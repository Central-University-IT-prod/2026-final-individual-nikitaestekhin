use crate::server::proto::proto::CreateEventRequest;
use anyhow::{Context, Result};
use chrono::Utc;
use clickhouse::Client;
use clickhouse::Row;
use serde::Serialize;
use serde_json::Value;
use std::collections::HashMap;
use uuid::Uuid;

#[derive(Serialize, Debug, Clone, Row)]
pub struct ClickHouseEvent {
    pub event_type: String,
    pub created_at: i64,
    pub saved_at: i64,

    #[serde(with = "clickhouse::serde::uuid")]
    pub session_id: Uuid,

    #[serde(with = "clickhouse::serde::uuid")]
    pub experiment_id: Uuid,

    #[serde(with = "clickhouse::serde::uuid")]
    pub subject_id: Uuid,

    #[serde(with = "clickhouse::serde::uuid")]
    pub variant_id: Uuid,

    #[serde(with = "clickhouse::serde::uuid")]
    pub event_id: Uuid,

    pub int_props: HashMap<String, i64>,
    pub str_props: HashMap<String, String>,
}

impl From<&CreateEventRequest> for ClickHouseEvent {
    fn from(event: &CreateEventRequest) -> Self {
        let now_millis = Utc::now().timestamp_millis();

        let event_millis = if event.created_at_unix_ms > 0 {
            event.created_at_unix_ms
        } else {
            now_millis
        };

        let parse_uuid_or_nil = |s: &str| -> Uuid { Uuid::parse_str(s).unwrap_or(Uuid::nil()) };

        let (int_props, str_props) = parse_and_split_props(&event.props);

        Self {
            event_type: event.event_type.clone(),
            created_at: event_millis,
            saved_at: now_millis,
            session_id: parse_uuid_or_nil(&event.session_id),
            experiment_id: parse_uuid_or_nil(&event.experiment_id),
            subject_id: parse_uuid_or_nil(&event.subject_id),
            variant_id: parse_uuid_or_nil(&event.variant_id),
            event_id: parse_uuid_or_nil(&event.event_id),
            int_props,
            str_props,
        }
    }
}

fn parse_and_split_props(json_str: &str) -> (HashMap<String, i64>, HashMap<String, String>) {
    let mut int_props = HashMap::new();
    let mut str_props = HashMap::new();

    let value: Value = match serde_json::from_str(json_str) {
        Ok(v) => v,
        Err(_) => return (int_props, str_props),
    };

    if let Value::Object(map) = value {
        for (key, val) in map {
            match val {
                Value::Number(n) => {
                    if let Some(i) = n.as_i64() {
                        int_props.insert(key, i);
                    } else if let Some(f) = n.as_f64() {
                        int_props.insert(key, f.round() as i64);
                    }
                }
                Value::String(s) => {
                    str_props.insert(key, s);
                }
                Value::Bool(b) => {
                    int_props.insert(key, if b { 1 } else { 0 });
                }
                _ => {}
            }
        }
    }

    (int_props, str_props)
}

pub async fn insert_single(client: &Client, event: &CreateEventRequest) -> Result<()> {
    let row = ClickHouseEvent::from(event);

    let mut insert = client
        .insert::<ClickHouseEvent>("events")
        .await
        .context("ClickHouse insert init failed")?;

    insert
        .write(&row)
        .await
        .context("ClickHouse write failed")?;

    insert.end().await.context("ClickHouse insert end failed")?;

    Ok(())
}

pub async fn insert_batch(client: &Client, events: &[CreateEventRequest]) -> Result<()> {
    if events.is_empty() {
        return Ok(());
    }

    let mut insert = client
        .insert::<ClickHouseEvent>("events")
        .await
        .context("Batch insert init failed")?;

    for event in events {
        let row = ClickHouseEvent::from(event);
        insert.write(&row).await.context("Batch row write failed")?;
    }

    insert.end().await.context("Batch insert finalize failed")?;

    Ok(())
}

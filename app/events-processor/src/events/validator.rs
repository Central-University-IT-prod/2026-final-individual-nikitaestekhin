use super::schema_cache::SchemaCache;
use crate::server::proto::proto::CreateEventRequest;
use anyhow::Result;
use serde_json::Value;
use tracing::debug;
use uuid::Uuid;

pub async fn validate_event(
    req: &CreateEventRequest,
    schema_cache: &SchemaCache,
) -> Result<(), String> {
    parse_uuid(&req.event_id, "event_id")?;
    parse_uuid(&req.session_id, "session_id")?;
    parse_uuid(&req.subject_id, "subject_id")?;
    parse_uuid(&req.variant_id, "variant_id")?;

    let compiled_schema = schema_cache
        .get_schema(&req.event_type)
        .await
        .map_err(|e| format!("Schema load failed for type '{}': {}", req.event_type, e))?;

    let props: Value =
        serde_json::from_str(&req.props).map_err(|e| format!("Invalid JSON in 'props': {}", e))?;

    let mut errors = compiled_schema.validator.iter_errors(&props);

    if let Some(first_error) = errors.next() {
        let path_str = first_error.instance_path().to_string();
        let display_path = if path_str.is_empty() {
            "<root>".to_string()
        } else {
            path_str
        };

        return Err(format!(
            "Schema validation failed for event_type '{}': [{}] {}",
            req.event_type, display_path, first_error
        ));
    }

    debug!(
        event_type = %req.event_type,
        event_id = %req.event_id,
        "Event validated successfully against catalog schema"
    );

    Ok(())
}

fn parse_uuid(s: &str, field: &str) -> Result<Uuid, String> {
    Uuid::parse_str(s).map_err(|_| format!("Invalid UUID format in field '{}': {}", field, s))
}

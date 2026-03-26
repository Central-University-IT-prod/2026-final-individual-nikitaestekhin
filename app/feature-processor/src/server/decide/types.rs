use chrono::{DateTime, Utc};
use serde::{Deserialize, Serialize};
use sqlx::FromRow;
use uuid::Uuid;

pub const NULL_UUID: &str = "00000000-0000-0000-0000-000000000000";
pub const CACHE_TTL_SECONDS: i64 = 3600;

pub const DECISION_CACHE_PREFIX: &str = "ab:decision:";
pub const COOLDOWN_PREFIX: &str = "ab:cooldown:";
pub const ACTIVE_EXPERIMENTS_PREFIX: &str = "ab:active_experiments:";

#[derive(Debug, Clone, FromRow)]
#[allow(dead_code)]
pub struct ExperimentVariant {
    pub id: Uuid,
    pub name: String,
    pub value: String,
    pub weight: i32,
    #[sqlx(default)]
    pub is_control: bool,
}

#[derive(Debug, Clone)]
#[allow(dead_code)]
pub struct ExperimentVersion {
    pub id: Uuid,
    pub experiment_id: Uuid,
    pub feature_key: String,
    pub version_number: i32,
    pub status: String,
    pub audience_percentage: i32,
    pub targeting_dsl_compiled: Option<String>,
    pub variants: Vec<ExperimentVariant>,
    pub started_at: Option<DateTime<Utc>>,
}

#[derive(Debug, Clone, FromRow)]
#[allow(dead_code)]
pub struct FeatureFlag {
    pub id: Uuid,
    pub feature_key: String,
    pub feature_type: String,
    pub default_value: String,
    pub is_active: bool,
}

#[derive(Debug, Clone)]
pub struct Decision {
    pub value: String,
    pub variant_id: Uuid,
    pub experiment_id: Uuid,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CachedDecision {
    pub value: String,
    pub variant_id: String,
    pub experiment_id: String,
}

impl CachedDecision {
    pub fn from_decision(decision: &Decision) -> Self {
        Self {
            value: decision.value.clone(),
            variant_id: decision.variant_id.to_string(),
            experiment_id: decision.experiment_id.to_string(),
        }
    }

    pub fn to_decision(&self) -> Option<Decision> {
        Some(Decision {
            value: self.value.clone(),
            variant_id: Uuid::parse_str(&self.variant_id).ok()?,
            experiment_id: Uuid::parse_str(&self.experiment_id).ok()?,
        })
    }
}

#[derive(Debug, Clone)]
pub struct ExperimentDecisionRecord {
    pub decision_id: Uuid,
    pub subject_id: String,
    pub feature_key: String,
    pub experiment_id: Option<Uuid>,
    pub variant_id: Option<Uuid>,
    pub value: String,
}

#[derive(Debug, Clone)]
pub struct FeatureValueRequest {
    pub feature_key: String,
    pub subject_id: String,
    pub subject_attributes: String,
}

#[derive(Debug, Clone)]
pub struct FeatureValueResponse {
    pub value: String,
    pub variant_id: String,
    pub experiment_id: String,
}

impl FeatureValueResponse {
    pub fn from_decision(decision: &Decision) -> Self {
        Self {
            value: decision.value.clone(),
            variant_id: if decision.variant_id.is_nil() {
                NULL_UUID.to_string()
            } else {
                decision.variant_id.to_string()
            },
            experiment_id: if decision.experiment_id.is_nil() {
                NULL_UUID.to_string()
            } else {
                decision.experiment_id.to_string()
            },
        }
    }
}



#[derive(Debug, Clone)]
pub struct RolloutConfig {
    pub id: Uuid,
    pub experiment_id: Uuid,
    pub default_value: String,
    pub variant_id: Uuid,
    pub start_time: DateTime<Utc>,
    pub end_time: DateTime<Utc>, 
    pub enabled: bool,
}

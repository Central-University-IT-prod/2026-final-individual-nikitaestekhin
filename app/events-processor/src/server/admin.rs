use crate::server::proto::proto::{
    ValidateInstanceRequest, ValidateInstanceResponse, ValidateSchemaRequest,
    ValidateSchemaResponse, schema_validation_service_server::SchemaValidationService,
};
use serde_json::Value;
use std::time::Instant;
use tonic::{Request, Response, Status};
use tracing::{debug, info, warn};

#[derive(Debug, Default)]
pub struct AdminServiceImpl {}

#[tonic::async_trait]
impl SchemaValidationService for AdminServiceImpl {
    async fn validate_schema(
        &self,
        request: Request<ValidateSchemaRequest>,
    ) -> Result<Response<ValidateSchemaResponse>, Status> {
        let start = Instant::now();
        let req = request.into_inner();
        let schema_json = req.schema_json.trim();

        if schema_json.is_empty() {
            return Ok(Response::new(ValidateSchemaResponse {
                is_valid: false,
                errors: vec!["Schema cannot be empty".to_string()],
            }));
        }

        let schema_value: Value = serde_json::from_str(schema_json).map_err(|e| {
            warn!(event = "schema_parse_failed", error = %e, "Invalid JSON syntax");
            Status::invalid_argument(format!("Invalid JSON syntax: {}", e))
        })?;

        let mut errors = Vec::new();
        if let Err(meta_error) = jsonschema::draft7::meta::validate(&schema_value) {
            errors.push(format!("Meta-schema violation: {}", meta_error));
        }

        let has_external_refs = has_external_references(&schema_value);
        if has_external_refs {
            errors.push(
                "External $ref references detected (schemas must be self-contained). \
                 Only fragment references (#/...) are allowed for Rust validation compatibility."
                    .to_string(),
            );
        }

        if errors.is_empty() {
            match jsonschema::draft7::new(&schema_value) {
                Ok(_) => debug!(event = "schema_compiled_successfully"),
                Err(e) => errors.push(format!("Schema compilation failed: {}", e)),
            }
        }

        if !is_object_type_schema(&schema_value) {
            errors.push(
                "Event schema root must describe an 'object' type \
                 (events.props are always JSON objects per LOTTY specification)"
                    .to_string(),
            );
        }

        let is_valid = errors.is_empty();
        let duration_ms = start.elapsed().as_millis() as i32;

        if is_valid {
            info!(
                event = "schema_validated",
                duration_ms = duration_ms,
                has_external_refs = has_external_refs,
                "Schema validation succeeded"
            );
        } else {
            warn!(
                event = "schema_validation_failed",
                duration_ms = duration_ms,
                error_count = errors.len(),
                sample_error = errors.first().map(|s| s.as_str()).unwrap_or(""),
                "Schema validation failed"
            );
        }

        Ok(Response::new(ValidateSchemaResponse { is_valid, errors }))
    }

    async fn validate_instance(
        &self,
        request: Request<ValidateInstanceRequest>,
    ) -> Result<Response<ValidateInstanceResponse>, Status> {
        let start = Instant::now();
        let req = request.into_inner();

        let schema_value: Value = serde_json::from_str(&req.schema_json)
            .map_err(|e| Status::invalid_argument(format!("Invalid schema JSON: {}", e)))?;
        let instance: Value = serde_json::from_str(&req.instance_json)
            .map_err(|e| Status::invalid_argument(format!("Invalid instance JSON: {}", e)))?;

        let validator = jsonschema::draft7::new(&schema_value)
            .map_err(|e| Status::invalid_argument(format!("Schema compilation failed: {}", e)))?;

        let is_valid = validator.is_valid(&instance);
        let mut errors = Vec::new();

        if !is_valid {
            for error in validator.iter_errors(&instance).take(5) {
                let path = error.instance_path().to_string();
                errors.push(format!(
                    "[{}] {}",
                    if path.is_empty() { "<root>" } else { &path },
                    error
                ));
            }
        }

        let duration_ms = start.elapsed().as_millis() as i32;
        debug!(
            event = "instance_validated",
            is_valid = is_valid,
            duration_ms = duration_ms,
            error_count = errors.len(),
            "Instance validation completed"
        );

        Ok(Response::new(ValidateInstanceResponse { is_valid, errors }))
    }
}

fn has_external_references(value: &Value) -> bool {
    use serde_json::Value::*;
    match value {
        Object(map) => {
            for (key, val) in map {
                if key == "$ref" {
                    if let String(ref_str) = val {
                        if !ref_str.starts_with('#') {
                            return true;
                        }
                    }
                } else if has_external_references(val) {
                    return true;
                }
            }
            false
        }
        Array(arr) => arr.iter().any(has_external_references),
        _ => false,
    }
}

fn is_object_type_schema(schema: &Value) -> bool {
    if let Value::Bool(b) = schema {
        return *b;
    }
    if let Value::Object(map) = schema {
        if let Some(type_val) = map.get("type") {
            return match type_val {
                Value::String(t) => t == "object",
                Value::Array(arr) => arr.iter().any(|v| v == "object"),
                _ => false,
            };
        }
        map.contains_key("properties")
            || map.contains_key("patternProperties")
            || map.contains_key("additionalProperties")
            || map.contains_key("required")
    } else {
        false
    }
}

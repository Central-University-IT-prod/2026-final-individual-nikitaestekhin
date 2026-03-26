use crate::executor::{EvaluationContext, GuardrailExecutor, TargetingExecutor};
use crate::executor::{EvaluationError, MetricExecutor};
use crate::parser::{
    GuardrailExpr, MetricExpr, TargetingExpr, parse_metric_expr, parse_targeting_expr,
};
use crate::server::proto::proto::{
    CalculateMetricRequest, CalculateMetricResponse, CalculatePlotRequest, CalculatePlotResponse,
    GuardrailExecuteRequest, GuardrailExecuteResponse, PlotPoint, VariantMetricResult,
    VariantPlotResult,
};
use crate::server::proto::proto::{
    CompilationError, CompileRequest, CompileResponse, MetricOperationStatus,
    TargetingExecuteRequest, TargetingResult, dsl_service_server::DslService,
};
use crate::service::guardrail_compiler::{GuardrailCompilationError, GuardrailCompiler};

use base64::{Engine, engine::general_purpose};
use std::sync::Arc;
use tonic::{Request, Response, Status};
use tracing::{error, info, warn};
use uuid::Uuid;

#[derive(Clone)]
pub struct DslServiceImpl {
    guardrail_compiler: Arc<GuardrailCompiler>,
    metric_executor: Arc<MetricExecutor>,
}

impl DslServiceImpl {
    pub fn new(
        guardrail_compiler: Arc<GuardrailCompiler>,
        metric_executor: Arc<MetricExecutor>,
    ) -> Self {
        Self {
            guardrail_compiler,
            metric_executor,
        }
    }
}

impl Default for DslServiceImpl {
    fn default() -> Self {
        panic!(
            "DslServiceImpl::default() is not supported. Use DslServiceImpl::new() with dependencies."
        )
    }
}

#[tonic::async_trait]
impl DslService for DslServiceImpl {
    async fn execute_guardrail(
        &self,
        request: Request<GuardrailExecuteRequest>,
    ) -> Result<Response<GuardrailExecuteResponse>, Status> {
        let req = request.into_inner();

        info!(
            event = "execute_guardrail_requested",
            experiment_id = %req.experiment_id,
            variant_count = req.variants_ids.len(),
            "ExecuteGuardrail request received"
        );

        if req.compiled_guardrail_base64.trim().is_empty() {
            return Ok(Response::new(GuardrailExecuteResponse {
                status: MetricOperationStatus::ValidationError as i32,
                triggered: false,
                intermediate_values: Vec::new(),
                errors: vec![compilation_error(
                    "VALIDATION",
                    "compiled_guardrail_base64 cannot be empty",
                )],
            }));
        }

        let compiled_binary = match base64::Engine::decode(
            &base64::engine::general_purpose::STANDARD,
            &req.compiled_guardrail_base64,
        ) {
            Ok(bytes) => bytes,
            Err(e) => {
                return Ok(Response::new(GuardrailExecuteResponse {
                    status: MetricOperationStatus::ParseError as i32,
                    triggered: false,
                    intermediate_values: Vec::new(),
                    errors: vec![compilation_error(
                        "PARSE_ERROR",
                        &format!("Failed to decode base64: {}", e),
                    )],
                }));
            }
        };

        let ast = match GuardrailExpr::from_bytes(&compiled_binary) {
            Ok(expr) => expr,
            Err(e) => {
                return Ok(Response::new(GuardrailExecuteResponse {
                    status: MetricOperationStatus::ParseError as i32,
                    triggered: false,
                    intermediate_values: Vec::new(),
                    errors: vec![compilation_error(
                        "PARSE_ERROR",
                        &format!("Failed to deserialize: {}", e),
                    )],
                }));
            }
        };

        let variant_ids: Vec<Uuid> = req
            .variants_ids
            .iter()
            .filter_map(|id_str| match Uuid::parse_str(id_str) {
                Ok(uuid) => Some(uuid),
                Err(e) => {
                    warn!(
                        event = "invalid_variant_id_format",
                        variant_id = %id_str,
                        error = %e,
                        "Invalid UUID format for variant_id"
                    );
                    None
                }
            })
            .collect();

        if variant_ids.is_empty() {
            return Ok(Response::new(GuardrailExecuteResponse {
                status: MetricOperationStatus::ValidationError as i32,
                triggered: false,
                intermediate_values: Vec::new(),
                errors: vec![compilation_error(
                    "VALIDATION",
                    "No valid variant_ids provided",
                )],
            }));
        }

        let context = EvaluationContext::new();
        let executor = GuardrailExecutor::new(
            (*self.metric_executor).clone(),
            req.experiment_id,
            variant_ids,
            None,
        );

        match executor.execute(&ast, &context).await {
            Ok(triggered) => {
                let intermediate_values: Vec<_> = context
                    .get_values()
                    .into_iter()
                    .map(|v| crate::server::proto::proto::IntermediateValue {
                        function_name: v.function_name,
                        metric_name: v.metric_name,
                        window: v.window,
                        value: v.value,
                        sample_size: v.sample_size,
                    })
                    .collect();

                info!(
                    event = "execute_guardrail_success",
                    triggered = triggered,
                    intermediate_count = intermediate_values.len(),
                    "Guardrail executed successfully"
                );

                Ok(Response::new(GuardrailExecuteResponse {
                    status: MetricOperationStatus::Success as i32,
                    triggered,
                    intermediate_values,
                    errors: Vec::new(),
                }))
            }
            Err(e) => {
                let error_msg = e.to_string();
                warn!(
                    event = "execute_guardrail_failed",
                    error = %e,
                    "Guardrail execution failed"
                );

                Ok(Response::new(GuardrailExecuteResponse {
                    status: MetricOperationStatus::Failed as i32,
                    triggered: false,
                    intermediate_values: Vec::new(),
                    errors: vec![compilation_error("EXECUTION_ERROR", &error_msg)],
                }))
            }
        }
    }

    async fn compile_metric(
        &self,
        request: Request<CompileRequest>,
    ) -> Result<Response<CompileResponse>, Status> {
        let req = request.into_inner();

        info!(
            event = "compile_metric_requested",
            dsl_len = req.dsl_expression.len(),
            "CompileMetric request received"
        );

        if let Err(status) = validate_request(&req) {
            warn!(
                event = "compile_metric_validation_failed",
                error = %status,
                "Request validation failed"
            );
            return Ok(Response::new(CompileResponse {
                status: MetricOperationStatus::ValidationError as i32,
                compiled_base64: None,
                errors: vec![compilation_error("VALIDATION", &status.message())],
            }));
        }

        let ast = match parse_metric_expr(&req.dsl_expression) {
            Ok(expr) => expr,
            Err(parse_err) => {
                warn!(
                    event = "metric_parse_failed",
                    error = %parse_err,
                    "Failed to parse metric DSL"
                );
                return Ok(Response::new(CompileResponse {
                    status: MetricOperationStatus::ParseError as i32,
                    compiled_base64: None,
                    errors: vec![compilation_error(
                        "PARSE_ERROR",
                        &format!("Failed to parse DSL: {}", parse_err),
                    )],
                }));
            }
        };

        if let Err(validation_err) = validate_metric_ast(&ast) {
            warn!(
                event = "metric_validation_failed",
                error = %validation_err,
                "Metric AST validation failed"
            );
            return Ok(Response::new(CompileResponse {
                status: MetricOperationStatus::ValidationError as i32,
                compiled_base64: None,
                errors: vec![compilation_error("VALIDATION", &validation_err)],
            }));
        }

        let compiled_binary = match ast.to_bytes() {
            Ok(bytes) => bytes,
            Err(serde_err) => {
                error!(
                    event = "metric_serialization_failed",
                    error = %serde_err,
                    "Failed to serialize metric AST"
                );
                return Ok(Response::new(CompileResponse {
                    status: MetricOperationStatus::InternalError as i32,
                    compiled_base64: None,
                    errors: vec![compilation_error(
                        "SERIALIZATION_ERROR",
                        &format!("Failed to serialize: {}", serde_err),
                    )],
                }));
            }
        };

        let compiled_base64 = Some(general_purpose::STANDARD.encode(&compiled_binary));

        info!(
            event = "metric_compiled",
            binary_size = compiled_binary.len(),
            "Metric compiled successfully"
        );

        Ok(Response::new(CompileResponse {
            status: MetricOperationStatus::Success as i32,
            compiled_base64,
            errors: Vec::new(),
        }))
    }

    async fn compile_targeting(
        &self,
        request: Request<CompileRequest>,
    ) -> Result<Response<CompileResponse>, Status> {
        let req = request.into_inner();

        info!(
            event = "compile_targeting_requested",
            dsl_len = req.dsl_expression.len(),
            "CompileTargeting request received"
        );

        if let Err(status) = validate_request(&req) {
            warn!(
                event = "compile_targeting_validation_failed",
                error = %status,
                "Request validation failed"
            );
            return Ok(Response::new(CompileResponse {
                status: MetricOperationStatus::ValidationError as i32,
                compiled_base64: None,
                errors: vec![compilation_error("VALIDATION", &status.message())],
            }));
        }

        let ast = match parse_targeting_expr(&req.dsl_expression) {
            Ok(expr) => expr,
            Err(parse_err) => {
                warn!(
                    event = "targeting_parse_failed",
                    error = %parse_err,
                    "Failed to parse targeting DSL"
                );
                return Ok(Response::new(CompileResponse {
                    status: MetricOperationStatus::ParseError as i32,
                    compiled_base64: None,
                    errors: vec![compilation_error(
                        "PARSE_ERROR",
                        &format!("Failed to parse DSL: {}", parse_err),
                    )],
                }));
            }
        };

        if let Err(validation_err) = validate_targeting_ast(&ast) {
            warn!(
                event = "targeting_validation_failed",
                error = %validation_err,
                "Targeting AST validation failed"
            );
            return Ok(Response::new(CompileResponse {
                status: MetricOperationStatus::ValidationError as i32,
                compiled_base64: None,
                errors: vec![compilation_error("VALIDATION", &validation_err)],
            }));
        }

        let compiled_binary = match ast.to_bytes() {
            Ok(bytes) => bytes,
            Err(serde_err) => {
                error!(
                    event = "targeting_serialization_failed",
                    error = %serde_err,
                    "Failed to serialize targeting AST"
                );
                return Ok(Response::new(CompileResponse {
                    status: MetricOperationStatus::InternalError as i32,
                    compiled_base64: None,
                    errors: vec![compilation_error(
                        "SERIALIZATION_ERROR",
                        &format!("Failed to serialize: {}", serde_err),
                    )],
                }));
            }
        };

        let compiled_base64 = Some(general_purpose::STANDARD.encode(&compiled_binary));

        info!(
            event = "targeting_compiled",
            binary_size = compiled_binary.len(),
            "Targeting compiled successfully"
        );

        Ok(Response::new(CompileResponse {
            status: MetricOperationStatus::Success as i32,
            compiled_base64,
            errors: Vec::new(),
        }))
    }

    async fn compile_guardrail(
        &self,
        request: Request<CompileRequest>,
    ) -> Result<Response<CompileResponse>, Status> {
        let req = request.into_inner();

        info!(
            event = "compile_guardrail_requested",
            dsl_len = req.dsl_expression.len(),
            "CompileGuardrail request received"
        );

        if req.dsl_expression.trim().is_empty() {
            return Ok(Response::new(CompileResponse {
                status: MetricOperationStatus::ValidationError as i32,
                compiled_base64: None,
                errors: vec![compilation_error(
                    "VALIDATION",
                    "DSL expression cannot be empty",
                )],
            }));
        }

        match self.guardrail_compiler.compile(&req.dsl_expression).await {
            Ok(compiled_base64) => {
                info!(
                    event = "guardrail_compiled_success",
                    base64_len = compiled_base64.len(),
                    "Guardrail compiled successfully"
                );

                Ok(Response::new(CompileResponse {
                    status: MetricOperationStatus::Success as i32,
                    compiled_base64: Some(compiled_base64),
                    errors: Vec::new(),
                }))
            }
            Err(e) => {
                let (status, error_msg) = match &e {
                    GuardrailCompilationError::ParseError(msg) => {
                        (MetricOperationStatus::ParseError, msg.clone())
                    }
                    GuardrailCompilationError::UnknownMetric(msg) => (
                        MetricOperationStatus::ValidationError,
                        format!("Unknown metric(s): {}", msg),
                    ),
                    GuardrailCompilationError::SerializationError(msg) => {
                        (MetricOperationStatus::InternalError, msg.clone())
                    }
                    GuardrailCompilationError::DatabaseError(msg) => {
                        (MetricOperationStatus::InternalError, msg.clone())
                    }
                };

                warn!(
                    event = "guardrail_compilation_failed",
                    "Guardrail compilation failed"
                );

                Ok(Response::new(CompileResponse {
                    status: status as i32,
                    compiled_base64: None,
                    errors: vec![compilation_error("COMPILATION_ERROR", &error_msg)],
                }))
            }
        }
    }

    async fn execute_targeting(
        &self,
        request: Request<TargetingExecuteRequest>,
    ) -> Result<Response<TargetingResult>, Status> {
        let req = request.into_inner();

        info!(
            event = "execute_targeting_requested",
            dsl_len = req.dsl.len(),
            data_len = req.data.len(),
            "ExecuteTargeting request received"
        );

        if req.dsl.trim().is_empty() {
            return Err(Status::invalid_argument("DSL expression cannot be empty"));
        }

        if req.data.trim().is_empty() {
            return Err(Status::invalid_argument("Data JSON cannot be empty"));
        }

        let compiled_binary =
            match base64::Engine::decode(&base64::engine::general_purpose::STANDARD, &req.dsl) {
                Ok(bytes) => bytes,
                Err(e) => {
                    return Err(Status::invalid_argument(format!(
                        "Failed to decode base64: {}",
                        e
                    )));
                }
            };

        let ast = match TargetingExpr::from_bytes(&compiled_binary) {
            Ok(expr) => expr,
            Err(e) => {
                return Err(Status::internal(format!(
                    "Failed to deserialize targeting expression: {}",
                    e
                )));
            }
        };

        let data: serde_json::Value = match serde_json::from_str(&req.data) {
            Ok(value) => value,
            Err(e) => {
                return Err(Status::invalid_argument(format!(
                    "Invalid JSON data: {}",
                    e
                )));
            }
        };

        let executor = TargetingExecutor::new(data);
        match executor.execute(&ast) {
            Ok(result) => {
                info!(
                    event = "execute_targeting_success",
                    result = result,
                    "Targeting executed successfully"
                );

                Ok(Response::new(TargetingResult { result }))
            }
            Err(e) => {
                let status = match &e {
                    EvaluationError::TypeMismatch { .. } => {
                        Status::failed_precondition(e.to_string())
                    }
                };

                warn!(
                    event = "execute_targeting_failed",
                    error = %e,
                    "Targeting execution failed"
                );

                Err(status)
            }
        }
    }

    async fn calculate_metric(
        &self,
        request: Request<CalculateMetricRequest>,
    ) -> Result<Response<CalculateMetricResponse>, Status> {
        let req = request.into_inner();

        info!(
            event = "calculate_metric_requested",
            experiment_id = %req.experiment_id,
            variant_count = req.variant_ids.len(),
            "CalculateMetric request received"
        );

        if req.variant_ids.is_empty() {
            return Ok(Response::new(CalculateMetricResponse {
                status: MetricOperationStatus::ValidationError as i32,
                variant_results: Vec::new(),
                errors: vec![compilation_error(
                    "VALIDATION",
                    "variant_ids cannot be empty",
                )],
            }));
        }

        let variant_ids: Vec<Uuid> = req
            .variant_ids
            .iter()
            .filter_map(|id_str| match Uuid::parse_str(id_str) {
                Ok(uuid) => Some(uuid),
                Err(e) => {
                    warn!(
                        event = "invalid_variant_id_format",
                        variant_id = %id_str,
                        error = %e,
                        "Invalid UUID format for variant_id"
                    );
                    None
                }
            })
            .collect();

        if variant_ids.len() != req.variant_ids.len() {
            return Ok(Response::new(CalculateMetricResponse {
                status: MetricOperationStatus::ValidationError as i32,
                variant_results: Vec::new(),
                errors: vec![compilation_error(
                    "VALIDATION",
                    "One or more variant_ids have invalid UUID format",
                )],
            }));
        }

        let ast =
            match base64::Engine::decode(&base64::engine::general_purpose::STANDARD, &req.metric) {
                Ok(bytes) => match MetricExpr::from_bytes(&bytes) {
                    Ok(expr) => expr,
                    Err(e) => {
                        return Ok(Response::new(CalculateMetricResponse {
                            status: MetricOperationStatus::ParseError as i32,
                            variant_results: Vec::new(),
                            errors: vec![compilation_error(
                                "PARSE_ERROR",
                                &format!("Failed to deserialize: {}", e),
                            )],
                        }));
                    }
                },
                Err(e) => {
                    return Ok(Response::new(CalculateMetricResponse {
                        status: MetricOperationStatus::ParseError as i32,
                        variant_results: Vec::new(),
                        errors: vec![compilation_error(
                            "PARSE_ERROR",
                            &format!("Failed to decode base64: {}", e),
                        )],
                    }));
                }
            };

        let time_range = req.time_range.map(|tr| (tr.start_unix_ms, tr.end_unix_ms));

        info!(
            event = "calculate_metric_executing",
            variant_ids = ?variant_ids,
            "Executing metric calculation"
        );

        match self
            .metric_executor
            .calculate_metric(&ast, &req.experiment_id, &variant_ids, time_range)
            .await
        {
            Ok(results) => {
                let variant_results: Vec<_> = req
                    .variant_ids
                    .iter()
                    .map(|original_id_str| {
                        if let Ok(uuid) = Uuid::parse_str(original_id_str) {
                            let (value, _) = results.get(&uuid).unwrap_or(&(0.0, 0));
                            VariantMetricResult {
                                variant_id: original_id_str.clone(),
                                value: *value,
                                error: None,
                            }
                        } else {
                            VariantMetricResult {
                                variant_id: original_id_str.clone(),
                                value: 0.0,
                                error: Some("Invalid UUID format".to_string()),
                            }
                        }
                    })
                    .collect();

                info!(
                    event = "calculate_metric_success",
                    variant_count = variant_results.len(),
                    "Metric calculated successfully"
                );

                Ok(Response::new(CalculateMetricResponse {
                    status: MetricOperationStatus::Success as i32,
                    variant_results,
                    errors: Vec::new(),
                }))
            }
            Err(e) => {
                let error_msg = e.to_string();
                warn!(
                    event = "calculate_metric_failed",
                    error = %e,
                    "Metric calculation failed"
                );

                Ok(Response::new(CalculateMetricResponse {
                    status: MetricOperationStatus::Failed as i32,
                    variant_results: Vec::new(),
                    errors: vec![compilation_error("EXECUTION_ERROR", &error_msg)],
                }))
            }
        }
    }

    async fn calculate_plot(
        &self,
        request: Request<CalculatePlotRequest>,
    ) -> Result<Response<CalculatePlotResponse>, Status> {
        let req = request.into_inner();

        info!(
            event = "calculate_plot_requested",
            experiment_id = %req.experiment_id,
            variant_count = req.variant_ids.len(),
            "CalculatePlot request received"
        );

        if req.variant_ids.is_empty() {
            return Ok(Response::new(CalculatePlotResponse {
                status: MetricOperationStatus::ValidationError as i32,
                variant_plots: Vec::new(),
                errors: vec![compilation_error(
                    "VALIDATION",
                    "variant_ids cannot be empty",
                )],
            }));
        }

        let variant_ids: Vec<Uuid> = req
            .variant_ids
            .iter()
            .filter_map(|id_str| match Uuid::parse_str(id_str) {
                Ok(uuid) => Some(uuid),
                Err(e) => {
                    warn!(
                        event = "invalid_variant_id_format",
                        variant_id = %id_str,
                        error = %e,
                        "Invalid UUID format for variant_id"
                    );
                    None
                }
            })
            .collect();

        if variant_ids.len() != req.variant_ids.len() {
            return Ok(Response::new(CalculatePlotResponse {
                status: MetricOperationStatus::ValidationError as i32,
                variant_plots: Vec::new(),
                errors: vec![compilation_error(
                    "VALIDATION",
                    "One or more variant_ids have invalid UUID format",
                )],
            }));
        }

        let ast = match general_purpose::STANDARD.decode(&req.compiled_metric_base64) {
            Ok(bytes) => match MetricExpr::from_bytes(&bytes) {
                Ok(expr) => expr,
                Err(e) => {
                    return Ok(Response::new(CalculatePlotResponse {
                        status: MetricOperationStatus::ParseError as i32,
                        variant_plots: Vec::new(),
                        errors: vec![compilation_error(
                            "PARSE_ERROR",
                            &format!("Failed to deserialize: {}", e),
                        )],
                    }));
                }
            },
            Err(e) => {
                return Ok(Response::new(CalculatePlotResponse {
                    status: MetricOperationStatus::ParseError as i32,
                    variant_plots: Vec::new(),
                    errors: vec![compilation_error(
                        "PARSE_ERROR",
                        &format!("Failed to decode base64: {}", e),
                    )],
                }));
            }
        };

        let bucket = req
            .bucket
            .ok_or_else(|| Status::invalid_argument("time_bucket is required"))?;

        let time_range = req
            .time_range
            .ok_or_else(|| Status::invalid_argument("time_range is required"))?;

        info!(
            event = "calculate_plot_executing",
            variant_ids = ?variant_ids,
            time_range_start = time_range.start_unix_ms,
            time_range_end = time_range.end_unix_ms,
            "Executing plot calculation"
        );

        match self
            .metric_executor
            .calculate_plot(
                &ast,
                &req.experiment_id,
                &variant_ids,
                (time_range.start_unix_ms, time_range.end_unix_ms),
                &bucket,
            )
            .await
        {
            Ok(results) => {
                let variant_plots: Vec<_> = results
                    .into_iter()
                    .map(|(variant_id, points)| {
                        let points = points
                            .into_iter()
                            .map(|p| PlotPoint {
                                timestamp_unix_ms: p.timestamp_ms,
                                value: p.value,
                                sample_size: p.sample_size,
                            })
                            .collect();
                        VariantPlotResult {
                            variant_id: variant_id.to_string(),
                            points,
                            error: None,
                        }
                    })
                    .collect();

                info!(
                    event = "calculate_plot_success",
                    variant_count = variant_plots.len(),
                    "Plot calculated successfully"
                );

                Ok(Response::new(CalculatePlotResponse {
                    status: MetricOperationStatus::Success as i32,
                    variant_plots,
                    errors: Vec::new(),
                }))
            }
            Err(e) => {
                let error_msg = e.to_string();
                let status_code = match &e {
                    crate::executor::MetricExecutionError::TooManyPlotPoints { .. } => {
                        MetricOperationStatus::ValidationError
                    }
                    _ => MetricOperationStatus::Failed,
                };

                warn!(
                    event = "calculate_plot_failed",
                    error = %e,
                    "Plot calculation failed"
                );

                Ok(Response::new(CalculatePlotResponse {
                    status: status_code as i32,
                    variant_plots: Vec::new(),
                    errors: vec![compilation_error("EXECUTION_ERROR", &error_msg)],
                }))
            }
        }
    }
}

fn validate_request(req: &CompileRequest) -> Result<(), Status> {
    if req.dsl_expression.trim().is_empty() {
        return Err(Status::invalid_argument("DSL expression cannot be empty"));
    }

    if req.dsl_expression.len() > 10240 {
        return Err(Status::invalid_argument(
            "DSL expression exceeds maximum size (10KB)",
        ));
    }

    Ok(())
}

fn validate_metric_ast(expr: &MetricExpr) -> Result<(), String> {
    match expr {
        MetricExpr::MetricRef { name, .. } => Err(format!(
            "Metric references (m.{}) are not allowed in metric definitions. \
             Use guardrails for metric compositions.",
            name
        )),

        MetricExpr::AggregationCall { window: None, .. } => Ok(()),

        MetricExpr::AggregationCall {
            window: Some(_),
            name,
            ..
        } => Err(format!(
            "Time windows are not allowed in metric definitions for aggregation '{}'. \
             Windows are specified during calculation (calc_metric/calc_plot).",
            name
        )),

        MetricExpr::Binary { left, right, .. } => {
            validate_metric_ast(left)?;
            validate_metric_ast(right)
        }

        MetricExpr::UnaryMinus { expr } => validate_metric_ast(expr),

        MetricExpr::Parenthesized { expr } => validate_metric_ast(expr),

        MetricExpr::FunnelCall { .. } => Ok(()),
        MetricExpr::Number { .. } => Ok(()),
    }
}

fn validate_targeting_ast(expr: &TargetingExpr) -> Result<(), String> {
    match expr {
        TargetingExpr::Comparison { field, value, .. } => {
            if field.parts.is_empty() {
                return Err("Field path cannot be empty".to_string());
            }

            if let crate::parser::TargetingValue::Date(date_str) = value {
                if !is_valid_date_format(date_str) {
                    return Err(format!(
                        "Invalid date format: '{}' (expected YYYY-MM-DD)",
                        date_str
                    ));
                }
            }

            Ok(())
        }

        TargetingExpr::In { values, .. } => {
            if values.is_empty() {
                warn!(
                    event = "targeting_in_empty_array",
                    "IN expression with empty array"
                );
            }
            Ok(())
        }

        TargetingExpr::Binary { left, right, .. } => {
            validate_targeting_ast(left)?;
            validate_targeting_ast(right)
        }

        TargetingExpr::Not { expr } => validate_targeting_ast(expr),

        TargetingExpr::Parenthesized { expr } => validate_targeting_ast(expr),
    }
}

fn is_valid_date_format(s: &str) -> bool {
    if s.len() != 10 {
        return false;
    }

    let chars: Vec<char> = s.chars().collect();

    if chars[4] != '-' || chars[7] != '-' {
        return false;
    }

    for (i, &c) in chars.iter().enumerate() {
        if i == 4 || i == 7 {
            continue;
        }
        if !c.is_ascii_digit() {
            return false;
        }
    }

    true
}

fn compilation_error(code: &str, message: &str) -> CompilationError {
    CompilationError {
        code: code.to_string(),
        message: message.to_string(),
    }
}

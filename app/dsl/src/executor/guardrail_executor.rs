use crate::executor::evaluation_context::EvaluationContext;
use crate::executor::metric_executor::MetricExecutor;
use crate::parser::{ComparisonOp, GuardrailExpr, GuardrailOp, MetricExpr, MetricOp};
use std::collections::HashMap;
use tracing::{debug, error, info};
use uuid::Uuid;

#[derive(Debug, thiserror::Error)]
pub enum GuardrailExecutionError {
    #[error("Database error: {0}")]
    DatabaseError(String),
    #[error("Invalid expression: {0}")]
    InvalidExpression(String),
}

pub struct GuardrailExecutor {
    metric_executor: MetricExecutor,
    experiment_id: String,
    variant_ids: Vec<Uuid>,
    time_range: Option<(i64, i64)>,
}

impl GuardrailExecutor {
    pub fn new(
        metric_executor: MetricExecutor,
        experiment_id: String,
        variant_ids: Vec<Uuid>,
        time_range: Option<(i64, i64)>,
    ) -> Self {
        Self {
            metric_executor,
            experiment_id,
            variant_ids,
            time_range,
        }
    }

    pub async fn execute(
        &self,
        expr: &GuardrailExpr,
        context: &EvaluationContext,
    ) -> Result<bool, GuardrailExecutionError> {
        info!(
            event = "guardrail_execution_started",
            experiment_id = %self.experiment_id,
            "Starting guardrail evaluation"
        );

        let result = self.evaluate_guardrail(expr, context).await?;

        info!(
            event = "guardrail_execution_completed",
            triggered = result,
            intermediate_count = context.get_values().len(),
            "Guardrail evaluation completed"
        );

        Ok(result)
    }

    async fn evaluate_guardrail(
        &self,
        expr: &GuardrailExpr,
        context: &EvaluationContext,
    ) -> Result<bool, GuardrailExecutionError> {
        match expr {
            GuardrailExpr::MetricComparison { left, op, right } => {
                self.evaluate_metric_comparison(left, right, op, context)
                    .await
            }
            GuardrailExpr::Binary { left, op, right } => {
                Box::pin(self.evaluate_binary(left, right, op, context)).await
            }
            GuardrailExpr::Not { expr } => {
                let inner = Box::pin(self.evaluate_guardrail(expr, context)).await?;
                Ok(!inner)
            }
            GuardrailExpr::Parenthesized { expr } => {
                Box::pin(self.evaluate_guardrail(expr, context)).await
            }
        }
    }

    async fn evaluate_metric_comparison(
        &self,
        left: &MetricExpr,
        right: &MetricExpr,
        op: &ComparisonOp,
        context: &EvaluationContext,
    ) -> Result<bool, GuardrailExecutionError> {
        debug!(
            event = "evaluating_metric_comparison",
            "Evaluating metric comparison"
        );

        let left_values = self.evaluate_metric_expr(left, context).await?;
        let right_values = self.evaluate_metric_expr(right, context).await?;

        let mut result = true;

        for (variant_id, (left_val, _)) in &left_values {
            if let Some((right_val, _)) = right_values.get(variant_id) {
                let comparison_result = match op {
                    ComparisonOp::Eq => (left_val - right_val).abs() < f64::EPSILON,
                    ComparisonOp::NotEq => (left_val - right_val).abs() >= f64::EPSILON,
                    ComparisonOp::Lt => left_val < right_val,
                    ComparisonOp::Le => left_val <= right_val,
                    ComparisonOp::Gt => left_val > right_val,
                    ComparisonOp::Ge => left_val >= right_val,
                };

                debug!(
                    event = "comparison_result",
                    variant_id = %variant_id,
                    left = left_val,
                    right = right_val,
                    op = ?op,
                    result = comparison_result,
                    "Comparison result for variant"
                );

                result = result && comparison_result;
            }
        }

        Ok(result)
    }

    async fn evaluate_binary(
        &self,
        left: &GuardrailExpr,
        right: &GuardrailExpr,
        op: &GuardrailOp,
        context: &EvaluationContext,
    ) -> Result<bool, GuardrailExecutionError> {
        let left_result = Box::pin(self.evaluate_guardrail(left, context)).await?;

        let right_result = match op {
            GuardrailOp::And => {
                if !left_result {
                    return Ok(false);
                }
                Box::pin(self.evaluate_guardrail(right, context)).await?
            }
            GuardrailOp::Or => {
                if left_result {
                    return Ok(true);
                }
                Box::pin(self.evaluate_guardrail(right, context)).await?
            }
        };

        Ok(match op {
            GuardrailOp::And => left_result && right_result,
            GuardrailOp::Or => left_result || right_result,
        })
    }

    async fn evaluate_metric_expr(
        &self,
        expr: &MetricExpr,
        context: &EvaluationContext,
    ) -> Result<HashMap<Uuid, (f64, u64)>, GuardrailExecutionError> {
        match expr {
            MetricExpr::AggregationCall {
                name,
                event_path,
                window,
            } => {
                let results = self
                    .metric_executor
                    .calculate_metric(
                        expr,
                        &self.experiment_id,
                        &self.variant_ids,
                        self.time_range,
                    )
                    .await
                    .map_err(|e| GuardrailExecutionError::DatabaseError(e.to_string()))?;

                for (_variant_id, (value, sample_size)) in &results {
                    context.record_aggregation(
                        name,
                        event_path,
                        window.as_ref(),
                        *value,
                        *sample_size,
                    );

                    debug!(
                        event = "aggregation_recorded",
                        function = %name,
                        value = value,
                        sample_size = sample_size,
                        "Recorded aggregation value"
                    );
                }

                Ok(results)
            }
            MetricExpr::Number { value } => {
                let mut results = HashMap::new();
                for variant_id in &self.variant_ids {
                    results.insert(*variant_id, (*value, 0));
                }
                Ok(results)
            }
            MetricExpr::Binary { left, op, right } => {
                let left_results = Box::pin(self.evaluate_metric_expr(left, context)).await?;
                let right_results = Box::pin(self.evaluate_metric_expr(right, context)).await?;

                let mut final_results = HashMap::new();
                for (variant_id, (left_val, left_size)) in &left_results {
                    if let Some((right_val, right_size)) = right_results.get(variant_id) {
                        let value = match op {
                            MetricOp::Add => left_val + right_val,
                            MetricOp::Sub => left_val - right_val,
                            MetricOp::Mul => left_val * right_val,
                            MetricOp::Div => {
                                if right_val.abs() < f64::EPSILON {
                                    return Err(GuardrailExecutionError::InvalidExpression(
                                        "Division by zero".to_string(),
                                    ));
                                }
                                left_val / right_val
                            }
                        };
                        final_results.insert(*variant_id, (value, *left_size + *right_size));
                    }
                }
                Ok(final_results)
            }
            MetricExpr::UnaryMinus { expr } => {
                let inner = Box::pin(self.evaluate_metric_expr(expr, context)).await?;
                Ok(inner.into_iter().map(|(k, (v, s))| (k, (-v, s))).collect())
            }
            MetricExpr::Parenthesized { expr } => {
                Box::pin(self.evaluate_metric_expr(expr, context)).await
            }
            MetricExpr::FunnelCall {
                start_event,
                end_event: _,
                window,
                attribution_fields: _,
            } => {
                let results = self
                    .metric_executor
                    .calculate_metric(
                        expr,
                        &self.experiment_id,
                        &self.variant_ids,
                        self.time_range,
                    )
                    .await
                    .map_err(|e| GuardrailExecutionError::DatabaseError(e.to_string()))?;

                for (_variant_id, (value, sample_size)) in &results {
                    context.record_aggregation(
                        "funnel",
                        start_event,
                        Some(window),
                        *value,
                        *sample_size,
                    );
                }

                Ok(results)
            }
            MetricExpr::MetricRef { .. } => Err(GuardrailExecutionError::InvalidExpression(
                "Metric references should be resolved before execution".to_string(),
            )),
        }
    }
}

use crate::parser::{GuardrailExpr, MetricExpr, parse_guardrail_expr};
use crate::repository::metric_repository::MetricRepository;
use anyhow::{Context, Result};
use base64::{Engine, engine::general_purpose};
use std::collections::{HashMap, HashSet};
use std::sync::Arc;
use tracing::{debug, info};

#[derive(Debug, thiserror::Error)]
pub enum GuardrailCompilationError {
    #[error("Parse error: {0}")]
    ParseError(String),

    #[error("Unknown metric: {0}")]
    UnknownMetric(String),

    #[error("Serialization error: {0}")]
    SerializationError(String),

    #[error("Database error: {0}")]
    DatabaseError(String),
}
pub struct GuardrailCompiler {
    metric_repo: Arc<MetricRepository>,
}

impl GuardrailCompiler {
    pub fn new(metric_repo: Arc<MetricRepository>) -> Self {
        Self { metric_repo }
    }

    pub async fn compile(&self, dsl_expression: &str) -> Result<String, GuardrailCompilationError> {
        info!(
            event = "guardrail_compilation_started",
            dsl_len = dsl_expression.len(),
            "Starting guardrail compilation (non-recursive mode)"
        );

        let guardrail_ast = parse_guardrail_expr(dsl_expression)
            .map_err(|e| GuardrailCompilationError::ParseError(e.to_string()))?;

        debug!(
            event = "guardrail_parsed",
            "Guardrail DSL parsed successfully"
        );

        let metric_refs = extract_metric_references(&guardrail_ast);

        if metric_refs.is_empty() {
            debug!(
                event = "no_metric_refs",
                "No metric references found in guardrail"
            );
        } else {
            debug!(
                event = "metric_refs_found",
                count = metric_refs.len(),
                refs = ?metric_refs,
                "Found metric references"
            );
        }

        let metric_map = self
            .load_metrics(&metric_refs)
            .await
            .map_err(|e| GuardrailCompilationError::DatabaseError(e.to_string()))?;

        let missing = metric_refs
            .iter()
            .filter(|name| !metric_map.contains_key(*name))
            .collect::<Vec<_>>();

        if !missing.is_empty() {
            return Err(GuardrailCompilationError::UnknownMetric(
                missing
                    .iter()
                    .map(|s| s.as_str())
                    .collect::<Vec<_>>()
                    .join(", "),
            ));
        }

        let resolved_ast = resolve_guardrail_one_level(guardrail_ast, &metric_map)
            .map_err(|e| GuardrailCompilationError::UnknownMetric(e))?;

        debug!(
            event = "guardrail_resolved",
            "Metric references resolved (one-level only)"
        );

        let compiled_binary = resolved_ast
            .to_bytes()
            .map_err(|e| GuardrailCompilationError::SerializationError(e.to_string()))?;

        let compiled_base64 = general_purpose::STANDARD.encode(&compiled_binary);

        info!(
            event = "guardrail_compiled",
            binary_size = compiled_binary.len(),
            base64_len = compiled_base64.len(),
            metric_count = metric_map.len(),
            "Guardrail compiled successfully"
        );

        Ok(compiled_base64)
    }

    async fn load_metrics(
        &self,
        keys: &[String],
    ) -> Result<HashMap<String, MetricExpr>, anyhow::Error> {
        if keys.is_empty() {
            return Ok(HashMap::new());
        }

        let records = self.metric_repo.get_by_keys(keys).await?;

        let mut metric_map = HashMap::with_capacity(records.len());

        for record in records {
            let binary = general_purpose::STANDARD
                .decode(&record.compiled_ast)
                .context(format!(
                    "Failed to decode base64 for metric '{}'",
                    record.metric_key
                ))?;

            let expr = MetricExpr::from_bytes(&binary).context(format!(
                "Failed to deserialize metric '{}'",
                record.metric_key
            ))?;

            metric_map.insert(record.metric_key.clone(), expr);
        }

        Ok(metric_map)
    }
}

fn extract_metric_references(expr: &GuardrailExpr) -> Vec<String> {
    let mut refs = Vec::new();
    collect_refs_in_guardrail(expr, &mut refs);

    let mut seen = HashSet::new();
    refs.into_iter()
        .filter(|name| seen.insert(name.clone()))
        .collect()
}

fn collect_refs_in_guardrail(expr: &GuardrailExpr, out: &mut Vec<String>) {
    match expr {
        GuardrailExpr::MetricComparison { left, right, .. } => {
            collect_refs_in_metric(left, out);
            collect_refs_in_metric(right, out);
        }
        GuardrailExpr::Binary { left, right, .. } => {
            collect_refs_in_guardrail(left, out);
            collect_refs_in_guardrail(right, out);
        }
        GuardrailExpr::Not { expr, .. } => collect_refs_in_guardrail(expr, out),
        GuardrailExpr::Parenthesized { expr, .. } => collect_refs_in_guardrail(expr, out),
    }
}

fn collect_refs_in_metric(expr: &MetricExpr, out: &mut Vec<String>) {
    match expr {
        MetricExpr::MetricRef { name, .. } => out.push(name.clone()),
        MetricExpr::Binary { left, right, .. } => {
            collect_refs_in_metric(left, out);
            collect_refs_in_metric(right, out);
        }
        MetricExpr::UnaryMinus { expr, .. } => collect_refs_in_metric(expr, out),
        MetricExpr::Parenthesized { expr, .. } => collect_refs_in_metric(expr, out),
        MetricExpr::FunnelCall { .. } => {}
        MetricExpr::AggregationCall { .. } => {}
        MetricExpr::Number { .. } => {}
    }
}

fn resolve_guardrail_one_level(
    expr: GuardrailExpr,
    metric_map: &HashMap<String, MetricExpr>,
) -> Result<GuardrailExpr, String> {
    let ctx = ResolutionContext { metric_map };
    ctx.resolve_guardrail(expr)
}

struct ResolutionContext<'a> {
    metric_map: &'a HashMap<String, MetricExpr>,
}

impl<'a> ResolutionContext<'a> {
    fn resolve_guardrail(&self, expr: GuardrailExpr) -> Result<GuardrailExpr, String> {
        match expr {
            GuardrailExpr::MetricComparison { left, op, right } => {
                let left = Box::new(self.resolve_metric(*left)?);
                let right = Box::new(self.resolve_metric(*right)?);
                Ok(GuardrailExpr::MetricComparison { left, op, right })
            }
            GuardrailExpr::Binary { left, op, right } => {
                let left = Box::new(self.resolve_guardrail(*left)?);
                let right = Box::new(self.resolve_guardrail(*right)?);
                Ok(GuardrailExpr::Binary { left, op, right })
            }
            GuardrailExpr::Not { expr } => {
                let expr = Box::new(self.resolve_guardrail(*expr)?);
                Ok(GuardrailExpr::Not { expr })
            }
            GuardrailExpr::Parenthesized { expr } => {
                let expr = Box::new(self.resolve_guardrail(*expr)?);
                Ok(GuardrailExpr::Parenthesized { expr })
            }
        }
    }

    fn resolve_metric(&self, expr: MetricExpr) -> Result<MetricExpr, String> {
        match expr {
            MetricExpr::MetricRef { name, .. } => {
                let resolved = self
                    .metric_map
                    .get(&name)
                    .ok_or_else(|| format!("Unknown metric: {}", name))?
                    .clone();

                match resolved {
                    MetricExpr::Parenthesized { expr, .. } => Ok(*expr),
                    _ => Ok(resolved),
                }
            }
            MetricExpr::Binary { left, op, right } => {
                let left = Box::new(self.resolve_metric(*left)?);
                let right = Box::new(self.resolve_metric(*right)?);
                Ok(MetricExpr::Binary { left, op, right })
            }
            MetricExpr::UnaryMinus { expr } => {
                let expr = Box::new(self.resolve_metric(*expr)?);
                Ok(MetricExpr::UnaryMinus { expr })
            }
            MetricExpr::Parenthesized { expr } => {
                let expr = Box::new(self.resolve_metric(*expr)?);
                Ok(MetricExpr::Parenthesized { expr })
            }
            other => Ok(other),
        }
    }
}

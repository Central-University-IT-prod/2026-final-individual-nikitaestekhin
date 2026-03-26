use crate::parser::{Duration, EventPath, MetricExpr, MetricOp, TimeUnit};
use clickhouse::{Client, Row};
use regex::Regex;
use serde::Deserialize;
use std::collections::HashMap;
use tracing::{debug, error, info, warn};
use uuid::Uuid;

#[derive(Debug, thiserror::Error)]
pub enum MetricExecutionError {
    #[error("Database error: {0}")]
    DatabaseError(String),
    #[error("Invalid expression: {0}")]
    InvalidExpression(String),
    #[error("Too many plot points requested: {requested} (max: {max})")]
    TooManyPlotPoints { requested: usize, max: usize },
    #[error("Missing aggregation result for key: {0}")]
    MissingAggregationResult(String),
}

#[derive(Debug, Clone, Row, Deserialize)]
pub struct QueryResult {
    #[serde(with = "clickhouse::serde::uuid")]
    pub variant_id: Uuid,
    pub bucket_start_ts: i64,
    pub value: f64,
    pub sample_size: u64,
}

#[derive(Debug, Clone)]
pub struct PlotPoint {
    pub timestamp_ms: i64,
    pub value: f64,
    pub sample_size: u64,
}

#[derive(Debug, Clone, Hash, PartialEq, Eq, PartialOrd, Ord)]
struct AggregationKey {
    agg_type: String,
    agg_name: Option<String>,
    event_path: String,
    window: Option<String>,
    funnel_config: Option<String>,
}

type AggregationResults = HashMap<(Uuid, i64), HashMap<AggregationKey, (f64, u64)>>;

#[derive(Clone)]
pub struct MetricExecutor {
    ch_client: Client,
    max_plot_points: usize,
}

impl MetricExecutor {
    pub fn new(ch_client: Client, max_plot_points: usize) -> Self {
        Self {
            ch_client,
            max_plot_points,
        }
    }

    pub async fn calculate_metric(
        &self,
        expr: &MetricExpr,
        experiment_id: &str,
        variant_ids: &[Uuid],
        time_range: Option<(i64, i64)>,
    ) -> Result<HashMap<Uuid, (f64, u64)>, MetricExecutionError> {
        info!(
            event = "calculate_metric_started",
            experiment_id = %experiment_id,
            variant_count = variant_ids.len(),
            expr_type = ?expr,
            "Starting metric calculation"
        );

        let aggregations = self.extract_aggregations(expr);
        info!(
            event = "aggregations_extracted",
            count = aggregations.len(),
            "Extracted {} unique aggregations",
            aggregations.len()
        );

        let agg_results = self
            .execute_aggregation_queries(
                &aggregations,
                experiment_id,
                variant_ids,
                time_range,
                None,
            )
            .await?;

        let results = self.evaluate_metric_expr_for_period(expr, &agg_results, variant_ids)?;

        info!(
            event = "calculate_metric_completed",
            result_count = results.len(),
            "Metric calculation completed"
        );

        Ok(results)
    }

    pub async fn calculate_plot(
        &self,
        expr: &MetricExpr,
        experiment_id: &str,
        variant_ids: &[Uuid],
        time_range: (i64, i64),
        bucket: &crate::server::proto::proto::TimeBucket,
    ) -> Result<HashMap<Uuid, Vec<PlotPoint>>, MetricExecutionError> {
        info!(
            event = "calculate_plot_started",
            experiment_id = %experiment_id,
            variant_count = variant_ids.len(),
            time_range_start = time_range.0,
            time_range_end = time_range.1,
            bucket_unit = bucket.unit,
            bucket_value = bucket.value,
            "Starting plot calculation"
        );

        let point_count = self.calculate_point_count(time_range, bucket);
        if point_count > self.max_plot_points {
            warn!(
                event = "too_many_plot_points",
                requested = point_count,
                max = self.max_plot_points,
                "Too many plot points requested"
            );
            return Err(MetricExecutionError::TooManyPlotPoints {
                requested: point_count,
                max: self.max_plot_points,
            });
        }

        let aggregations = self.extract_aggregations(expr);
        info!(
            event = "aggregations_extracted",
            count = aggregations.len(),
            "Extracted {} unique aggregations for plot",
            aggregations.len()
        );

        let time_group_func = self.get_time_group_function(bucket);
        info!(
            event = "time_group_function",
            function = %time_group_func,
            "Using time grouping function: {}",
            time_group_func
        );

        let agg_results = self
            .execute_aggregation_queries(
                &aggregations,
                experiment_id,
                variant_ids,
                Some(time_range),
                Some(&time_group_func),
            )
            .await?;

        info!(
            event = "aggregation_results_collected",
            unique_keys = agg_results.len(),
            "Collected aggregation results for {} (variant, timestamp) combinations",
            agg_results.len()
        );

        let mut plot_results: HashMap<Uuid, Vec<PlotPoint>> = HashMap::new();

        let mut all_timestamps: Vec<i64> = agg_results
            .keys()
            .map(|(_, ts)| *ts)
            .collect::<std::collections::HashSet<_>>()
            .into_iter()
            .collect();
        all_timestamps.sort();

        info!(
            event = "timestamps_collected",
            count = all_timestamps.len(),
            "Found {} unique timestamps",
            all_timestamps.len()
        );

        for &variant_id in variant_ids {
            let mut points = Vec::with_capacity(all_timestamps.len());

            for &timestamp in &all_timestamps {
                let key = (variant_id, timestamp);

                if let Some(agg_values) = agg_results.get(&key) {
                    if let Ok((value, sample_size)) =
                        self.evaluate_metric_expr_for_timestamp(expr, agg_values)
                    {
                        points.push(PlotPoint {
                            timestamp_ms: timestamp,
                            value,
                            sample_size,
                        });
                    } else {
                        warn!(
                            event = "expression_evaluation_failed",
                            variant_id = %variant_id,
                            timestamp = timestamp,
                            "Failed to evaluate expression for variant {} at timestamp {}",
                            variant_id,
                            timestamp
                        );
                    }
                } else {
                    debug!(
                        event = "no_data_for_point",
                        variant_id = %variant_id,
                        timestamp = timestamp,
                        "No aggregation data for variant {} at timestamp {}",
                        variant_id,
                        timestamp
                    );
                }
            }

            info!(
                event = "variant_plot_built",
                variant_id = %variant_id,
                point_count = points.len(),
                "Built plot with {} points for variant {}",
                points.len(),
                variant_id
            );

            plot_results.insert(variant_id, points);
        }

        info!(
            event = "calculate_plot_completed",
            variant_count = plot_results.len(),
            "Plot calculation completed for {} variants",
            plot_results.len()
        );

        Ok(plot_results)
    }

    fn extract_aggregations(&self, expr: &MetricExpr) -> Vec<AggregationKey> {
        let mut aggregations = Vec::new();
        self.collect_aggregations(expr, &mut aggregations);

        aggregations.sort();
        aggregations.dedup();

        aggregations
    }

    fn collect_aggregations(&self, expr: &MetricExpr, aggregations: &mut Vec<AggregationKey>) {
        match expr {
            MetricExpr::AggregationCall {
                name,
                event_path,
                window,
            } => {
                let key = AggregationKey {
                    agg_type: "aggregation".to_string(),
                    agg_name: Some(name.clone()),
                    event_path: self.event_path_to_string(event_path),
                    window: window.as_ref().map(|w| self.duration_to_string(w)),
                    funnel_config: None,
                };
                aggregations.push(key);
            }
            MetricExpr::FunnelCall {
                start_event,
                end_event,
                window,
                attribution_fields,
            } => {
                let key = AggregationKey {
                    agg_type: "funnel".to_string(),
                    agg_name: None,
                    event_path: format!(
                        "{}->{}",
                        self.event_path_to_string(start_event),
                        self.event_path_to_string(end_event)
                    ),
                    window: Some(self.duration_to_string(window)),
                    funnel_config: Some(attribution_fields.join(",")),
                };
                aggregations.push(key);
            }
            MetricExpr::Binary { left, right, op: _ } => {
                self.collect_aggregations(left, aggregations);
                self.collect_aggregations(right, aggregations);
            }
            MetricExpr::UnaryMinus { expr } => {
                self.collect_aggregations(expr, aggregations);
            }
            MetricExpr::Parenthesized { expr } => {
                self.collect_aggregations(expr, aggregations);
            }
            MetricExpr::Number { .. } => {}
            MetricExpr::MetricRef { .. } => {
                warn!(
                    event = "unresolved_metric_ref",
                    "Unresolved metric reference in expression"
                );
            }
        }
    }

    async fn execute_aggregation_queries(
        &self,
        aggregations: &[AggregationKey],
        experiment_id: &str,
        variant_ids: &[Uuid],
        time_range: Option<(i64, i64)>,
        time_group_func: Option<&str>,
    ) -> Result<AggregationResults, MetricExecutionError> {
        let mut results: AggregationResults = HashMap::new();

        for (idx, agg_key) in aggregations.iter().enumerate() {
            info!(
                event = "executing_aggregation_query",
                index = idx,
                total = aggregations.len(),
                agg_type = %agg_key.agg_type,
                "Executing aggregation query {}/{}",
                idx + 1,
                aggregations.len()
            );

            let sql = self.build_aggregation_query_by_key(
                agg_key,
                experiment_id,
                variant_ids,
                time_range,
                time_group_func,
            )?;

            let query_results = self.execute_query(&sql).await?;

            info!(
                event = "aggregation_query_completed",
                index = idx,
                rows_returned = query_results.len(),
                "Aggregation query {}/{} returned {} rows",
                idx + 1,
                aggregations.len(),
                query_results.len()
            );

            for row in query_results {
                let key = (row.variant_id, row.bucket_start_ts);
                results
                    .entry(key)
                    .or_insert_with(HashMap::new)
                    .insert(agg_key.clone(), (row.value, row.sample_size));
            }
        }

        Ok(results)
    }

    fn build_aggregation_query_by_key(
        &self,
        agg_key: &AggregationKey,
        experiment_id: &str,
        variant_ids: &[Uuid],
        time_range: Option<(i64, i64)>,
        time_group_func: Option<&str>,
    ) -> Result<String, MetricExecutionError> {
        match agg_key.agg_type.as_str() {
            "aggregation" => {
                let agg_name = agg_key.agg_name.as_ref().ok_or_else(|| {
                    MetricExecutionError::InvalidExpression("Missing aggregation name".to_string())
                })?;
                let event_path = self.string_to_event_path(&agg_key.event_path)?;
                let window = agg_key.window.as_ref().map(|s| self.string_to_duration(s));

                self.build_aggregation_query(
                    agg_name,
                    &event_path,
                    window.as_ref(),
                    experiment_id,
                    variant_ids,
                    time_range,
                    time_group_func,
                )
            }
            "funnel" => {
                let parts: Vec<&str> = agg_key.event_path.split("->").collect();
                if parts.len() != 2 {
                    return Err(MetricExecutionError::InvalidExpression(
                        "Invalid funnel event path format".to_string(),
                    ));
                }
                let start_event = self.string_to_event_path(parts[0])?;
                let end_event = self.string_to_event_path(parts[1])?;
                let window = agg_key
                    .window
                    .as_ref()
                    .map(|s| self.string_to_duration(s))
                    .ok_or_else(|| {
                        MetricExecutionError::InvalidExpression("Missing funnel window".to_string())
                    })?;
                let attribution_fields: Vec<String> = agg_key
                    .funnel_config
                    .as_ref()
                    .map(|s| s.split(',').map(|s| s.to_string()).collect())
                    .unwrap_or_default();

                self.build_funnel_query(
                    &start_event,
                    &end_event,
                    &window,
                    &attribution_fields,
                    experiment_id,
                    variant_ids,
                    time_range,
                    time_group_func,
                )
            }
            _ => Err(MetricExecutionError::InvalidExpression(format!(
                "Unknown aggregation type: {}",
                agg_key.agg_type
            ))),
        }
    }

    fn build_aggregation_query(
        &self,
        agg_name: &str,
        event_path: &EventPath,
        window: Option<&Duration>,
        experiment_id: &str,
        variant_ids: &[Uuid],
        time_range: Option<(i64, i64)>,
        time_group_func: Option<&str>,
    ) -> Result<String, MetricExecutionError> {
        let event_type = self.event_path_to_type(event_path);
        let agg_function = self.agg_name_to_sql(agg_name, event_path);
        let time_filter = self.build_time_filter(time_range, window);
        let variant_filter = self.build_variant_filter(variant_ids);

        let (time_select, time_group_by) = if let Some(time_func) = time_group_func {
            (
                format!("toInt64({}) AS bucket_start_ts, ", time_func),
                ", bucket_start_ts",
            )
        } else {
            ("toInt64(1) as bucket_start_ts,".to_string(), "")
        };

        let sql = format!(
            "SELECT
                variant_id,
                {}{} AS value,
                count() AS sample_size
            FROM ab_platform.events FINAL
            WHERE experiment_id = '{}'
            AND event_type = '{}'
            AND {}
            AND {}
            GROUP BY variant_id{}",
            time_select,
            agg_function,
            experiment_id,
            event_type,
            time_filter,
            variant_filter,
            time_group_by
        );

        debug!(
            event = "aggregation_query_built",
            sql = %sql,
            "Aggregation query built"
        );

        Ok(sql)
    }

    fn build_funnel_query(
        &self,
        start_event: &EventPath,
        end_event: &EventPath,
        window: &Duration,
        attribution_fields_raw: &[String],
        experiment_id: &str,
        variant_ids: &[Uuid],
        time_range: Option<(i64, i64)>,
        time_group_func: Option<&str>,
    ) -> Result<String, MetricExecutionError> {
        let attribution_fields: &[String];
        if attribution_fields_raw.len() == 1 && attribution_fields_raw[0] == "" {
            attribution_fields = &[];
        } else {
            attribution_fields = attribution_fields_raw;
        }

        let start_type = self.event_path_to_type(start_event);
        let end_type = self.event_path_to_type(end_event);
        let time_filter = self.build_time_filter(time_range, None);
        let variant_filter = self.build_variant_filter(variant_ids);

        let (time_select, time_group_by, time_join) = if let Some(time_func) = time_group_func {
            (
                format!("toInt64({}) AS bucket_start_ts, ", time_func),
                ", bucket_start_ts",
                "AND v.bucket_start_ts = b.bucket_start_ts",
            )
        } else {
            ("toInt64(1) AS bucket_start_ts,".to_string(), "", "")
        };

        let (view_select_fields, buy_select_fields, join_conditions, count_expr, view_subject_expr) =
            if attribution_fields.is_empty() {
                (
                    "subject_id,".to_string(),
                    "subject_id,".to_string(),
                    "AND v.subject_id = b.subject_id".to_string(),
                    "count(DISTINCT m.subject_id)".to_string(),
                    "v.subject_id".to_string(),
                )
            } else {
                let view_fields: Vec<String> = attribution_fields
                    .iter()
                    .map(|field| format!("str_props['{}'] AS {}", field, field))
                    .collect();
                let view_select = format!("subject_id, {},", view_fields.join(", "));

                let buy_fields: Vec<String> = attribution_fields
                    .iter()
                    .map(|field| format!("str_props['{}'] AS {}", field, field))
                    .collect();
                let buy_select = format!("subject_id, {},", buy_fields.join(", "));

                let join_conds: Vec<String> = attribution_fields
                    .iter()
                    .map(|field| format!("AND v.{} = b.{}", field, field))
                    .collect();
                let join_cond_str =
                    format!("AND v.subject_id = b.subject_id {}", join_conds.join(" "));

                let count_fields: Vec<String> = attribution_fields
                    .iter()
                    .map(|field| format!("m.{}", field))
                    .collect();
                let count_expr = if count_fields.len() == 1 {
                    format!("count(DISTINCT {})", count_fields[0])
                } else {
                    format!("count(DISTINCT ({}))", count_fields.join(", "))
                };

                let count_fields: Vec<String> = attribution_fields
                    .iter()
                    .map(|field| format!("v.{}", field))
                    .collect();
                let view_subject_expr = if count_fields.len() == 1 {
                    count_fields[0].clone()
                } else {
                    format!("({})", count_fields.join(", "))
                };

                (
                    view_select,
                    buy_select,
                    join_cond_str,
                    count_expr,
                    view_subject_expr,
                )
            };

        let matched_select = if attribution_fields.is_empty() {
            "v.variant_id, v.subject_id".to_string()
        } else {
            let attr_fields: Vec<String> = attribution_fields
                .iter()
                .map(|field| format!("v.{}", field))
                .collect();
            format!("v.variant_id, v.subject_id, {}", attr_fields.join(", "))
        };

        let final_join_conditions = if attribution_fields.is_empty() {
            "AND v.subject_id = m.subject_id".to_string()
        } else {
            let attr_joins: Vec<String> = attribution_fields
                .iter()
                .map(|field| format!("AND v.{} = m.{}", field, field))
                .collect();
            format!("AND v.subject_id = m.subject_id {}", attr_joins.join(" "))
        };

        let sql_raw = format!(
            "WITH
            views AS (
                SELECT DISTINCT
                    variant_id,
                    {time_select}
                    {view_select_fields}
                    created_at AS view_time
                FROM ab_platform.events FINAL
                WHERE experiment_id = '{experiment_id}'
                AND event_type = '{start_type}'
                AND {time_filter}
                AND {variant_filter}
            ),
            buys AS (
                SELECT DISTINCT
                    variant_id,
                    {time_select}
                    {buy_select_fields}
                    created_at AS buy_time
                FROM ab_platform.events FINAL
                WHERE experiment_id = '{experiment_id}'
                AND event_type = '{end_type}'
                AND {time_filter}
                AND {variant_filter}
            ),
            matched AS (
                SELECT DISTINCT
                    {matched_select}
                FROM views v
                INNER JOIN buys b
                ON v.variant_id = b.variant_id
                {time_join}
                {join_conditions}
                AND b.buy_time >= v.view_time
                AND b.buy_time < v.view_time + {window_sql}
            )
            SELECT
                v.variant_id,
                {time_select}
                COALESCE((toFloat64({count_expr})-1) * 100.0 / NULLIF(count(DISTINCT {view_subject_expr}), 0), 0.0) AS value,
                toUInt64(COALESCE(count(DISTINCT {view_subject_expr}), 0)) AS sample_size
            FROM views v
            LEFT JOIN matched m
            ON v.variant_id = m.variant_id
            {time_join}
            {final_join_conditions}
            GROUP BY v.variant_id{time_group_by}",
            experiment_id = experiment_id,
            start_type = start_type,
            end_type = end_type,
            time_filter = time_filter,
            variant_filter = variant_filter,
            time_select = time_select,
            time_group_by = time_group_by,
            time_join = time_join,
            view_select_fields = view_select_fields,
            buy_select_fields = buy_select_fields,
            matched_select = matched_select,
            join_conditions = join_conditions,
            window_sql = self.duration_to_sql(window),
            count_expr = count_expr,
            final_join_conditions = final_join_conditions,
            view_subject_expr = view_subject_expr,
        );

        let re = Regex::new(r"\n[ ]*\n").unwrap();
        let sql = re.replace_all(&sql_raw, " ").into_owned();

        debug!(
            event = "funnel_query_built",
            sql = %sql,
            "Funnel query built"
        );

        Ok(sql)
    }

    fn evaluate_metric_expr_for_period(
        &self,
        expr: &MetricExpr,
        agg_results: &AggregationResults,
        variant_ids: &[Uuid],
    ) -> Result<HashMap<Uuid, (f64, u64)>, MetricExecutionError> {
        let mut results = HashMap::new();

        for &variant_id in variant_ids {
            let variant_agg: HashMap<AggregationKey, (f64, u64)> = agg_results
                .iter()
                .filter(|((vid, _), _)| *vid == variant_id)
                .flat_map(|(_, aggs)| aggs.clone())
                .collect();

            if let Ok((value, sample_size)) =
                self.evaluate_metric_expr_for_timestamp(expr, &variant_agg)
            {
                results.insert(variant_id, (value, sample_size));
            }
        }

        Ok(results)
    }

    fn evaluate_metric_expr_for_timestamp(
        &self,
        expr: &MetricExpr,
        agg_values: &HashMap<AggregationKey, (f64, u64)>,
    ) -> Result<(f64, u64), MetricExecutionError> {
        match expr {
            MetricExpr::Number { value } => Ok((*value, 0)),
            MetricExpr::AggregationCall {
                name,
                event_path,
                window,
            } => {
                let key = AggregationKey {
                    agg_type: "aggregation".to_string(),
                    agg_name: Some(name.clone()),
                    event_path: self.event_path_to_string(event_path),
                    window: window.as_ref().map(|w| self.duration_to_string(w)),
                    funnel_config: None,
                };
                agg_values.get(&key).copied().ok_or_else(|| {
                    MetricExecutionError::MissingAggregationResult(format!(
                        "Aggregation {:?} not found",
                        key
                    ))
                })
            }
            MetricExpr::FunnelCall {
                start_event,
                end_event,
                window,
                attribution_fields,
            } => {
                let key = AggregationKey {
                    agg_type: "funnel".to_string(),
                    agg_name: None,
                    event_path: format!(
                        "{}->{}",
                        self.event_path_to_string(start_event),
                        self.event_path_to_string(end_event)
                    ),
                    window: Some(self.duration_to_string(window)),
                    funnel_config: Some(attribution_fields.join(",")),
                };
                agg_values.get(&key).copied().ok_or_else(|| {
                    MetricExecutionError::MissingAggregationResult(format!(
                        "Funnel {:?} not found",
                        key
                    ))
                })
            }
            MetricExpr::Binary { left, op, right } => {
                let (left_val, left_size) =
                    self.evaluate_metric_expr_for_timestamp(left, agg_values)?;
                let (right_val, right_size) =
                    self.evaluate_metric_expr_for_timestamp(right, agg_values)?;

                let value = match op {
                    MetricOp::Add => left_val + right_val,
                    MetricOp::Sub => left_val - right_val,
                    MetricOp::Mul => left_val * right_val,
                    MetricOp::Div => {
                        if right_val.abs() < f64::EPSILON {
                            return Err(MetricExecutionError::InvalidExpression(
                                "Division by zero".to_string(),
                            ));
                        }
                        left_val / right_val
                    }
                };

                Ok((value, left_size + right_size))
            }
            MetricExpr::UnaryMinus { expr } => {
                let (val, size) = self.evaluate_metric_expr_for_timestamp(expr, agg_values)?;
                Ok((-val, size))
            }
            MetricExpr::Parenthesized { expr } => {
                self.evaluate_metric_expr_for_timestamp(expr, agg_values)
            }
            MetricExpr::MetricRef { name, window: _ } => {
                Err(MetricExecutionError::InvalidExpression(format!(
                    "Unresolved metric reference: {}",
                    name
                )))
            }
        }
    }

    fn get_time_group_function(&self, bucket: &crate::server::proto::proto::TimeBucket) -> String {
        let unit = crate::server::proto::proto::BucketUnit::try_from(bucket.unit)
            .unwrap_or(crate::server::proto::proto::BucketUnit::Hour);

        match unit {
            crate::server::proto::proto::BucketUnit::Minute => {
                format!("toStartOfMinute(created_at)")
            }
            crate::server::proto::proto::BucketUnit::Hour => {
                format!("toStartOfHour(created_at)")
            }
            crate::server::proto::proto::BucketUnit::Day => {
                format!("toStartOfDay(created_at)")
            }
            crate::server::proto::proto::BucketUnit::Week => {
                format!("toStartOfWeek(created_at)")
            }
        }
    }

    async fn execute_query(&self, sql: &str) -> Result<Vec<QueryResult>, MetricExecutionError> {
        info!(
            event = "execute_query_start",
            sql = %sql,
            sql_length = sql.len(),
            "Executing ClickHouse query"
        );

        let results = self
            .ch_client
            .query(sql)
            .fetch_all::<QueryResult>()
            .await
            .map_err(|e| {
                error!(
                    event = "execute_query_error",
                    error = %e,
                    sql = %sql,
                    "ClickHouse query failed: {}",
                    e
                );
                MetricExecutionError::DatabaseError(e.to_string())
            })?;

        info!(
            event = "execute_query_complete",
            rows_returned = results.len(),
            "ClickHouse query completed with {} rows",
            results.len()
        );

        Ok(results)
    }

    fn event_path_to_type(&self, path: &EventPath) -> String {
        match path {
            EventPath::Event { name } => name.clone(),
            EventPath::EventField { event, .. } => event.clone(),
        }
    }

    fn event_path_to_string(&self, path: &EventPath) -> String {
        match path {
            EventPath::Event { name } => format!("event:{}", name),
            EventPath::EventField { event, field } => format!("event:{},field:{}", event, field),
        }
    }

    fn string_to_event_path(&self, s: &str) -> Result<EventPath, MetricExecutionError> {
        if s.starts_with("event:") {
            let parts: Vec<&str> = s[6..].split(',').collect();
            if parts.len() == 1 {
                Ok(EventPath::Event {
                    name: parts[0].to_string(),
                })
            } else if parts.len() == 2
                && parts[0].starts_with("event:")
                && parts[1].starts_with("field:")
            {
                Ok(EventPath::Event {
                    name: parts[0].to_string(),
                })
            } else {
                Err(MetricExecutionError::InvalidExpression(format!(
                    "Invalid event path string: {}",
                    s
                )))
            }
        } else {
            Err(MetricExecutionError::InvalidExpression(format!(
                "Invalid event path format: {}",
                s
            )))
        }
    }

    fn agg_name_to_sql(&self, name: &str, path: &EventPath) -> String {
        let event_type = self.event_path_to_type(path);
        let base_agg = match name {
            "count" => "count()".to_string(),
            "user_count" => "count(DISTINCT subject_id)".to_string(),
            "sum" => format!("sum(mapValues(int_props)['{}'])", event_type),
            "avg" | "mean" => format!("avg(mapValues(int_props)['{}'])", event_type),
            "min" => format!("min(mapValues(int_props)['{}'])", event_type),
            "max" => format!("max(mapValues(int_props)['{}'])", event_type),
            "p50" => format!("quantile(0.50)(mapValues(int_props)['{}'])", event_type),
            "p75" => format!("quantile(0.75)(mapValues(int_props)['{}'])", event_type),
            "p90" => format!("quantile(0.90)(mapValues(int_props)['{}'])", event_type),
            "p95" => format!("quantile(0.95)(mapValues(int_props)['{}'])", event_type),
            "p99" => format!("quantile(0.99)(mapValues(int_props)['{}'])", event_type),
            _ => {
                warn!(event = "unknown_aggregation", name = %name, "Unknown aggregation name");
                "count()".to_string()
            }
        };
        format!("toFloat64({})", base_agg)
    }

    fn build_time_filter(
        &self,
        time_range: Option<(i64, i64)>,
        window: Option<&Duration>,
    ) -> String {
        if let Some((start, end)) = time_range {
            format!(
                "created_at >= toDateTime64({} / 1000, 3) AND created_at < toDateTime64({} / 1000, 3)",
                start, end
            )
        } else if let Some(w) = window {
            format!(
                "created_at >= now() - {} AND created_at < now()",
                self.duration_to_sql(w)
            )
        } else {
            "1 = 1".to_string()
        }
    }

    fn build_variant_filter(&self, variant_ids: &[Uuid]) -> String {
        if variant_ids.is_empty() {
            "1 = 1".to_string()
        } else {
            format!(
                "variant_id IN ({})",
                variant_ids
                    .iter()
                    .map(|id| format!("'{}'", id))
                    .collect::<Vec<_>>()
                    .join(", ")
            )
        }
    }

    fn duration_to_sql(&self, duration: &Duration) -> String {
        let unit = match duration.unit {
            TimeUnit::Second => "SECOND",
            TimeUnit::Minute => "MINUTE",
            TimeUnit::Hour => "HOUR",
            TimeUnit::Day => "DAY",
            TimeUnit::Week => "WEEK",
        };
        format!("INTERVAL {} {}", duration.value, unit)
    }

    fn duration_to_string(&self, duration: &Duration) -> String {
        format!("{}:{:?}", duration.value, duration.unit)
    }

    fn string_to_duration(&self, s: &str) -> Duration {
        let parts: Vec<&str> = s.split(':').collect();

        if parts.len() != 2 {
            warn!(
                event = "invalid_duration_string",
                input = %s,
                "Invalid duration string format, defaulting to 1 hour"
            );
            return Duration {
                value: 1,
                unit: TimeUnit::Hour,
            };
        }

        let value = parts[0].parse::<u32>().unwrap_or_else(|e| {
            warn!(
                event = "invalid_duration_value",
                input = %s,
                error = %e,
                "Failed to parse duration value, defaulting to 1"
            );
            1
        });

        let unit = match parts[1] {
            "Minute" => TimeUnit::Minute,
            "Hour" => TimeUnit::Hour,
            "Day" => TimeUnit::Day,
            "Week" => TimeUnit::Week,
            _ => {
                warn!(
                    event = "unknown_time_unit",
                    input = %s,
                    unit = %parts[1],
                    "Unknown time unit, defaulting to Hour"
                );
                TimeUnit::Hour
            }
        };

        Duration { value, unit }
    }

    fn calculate_point_count(
        &self,
        time_range: (i64, i64),
        bucket: &crate::server::proto::proto::TimeBucket,
    ) -> usize {
        let duration_ms = time_range.1 - time_range.0;
        let unit = crate::server::proto::proto::BucketUnit::try_from(bucket.unit)
            .unwrap_or(crate::server::proto::proto::BucketUnit::Hour);
        let bucket_ms = match unit {
            crate::server::proto::proto::BucketUnit::Minute => bucket.value as i64 * 60 * 1000,
            crate::server::proto::proto::BucketUnit::Hour => bucket.value as i64 * 60 * 60 * 1000,
            crate::server::proto::proto::BucketUnit::Day => {
                bucket.value as i64 * 24 * 60 * 60 * 1000
            }
            crate::server::proto::proto::BucketUnit::Week => {
                bucket.value as i64 * 7 * 24 * 60 * 60 * 1000
            }
        };
        if bucket_ms <= 0 {
            usize::MAX
        } else {
            (duration_ms / bucket_ms) as usize
        }
    }
}

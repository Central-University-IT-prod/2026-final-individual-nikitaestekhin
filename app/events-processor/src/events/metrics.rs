use sqlx::PgPool;
use std::sync::Arc;

pub struct EventMetricsRecorder {
    pool: Arc<PgPool>,
}

impl EventMetricsRecorder {
    pub fn new(pool: Arc<PgPool>) -> Self {
        Self { pool }
    }

    pub async fn record_metrics(
        &self,
        experiment_id: &str,
        event_type: &str,
        success_count: i32,
        validation_error_count: i32,
    ) -> Result<(), sqlx::Error> {
        if success_count == 0 && validation_error_count == 0 {
            return Ok(());
        }

        sqlx::query(
            r#"
            INSERT INTO event_processing_metrics 
                (experiment_id, event_type, success_count, validation_error_count, event_date)
            VALUES ($1, $2, $3, $4, CURRENT_DATE)
            ON CONFLICT (experiment_id, event_type, event_date) 
            DO UPDATE SET 
                success_count = event_processing_metrics.success_count + $3,
                validation_error_count = event_processing_metrics.validation_error_count + $4
            "#,
        )
        .bind(experiment_id)
        .bind(event_type)
        .bind(success_count)
        .bind(validation_error_count)
        .execute(&*self.pool)
        .await?;

        Ok(())
    }

    pub async fn record_single_success(
        &self,
        experiment_id: &str,
        event_type: &str,
    ) -> Result<(), sqlx::Error> {
        self.record_metrics(experiment_id, event_type, 1, 0).await
    }

    pub async fn record_single_validation_error(
        &self,
        experiment_id: &str,
        event_type: &str,
    ) -> Result<(), sqlx::Error> {
        self.record_metrics(experiment_id, event_type, 0, 1).await
    }
}

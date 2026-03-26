use crate::parser::{Duration, EventPath};
use std::sync::{Arc, Mutex};

#[derive(Debug, Clone)]
pub struct IntermediateValue {
    pub function_name: String,
    pub metric_name: String,
    pub window: Option<String>,
    pub value: f64,
    pub sample_size: u64,
}

#[derive(Debug, Clone)]
pub struct EvaluationContext {
    values: Arc<Mutex<Vec<IntermediateValue>>>,
    max_values: usize,
}

impl EvaluationContext {
    pub fn new() -> Self {
        Self {
            values: Arc::new(Mutex::new(Vec::new())),
            max_values: 50,
        }
    }

    pub fn record_aggregation(
        &self,
        function_name: &str,
        event_path: &EventPath,
        window: Option<&Duration>,
        value: f64,
        sample_size: u64,
    ) {
        let mut values = self.values.lock().unwrap();

        if values.len() >= self.max_values {
            return;
        }

        let metric_name = match event_path {
            EventPath::Event { name } => name.clone(),
            EventPath::EventField { event, field } => format!("{}.{}", event, field),
        };

        let window_str = window.map(|w| format!("{}{}", w.value, w.unit.as_str()));

        values.push(IntermediateValue {
            function_name: function_name.to_string(),
            metric_name,
            window: window_str,
            value,
            sample_size,
        });
    }

    pub fn get_values(&self) -> Vec<IntermediateValue> {
        let values = self.values.lock().unwrap();
        values.clone()
    }
}

impl Default for EvaluationContext {
    fn default() -> Self {
        Self::new()
    }
}

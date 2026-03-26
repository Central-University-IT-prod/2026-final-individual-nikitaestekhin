use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum TimeUnit {
    Second,
    Minute,
    Hour,
    Day,
    Week,
}

impl TimeUnit {
    pub fn as_str(&self) -> &'static str {
        match self {
            TimeUnit::Second => "s",
            TimeUnit::Minute => "m",
            TimeUnit::Hour => "h",
            TimeUnit::Day => "d",
            TimeUnit::Week => "w",
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Duration {
    pub value: u32,
    pub unit: TimeUnit,
}

impl Duration {}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub enum EventPath {
    Event { name: String },
    EventField { event: String, field: String },
}

impl EventPath {}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct FieldPath {
    pub parts: Vec<String>,
}

impl FieldPath {}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum ComparisonOp {
    Eq,
    NotEq,
    Lt,
    Le,
    Gt,
    Ge,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub enum TargetingValue {
    Number(f64),
    String(String),
    Boolean(bool),
    Date(String),
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub enum MetricExpr {
    Binary {
        left: Box<MetricExpr>,
        op: MetricOp,
        right: Box<MetricExpr>,
    },
    UnaryMinus {
        expr: Box<MetricExpr>,
    },
    FunnelCall {
        start_event: EventPath,
        end_event: EventPath,
        window: Duration,
        attribution_fields: Vec<String>,
    },
    AggregationCall {
        name: String,
        event_path: EventPath,
        window: Option<Duration>,
    },
    MetricRef {
        name: String,
        window: Option<Duration>,
    },
    Number {
        value: f64,
    },
    Parenthesized {
        expr: Box<MetricExpr>,
    },
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum MetricOp {
    Add,
    Sub,
    Mul,
    Div,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub enum TargetingExpr {
    Binary {
        left: Box<TargetingExpr>,
        op: TargetingOp,
        right: Box<TargetingExpr>,
    },
    Not {
        expr: Box<TargetingExpr>,
    },
    Comparison {
        field: FieldPath,
        op: ComparisonOp,
        value: TargetingValue,
    },
    In {
        field: FieldPath,
        values: Vec<TargetingValue>,
        not_in: bool,
    },
    Parenthesized {
        expr: Box<TargetingExpr>,
    },
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum TargetingOp {
    And,
    Or,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub enum GuardrailExpr {
    Binary {
        left: Box<GuardrailExpr>,
        op: GuardrailOp,
        right: Box<GuardrailExpr>,
    },
    Not {
        expr: Box<GuardrailExpr>,
    },
    MetricComparison {
        left: Box<MetricExpr>,
        op: ComparisonOp,
        right: Box<MetricExpr>,
    },
    Parenthesized {
        expr: Box<GuardrailExpr>,
    },
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum GuardrailOp {
    And,
    Or,
}

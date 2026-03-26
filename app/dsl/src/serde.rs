use std::io::{self, Cursor, Read, Write};

use crate::parser::ast::*;

fn write_string(writer: &mut impl Write, s: &str) -> io::Result<()> {
    let len = s.len() as u16;
    writer.write_all(&len.to_be_bytes())?;
    writer.write_all(s.as_bytes())
}

fn read_string(reader: &mut impl Read) -> io::Result<String> {
    let mut len_bytes = [0u8; 2];
    reader.read_exact(&mut len_bytes)?;
    let len = u16::from_be_bytes(len_bytes) as usize;
    let mut buf = vec![0u8; len];
    reader.read_exact(&mut buf)?;
    String::from_utf8(buf)
        .map_err(|_| io::Error::new(io::ErrorKind::InvalidData, "Invalid UTF-8 string"))
}

fn write_f64(writer: &mut impl Write, val: f64) -> io::Result<()> {
    writer.write_all(&val.to_be_bytes())
}

fn read_f64(reader: &mut impl Read) -> io::Result<f64> {
    let mut bytes = [0u8; 8];
    reader.read_exact(&mut bytes)?;
    Ok(f64::from_be_bytes(bytes))
}

fn write_u32(writer: &mut impl Write, val: u32) -> io::Result<()> {
    writer.write_all(&val.to_be_bytes())
}

fn read_u32(reader: &mut impl Read) -> io::Result<u32> {
    let mut bytes = [0u8; 4];
    reader.read_exact(&mut bytes)?;
    Ok(u32::from_be_bytes(bytes))
}

fn write_bool(writer: &mut impl Write, val: bool) -> io::Result<()> {
    writer.write_all(&[val as u8])
}

fn read_bool(reader: &mut impl Read) -> io::Result<bool> {
    let mut b = [0u8; 1];
    reader.read_exact(&mut b)?;
    Ok(b[0] != 0)
}

fn write_option<T, F, W>(writer: &mut W, opt: &Option<T>, write_fn: F) -> io::Result<()>
where
    F: Fn(&mut W, &T) -> io::Result<()>,
    W: Write,
{
    match opt {
        Some(val) => {
            writer.write_all(&[1])?;
            write_fn(writer, val)
        }
        None => writer.write_all(&[0]),
    }
}

fn read_option<T, F, R>(reader: &mut R, read_fn: F) -> io::Result<Option<T>>
where
    F: Fn(&mut R) -> io::Result<T>,
    R: Read,
{
    let mut tag = [0u8; 1];
    reader.read_exact(&mut tag)?;
    match tag[0] {
        0 => Ok(None),
        1 => read_fn(reader).map(Some),
        _ => Err(io::Error::new(
            io::ErrorKind::InvalidData,
            "Invalid option tag",
        )),
    }
}

fn write_time_unit(writer: &mut impl Write, unit: &TimeUnit) -> io::Result<()> {
    let tag = match unit {
        TimeUnit::Second => 0,
        TimeUnit::Minute => 1,
        TimeUnit::Hour => 2,
        TimeUnit::Day => 3,
        TimeUnit::Week => 4,
    };
    writer.write_all(&[tag])
}

fn read_time_unit(reader: &mut impl Read) -> io::Result<TimeUnit> {
    let mut tag = [0u8; 1];
    reader.read_exact(&mut tag)?;
    match tag[0] {
        0 => Ok(TimeUnit::Second),
        1 => Ok(TimeUnit::Minute),
        2 => Ok(TimeUnit::Hour),
        3 => Ok(TimeUnit::Day),
        4 => Ok(TimeUnit::Week),
        _ => Err(io::Error::new(
            io::ErrorKind::InvalidData,
            "Unknown time unit tag",
        )),
    }
}

fn write_duration(writer: &mut impl Write, duration: &Duration) -> io::Result<()> {
    write_u32(writer, duration.value)?;
    write_time_unit(writer, &duration.unit)
}

fn read_duration(reader: &mut impl Read) -> io::Result<Duration> {
    let value = read_u32(reader)?;
    let unit = read_time_unit(reader)?;
    Ok(Duration { value, unit })
}

fn write_comparison_op(writer: &mut impl Write, op: &ComparisonOp) -> io::Result<()> {
    let tag = match op {
        ComparisonOp::Eq => 0,
        ComparisonOp::NotEq => 1,
        ComparisonOp::Lt => 2,
        ComparisonOp::Le => 3,
        ComparisonOp::Gt => 4,
        ComparisonOp::Ge => 5,
    };
    writer.write_all(&[tag])
}

fn read_comparison_op(reader: &mut impl Read) -> io::Result<ComparisonOp> {
    let mut tag = [0u8; 1];
    reader.read_exact(&mut tag)?;
    match tag[0] {
        0 => Ok(ComparisonOp::Eq),
        1 => Ok(ComparisonOp::NotEq),
        2 => Ok(ComparisonOp::Lt),
        3 => Ok(ComparisonOp::Le),
        4 => Ok(ComparisonOp::Gt),
        5 => Ok(ComparisonOp::Ge),
        _ => Err(io::Error::new(
            io::ErrorKind::InvalidData,
            "Unknown comparison op tag",
        )),
    }
}

fn write_metric_op(writer: &mut impl Write, op: &MetricOp) -> io::Result<()> {
    let tag = match op {
        MetricOp::Add => 0,
        MetricOp::Sub => 1,
        MetricOp::Mul => 2,
        MetricOp::Div => 3,
    };
    writer.write_all(&[tag])
}

fn read_metric_op(reader: &mut impl Read) -> io::Result<MetricOp> {
    let mut tag = [0u8; 1];
    reader.read_exact(&mut tag)?;
    match tag[0] {
        0 => Ok(MetricOp::Add),
        1 => Ok(MetricOp::Sub),
        2 => Ok(MetricOp::Mul),
        3 => Ok(MetricOp::Div),
        _ => Err(io::Error::new(
            io::ErrorKind::InvalidData,
            "Unknown metric op tag",
        )),
    }
}

fn write_targeting_op(writer: &mut impl Write, op: &TargetingOp) -> io::Result<()> {
    let tag = match op {
        TargetingOp::And => 0,
        TargetingOp::Or => 1,
    };
    writer.write_all(&[tag])
}

fn read_targeting_op(reader: &mut impl Read) -> io::Result<TargetingOp> {
    let mut tag = [0u8; 1];
    reader.read_exact(&mut tag)?;
    match tag[0] {
        0 => Ok(TargetingOp::And),
        1 => Ok(TargetingOp::Or),
        _ => Err(io::Error::new(
            io::ErrorKind::InvalidData,
            "Unknown targeting op tag",
        )),
    }
}

fn write_guardrail_op(writer: &mut impl Write, op: &GuardrailOp) -> io::Result<()> {
    let tag = match op {
        GuardrailOp::And => 0,
        GuardrailOp::Or => 1,
    };
    writer.write_all(&[tag])
}

fn read_guardrail_op(reader: &mut impl Read) -> io::Result<GuardrailOp> {
    let mut tag = [0u8; 1];
    reader.read_exact(&mut tag)?;
    match tag[0] {
        0 => Ok(GuardrailOp::And),
        1 => Ok(GuardrailOp::Or),
        _ => Err(io::Error::new(
            io::ErrorKind::InvalidData,
            "Unknown guardrail op tag",
        )),
    }
}

fn write_targeting_value(writer: &mut impl Write, value: &TargetingValue) -> io::Result<()> {
    match value {
        TargetingValue::Number(n) => {
            writer.write_all(&[0])?;
            write_f64(writer, *n)
        }
        TargetingValue::String(s) => {
            writer.write_all(&[1])?;
            write_string(writer, s)
        }
        TargetingValue::Boolean(b) => {
            writer.write_all(&[2])?;
            write_bool(writer, *b)
        }
        TargetingValue::Date(d) => {
            writer.write_all(&[3])?;
            write_string(writer, d)
        }
    }
}

fn read_targeting_value(reader: &mut impl Read) -> io::Result<TargetingValue> {
    let mut tag = [0u8; 1];
    reader.read_exact(&mut tag)?;
    match tag[0] {
        0 => Ok(TargetingValue::Number(read_f64(reader)?)),
        1 => Ok(TargetingValue::String(read_string(reader)?)),
        2 => Ok(TargetingValue::Boolean(read_bool(reader)?)),
        3 => Ok(TargetingValue::Date(read_string(reader)?)),
        _ => Err(io::Error::new(
            io::ErrorKind::InvalidData,
            "Unknown targeting value tag",
        )),
    }
}

fn write_field_path(writer: &mut impl Write, path: &FieldPath) -> io::Result<()> {
    write_u32(writer, path.parts.len() as u32)?;
    for part in &path.parts {
        write_string(writer, part)?;
    }
    Ok(())
}

fn read_field_path(reader: &mut impl Read) -> io::Result<FieldPath> {
    let len = read_u32(reader)? as usize;
    let mut parts = Vec::with_capacity(len);
    for _ in 0..len {
        parts.push(read_string(reader)?);
    }
    Ok(FieldPath { parts })
}

fn write_event_path(writer: &mut impl Write, path: &EventPath) -> io::Result<()> {
    match path {
        EventPath::Event { name } => {
            writer.write_all(&[0])?;
            write_string(writer, name)
        }
        EventPath::EventField { event, field } => {
            writer.write_all(&[1])?;
            write_string(writer, event)?;
            write_string(writer, field)
        }
    }
}

fn read_event_path(reader: &mut impl Read) -> io::Result<EventPath> {
    let mut tag = [0u8; 1];
    reader.read_exact(&mut tag)?;
    match tag[0] {
        0 => {
            let name = read_string(reader)?;
            Ok(EventPath::Event { name })
        }
        1 => {
            let event = read_string(reader)?;
            let field = read_string(reader)?;
            Ok(EventPath::EventField { event, field })
        }
        _ => Err(io::Error::new(
            io::ErrorKind::InvalidData,
            "Unknown EventPath tag",
        )),
    }
}

impl MetricExpr {
    pub fn to_bytes(&self) -> io::Result<Vec<u8>> {
        let mut buf = Vec::new();
        self.write_to(&mut buf)?;
        Ok(buf)
    }

    pub fn from_bytes(data: &[u8]) -> io::Result<Self> {
        let mut cursor = Cursor::new(data);
        Self::read_from(&mut cursor)
    }

    fn write_to(&self, writer: &mut impl Write) -> io::Result<()> {
        match self {
            MetricExpr::Binary { left, op, right } => {
                writer.write_all(&[0])?;
                left.write_to(writer)?;
                write_metric_op(writer, op)?;
                right.write_to(writer)?;
            }
            MetricExpr::UnaryMinus { expr } => {
                writer.write_all(&[1])?;
                expr.write_to(writer)?;
            }
            MetricExpr::FunnelCall {
                start_event,
                end_event,
                window,
                attribution_fields,
            } => {
                writer.write_all(&[2])?;
                write_event_path(writer, start_event)?;
                write_event_path(writer, end_event)?;
                write_duration(writer, window)?;
                write_u32(writer, attribution_fields.len() as u32)?;
                for field in attribution_fields {
                    write_string(writer, field)?;
                }
            }
            MetricExpr::AggregationCall {
                name,
                event_path,
                window,
            } => {
                writer.write_all(&[3])?;
                write_string(writer, name)?;
                write_event_path(writer, event_path)?;
                write_option(writer, window, write_duration)?;
            }
            MetricExpr::MetricRef { name, window } => {
                writer.write_all(&[4])?;
                write_string(writer, name)?;
                write_option(writer, window, write_duration)?;
            }
            MetricExpr::Number { value } => {
                writer.write_all(&[5])?;
                write_f64(writer, *value)?;
            }
            MetricExpr::Parenthesized { expr } => {
                writer.write_all(&[6])?;
                expr.write_to(writer)?;
            }
        }
        Ok(())
    }

    fn read_from(reader: &mut impl Read) -> io::Result<Self> {
        let mut tag = [0u8; 1];
        reader.read_exact(&mut tag)?;
        match tag[0] {
            0 => {
                let left = Box::new(Self::read_from(reader)?);
                let op = read_metric_op(reader)?;
                let right = Box::new(Self::read_from(reader)?);
                Ok(MetricExpr::Binary { left, op, right })
            }
            1 => {
                let expr = Box::new(Self::read_from(reader)?);
                Ok(MetricExpr::UnaryMinus { expr })
            }
            2 => {
                let start_event = read_event_path(reader)?;
                let end_event = read_event_path(reader)?;
                let window = read_duration(reader)?;
                let len = read_u32(reader)? as usize;
                let mut attribution_fields = Vec::with_capacity(len);
                for _ in 0..len {
                    attribution_fields.push(read_string(reader)?);
                }
                Ok(MetricExpr::FunnelCall {
                    start_event,
                    end_event,
                    window,
                    attribution_fields,
                })
            }
            3 => {
                let name = read_string(reader)?;
                let event_path = read_event_path(reader)?;
                let window = read_option(reader, read_duration)?;
                Ok(MetricExpr::AggregationCall {
                    name,
                    event_path,
                    window,
                })
            }
            4 => {
                let name = read_string(reader)?;
                let window = read_option(reader, read_duration)?;
                Ok(MetricExpr::MetricRef { name, window })
            }
            5 => {
                let value = read_f64(reader)?;
                Ok(MetricExpr::Number { value })
            }
            6 => {
                let expr = Box::new(Self::read_from(reader)?);
                Ok(MetricExpr::Parenthesized { expr })
            }
            _ => Err(io::Error::new(
                io::ErrorKind::InvalidData,
                "Unknown MetricExpr tag",
            )),
        }
    }
}

impl TargetingExpr {
    pub fn to_bytes(&self) -> io::Result<Vec<u8>> {
        let mut buf = Vec::new();
        self.write_to(&mut buf)?;
        Ok(buf)
    }

    pub fn from_bytes(data: &[u8]) -> io::Result<Self> {
        let mut cursor = Cursor::new(data);
        Self::read_from(&mut cursor)
    }

    fn write_to(&self, writer: &mut impl Write) -> io::Result<()> {
        match self {
            TargetingExpr::Binary { left, op, right } => {
                writer.write_all(&[0])?;
                left.write_to(writer)?;
                write_targeting_op(writer, op)?;
                right.write_to(writer)?;
            }
            TargetingExpr::Not { expr } => {
                writer.write_all(&[1])?;
                expr.write_to(writer)?;
            }
            TargetingExpr::Comparison { field, op, value } => {
                writer.write_all(&[2])?;
                write_field_path(writer, field)?;
                write_comparison_op(writer, op)?;
                write_targeting_value(writer, value)?;
            }
            TargetingExpr::In {
                field,
                values,
                not_in,
            } => {
                writer.write_all(&[3])?;
                write_field_path(writer, field)?;
                write_bool(writer, *not_in)?;
                write_u32(writer, values.len() as u32)?;
                for val in values {
                    write_targeting_value(writer, val)?;
                }
            }
            TargetingExpr::Parenthesized { expr } => {
                writer.write_all(&[4])?;
                expr.write_to(writer)?;
            }
        }
        Ok(())
    }

    fn read_from(reader: &mut impl Read) -> io::Result<Self> {
        let mut tag = [0u8; 1];
        reader.read_exact(&mut tag)?;
        match tag[0] {
            0 => {
                let left = Box::new(Self::read_from(reader)?);
                let op = read_targeting_op(reader)?;
                let right = Box::new(Self::read_from(reader)?);
                Ok(TargetingExpr::Binary { left, op, right })
            }
            1 => {
                let expr = Box::new(Self::read_from(reader)?);
                Ok(TargetingExpr::Not { expr })
            }
            2 => {
                let field = read_field_path(reader)?;
                let op = read_comparison_op(reader)?;
                let value = read_targeting_value(reader)?;
                Ok(TargetingExpr::Comparison { field, op, value })
            }
            3 => {
                let field = read_field_path(reader)?;
                let not_in = read_bool(reader)?;
                let len = read_u32(reader)? as usize;
                let mut values = Vec::with_capacity(len);
                for _ in 0..len {
                    values.push(read_targeting_value(reader)?);
                }
                Ok(TargetingExpr::In {
                    field,
                    values,
                    not_in,
                })
            }
            4 => {
                let expr = Box::new(Self::read_from(reader)?);
                Ok(TargetingExpr::Parenthesized { expr })
            }
            _ => Err(io::Error::new(
                io::ErrorKind::InvalidData,
                "Unknown TargetingExpr tag",
            )),
        }
    }
}

impl GuardrailExpr {
    pub fn to_bytes(&self) -> io::Result<Vec<u8>> {
        let mut buf = Vec::new();
        self.write_to(&mut buf)?;
        Ok(buf)
    }

    pub fn from_bytes(data: &[u8]) -> io::Result<Self> {
        let mut cursor = Cursor::new(data);
        Self::read_from(&mut cursor)
    }

    fn write_to(&self, writer: &mut impl Write) -> io::Result<()> {
        match self {
            GuardrailExpr::Binary { left, op, right } => {
                writer.write_all(&[0])?;
                left.write_to(writer)?;
                write_guardrail_op(writer, op)?;
                right.write_to(writer)?;
            }
            GuardrailExpr::Not { expr } => {
                writer.write_all(&[1])?;
                expr.write_to(writer)?;
            }
            GuardrailExpr::MetricComparison { left, op, right } => {
                writer.write_all(&[2])?;
                left.write_to(writer)?;
                write_comparison_op(writer, op)?;
                right.write_to(writer)?;
            }
            GuardrailExpr::Parenthesized { expr } => {
                writer.write_all(&[3])?;
                expr.write_to(writer)?;
            }
        }
        Ok(())
    }

    fn read_from(reader: &mut impl Read) -> io::Result<Self> {
        let mut tag = [0u8; 1];
        reader.read_exact(&mut tag)?;
        match tag[0] {
            0 => {
                let left = Box::new(Self::read_from(reader)?);
                let op = read_guardrail_op(reader)?;
                let right = Box::new(Self::read_from(reader)?);
                Ok(GuardrailExpr::Binary { left, op, right })
            }
            1 => {
                let expr = Box::new(Self::read_from(reader)?);
                Ok(GuardrailExpr::Not { expr })
            }
            2 => {
                let left = Box::new(MetricExpr::read_from(reader)?);
                let op = read_comparison_op(reader)?;
                let right = Box::new(MetricExpr::read_from(reader)?);
                Ok(GuardrailExpr::MetricComparison { left, op, right })
            }
            3 => {
                let expr = Box::new(Self::read_from(reader)?);
                Ok(GuardrailExpr::Parenthesized { expr })
            }
            _ => Err(io::Error::new(
                io::ErrorKind::InvalidData,
                "Unknown GuardrailExpr tag",
            )),
        }
    }
}

// ========================================
// TESTS
// ========================================

#[cfg(test)]
mod tests {
    use super::*;

    // ===== MetricExpr Tests =====

    #[test]
    fn test_metric_number_roundtrip() {
        let expr = MetricExpr::Number { value: 42.5 };
        let bytes = expr.to_bytes().unwrap();
        let restored = MetricExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_metric_aggregation_no_window() {
        let expr = MetricExpr::AggregationCall {
            name: "count".to_string(),
            event_path: EventPath::Event {
                name: "error".to_string(),
            },
            window: None,
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = MetricExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_metric_aggregation_with_window() {
        let expr = MetricExpr::AggregationCall {
            name: "sum".to_string(),
            event_path: EventPath::EventField {
                event: "purchase".to_string(),
                field: "amount".to_string(),
            },
            window: Some(Duration {
                value: 1,
                unit: TimeUnit::Day,
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = MetricExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_metric_ref_no_window() {
        let expr = MetricExpr::MetricRef {
            name: "error_rate".to_string(),
            window: None,
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = MetricExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_metric_ref_with_window() {
        let expr = MetricExpr::MetricRef {
            name: "conversion".to_string(),
            window: Some(Duration {
                value: 1,
                unit: TimeUnit::Hour,
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = MetricExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_metric_binary_operation() {
        let expr = MetricExpr::Binary {
            left: Box::new(MetricExpr::Number { value: 10.0 }),
            op: MetricOp::Div,
            right: Box::new(MetricExpr::Number { value: 2.0 }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = MetricExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_metric_unary_minus() {
        let expr = MetricExpr::UnaryMinus {
            expr: Box::new(MetricExpr::Number { value: 5.0 }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = MetricExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_metric_funnel() {
        let expr = MetricExpr::FunnelCall {
            start_event: EventPath::Event {
                name: "view".to_string(),
            },
            end_event: EventPath::Event {
                name: "purchase".to_string(),
            },
            window: Duration {
                value: 1,
                unit: TimeUnit::Hour,
            },
            attribution_fields: vec!["user_id".to_string(), "session_id".to_string()],
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = MetricExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_metric_parenthesized() {
        let expr = MetricExpr::Parenthesized {
            expr: Box::new(MetricExpr::Number { value: 42.0 }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = MetricExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_metric_complex_expression() {
        let expr = MetricExpr::Binary {
            left: Box::new(MetricExpr::AggregationCall {
                name: "count".to_string(),
                event_path: EventPath::Event {
                    name: "error".to_string(),
                },
                window: None,
            }),
            op: MetricOp::Div,
            right: Box::new(MetricExpr::AggregationCall {
                name: "count".to_string(),
                event_path: EventPath::Event {
                    name: "request".to_string(),
                },
                window: Some(Duration {
                    value: 1,
                    unit: TimeUnit::Hour,
                }),
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = MetricExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    // ===== TargetingExpr Tests =====

    #[test]
    fn test_targeting_comparison_number() {
        let expr = TargetingExpr::Comparison {
            field: FieldPath {
                parts: vec!["user".to_string(), "age".to_string()],
            },
            op: ComparisonOp::Gt,
            value: TargetingValue::Number(25.0),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = TargetingExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_targeting_comparison_string() {
        let expr = TargetingExpr::Comparison {
            field: FieldPath {
                parts: vec!["country".to_string()],
            },
            op: ComparisonOp::Eq,
            value: TargetingValue::String("KZ".to_string()),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = TargetingExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_targeting_comparison_boolean() {
        let expr = TargetingExpr::Comparison {
            field: FieldPath {
                parts: vec!["user".to_string(), "is_premium".to_string()],
            },
            op: ComparisonOp::Eq,
            value: TargetingValue::Boolean(true),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = TargetingExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_targeting_comparison_date() {
        let expr = TargetingExpr::Comparison {
            field: FieldPath {
                parts: vec!["signup_date".to_string()],
            },
            op: ComparisonOp::Ge,
            value: TargetingValue::Date("2024-01-01".to_string()),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = TargetingExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_targeting_in_operator() {
        let expr = TargetingExpr::In {
            field: FieldPath {
                parts: vec!["device_type".to_string()],
            },
            values: vec![
                TargetingValue::String("IOS".to_string()),
                TargetingValue::String("ANDROID".to_string()),
            ],
            not_in: false,
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = TargetingExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_targeting_not_in_operator() {
        let expr = TargetingExpr::In {
            field: FieldPath {
                parts: vec!["country".to_string()],
            },
            values: vec![
                TargetingValue::String("RU".to_string()),
                TargetingValue::String("BY".to_string()),
            ],
            not_in: true,
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = TargetingExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_targeting_binary_and() {
        let expr = TargetingExpr::Binary {
            left: Box::new(TargetingExpr::Comparison {
                field: FieldPath {
                    parts: vec!["a".to_string()],
                },
                op: ComparisonOp::Gt,
                value: TargetingValue::Number(1.0),
            }),
            op: TargetingOp::And,
            right: Box::new(TargetingExpr::Comparison {
                field: FieldPath {
                    parts: vec!["b".to_string()],
                },
                op: ComparisonOp::Lt,
                value: TargetingValue::Number(10.0),
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = TargetingExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_targeting_binary_or() {
        let expr = TargetingExpr::Binary {
            left: Box::new(TargetingExpr::Comparison {
                field: FieldPath {
                    parts: vec!["x".to_string()],
                },
                op: ComparisonOp::Eq,
                value: TargetingValue::String("A".to_string()),
            }),
            op: TargetingOp::Or,
            right: Box::new(TargetingExpr::Comparison {
                field: FieldPath {
                    parts: vec!["y".to_string()],
                },
                op: ComparisonOp::Eq,
                value: TargetingValue::String("B".to_string()),
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = TargetingExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_targeting_not() {
        let expr = TargetingExpr::Not {
            expr: Box::new(TargetingExpr::Comparison {
                field: FieldPath {
                    parts: vec!["banned".to_string()],
                },
                op: ComparisonOp::Eq,
                value: TargetingValue::Boolean(true),
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = TargetingExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_targeting_parenthesized() {
        let expr = TargetingExpr::Parenthesized {
            expr: Box::new(TargetingExpr::Comparison {
                field: FieldPath {
                    parts: vec!["x".to_string()],
                },
                op: ComparisonOp::Gt,
                value: TargetingValue::Number(5.0),
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = TargetingExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_targeting_complex_expression() {
        let expr = TargetingExpr::Binary {
            op: TargetingOp::Or,
            left: Box::new(TargetingExpr::Parenthesized {
                expr: Box::new(TargetingExpr::Binary {
                    op: TargetingOp::And,
                    left: Box::new(TargetingExpr::Comparison {
                        field: FieldPath {
                            parts: vec!["age".to_string()],
                        },
                        op: ComparisonOp::Gt,
                        value: TargetingValue::Number(25.0),
                    }),
                    right: Box::new(TargetingExpr::In {
                        field: FieldPath {
                            parts: vec!["device".to_string()],
                        },
                        values: vec![TargetingValue::String("IOS".to_string())],
                        not_in: false,
                    }),
                }),
            }),
            right: Box::new(TargetingExpr::Comparison {
                field: FieldPath {
                    parts: vec!["country".to_string()],
                },
                op: ComparisonOp::NotEq,
                value: TargetingValue::String("KZ".to_string()),
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = TargetingExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    // ===== GuardrailExpr Tests =====

    #[test]
    fn test_guardrail_metric_comparison() {
        let expr = GuardrailExpr::MetricComparison {
            left: Box::new(MetricExpr::AggregationCall {
                name: "count".to_string(),
                event_path: EventPath::Event {
                    name: "error".to_string(),
                },
                window: None,
            }),
            op: ComparisonOp::Gt,
            right: Box::new(MetricExpr::Number { value: 10.0 }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = GuardrailExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_guardrail_with_metric_ref() {
        let expr = GuardrailExpr::MetricComparison {
            left: Box::new(MetricExpr::MetricRef {
                name: "error_rate".to_string(),
                window: Some(Duration {
                    value: 10,
                    unit: TimeUnit::Second,
                }),
            }),
            op: ComparisonOp::Gt,
            right: Box::new(MetricExpr::Number { value: 0.1 }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = GuardrailExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_guardrail_binary_and() {
        let expr = GuardrailExpr::Binary {
            left: Box::new(GuardrailExpr::MetricComparison {
                left: Box::new(MetricExpr::Number { value: 1.0 }),
                op: ComparisonOp::Gt,
                right: Box::new(MetricExpr::Number { value: 0.0 }),
            }),
            op: GuardrailOp::And,
            right: Box::new(GuardrailExpr::MetricComparison {
                left: Box::new(MetricExpr::Number { value: 2.0 }),
                op: ComparisonOp::Lt,
                right: Box::new(MetricExpr::Number { value: 100.0 }),
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = GuardrailExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_guardrail_binary_or() {
        let expr = GuardrailExpr::Binary {
            left: Box::new(GuardrailExpr::MetricComparison {
                left: Box::new(MetricExpr::Number { value: 1.0 }),
                op: ComparisonOp::Gt,
                right: Box::new(MetricExpr::Number { value: 0.0 }),
            }),
            op: GuardrailOp::Or,
            right: Box::new(GuardrailExpr::MetricComparison {
                left: Box::new(MetricExpr::Number { value: 2.0 }),
                op: ComparisonOp::Lt,
                right: Box::new(MetricExpr::Number { value: 100.0 }),
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = GuardrailExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_guardrail_not() {
        let expr = GuardrailExpr::Not {
            expr: Box::new(GuardrailExpr::MetricComparison {
                left: Box::new(MetricExpr::Number { value: 1.0 }),
                op: ComparisonOp::Gt,
                right: Box::new(MetricExpr::Number { value: 10.0 }),
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = GuardrailExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_guardrail_parenthesized() {
        let expr = GuardrailExpr::Parenthesized {
            expr: Box::new(GuardrailExpr::MetricComparison {
                left: Box::new(MetricExpr::Number { value: 5.0 }),
                op: ComparisonOp::Gt,
                right: Box::new(MetricExpr::Number { value: 0.0 }),
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = GuardrailExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_guardrail_complex_expression() {
        let expr = GuardrailExpr::Binary {
            op: GuardrailOp::Or,
            left: Box::new(GuardrailExpr::MetricComparison {
                left: Box::new(MetricExpr::MetricRef {
                    name: "error_rate".to_string(),
                    window: Some(Duration {
                        value: 10,
                        unit: TimeUnit::Second,
                    }),
                }),
                op: ComparisonOp::Gt,
                right: Box::new(MetricExpr::Number { value: 0.1 }),
            }),
            right: Box::new(GuardrailExpr::Parenthesized {
                expr: Box::new(GuardrailExpr::Binary {
                    op: GuardrailOp::And,
                    left: Box::new(GuardrailExpr::MetricComparison {
                        left: Box::new(MetricExpr::AggregationCall {
                            name: "count".to_string(),
                            event_path: EventPath::Event {
                                name: "purchase".to_string(),
                            },
                            window: Some(Duration {
                                value: 1,
                                unit: TimeUnit::Day,
                            }),
                        }),
                        op: ComparisonOp::Lt,
                        right: Box::new(MetricExpr::Number { value: 100.0 }),
                    }),
                    right: Box::new(GuardrailExpr::MetricComparison {
                        left: Box::new(MetricExpr::AggregationCall {
                            name: "count".to_string(),
                            event_path: EventPath::Event {
                                name: "visit".to_string(),
                            },
                            window: Some(Duration {
                                value: 1,
                                unit: TimeUnit::Day,
                            }),
                        }),
                        op: ComparisonOp::Gt,
                        right: Box::new(MetricExpr::Number { value: 100000.0 }),
                    }),
                }),
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = GuardrailExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    // ===== Edge Cases =====

    #[test]
    fn test_empty_attribution_fields() {
        let expr = MetricExpr::FunnelCall {
            start_event: EventPath::Event {
                name: "view".to_string(),
            },
            end_event: EventPath::Event {
                name: "purchase".to_string(),
            },
            window: Duration {
                value: 1,
                unit: TimeUnit::Hour,
            },
            attribution_fields: vec![],
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = MetricExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_empty_in_values() {
        let expr = TargetingExpr::In {
            field: FieldPath {
                parts: vec!["x".to_string()],
            },
            values: vec![],
            not_in: false,
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = TargetingExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_nested_unary_minus() {
        let expr = MetricExpr::UnaryMinus {
            expr: Box::new(MetricExpr::UnaryMinus {
                expr: Box::new(MetricExpr::Number { value: 5.0 }),
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        let restored = MetricExpr::from_bytes(&bytes).unwrap();
        assert_eq!(expr, restored);
    }

    #[test]
    fn test_all_time_units() {
        let units = [
            TimeUnit::Second,
            TimeUnit::Minute,
            TimeUnit::Hour,
            TimeUnit::Day,
            TimeUnit::Week,
        ];
        for unit in units {
            let expr = MetricExpr::MetricRef {
                name: "test".to_string(),
                window: Some(Duration { value: 1, unit }),
            };
            let bytes = expr.to_bytes().unwrap();
            let restored = MetricExpr::from_bytes(&bytes).unwrap();
            assert_eq!(expr, restored, "Failed for unit: {:?}", unit);
        }
    }

    #[test]
    fn test_all_comparison_ops() {
        let ops = [
            ComparisonOp::Eq,
            ComparisonOp::NotEq,
            ComparisonOp::Lt,
            ComparisonOp::Le,
            ComparisonOp::Gt,
            ComparisonOp::Ge,
        ];
        for op in ops {
            let expr = GuardrailExpr::MetricComparison {
                left: Box::new(MetricExpr::Number { value: 1.0 }),
                op,
                right: Box::new(MetricExpr::Number { value: 2.0 }),
            };
            let bytes = expr.to_bytes().unwrap();
            let restored = GuardrailExpr::from_bytes(&bytes).unwrap();
            assert_eq!(expr, restored, "Failed for op: {:?}", op);
        }
    }

    #[test]
    fn test_binary_size_reasonable() {
        let expr = MetricExpr::AggregationCall {
            name: "count".to_string(),
            event_path: EventPath::Event {
                name: "error".to_string(),
            },
            window: Some(Duration {
                value: 1,
                unit: TimeUnit::Hour,
            }),
        };
        let bytes = expr.to_bytes().unwrap();
        // Should be significantly smaller than JSON representation
        assert!(
            bytes.len() < 200,
            "Binary size too large: {} bytes",
            bytes.len()
        );
    }
}

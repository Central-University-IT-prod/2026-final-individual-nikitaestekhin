use crate::parser::{ComparisonOp, TargetingExpr, TargetingOp, TargetingValue};
use serde_json::Value;
use std::fmt;

#[derive(Debug)]
pub enum EvaluationError {
    TypeMismatch {
        field: String,
        expected: String,
        actual: String,
    },
}

impl fmt::Display for EvaluationError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            EvaluationError::TypeMismatch {
                field,
                expected,
                actual,
            } => write!(
                f,
                "Type mismatch for field '{}': expected {}, got {}",
                field, expected, actual
            ),
        }
    }
}

impl std::error::Error for EvaluationError {}

pub struct TargetingExecutor {
    data: Value,
}

impl TargetingExecutor {
    pub fn new(data: Value) -> Self {
        Self { data }
    }

    pub fn execute(&self, expr: &TargetingExpr) -> Result<bool, EvaluationError> {
        self.evaluate_expr(expr)
    }

    fn evaluate_expr(&self, expr: &TargetingExpr) -> Result<bool, EvaluationError> {
        match expr {
            TargetingExpr::Comparison { field, op, value } => {
                self.evaluate_comparison(field, op, value)
            }

            TargetingExpr::In {
                field,
                values,
                not_in,
            } => self.evaluate_in(field, values, *not_in),

            TargetingExpr::Binary { left, op, right } => self.evaluate_binary(left, op, right),

            TargetingExpr::Not { expr } => {
                let result = self.evaluate_expr(expr)?;
                Ok(!result)
            }

            TargetingExpr::Parenthesized { expr } => self.evaluate_expr(expr),
        }
    }

    fn evaluate_comparison(
        &self,
        field: &crate::parser::FieldPath,
        op: &ComparisonOp,
        value: &TargetingValue,
    ) -> Result<bool, EvaluationError> {
        let field_path = field.parts.join(".");
        let actual_value = self.get_field_value(&field.parts);

        let actual_value = match actual_value {
            Some(v) => v,
            None => return Ok(false),
        };

        match value {
            TargetingValue::Number(expected_num) => {
                let actual_num = self.extract_number(actual_value, &field_path)?;
                Ok(self.compare_numbers(actual_num, *expected_num, op))
            }

            TargetingValue::String(expected_str) => {
                let actual_str = self.extract_string(actual_value, &field_path)?;
                Ok(self.compare_strings(&actual_str, expected_str, op))
            }

            TargetingValue::Boolean(expected_bool) => {
                let actual_bool = self.extract_boolean(actual_value, &field_path)?;
                Ok(self.compare_booleans(actual_bool, *expected_bool, op))
            }

            TargetingValue::Date(expected_date) => {
                let actual_date = self.extract_string(actual_value, &field_path)?;
                Ok(self.compare_strings(&actual_date, expected_date, op))
            }
        }
    }

    fn evaluate_in(
        &self,
        field: &crate::parser::FieldPath,
        values: &[TargetingValue],
        not_in: bool,
    ) -> Result<bool, EvaluationError> {
        let actual_value = self.get_field_value(&field.parts);

        let actual_value = match actual_value {
            Some(v) => v,
            None => return Ok(false),
        };

        let found = values
            .iter()
            .any(|expected| match (actual_value, expected) {
                (Value::String(actual_str), TargetingValue::String(expected_str)) => {
                    actual_str == expected_str
                }
                (Value::Number(actual_num), TargetingValue::Number(expected_num)) => {
                    actual_num.as_f64() == Some(*expected_num)
                }
                (Value::Bool(actual_bool), TargetingValue::Boolean(expected_bool)) => {
                    actual_bool == expected_bool
                }
                (Value::String(actual_str), TargetingValue::Date(expected_date)) => {
                    actual_str == expected_date
                }
                _ => false,
            });

        Ok(if not_in { !found } else { found })
    }

    fn evaluate_binary(
        &self,
        left: &TargetingExpr,
        op: &TargetingOp,
        right: &TargetingExpr,
    ) -> Result<bool, EvaluationError> {
        let left_result = self.evaluate_expr(left)?;
        let right_result = self.evaluate_expr(right)?;

        match op {
            TargetingOp::And => Ok(left_result && right_result),
            TargetingOp::Or => Ok(left_result || right_result),
        }
    }

    fn get_field_value(&self, parts: &[String]) -> Option<&Value> {
        let mut current = &self.data;

        for part in parts {
            match current {
                Value::Object(map) => {
                    current = map.get(part)?;
                }
                _ => return None,
            }
        }

        if matches!(current, Value::Null) {
            None
        } else {
            Some(current)
        }
    }

    fn extract_number(&self, value: &Value, field_path: &str) -> Result<f64, EvaluationError> {
        match value {
            Value::Number(n) => n.as_f64().ok_or_else(|| EvaluationError::TypeMismatch {
                field: field_path.to_string(),
                expected: "number".to_string(),
                actual: "number (overflow)".to_string(),
            }),
            _ => Err(EvaluationError::TypeMismatch {
                field: field_path.to_string(),
                expected: "number".to_string(),
                actual: self.get_type_name(value),
            }),
        }
    }

    fn extract_string(&self, value: &Value, field_path: &str) -> Result<String, EvaluationError> {
        match value {
            Value::String(s) => Ok(s.clone()),
            _ => Err(EvaluationError::TypeMismatch {
                field: field_path.to_string(),
                expected: "string".to_string(),
                actual: self.get_type_name(value),
            }),
        }
    }

    fn extract_boolean(&self, value: &Value, field_path: &str) -> Result<bool, EvaluationError> {
        match value {
            Value::Bool(b) => Ok(*b),
            _ => Err(EvaluationError::TypeMismatch {
                field: field_path.to_string(),
                expected: "boolean".to_string(),
                actual: self.get_type_name(value),
            }),
        }
    }

    fn get_type_name(&self, value: &Value) -> String {
        match value {
            Value::Null => "null".to_string(),
            Value::Bool(_) => "boolean".to_string(),
            Value::Number(_) => "number".to_string(),
            Value::String(_) => "string".to_string(),
            Value::Array(_) => "array".to_string(),
            Value::Object(_) => "object".to_string(),
        }
    }

    fn compare_numbers(&self, actual: f64, expected: f64, op: &ComparisonOp) -> bool {
        match op {
            ComparisonOp::Eq => (actual - expected).abs() < f64::EPSILON,
            ComparisonOp::NotEq => (actual - expected).abs() >= f64::EPSILON,
            ComparisonOp::Lt => actual < expected,
            ComparisonOp::Le => actual <= expected,
            ComparisonOp::Gt => actual > expected,
            ComparisonOp::Ge => actual >= expected,
        }
    }

    fn compare_strings(&self, actual: &str, expected: &str, op: &ComparisonOp) -> bool {
        match op {
            ComparisonOp::Eq => actual == expected,
            ComparisonOp::NotEq => actual != expected,
            ComparisonOp::Lt => actual < expected,
            ComparisonOp::Le => actual <= expected,
            ComparisonOp::Gt => actual > expected,
            ComparisonOp::Ge => actual >= expected,
        }
    }

    fn compare_booleans(&self, actual: bool, expected: bool, op: &ComparisonOp) -> bool {
        match op {
            ComparisonOp::Eq => actual == expected,
            ComparisonOp::NotEq => actual != expected,
            _ => false,
        }
    }
}

// ========================================
// Tests
// ========================================

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    fn create_executor(data: Value) -> TargetingExecutor {
        TargetingExecutor::new(data)
    }

    #[test]
    fn test_number_comparison_equal() {
        let data = json!({ "user": { "age": 25 } });
        let executor = create_executor(data);

        let expr = TargetingExpr::Comparison {
            field: crate::parser::FieldPath {
                parts: vec!["user".to_string(), "age".to_string()],
            },
            op: ComparisonOp::Eq,
            value: TargetingValue::Number(25.0),
        };

        assert_eq!(executor.execute(&expr).unwrap(), true);
    }

    #[test]
    fn test_number_comparison_greater() {
        let data = json!({ "user": { "age": 30 } });
        let executor = create_executor(data);

        let expr = TargetingExpr::Comparison {
            field: crate::parser::FieldPath {
                parts: vec!["user".to_string(), "age".to_string()],
            },
            op: ComparisonOp::Gt,
            value: TargetingValue::Number(25.0),
        };

        assert_eq!(executor.execute(&expr).unwrap(), true);
    }

    #[test]
    fn test_missing_field_returns_false() {
        let data = json!({ "user": { "name": "test" } });
        let executor = create_executor(data);

        let expr = TargetingExpr::Comparison {
            field: crate::parser::FieldPath {
                parts: vec!["user".to_string(), "age".to_string()],
            },
            op: ComparisonOp::Gt,
            value: TargetingValue::Number(25.0),
        };

        // Отсутствующее поле → false (не ошибка)
        assert_eq!(executor.execute(&expr).unwrap(), false);
    }

    #[test]
    fn test_null_field_returns_false() {
        let data = json!({ "user": { "age": null } });
        let executor = create_executor(data);

        let expr = TargetingExpr::Comparison {
            field: crate::parser::FieldPath {
                parts: vec!["user".to_string(), "age".to_string()],
            },
            op: ComparisonOp::Gt,
            value: TargetingValue::Number(25.0),
        };

        // Null поле → false (не ошибка)
        assert_eq!(executor.execute(&expr).unwrap(), false);
    }

    #[test]
    fn test_type_mismatch_returns_error() {
        let data = json!({ "user": { "country": "KZ" } });
        let executor = create_executor(data);

        let expr = TargetingExpr::Comparison {
            field: crate::parser::FieldPath {
                parts: vec!["user".to_string(), "country".to_string()],
            },
            op: ComparisonOp::Gt,
            value: TargetingValue::Number(10.0), // Ожидаем число, но поле строка
        };

        let result = executor.execute(&expr);
        assert!(result.is_err());
        assert!(matches!(
            result.unwrap_err(),
            EvaluationError::TypeMismatch { .. }
        ));
    }

    #[test]
    fn test_string_comparison() {
        let data = json!({ "user": { "country": "KZ" } });
        let executor = create_executor(data);

        let expr = TargetingExpr::Comparison {
            field: crate::parser::FieldPath {
                parts: vec!["user".to_string(), "country".to_string()],
            },
            op: ComparisonOp::Eq,
            value: TargetingValue::String("KZ".to_string()),
        };

        assert_eq!(executor.execute(&expr).unwrap(), true);
    }

    #[test]
    fn test_boolean_comparison() {
        let data = json!({ "user": { "is_premium": true } });
        let executor = create_executor(data);

        let expr = TargetingExpr::Comparison {
            field: crate::parser::FieldPath {
                parts: vec!["user".to_string(), "is_premium".to_string()],
            },
            op: ComparisonOp::Eq,
            value: TargetingValue::Boolean(true),
        };

        assert_eq!(executor.execute(&expr).unwrap(), true);
    }

    #[test]
    fn test_in_operator() {
        let data = json!({ "device": "IOS" });
        let executor = create_executor(data);

        let expr = TargetingExpr::In {
            field: crate::parser::FieldPath {
                parts: vec!["device".to_string()],
            },
            values: vec![
                TargetingValue::String("IOS".to_string()),
                TargetingValue::String("ANDROID".to_string()),
            ],
            not_in: false,
        };

        assert_eq!(executor.execute(&expr).unwrap(), true);
    }

    #[test]
    fn test_not_in_operator() {
        let data = json!({ "country": "KZ" });
        let executor = create_executor(data);

        let expr = TargetingExpr::In {
            field: crate::parser::FieldPath {
                parts: vec!["country".to_string()],
            },
            values: vec![
                TargetingValue::String("RU".to_string()),
                TargetingValue::String("BY".to_string()),
            ],
            not_in: true,
        };

        assert_eq!(executor.execute(&expr).unwrap(), true);
    }

    #[test]
    fn test_and_operator() {
        let data = json!({ "user": { "age": 30, "country": "KZ" } });
        let executor = create_executor(data);

        let expr = TargetingExpr::Binary {
            left: Box::new(TargetingExpr::Comparison {
                field: crate::parser::FieldPath {
                    parts: vec!["user".to_string(), "age".to_string()],
                },
                op: ComparisonOp::Gt,
                value: TargetingValue::Number(25.0),
            }),
            op: TargetingOp::And,
            right: Box::new(TargetingExpr::Comparison {
                field: crate::parser::FieldPath {
                    parts: vec!["user".to_string(), "country".to_string()],
                },
                op: ComparisonOp::Eq,
                value: TargetingValue::String("KZ".to_string()),
            }),
        };

        assert_eq!(executor.execute(&expr).unwrap(), true);
    }

    #[test]
    fn test_or_operator() {
        let data = json!({ "user": { "age": 20, "country": "KZ" } });
        let executor = create_executor(data);

        let expr = TargetingExpr::Binary {
            left: Box::new(TargetingExpr::Comparison {
                field: crate::parser::FieldPath {
                    parts: vec!["user".to_string(), "age".to_string()],
                },
                op: ComparisonOp::Gt,
                value: TargetingValue::Number(25.0),
            }),
            op: TargetingOp::Or,
            right: Box::new(TargetingExpr::Comparison {
                field: crate::parser::FieldPath {
                    parts: vec!["user".to_string(), "country".to_string()],
                },
                op: ComparisonOp::Eq,
                value: TargetingValue::String("KZ".to_string()),
            }),
        };

        // Первое false, второе true → OR = true
        assert_eq!(executor.execute(&expr).unwrap(), true);
    }

    #[test]
    fn test_not_operator() {
        let data = json!({ "user": { "is_banned": false } });
        let executor = create_executor(data);

        let expr = TargetingExpr::Not {
            expr: Box::new(TargetingExpr::Comparison {
                field: crate::parser::FieldPath {
                    parts: vec!["user".to_string(), "is_banned".to_string()],
                },
                op: ComparisonOp::Eq,
                value: TargetingValue::Boolean(true),
            }),
        };

        // is_banned == true → false, NOT false → true
        assert_eq!(executor.execute(&expr).unwrap(), true);
    }

    #[test]
    fn test_complex_expression() {
        let data = json!({
            "user": { "age": 30, "country": "KZ" },
            "device": "IOS"
        });
        let executor = create_executor(data);

        // (age > 25 AND country == "KZ") OR device == "ANDROID"
        let expr = TargetingExpr::Binary {
            left: Box::new(TargetingExpr::Parenthesized {
                expr: Box::new(TargetingExpr::Binary {
                    left: Box::new(TargetingExpr::Comparison {
                        field: crate::parser::FieldPath {
                            parts: vec!["user".to_string(), "age".to_string()],
                        },
                        op: ComparisonOp::Gt,
                        value: TargetingValue::Number(25.0),
                    }),
                    op: TargetingOp::And,
                    right: Box::new(TargetingExpr::Comparison {
                        field: crate::parser::FieldPath {
                            parts: vec!["user".to_string(), "country".to_string()],
                        },
                        op: ComparisonOp::Eq,
                        value: TargetingValue::String("KZ".to_string()),
                    }),
                }),
            }),
            op: TargetingOp::Or,
            right: Box::new(TargetingExpr::Comparison {
                field: crate::parser::FieldPath {
                    parts: vec!["device".to_string()],
                },
                op: ComparisonOp::Eq,
                value: TargetingValue::String("ANDROID".to_string()),
            }),
        };

        assert_eq!(executor.execute(&expr).unwrap(), true);
    }

    #[test]
    fn test_date_comparison() {
        let data = json!({ "user": { "signup_date": "2024-01-15" } });
        let executor = create_executor(data);

        let expr = TargetingExpr::Comparison {
            field: crate::parser::FieldPath {
                parts: vec!["user".to_string(), "signup_date".to_string()],
            },
            op: ComparisonOp::Ge,
            value: TargetingValue::Date("2024-01-01".to_string()),
        };

        assert_eq!(executor.execute(&expr).unwrap(), true);
    }
}

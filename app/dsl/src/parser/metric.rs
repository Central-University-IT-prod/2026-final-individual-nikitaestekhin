use pest::Parser;

use super::DslParser;
use super::Rule;
use super::ast::*;
use super::error::{ParseError, ParseResult};

pub fn parse_metric_expr(input: &str) -> ParseResult<MetricExpr> {
    let pair = DslParser::parse(Rule::metric_expr, input)
        .map_err(|e| ParseError::from_pest_error(&e, input))?
        .next()
        .ok_or_else(|| ParseError {
            message: "Empty input".to_string(),
            line: 1,
            column: 1,
        })?;

    build_metric_expr(pair)
}

fn build_metric_expr(pair: pest::iterators::Pair<Rule>) -> ParseResult<MetricExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::metric_expr);
    let inner = pair.into_inner().next().unwrap();
    build_metric_arithmetic(inner)
}

pub fn build_metric_arithmetic(pair: pest::iterators::Pair<Rule>) -> ParseResult<MetricExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::metric_arithmetic);
    let mut pairs: Vec<_> = pair.into_inner().collect();

    if pairs.is_empty() {
        return Err(ParseError {
            message: "Empty arithmetic expression".to_string(),
            line: 1,
            column: 1,
        });
    }

    let mut left = build_metric_term(pairs.remove(0))?;

    while !pairs.is_empty() {
        let op_pair = pairs.remove(0);
        let right_pair = pairs.remove(0);

        let op = match op_pair.as_str().trim() {
            "+" => MetricOp::Add,
            "-" => MetricOp::Sub,
            _ => {
                return Err(ParseError {
                    message: format!("Unknown add/sub operator: {}", op_pair.as_str()),
                    line: 1,
                    column: 1,
                });
            }
        };

        let right = build_metric_term(right_pair)?;
        left = MetricExpr::Binary {
            left: Box::new(left),
            op,
            right: Box::new(right),
        };
    }

    Ok(left)
}

fn build_metric_term(pair: pest::iterators::Pair<Rule>) -> ParseResult<MetricExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::metric_term);
    let mut pairs: Vec<_> = pair.into_inner().collect();

    if pairs.is_empty() {
        return Err(ParseError {
            message: "Empty term expression".to_string(),
            line: 1,
            column: 1,
        });
    }

    let mut left = build_metric_factor(pairs.remove(0))?;

    while !pairs.is_empty() {
        let op_pair = pairs.remove(0);
        let right_pair = pairs.remove(0);

        let op = match op_pair.as_str().trim() {
            "*" => MetricOp::Mul,
            "/" => MetricOp::Div,
            _ => {
                return Err(ParseError {
                    message: format!("Unknown mul/div operator: {}", op_pair.as_str()),
                    line: 1,
                    column: 1,
                });
            }
        };

        let right = build_metric_factor(right_pair)?;
        left = MetricExpr::Binary {
            left: Box::new(left),
            op,
            right: Box::new(right),
        };
    }

    Ok(left)
}

fn build_metric_factor(pair: pest::iterators::Pair<Rule>) -> ParseResult<MetricExpr> {
    let original_str = pair.as_str();
    let mut children: Vec<_> = pair
        .clone()
        .into_inner()
        .filter(|c| !matches!(c.as_rule(), Rule::WHITESPACE))
        .collect();

    if children.is_empty() {
        return Err(ParseError {
            message: "Empty factor expression".to_string(),
            line: 1,
            column: 1,
        });
    }

    let starts_with_minus = original_str.trim_start().starts_with('-');
    let has_nested_factor = children[0].as_rule() == Rule::metric_factor;

    if starts_with_minus && has_nested_factor {
        let expr = build_metric_factor(children[0].clone())?;
        return Ok(MetricExpr::UnaryMinus {
            expr: Box::new(expr),
        });
    }

    if has_nested_factor {
        return build_metric_factor(children.remove(0));
    }

    if children[0].as_rule() != Rule::metric_primary {
        return Err(ParseError {
            message: format!(
                "Expected metric_primary in factor, got {:?} (input: '{}')",
                children[0].as_rule(),
                pair.as_str()
            ),
            line: 1,
            column: 1,
        });
    }

    build_metric_primary(children.remove(0))
}

fn build_metric_primary(pair: pest::iterators::Pair<Rule>) -> ParseResult<MetricExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::metric_primary);
    let mut inner = pair.into_inner();
    let first = inner.next().ok_or_else(|| ParseError {
        message: "Empty metric primary".to_string(),
        line: 1,
        column: 1,
    })?;

    match first.as_rule() {
        Rule::funnel_call => build_funnel_call(first),
        Rule::aggregation_call => build_aggregation_call(first),
        Rule::metric_reference => build_metric_reference(first),
        Rule::number => build_number(first),
        Rule::metric_arithmetic => {
            let expr = build_metric_arithmetic(first)?;
            Ok(MetricExpr::Parenthesized {
                expr: Box::new(expr),
            })
        }
        _ => Err(ParseError {
            message: format!("Unexpected rule in metric_primary: {:?}", first.as_rule()),
            line: 1,
            column: 1,
        }),
    }
}

fn build_funnel_call(pair: pest::iterators::Pair<Rule>) -> ParseResult<MetricExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::funnel_call);
    let mut children: Vec<_> = pair
        .into_inner()
        .filter(|p| !matches!(p.as_rule(), Rule::WHITESPACE))
        .collect();

    if children.len() < 4 {
        return Err(ParseError {
            message: "Funnel call requires: start_event, end_event, duration, attribution_fields"
                .to_string(),
            line: 1,
            column: 1,
        });
    }

    let start_event = build_event_path(children.remove(0))?;
    let end_event = build_event_path(children.remove(0))?;
    let window = build_duration(children.remove(0))?;
    let attribution_fields = build_attribution_fields(children.remove(0))?;

    Ok(MetricExpr::FunnelCall {
        start_event,
        end_event,
        window,
        attribution_fields,
    })
}

fn build_aggregation_call(pair: pest::iterators::Pair<Rule>) -> ParseResult<MetricExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::aggregation_call);
    let mut children: Vec<_> = pair
        .into_inner()
        .filter(|p| !matches!(p.as_rule(), Rule::WHITESPACE))
        .collect();

    if children.is_empty() {
        return Err(ParseError {
            message: "Aggregation call requires at least name and event_path".to_string(),
            line: 1,
            column: 1,
        });
    }

    let name = children.remove(0).as_str().to_string();
    let event_path = build_event_path(children.remove(0))?;

    // Window is optional
    let window = if !children.is_empty() {
        Some(build_duration(children.remove(0))?)
    } else {
        None
    };

    Ok(MetricExpr::AggregationCall {
        name,
        event_path,
        window,
    })
}

fn parse_duration_string(s: &str) -> ParseResult<Duration> {
    let s = s.trim();

    if s.is_empty() {
        return Err(ParseError {
            message: "Empty duration string".to_string(),
            line: 1,
            column: 1,
        });
    }

    let split_pos = s
        .find(|c: char| !c.is_ascii_digit())
        .ok_or_else(|| ParseError {
            message: format!("Duration must end with time unit (s/m/h/d/w): {}", s),
            line: 1,
            column: 1,
        })?;

    if split_pos == 0 {
        return Err(ParseError {
            message: format!("Duration must start with a number: {}", s),
            line: 1,
            column: 1,
        });
    }

    let (value_str, unit_str) = s.split_at(split_pos);
    let value = value_str.parse::<u32>().map_err(|_| ParseError {
        message: format!("Invalid duration value: {}", value_str),
        line: 1,
        column: 1,
    })?;

    let unit = match unit_str {
        "s" => TimeUnit::Second,
        "m" => TimeUnit::Minute,
        "h" => TimeUnit::Hour,
        "d" => TimeUnit::Day,
        "w" => TimeUnit::Week,
        _ => {
            return Err(ParseError {
                message: format!("Unknown time unit: '{}' (expected s/m/h/d/w)", unit_str),
                line: 1,
                column: 1,
            });
        }
    };

    Ok(Duration { value, unit })
}

fn build_metric_reference(pair: pest::iterators::Pair<Rule>) -> ParseResult<MetricExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::metric_reference);
    let input = pair.as_str();

    let rest = if input.len() >= 2 && input[..2].eq_ignore_ascii_case("m.") {
        &input[2..]
    } else {
        return Err(ParseError {
            message: format!("Metric reference must start with 'm.' or 'M.': {}", input),
            line: 1,
            column: 1,
        });
    };

    if let Some(paren_pos) = rest.find('(') {
        let name = rest[..paren_pos].trim().to_string();
        let inner = &rest[paren_pos + 1..rest.len() - 1];
        let window = parse_duration_string(inner)?;
        Ok(MetricExpr::MetricRef {
            name,
            window: Some(window),
        })
    } else {
        Ok(MetricExpr::MetricRef {
            name: rest.trim().to_string(),
            window: None,
        })
    }
}

fn build_event_path(pair: pest::iterators::Pair<Rule>) -> ParseResult<EventPath> {
    debug_assert_eq!(pair.as_rule(), Rule::event_path);
    let input = pair.as_str();

    let rest = if input.len() >= 2 && input[..2].eq_ignore_ascii_case("e.") {
        &input[2..]
    } else {
        return Err(ParseError {
            message: format!("Event path must start with 'e.' or 'E.': {}", input),
            line: 1,
            column: 1,
        });
    };

    let parts: Vec<&str> = rest.split('.').collect();

    match parts.as_slice() {
        [event] => Ok(EventPath::Event {
            name: event.to_string(),
        }),
        [event, field] => Ok(EventPath::EventField {
            event: event.to_string(),
            field: field.to_string(),
        }),
        _ => Err(ParseError {
            message: format!("Invalid event_path format: {}", input),
            line: 1,
            column: 1,
        }),
    }
}

pub fn build_duration(pair: pest::iterators::Pair<Rule>) -> ParseResult<Duration> {
    debug_assert_eq!(pair.as_rule(), Rule::duration);
    let s = pair.as_str();

    if s.is_empty()
        || !s.ends_with(|c: char| c == 's' || c == 'm' || c == 'h' || c == 'd' || c == 'w')
    {
        return Err(ParseError {
            message: format!("Invalid duration format: {}", s),
            line: 1,
            column: 1,
        });
    }

    let (value_str, unit_str) = s.split_at(s.len() - 1);
    let value = value_str.parse::<u32>().map_err(|_| ParseError {
        message: format!("Invalid duration value: {}", value_str),
        line: 1,
        column: 1,
    })?;

    let unit = match unit_str {
        "s" => TimeUnit::Second,
        "m" => TimeUnit::Minute,
        "h" => TimeUnit::Hour,
        "d" => TimeUnit::Day,
        "w" => TimeUnit::Week,
        _ => {
            return Err(ParseError {
                message: format!("Unknown time unit: {}", unit_str),
                line: 1,
                column: 1,
            });
        }
    };

    Ok(Duration { value, unit })
}

fn build_attribution_fields(pair: pest::iterators::Pair<Rule>) -> ParseResult<Vec<String>> {
    debug_assert_eq!(pair.as_rule(), Rule::attribution_fields);
    let mut fields = Vec::new();

    for list_item in pair.into_inner() {
        if matches!(list_item.as_rule(), Rule::attribution_field_list) {
            for ident in list_item.into_inner() {
                if matches!(ident.as_rule(), Rule::identifier) {
                    fields.push(ident.as_str().to_string());
                }
            }
        }
    }

    Ok(fields)
}

fn build_number(pair: pest::iterators::Pair<Rule>) -> ParseResult<MetricExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::number);
    let value = pair.as_str().parse::<f64>().map_err(|_| ParseError {
        message: format!("Invalid number: {}", pair.as_str()),
        line: 1,
        column: 1,
    })?;
    Ok(MetricExpr::Number { value })
}

// ==================== TESTS ====================

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_precedence() {
        let result = parse_metric_expr("1 + 2 * 3").unwrap();
        if let MetricExpr::Binary {
            left,
            op: MetricOp::Add,
            right,
        } = result
        {
            assert_eq!(*left, MetricExpr::Number { value: 1.0 });
            assert!(matches!(
                *right,
                MetricExpr::Binary {
                    op: MetricOp::Mul,
                    ..
                }
            ));
        } else {
            panic!("Expected Binary with Add");
        }
    }

    #[test]
    fn test_invalid_event_path() {
        let result = parse_metric_expr("count(x.error)");
        assert!(result.is_err());
    }

    #[test]
    fn test_empty_input() {
        let result = parse_metric_expr("");
        assert!(result.is_err());
    }

    // ==================== NUMBERS ====================

    #[test]
    fn test_number_integer() {
        let result = parse_metric_expr("42").unwrap();
        assert_eq!(result, MetricExpr::Number { value: 42.0 });
    }

    #[test]
    fn test_number_float() {
        let result = parse_metric_expr("5.14").unwrap();
        assert_eq!(result, MetricExpr::Number { value: 5.14 });
    }

    #[test]
    fn test_number_negative_literal() {
        let result = parse_metric_expr("-10.5").unwrap();
        assert!(
            matches!(result, MetricExpr::UnaryMinus { ref expr } if matches!(&**expr, MetricExpr::Number { value: 10.5 }))
        );
    }

    #[test]
    fn test_number_scientific_notation() {
        let result = parse_metric_expr("1e5");
        assert!(result.is_err());
    }

    // ==================== AGGREGATIONS ====================

    #[test]
    fn test_count_no_window() {
        let result = parse_metric_expr("count(e.error)").unwrap();
        assert_eq!(
            result,
            MetricExpr::AggregationCall {
                name: "count".to_string(),
                event_path: EventPath::Event {
                    name: "error".to_string()
                },
                window: None,
            }
        );
    }

    #[test]
    fn test_count_with_window() {
        let result = parse_metric_expr("count(e.error, 10s)").unwrap();
        assert_eq!(
            result,
            MetricExpr::AggregationCall {
                name: "count".to_string(),
                event_path: EventPath::Event {
                    name: "error".to_string()
                },
                window: Some(Duration {
                    value: 10,
                    unit: TimeUnit::Second
                }),
            }
        );
    }

    #[test]
    fn test_aggregation_with_event_field() {
        let result = parse_metric_expr("sum(e.purchase.amount, 1d)").unwrap();
        assert_eq!(
            result,
            MetricExpr::AggregationCall {
                name: "sum".to_string(),
                event_path: EventPath::EventField {
                    event: "purchase".to_string(),
                    field: "amount".to_string()
                },
                window: Some(Duration {
                    value: 1,
                    unit: TimeUnit::Day
                }),
            }
        );
    }

    #[test]
    fn test_all_aggregation_names() {
        let aggs = [
            "count",
            "user_count",
            "sum",
            "mean",
            "median",
            "min",
            "max",
            "p50",
            "p75",
            "p90",
            "p95",
            "p99",
        ];

        for agg in aggs {
            let input = format!("{}(e.event)", agg);
            let result = parse_metric_expr(&input).unwrap();
            assert!(
                matches!(&result, MetricExpr::AggregationCall { name, .. } if name == agg),
                "Failed for aggregation: {}",
                agg
            );
        }
    }

    #[test]
    fn test_all_time_units() {
        let units = [
            ("1s", TimeUnit::Second),
            ("30m", TimeUnit::Minute),
            ("2h", TimeUnit::Hour),
            ("7d", TimeUnit::Day),
            ("1w", TimeUnit::Week),
        ];

        for (input_unit, expected_unit) in units {
            let input = format!("count(e.test, {})", input_unit);
            let result = parse_metric_expr(&input).unwrap();
            if let MetricExpr::AggregationCall {
                window: Some(window),
                ..
            } = result
            {
                assert_eq!(
                    window.unit, expected_unit,
                    "Failed for unit: {}",
                    input_unit
                );
            } else {
                panic!("Expected window for input: {}", input);
            }
        }
    }

    #[test]
    fn test_aggregation_large_duration_value() {
        let result = parse_metric_expr("count(e.event, 999w)").unwrap();
        if let MetricExpr::AggregationCall {
            window: Some(window),
            ..
        } = result
        {
            assert_eq!(window.value, 999);
            assert_eq!(window.unit, TimeUnit::Week);
        }
    }

    // ==================== METRIC REFERENCES ====================

    #[test]
    fn test_metric_ref_simple() {
        let result = parse_metric_expr("m.error_rate").unwrap();
        assert_eq!(
            result,
            MetricExpr::MetricRef {
                name: "error_rate".to_string(),
                window: None,
            }
        );
    }

    #[test]
    fn test_metric_ref_with_window() {
        let result = parse_metric_expr("m.conversion(1h)").unwrap();
        assert_eq!(
            result,
            MetricExpr::MetricRef {
                name: "conversion".to_string(),
                window: Some(Duration {
                    value: 1,
                    unit: TimeUnit::Hour
                }),
            }
        );
    }

    #[test]
    fn test_metric_ref_uppercase_prefix() {
        let result = parse_metric_expr("M.RATE").unwrap();
        assert_eq!(
            result,
            MetricExpr::MetricRef {
                name: "RATE".to_string(),
                window: None,
            }
        );
    }

    #[test]
    fn test_metric_ref_with_complex_name() {
        let result = parse_metric_expr("m.user_conversion_rate_v2(30m)").unwrap();
        assert_eq!(
            result,
            MetricExpr::MetricRef {
                name: "user_conversion_rate_v2".to_string(),
                window: Some(Duration {
                    value: 30,
                    unit: TimeUnit::Minute
                }),
            }
        );
    }

    #[test]
    fn test_metric_ref_window_with_different_units() {
        let inputs = [
            ("m.x(5s)", TimeUnit::Second, 5),
            ("m.x(15m)", TimeUnit::Minute, 15),
            ("m.x(3h)", TimeUnit::Hour, 3),
            ("m.x(10d)", TimeUnit::Day, 10),
            ("m.x(2w)", TimeUnit::Week, 2),
        ];

        for (input, expected_unit, expected_value) in inputs {
            let result = parse_metric_expr(input).unwrap();
            if let MetricExpr::MetricRef {
                window: Some(window),
                ..
            } = result
            {
                assert_eq!(window.unit, expected_unit);
                assert_eq!(window.value, expected_value);
            } else {
                panic!("Expected window for: {}", input);
            }
        }
    }

    // ==================== ARITHMETIC OPERATIONS ====================

    #[test]
    fn test_addition() {
        let result = parse_metric_expr("count(e.a) + count(e.b)").unwrap();
        assert!(matches!(
            result,
            MetricExpr::Binary {
                op: MetricOp::Add,
                ..
            }
        ));
    }

    #[test]
    fn test_subtraction() {
        let result = parse_metric_expr("count(e.a) - count(e.b)").unwrap();
        assert!(matches!(
            result,
            MetricExpr::Binary {
                op: MetricOp::Sub,
                ..
            }
        ));
    }

    #[test]
    fn test_multiplication() {
        let result = parse_metric_expr("count(e.a) * 2").unwrap();
        assert!(matches!(
            result,
            MetricExpr::Binary {
                op: MetricOp::Mul,
                ..
            }
        ));
    }

    #[test]
    fn test_division() {
        let result = parse_metric_expr("count(e.error) / count(e.request)").unwrap();
        assert!(matches!(
            result,
            MetricExpr::Binary {
                op: MetricOp::Div,
                ..
            }
        ));
    }

    #[test]
    fn test_precedence_mul_before_add() {
        // 1 + 2 * 3 should parse as 1 + (2 * 3)
        let result = parse_metric_expr("1 + 2 * 3").unwrap();
        if let MetricExpr::Binary {
            left,
            op: MetricOp::Add,
            right,
        } = result
        {
            assert_eq!(*left, MetricExpr::Number { value: 1.0 });
            // right should be a Binary with Mul
            if let MetricExpr::Binary {
                op: MetricOp::Mul, ..
            } = *right
            {
                // correct
            } else {
                panic!("Expected right side to be multiplication");
            }
        } else {
            panic!("Expected top-level Binary with Add");
        }
    }

    #[test]
    fn test_precedence_div_before_sub() {
        // 10 - 6 / 2 should parse as 10 - (6 / 2)
        let result = parse_metric_expr("10 - 6 / 2").unwrap();
        if let MetricExpr::Binary {
            op: MetricOp::Sub,
            right,
            ..
        } = result
        {
            if let MetricExpr::Binary {
                op: MetricOp::Div, ..
            } = *right
            {
                // correct
            } else {
                panic!("Expected right side to be division");
            }
        } else {
            panic!("Expected top-level Binary with Sub");
        }
    }

    #[test]
    fn test_left_associativity_same_precedence() {
        // 1 - 2 - 3 should parse as (1 - 2) - 3
        let result = parse_metric_expr("1 - 2 - 3").unwrap();
        if let MetricExpr::Binary {
            left,
            op: MetricOp::Sub,
            right,
        } = result
        {
            // left should be (1 - 2), right should be 3
            assert!(matches!(
                &*left,
                MetricExpr::Binary {
                    op: MetricOp::Sub,
                    ..
                }
            ));
            assert_eq!(*right, MetricExpr::Number { value: 3.0 });
        } else {
            panic!("Expected Binary with Sub");
        }
    }

    #[test]
    fn test_parentheses_override_precedence() {
        // (1 + 2) * 3
        let result = parse_metric_expr("(1 + 2) * 3").unwrap();
        if let MetricExpr::Binary {
            op: MetricOp::Mul,
            left,
            ..
        } = result
        {
            // left should be Parenthesized containing Add
            if let MetricExpr::Parenthesized { expr } = &*left {
                if let MetricExpr::Binary {
                    op: MetricOp::Add, ..
                } = &**expr
                {
                    // correct
                } else {
                    panic!("Expected Add inside parentheses");
                }
            } else {
                panic!("Expected Parenthesized on left");
            }
        } else {
            panic!("Expected top-level Binary with Mul");
        }
    }

    #[test]
    fn test_nested_parentheses() {
        let result = parse_metric_expr("((1 + 2) * 3) / 4").unwrap();
        // Top level: Div
        if let MetricExpr::Binary {
            op: MetricOp::Div,
            left,
            right,
        } = result
        {
            assert_eq!(*right, MetricExpr::Number { value: 4.0 });
            // left should be Parenthesized
            if let MetricExpr::Parenthesized { expr } = &*left {
                // Inside: Mul
                if let MetricExpr::Binary {
                    op: MetricOp::Mul,
                    left: inner_left,
                    ..
                } = &**expr
                {
                    // inner_left should be Parenthesized with Add
                    if let MetricExpr::Parenthesized { expr: inner_expr } = &**inner_left {
                        if let MetricExpr::Binary {
                            op: MetricOp::Add, ..
                        } = &**inner_expr
                        {
                            // correct
                        } else {
                            panic!("Expected Add in innermost");
                        }
                    }
                }
            }
        } else {
            panic!("Expected top-level Div");
        }
    }

    #[test]
    fn test_unary_minus_simple() {
        let result = parse_metric_expr("-5").unwrap();
        assert!(
            matches!(result, MetricExpr::UnaryMinus { expr } if matches!(&*expr, MetricExpr::Number { value: 5.0 }))
        );
    }

    #[test]
    fn test_unary_minus_with_aggregation() {
        let result = parse_metric_expr("-count(e.error)").unwrap();
        assert!(
            matches!(result, MetricExpr::UnaryMinus { expr } if matches!(&*expr, MetricExpr::AggregationCall { name, .. } if name == "count"))
        );
    }

    #[test]
    fn test_unary_minus_in_expression() {
        let result = parse_metric_expr("10 + -5").unwrap();
        if let MetricExpr::Binary {
            op: MetricOp::Add,
            right,
            ..
        } = result
        {
            assert!(
                matches!(&*right, MetricExpr::UnaryMinus { expr } if matches!(&**expr, MetricExpr::Number { value: 5.0 }))
            );
        } else {
            panic!("Expected Binary with Add");
        }
    }

    #[test]
    fn test_double_unary_minus() {
        let result = parse_metric_expr("--5").unwrap();
        if let MetricExpr::UnaryMinus { expr: outer } = result {
            if let MetricExpr::UnaryMinus { expr: inner } = &*outer {
                assert_eq!(**inner, MetricExpr::Number { value: 5.0 });
            } else {
                panic!("Expected inner UnaryMinus");
            }
        } else {
            panic!("Expected outer UnaryMinus");
        }
    }

    // ==================== FUNNELS ====================

    #[test]
    fn test_funnel_basic() {
        let result = parse_metric_expr("funnel(e.view, e.purchase, 1h, [])").unwrap();
        assert!(matches!(result, MetricExpr::FunnelCall {
            start_event: EventPath::Event { name },
            end_event: EventPath::Event { name: end_name },
            window: Duration { value: 1, unit: TimeUnit::Hour },
            attribution_fields,
            ..
        } if name == "view" && end_name == "purchase" && attribution_fields.is_empty()));
    }

    #[test]
    fn test_funnel_with_attribution_fields() {
        let result =
            parse_metric_expr("funnel(e.view, e.purchase, 1d, [user_id, session_id])").unwrap();
        if let MetricExpr::FunnelCall {
            attribution_fields, ..
        } = result
        {
            assert_eq!(attribution_fields, vec!["user_id", "session_id"]);
        } else {
            panic!("Expected FunnelCall");
        }
    }

    #[test]
    fn test_funnel_with_single_attribution_field() {
        let result = parse_metric_expr("funnel(e.a, e.b, 30m, [user_id])").unwrap();
        if let MetricExpr::FunnelCall {
            attribution_fields, ..
        } = result
        {
            assert_eq!(attribution_fields, vec!["user_id"]);
        }
    }

    #[test]
    fn test_funnel_with_event_fields() {
        let result =
            parse_metric_expr("funnel(e.page.view, e.checkout.complete, 30m, [user_id])").unwrap();
        if let MetricExpr::FunnelCall {
            start_event,
            end_event,
            ..
        } = result
        {
            assert_eq!(
                start_event,
                EventPath::EventField {
                    event: "page".to_string(),
                    field: "view".to_string(),
                }
            );
            assert_eq!(
                end_event,
                EventPath::EventField {
                    event: "checkout".to_string(),
                    field: "complete".to_string(),
                }
            );
        }
    }

    #[test]
    fn test_funnel_all_time_units() {
        let units = [
            ("1s", TimeUnit::Second),
            ("15m", TimeUnit::Minute),
            ("2h", TimeUnit::Hour),
            ("7d", TimeUnit::Day),
            ("1w", TimeUnit::Week),
        ];

        for (input_unit, expected_unit) in units {
            let input = format!("funnel(e.a, e.b, {}, [])", input_unit);
            let result = parse_metric_expr(&input).unwrap();
            if let MetricExpr::FunnelCall { window, .. } = result {
                assert_eq!(window.unit, expected_unit);
            } else {
                panic!("Expected FunnelCall for: {}", input);
            }
        }
    }

    // ==================== COMPLEX EXPRESSIONS ====================

    #[test]
    fn test_complex_metric_ratio() {
        let input = "count(e.error, 1h) / count(e.request, 1h)";
        let result = parse_metric_expr(input).unwrap();

        if let MetricExpr::Binary {
            op: MetricOp::Div,
            left,
            right,
            ..
        } = result
        {
            if let MetricExpr::AggregationCall {
                name: left_name, ..
            } = &*left
            {
                if let MetricExpr::AggregationCall {
                    name: right_name, ..
                } = &*right
                {
                    assert_eq!(left_name, "count");
                    assert_eq!(right_name, "count");
                    return;
                }
            }
        }
        panic!("Expected division of two count aggregations");
    }

    #[test]
    fn test_metric_with_reference_and_arithmetic() {
        let result = parse_metric_expr("m.error_rate + count(e.new_error)").unwrap();
        if let MetricExpr::Binary {
            op: MetricOp::Add,
            left,
            ..
        } = result
        {
            if let MetricExpr::MetricRef { name, .. } = &*left {
                assert_eq!(name, "error_rate");
            } else {
                panic!("Expected MetricRef on left");
            }
        } else {
            panic!("Expected Binary with Add");
        }
    }

    #[test]
    fn test_mixed_refs_and_aggregations() {
        let input = "m.base_rate * (count(e.error) / count(e.request))";
        let result = parse_metric_expr(input).unwrap();
        // Top level: Mul
        if let MetricExpr::Binary {
            op: MetricOp::Mul,
            left,
            right,
        } = result
        {
            // left: MetricRef
            assert!(matches!(&*left, MetricExpr::MetricRef { name, .. } if name == "base_rate"));
            // right: Parenthesized with Div
            if let MetricExpr::Parenthesized { expr } = &*right {
                if let MetricExpr::Binary {
                    op: MetricOp::Div, ..
                } = &**expr
                {
                    // correct
                } else {
                    panic!("Expected Div inside parentheses");
                }
            }
        }
    }

    #[test]
    fn test_deeply_nested_expression() {
        let input = "((count(e.a) + count(e.b)) * 2 - count(e.c)) / m.ratio(1h)";
        let result = parse_metric_expr(input).unwrap();
        // Should parse without error - structure check
        assert!(matches!(
            result,
            MetricExpr::Binary {
                op: MetricOp::Div,
                ..
            }
        ));
    }

    // ==================== WHITESPACE HANDLING ====================

    #[test]
    fn test_whitespace_tolerance_basic() {
        let inputs = [
            "count(e.error)/count(e.request)",
            "count(e.error) / count(e.request)",
            "count(e.error)  /  count(e.request)  ",
            "count( e.error ) / count( e.request )",
            "count\t(\te.error\t)\t/\tcount(\te.request\t)",
            "count(e.error)/count(e.request)",
        ];

        let expected = MetricExpr::Binary {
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
                window: None,
            }),
        };

        for input in inputs {
            let result = parse_metric_expr(input).unwrap();
            assert_eq!(result, expected, "Failed for input: '{}'", input);
        }
    }

    #[test]
    fn test_whitespace_in_funnel() {
        let result =
            parse_metric_expr("funnel( e.view , e.purchase , 1h , [ user_id , session_id ] )")
                .unwrap();
        assert!(matches!(result, MetricExpr::FunnelCall {
            attribution_fields,
            ..
        } if attribution_fields == vec!["user_id", "session_id"]));
    }

    #[test]
    fn test_whitespace_in_metric_ref_window() {
        let result = parse_metric_expr("m.rate( 10 s )");
        assert!(result.is_err());
    }

    // ==================== EVENT PATH VARIATIONS ====================

    #[test]
    fn test_event_path_simple() {
        let result = parse_metric_expr("count(e.error)").unwrap();
        if let MetricExpr::AggregationCall { event_path, .. } = result {
            assert_eq!(
                event_path,
                EventPath::Event {
                    name: "error".to_string()
                }
            );
        }
    }

    #[test]
    fn test_event_path_with_field() {
        let result = parse_metric_expr("sum(e.purchase.amount)").unwrap();
        if let MetricExpr::AggregationCall { event_path, .. } = result {
            assert_eq!(
                event_path,
                EventPath::EventField {
                    event: "purchase".to_string(),
                    field: "amount".to_string(),
                }
            );
        }
    }

    #[test]
    fn test_event_path_uppercase_prefix() {
        let result = parse_metric_expr("count(E.error)").unwrap();
        assert!(matches!(result, MetricExpr::AggregationCall {
            event_path: EventPath::Event { name },
            ..
        } if name == "error"));
    }

    #[test]
    fn test_event_field_uppercase_prefix() {
        let result = parse_metric_expr("sum(E.Purchase.Amount)").unwrap();
        if let MetricExpr::AggregationCall { event_path, .. } = result {
            assert_eq!(
                event_path,
                EventPath::EventField {
                    event: "Purchase".to_string(),
                    field: "Amount".to_string(),
                }
            );
        }
    }

    // ==================== ERROR CASES ====================

    #[test]
    fn test_invalid_event_path_prefix() {
        let result = parse_metric_expr("count(x.error)");
        assert!(result.is_err());
    }

    #[test]
    fn test_invalid_duration_unit() {
        let result = parse_metric_expr("count(e.error, 10x)");
        assert!(result.is_err());
    }

    #[test]
    fn test_invalid_duration_no_unit() {
        let result = parse_metric_expr("count(e.error, 10)");
        assert!(result.is_err());
    }

    #[test]
    fn test_invalid_duration_no_value() {
        let result = parse_metric_expr("count(e.error, s)");
        assert!(result.is_err());
    }

    #[test]
    fn test_missing_closing_paren_aggregation() {
        let result = parse_metric_expr("count(e.error");
        assert!(result.is_err());
    }

    #[test]
    fn test_missing_closing_paren_funnel() {
        let result = parse_metric_expr("funnel(e.a, e.b, 1h, []");
        assert!(result.is_err());
    }

    #[test]
    fn test_whitespace_only_input() {
        let result = parse_metric_expr("   \n\t  ");
        assert!(result.is_err());
    }

    #[test]
    fn test_invalid_operator() {
        let result = parse_metric_expr("count(e.a) % count(e.b)");
        assert!(result.is_err());
    }

    #[test]
    fn test_trailing_operator() {
        let result = parse_metric_expr("count(e.a) +");
        assert!(result.is_err());
    }

    #[test]
    fn test_leading_operator_without_operand() {
        let result = parse_metric_expr("+ count(e.a)");
        assert!(result.is_err());
    }

    #[test]
    fn test_invalid_metric_ref_prefix() {
        let result = parse_metric_expr("x.error_rate");
        assert!(result.is_err());
    }

    #[test]
    fn test_metric_ref_invalid_window() {
        let result = parse_metric_expr("m.rate(abc)");
        assert!(result.is_err());
    }

    #[test]
    fn test_funnel_missing_attribution_brackets() {
        let result = parse_metric_expr("funnel(e.a, e.b, 1h)");
        assert!(result.is_err());
    }

    #[test]
    fn test_aggregation_missing_event_path() {
        let result = parse_metric_expr("count()");
        assert!(result.is_err());
    }

    // ==================== EDGE CASES ====================

    #[test]
    fn test_very_long_identifier() {
        let long_name = "a".repeat(100);
        let input = format!("m.{}", long_name);
        let result = parse_metric_expr(&input).unwrap();
        if let MetricExpr::MetricRef { name, .. } = result {
            assert_eq!(name.len(), 100);
        }
    }

    #[test]
    fn test_zero_duration_value() {
        let result = parse_metric_expr("count(e.test, 0s)").unwrap();
        if let MetricExpr::AggregationCall {
            window: Some(window),
            ..
        } = result
        {
            assert_eq!(window.value, 0);
        }
    }

    #[test]
    fn test_large_number_in_expression() {
        let result = parse_metric_expr("999999999.999").unwrap();
        assert!(
            matches!(result, MetricExpr::Number { value } if (value - 999999999.999).abs() < f64::EPSILON)
        );
    }

    #[test]
    fn test_zero_as_number() {
        let result = parse_metric_expr("0").unwrap();
        assert_eq!(result, MetricExpr::Number { value: 0.0 });
    }

    #[test]
    fn test_negative_zero() {
        let result = parse_metric_expr("-0").unwrap();
        assert!(
            matches!(result, MetricExpr::UnaryMinus { expr } if matches!(&*expr, MetricExpr::Number { value: 0.0 }))
        );
    }

    #[test]
    fn test_attr_fields_empty_vs_not_provided() {
        // Empty brackets
        let result1 = parse_metric_expr("funnel(e.a, e.b, 1h, [])").unwrap();
        if let MetricExpr::FunnelCall {
            attribution_fields, ..
        } = result1
        {
            assert!(attribution_fields.is_empty());
        }
    }

    #[test]
    fn test_metric_ref_without_window_vs_with_window() {
        let without = parse_metric_expr("m.rate").unwrap();
        let with = parse_metric_expr("m.rate(1h)").unwrap();

        if let MetricExpr::MetricRef {
            name: n1,
            window: w1,
        } = without
        {
            assert_eq!(n1, "rate");
            assert!(w1.is_none());
        }
        if let MetricExpr::MetricRef {
            name: n2,
            window: w2,
        } = with
        {
            assert_eq!(n2, "rate");
            assert!(w2.is_some());
        }
    }

    // ==================== REGRESSION TESTS ====================

    #[test]
    fn test_regression_complex_realistic_metric() {
        // Realistic error rate metric
        let input = "(count(e.error, 1h) + count(e.critical, 1h)) / count(e.request, 1h) * 100";
        let result = parse_metric_expr(input).unwrap();
        // Should be: ((A + B) / C) * 100
        assert!(matches!(
            result,
            MetricExpr::Binary {
                op: MetricOp::Mul,
                ..
            }
        ));
    }

    #[test]
    fn test_regression_funnel_in_arithmetic() {
        let input = "funnel(e.view, e.buy, 1d, [uid]) / count(e.view, 1d)";
        let result = parse_metric_expr(input).unwrap();
        assert!(matches!(
            result,
            MetricExpr::Binary {
                op: MetricOp::Div,
                ..
            }
        ));
    }

    #[test]
    fn test_regression_metric_ref_in_complex_expr() {
        let input = "m.baseline * (1 + m.improvement(7d) / 100)";
        let result = parse_metric_expr(input).unwrap();
        assert!(matches!(
            result,
            MetricExpr::Binary {
                op: MetricOp::Mul,
                ..
            }
        ));
    }
}

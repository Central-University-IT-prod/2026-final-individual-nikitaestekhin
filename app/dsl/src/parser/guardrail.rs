use pest::Parser;

use super::DslParser;
use super::Rule;
use super::ast::*;
use super::error::{ParseError, ParseResult};
use super::metric::build_metric_arithmetic;

pub fn parse_guardrail_expr(input: &str) -> ParseResult<GuardrailExpr> {
    let pair = DslParser::parse(Rule::guardrail_expr, input)
        .map_err(|e| ParseError::from_pest_error(&e, input))?
        .next()
        .ok_or_else(|| ParseError {
            message: "Empty input".to_string(),
            line: 1,
            column: 1,
        })?;

    build_guardrail_expr(pair)
}

fn build_guardrail_expr(pair: pest::iterators::Pair<Rule>) -> ParseResult<GuardrailExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::guardrail_expr);
    let inner = pair.into_inner().next().unwrap();
    build_guardrail_logic(inner)
}

fn build_guardrail_logic(pair: pest::iterators::Pair<Rule>) -> ParseResult<GuardrailExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::guardrail_logic);
    let mut pairs: Vec<_> = pair.into_inner().collect();

    if pairs.is_empty() {
        return Err(ParseError {
            message: "Empty guardrail logic expression".to_string(),
            line: 1,
            column: 1,
        });
    }

    let mut left = build_guardrail_term(pairs.remove(0))?;

    while !pairs.is_empty() {
        // Skip OR token
        pairs.remove(0);
        let right = build_guardrail_term(pairs.remove(0))?;
        left = GuardrailExpr::Binary {
            left: Box::new(left),
            op: GuardrailOp::Or,
            right: Box::new(right),
        };
    }

    Ok(left)
}

fn build_guardrail_term(pair: pest::iterators::Pair<Rule>) -> ParseResult<GuardrailExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::guardrail_term);
    let mut pairs: Vec<_> = pair.into_inner().collect();

    if pairs.is_empty() {
        return Err(ParseError {
            message: "Empty guardrail term expression".to_string(),
            line: 1,
            column: 1,
        });
    }

    let mut left = build_guardrail_factor(pairs.remove(0))?;

    while !pairs.is_empty() {
        // Skip AND token
        pairs.remove(0);
        let right = build_guardrail_factor(pairs.remove(0))?;
        left = GuardrailExpr::Binary {
            left: Box::new(left),
            op: GuardrailOp::And,
            right: Box::new(right),
        };
    }

    Ok(left)
}

fn build_guardrail_factor(pair: pest::iterators::Pair<Rule>) -> ParseResult<GuardrailExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::guardrail_factor);
    let mut children: Vec<_> = pair
        .clone()
        .into_inner()
        .filter(|c| !matches!(c.as_rule(), Rule::WHITESPACE))
        .collect();

    if children.is_empty() {
        return Err(ParseError {
            message: "Empty guardrail factor".to_string(),
            line: 1,
            column: 1,
        });
    }

    let first_token = children[0].as_str().trim().to_lowercase();
    if first_token == "not" {
        if children.len() < 2 {
            return Err(ParseError {
                message: "NOT operator requires an operand".to_string(),
                line: 1,
                column: 1,
            });
        }
        let expr = build_guardrail_factor(children[1].clone())?;
        return Ok(GuardrailExpr::Not {
            expr: Box::new(expr),
        });
    }

    if children[0].as_rule() != Rule::guardrail_primary {
        return Err(ParseError {
            message: format!(
                "Expected guardrail_primary in factor, got {:?} (input: '{}')",
                children[0].as_rule(),
                pair.as_str()
            ),
            line: 1,
            column: 1,
        });
    }

    build_guardrail_primary(children.remove(0))
}

fn build_guardrail_primary(pair: pest::iterators::Pair<Rule>) -> ParseResult<GuardrailExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::guardrail_primary);
    let mut inner = pair.clone().into_inner();
    let first = inner.next().ok_or_else(|| ParseError {
        message: "Empty guardrail primary".to_string(),
        line: 1,
        column: 1,
    })?;

    match first.as_rule() {
        Rule::metric_comparison => build_metric_comparison(first),
        Rule::guardrail_logic => {
            // Parenthesized expression
            let expr = build_guardrail_logic(first)?;
            Ok(GuardrailExpr::Parenthesized {
                expr: Box::new(expr),
            })
        }
        _ => Err(ParseError {
            message: format!(
                "Unexpected rule in guardrail_primary: {:?} (input: '{}')",
                first.as_rule(),
                pair.as_str()
            ),
            line: 1,
            column: 1,
        }),
    }
}

fn build_metric_comparison(pair: pest::iterators::Pair<Rule>) -> ParseResult<GuardrailExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::metric_comparison);
    let mut children: Vec<_> = pair
        .into_inner()
        .filter(|c| !matches!(c.as_rule(), Rule::WHITESPACE))
        .collect();

    if children.len() < 3 {
        return Err(ParseError {
            message: "Metric comparison requires: left metric, operator, right metric".to_string(),
            line: 1,
            column: 1,
        });
    }

    let left = build_metric_arithmetic(children.remove(0))?;
    let op = build_comparison_op(children.remove(0))?;
    let right = build_metric_arithmetic(children.remove(0))?;

    Ok(GuardrailExpr::MetricComparison {
        left: Box::new(left),
        op,
        right: Box::new(right),
    })
}

fn build_comparison_op(pair: pest::iterators::Pair<Rule>) -> ParseResult<ComparisonOp> {
    match pair.as_str().trim() {
        "==" | "=" => Ok(ComparisonOp::Eq),
        "!=" => Ok(ComparisonOp::NotEq),
        "<" => Ok(ComparisonOp::Lt),
        "<=" => Ok(ComparisonOp::Le),
        ">" => Ok(ComparisonOp::Gt),
        ">=" => Ok(ComparisonOp::Ge),
        other => Err(ParseError {
            message: format!("Unknown comparison operator: '{}'", other),
            line: 1,
            column: 1,
        }),
    }
}

// ==================== TESTS ====================

#[cfg(test)]
mod tests {
    use super::*;

    // ===== Helper assertions =====
    fn assert_metric_comparison(
        expr: &GuardrailExpr,
        expected_op: ComparisonOp,
    ) -> (&MetricExpr, &MetricExpr) {
        match expr {
            GuardrailExpr::MetricComparison { left, op, right } => {
                assert_eq!(*op, expected_op, "Comparison operator mismatch");
                (left, right)
            }
            _ => panic!("Expected MetricComparison expression"),
        }
    }

    // ===== Basic metric comparisons =====
    #[test]
    fn test_simple_comparison_gt() {
        let result = parse_guardrail_expr("count(e.error) > 10").unwrap();
        let (left, right) = assert_metric_comparison(&result, ComparisonOp::Gt);
        assert!(matches!(left, MetricExpr::AggregationCall { name, .. } if name == "count"));
        assert!(
            matches!(right, MetricExpr::Number { value, .. } if (value - 10.0).abs() < f64::EPSILON)
        );
    }

    #[test]
    fn test_comparison_with_metric_ref() {
        let result = parse_guardrail_expr("m.error_rate(10s) > 0.1").unwrap();
        let (left, right) = assert_metric_comparison(&result, ComparisonOp::Gt);
        assert!(
            matches!(left, MetricExpr::MetricRef { name, window: Some(_), .. } 
            if name == "error_rate")
        );
        assert!(matches!(right, MetricExpr::Number { value, .. } 
            if (value - 0.1).abs() < f64::EPSILON));
    }

    #[test]
    fn test_all_comparison_operators() {
        let operators = [
            ("==", ComparisonOp::Eq),
            ("=", ComparisonOp::Eq),
            ("!=", ComparisonOp::NotEq),
            ("<", ComparisonOp::Lt),
            ("<=", ComparisonOp::Le),
            (">", ComparisonOp::Gt),
            (">=", ComparisonOp::Ge),
        ];

        for (op_str, expected_op) in operators {
            let input = format!("count(e.a) {} 10", op_str);
            let result = parse_guardrail_expr(&input).unwrap();
            assert!(
                matches!(result, GuardrailExpr::MetricComparison {
                op, ..
            } if op == expected_op),
                "Failed for operator: {}",
                op_str
            );
        }
    }

    #[test]
    fn test_comparison_with_arithmetic_on_both_sides() {
        let result =
            parse_guardrail_expr("(count(e.a) + count(e.b)) / count(e.total) > 0.5").unwrap();
        let (left, right) = assert_metric_comparison(&result, ComparisonOp::Gt);
        // Left should be a division expression
        assert!(matches!(
            left,
            MetricExpr::Binary {
                op: MetricOp::Div,
                ..
            }
        ));
        assert!(matches!(right, MetricExpr::Number { value, .. } 
            if (value - 0.5).abs() < f64::EPSILON));
    }

    // ===== Logical operators =====
    #[test]
    fn test_and_operator() {
        let result = parse_guardrail_expr("count(e.a) > 1 AND count(e.b) < 100").unwrap();
        assert!(matches!(
            result,
            GuardrailExpr::Binary {
                op: GuardrailOp::And,
                ..
            }
        ));
    }

    #[test]
    fn test_or_operator() {
        let result = parse_guardrail_expr("count(e.a) > 1 OR count(e.b) < 100").unwrap();
        assert!(matches!(
            result,
            GuardrailExpr::Binary {
                op: GuardrailOp::Or,
                ..
            }
        ));
    }

    #[test]
    fn test_precedence_and_before_or() {
        // A OR B AND C should parse as A OR (B AND C)
        let result =
            parse_guardrail_expr("count(e.a) > 1 OR count(e.b) < 100 AND count(e.c) > 50").unwrap();
        if let GuardrailExpr::Binary {
            op: GuardrailOp::Or,
            right,
            ..
        } = result
        {
            assert!(
                matches!(
                    *right,
                    GuardrailExpr::Binary {
                        op: GuardrailOp::And,
                        ..
                    }
                ),
                "Expected AND on right side"
            );
        } else {
            panic!("Expected OR at top level");
        }
    }

    #[test]
    fn test_not_operator_simple() {
        let result = parse_guardrail_expr("NOT count(e.error) > 10").unwrap();
        assert!(matches!(result, GuardrailExpr::Not { .. }));
    }

    #[test]
    fn test_not_with_parentheses() {
        let result = parse_guardrail_expr("NOT (count(e.a) > 1 OR count(e.b) < 100)").unwrap();
        assert!(matches!(result, GuardrailExpr::Not {
            ref expr,
        } if matches!(**expr, GuardrailExpr::Parenthesized { .. })));
    }

    #[test]
    fn test_double_not() {
        let result = parse_guardrail_expr("NOT NOT count(e.x) > 5").unwrap();
        assert!(matches!(result, GuardrailExpr::Not {
            ref expr,
        } if matches!(**expr, GuardrailExpr::Not { .. })));
    }

    // ===== Parentheses and grouping =====
    #[test]
    fn test_parentheses_override_precedence() {
        // (A AND B) OR C
        let result =
            parse_guardrail_expr("(count(e.a) > 1 AND count(e.b) < 10) OR count(e.c) == 5")
                .unwrap();
        assert!(matches!(result, GuardrailExpr::Binary {
            op: GuardrailOp::Or,
            ref left,
            ..
        } if matches!(**left, GuardrailExpr::Parenthesized { .. })));
    }

    #[test]
    fn test_nested_parentheses() {
        let result = parse_guardrail_expr("((count(e.a) > 1))").unwrap();
        assert!(matches!(result, GuardrailExpr::Parenthesized { ref expr } 
            if matches!(**expr, GuardrailExpr::Parenthesized { .. })));
    }

    // ===== Complex guardrail expressions =====
    #[test]
    fn test_complex_guardrail_expression() {
        let input = "m.error_rate(10s) > 0.1 OR (count(e.purchase, 1d) < 100 AND count(e.visit, 1d) > 100000)";
        let result = parse_guardrail_expr(input).unwrap();

        // Top level should be OR
        assert!(matches!(result, GuardrailExpr::Binary {
            op: GuardrailOp::Or,
            ref left,
            ref right,
        } if matches!(**left, GuardrailExpr::MetricComparison { .. }) 
            && matches!(**right, GuardrailExpr::Parenthesized { .. })));
    }

    #[test]
    fn test_guardrail_with_metric_ref_no_window() {
        let result = parse_guardrail_expr("m.conversion > 0.05").unwrap();
        let (left, _) = assert_metric_comparison(&result, ComparisonOp::Gt);
        assert!(
            matches!(left, MetricExpr::MetricRef { name, window: None, .. } 
            if name == "conversion")
        );
    }

    #[test]
    fn test_guardrail_with_aggregation_no_window() {
        let result = parse_guardrail_expr("count(e.request) > 1000").unwrap();
        let (left, _) = assert_metric_comparison(&result, ComparisonOp::Gt);
        assert!(
            matches!(left, MetricExpr::AggregationCall { name, window: None, .. } 
            if name == "count")
        );
    }

    #[test]
    fn test_guardrail_with_aggregation_with_window() {
        let result = parse_guardrail_expr("count(e.request, 1h) > 1000").unwrap();
        let (left, _) = assert_metric_comparison(&result, ComparisonOp::Gt);
        assert!(matches!(left, MetricExpr::AggregationCall { 
            name, 
            window: Some(Duration { value: 1, unit: TimeUnit::Hour }), 
            .. 
        } if name == "count"));
    }

    #[test]
    fn test_comparison_with_unary_minus() {
        let result = parse_guardrail_expr("-count(e.loss) < 0").unwrap();
        let (left, _) = assert_metric_comparison(&result, ComparisonOp::Lt);
        assert!(matches!(left, MetricExpr::UnaryMinus { .. }));
    }

    #[test]
    fn test_comparison_with_parenthesized_metric() {
        let result = parse_guardrail_expr("(count(e.a) + count(e.b)) > 100").unwrap();
        let (left, _) = assert_metric_comparison(&result, ComparisonOp::Gt);
        assert!(matches!(left, MetricExpr::Parenthesized { .. }));
    }

    // ===== Whitespace handling =====
    #[test]
    fn test_whitespace_tolerance() {
        let inputs = [
            "count(e.a)>10",
            "count(e.a) > 10",
            "count(e.a)  >  10  ",
            "count(e.a)\t>\t10",
            "count(e.a)>10",
        ];

        for input in inputs {
            let result = parse_guardrail_expr(input).unwrap();
            assert!(
                matches!(
                    result,
                    GuardrailExpr::MetricComparison {
                        op: ComparisonOp::Gt,
                        ..
                    }
                ),
                "Failed for input: '{}'",
                input
            );
        }
    }

    #[test]
    fn test_case_insensitive_operators() {
        let inputs = [
            "count(e.x) == 1 AND count(e.y) > 1",
            "count(e.x) == 1 and count(e.y) > 1",
            "count(e.x) == 1 AnD count(e.y) > 1",
            "count(e.x) == 1 OR count(e.y) > 1",
            "count(e.x) == 1 or count(e.y) > 1",
            "NOT count(e.x) > 1",
            "not count(e.x) > 1",
            "Not count(e.x) > 1",
        ];

        for input in inputs {
            let result = parse_guardrail_expr(input);
            assert!(result.is_ok(), "Failed for case-variant: '{}'", input);
        }
    }

    // ===== Number parsing in comparisons =====
    #[test]
    fn test_integer_values() {
        let result = parse_guardrail_expr("count(e.x) == 42").unwrap();
        let (_, right) = assert_metric_comparison(&result, ComparisonOp::Eq);
        assert!(matches!(right, MetricExpr::Number { value, .. } 
            if (value - 42.0).abs() < f64::EPSILON));
    }

    #[test]
    fn test_float_values() {
        let result = parse_guardrail_expr("count(e.x) == 5.14159").unwrap();
        let (_, right) = assert_metric_comparison(&result, ComparisonOp::Eq);
        assert!(matches!(right, MetricExpr::Number { value, .. } 
            if (value - 5.14159).abs() < f64::EPSILON));
    }

    #[test]
    fn test_negative_numbers() {
        let result = parse_guardrail_expr("count(e.x) > -10.5").unwrap();
        let (_, right) = assert_metric_comparison(&result, ComparisonOp::Gt);

        // Отрицательные числа парсятся как UnaryMinus { expr: Number { positive_value } }
        assert!(
            matches!(*right, MetricExpr::UnaryMinus { ref expr } 
        if matches!(**expr, MetricExpr::Number { value, .. } 
            if (value - 10.5).abs() < f64::EPSILON)),
            "Expected UnaryMinus wrapping Number(10.5), got: {:?}",
            right
        );
    }

    // ===== Metric reference parsing =====
    #[test]
    fn test_metric_ref_with_different_windows() {
        let cases = [
            ("m.x", None),
            ("m.x(1s)", Some((1, TimeUnit::Second))),
            ("m.x(5m)", Some((5, TimeUnit::Minute))),
            ("m.x(2h)", Some((2, TimeUnit::Hour))),
            ("m.x(7d)", Some((7, TimeUnit::Day))),
            ("m.x(1w)", Some((1, TimeUnit::Week))),
        ];

        for (input, expected_window) in cases {
            let expr = format!("{} > 0", input);
            let result = parse_guardrail_expr(&expr).unwrap();
            let (left, _) = assert_metric_comparison(&result, ComparisonOp::Gt);

            if let Some((value, unit)) = expected_window {
                assert!(
                    matches!(left, MetricExpr::MetricRef { 
                    window: Some(Duration { value: v, unit: u }), 
                    .. 
                } if v == &value && u == &unit),
                    "Failed for: {}",
                    input
                );
            } else {
                assert!(
                    matches!(left, MetricExpr::MetricRef { window: None, .. }),
                    "Expected no window for: {}",
                    input
                );
            }
        }
    }

    #[test]
    fn test_metric_ref_case_insensitive_prefix() {
        let inputs = ["m.x > 1", "M.x > 1"];
        for input in inputs {
            let result = parse_guardrail_expr(input).unwrap();
            assert!(matches!(result, GuardrailExpr::MetricComparison { .. }));
        }
    }

    // ===== Aggregation parsing =====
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
            let input = format!("{}(e.event) > 0", agg);
            let result = parse_guardrail_expr(&input).unwrap();
            let (left, _) = assert_metric_comparison(&result, ComparisonOp::Gt);
            assert!(
                matches!(left, MetricExpr::AggregationCall { name, .. } 
                if name == agg),
                "Failed for aggregation: {}",
                agg
            );
        }
    }

    #[test]
    fn test_aggregation_with_event_field() {
        let result = parse_guardrail_expr("sum(e.purchase.amount, 1d) > 1000").unwrap();
        let (left, _) = assert_metric_comparison(&result, ComparisonOp::Gt);
        assert!(matches!(left, MetricExpr::AggregationCall {
            event_path: EventPath::EventField { event, field, .. },
            ..
        } if event == "purchase" && field == "amount"));
    }

    // ===== Error cases =====
    #[test]
    fn test_invalid_comparison_operator() {
        let cases = ["count(e.x) <> 10", "count(e.x) =< 10", "count(e.x) => 10"];
        for input in cases {
            let result = parse_guardrail_expr(input);
            assert!(result.is_err(), "Should fail for invalid op: '{}'", input);
        }
    }

    #[test]
    fn test_missing_right_operand() {
        let result = parse_guardrail_expr("count(e.a) >");
        assert!(result.is_err());
    }

    #[test]
    fn test_missing_left_operand() {
        let result = parse_guardrail_expr("> count(e.a)");
        assert!(result.is_err());
    }

    #[test]
    fn test_missing_operand_after_not() {
        let result = parse_guardrail_expr("NOT");
        assert!(result.is_err());
    }

    #[test]
    fn test_empty_input() {
        let result = parse_guardrail_expr("");
        assert!(result.is_err());
    }

    #[test]
    fn test_incomplete_comparison() {
        let cases = ["count(e.x) >", "count(e.x) ==", "> 10"];
        for input in cases {
            let result = parse_guardrail_expr(input);
            assert!(result.is_err(), "Should fail for incomplete: '{}'", input);
        }
    }

    #[test]
    fn test_invalid_duration_in_metric_ref() {
        let cases = ["m.x(10) > 1", "m.x(10x) > 1", "m.x(abc) > 1"];
        for input in cases {
            let result = parse_guardrail_expr(input);
            assert!(
                result.is_err(),
                "Should fail for invalid duration: '{}'",
                input
            );
        }
    }

    // ===== Edge cases =====
    #[test]
    fn test_zero_values() {
        let result = parse_guardrail_expr("count(e.x) >= 0").unwrap();
        let (_, right) = assert_metric_comparison(&result, ComparisonOp::Ge);
        assert!(matches!(right, MetricExpr::Number { value, .. } 
            if (value - 0.0).abs() < f64::EPSILON));
    }

    #[test]
    fn test_large_numbers() {
        let result = parse_guardrail_expr("count(e.x) > 999999999").unwrap();
        let (_, right) = assert_metric_comparison(&result, ComparisonOp::Gt);
        assert!(matches!(right, MetricExpr::Number { value, .. } 
            if value > &1e8));
    }

    #[test]
    fn test_very_long_metric_name() {
        let name = "very_long_metric_name_with_underscores_and_numbers_123";
        let input = format!("m.{} > 0", name);
        let result = parse_guardrail_expr(&input).unwrap();
        let (left, _) = assert_metric_comparison(&result, ComparisonOp::Gt);
        assert!(matches!(left, MetricExpr::MetricRef { name: n, .. } if n == name));
    }

    // ===== Integration-style tests =====
    #[test]
    fn test_realistic_guardrail_1() {
        // Error rate guardrail
        let input = "count(e.error, 5m) / count(e.request, 5m) > 0.05";
        let result = parse_guardrail_expr(input).unwrap();
        assert!(matches!(
            result,
            GuardrailExpr::MetricComparison {
                op: ComparisonOp::Gt,
                ..
            }
        ));
    }

    #[test]
    fn test_realistic_guardrail_2() {
        // Multi-metric guardrail with references
        let input = "m.error_rate(10s) > 0.1 OR m.latency_p95(1m) > 500";
        let result = parse_guardrail_expr(input).unwrap();
        assert!(matches!(result, GuardrailExpr::Binary {
            op: GuardrailOp::Or,
            left: ref l,
            right: ref r,
        } if matches!(**l, GuardrailExpr::MetricComparison { .. }) 
            && matches!(**r, GuardrailExpr::MetricComparison { .. })));
    }

    #[test]
    fn test_realistic_guardrail_3() {
        // Complex guardrail with nested logic
        let input =
            "(count(e.purchase, 1h) < 10 AND count(e.visit, 1h) > 1000) OR m.conversion(1h) < 0.01";
        let result = parse_guardrail_expr(input).unwrap();
        assert!(matches!(
            result,
            GuardrailExpr::Binary {
                op: GuardrailOp::Or,
                ..
            }
        ));
    }

    #[test]
    fn test_guardrail_with_funnel() {
        // Guardrails can contain funnel calls in metric expressions
        let result =
            parse_guardrail_expr("funnel(e.view, e.purchase, 1h, [user_id]) > 100").unwrap();
        let (left, _) = assert_metric_comparison(&result, ComparisonOp::Gt);
        assert!(matches!(left, MetricExpr::FunnelCall { .. }));
    }
}

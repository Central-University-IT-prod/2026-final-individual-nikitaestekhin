use pest::Parser;

use super::DslParser;
use super::Rule;
use super::ast::*;
use super::error::{ParseError, ParseResult};

pub fn parse_targeting_expr(input: &str) -> ParseResult<TargetingExpr> {
    let pair = DslParser::parse(Rule::targeting_expr, input)
        .map_err(|e| ParseError::from_pest_error(&e, input))?
        .next()
        .ok_or_else(|| ParseError {
            message: "Empty input".to_string(),
            line: 1,
            column: 1,
        })?;

    build_targeting_expr(pair)
}

fn build_targeting_expr(pair: pest::iterators::Pair<Rule>) -> ParseResult<TargetingExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::targeting_expr);
    let inner = pair.into_inner().next().unwrap();
    build_targeting_logic(inner)
}

fn build_targeting_logic(pair: pest::iterators::Pair<Rule>) -> ParseResult<TargetingExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::targeting_logic);
    let mut pairs: Vec<_> = pair.into_inner().collect();

    if pairs.is_empty() {
        return Err(ParseError {
            message: "Empty targeting logic expression".to_string(),
            line: 1,
            column: 1,
        });
    }

    let mut left = build_targeting_term(pairs.remove(0))?;

    while !pairs.is_empty() {
        // Skip OR token
        pairs.remove(0);
        let right = build_targeting_term(pairs.remove(0))?;
        left = TargetingExpr::Binary {
            left: Box::new(left),
            op: TargetingOp::Or,
            right: Box::new(right),
        };
    }

    Ok(left)
}

fn build_targeting_term(pair: pest::iterators::Pair<Rule>) -> ParseResult<TargetingExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::targeting_term);
    let mut pairs: Vec<_> = pair.into_inner().collect();

    if pairs.is_empty() {
        return Err(ParseError {
            message: "Empty targeting term expression".to_string(),
            line: 1,
            column: 1,
        });
    }

    let mut left = build_targeting_factor(pairs.remove(0))?;

    while !pairs.is_empty() {
        // Skip AND token
        pairs.remove(0);
        let right = build_targeting_factor(pairs.remove(0))?;
        left = TargetingExpr::Binary {
            left: Box::new(left),
            op: TargetingOp::And,
            right: Box::new(right),
        };
    }

    Ok(left)
}

fn build_targeting_factor(pair: pest::iterators::Pair<Rule>) -> ParseResult<TargetingExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::targeting_factor);
    let mut children: Vec<_> = pair
        .clone()
        .into_inner()
        .filter(|c| !matches!(c.as_rule(), Rule::WHITESPACE))
        .collect();

    if children.is_empty() {
        return Err(ParseError {
            message: "Empty targeting factor".to_string(),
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
        let expr = build_targeting_factor(children[1].clone())?;
        return Ok(TargetingExpr::Not {
            expr: Box::new(expr),
        });
    }

    if children[0].as_rule() != Rule::targeting_primary {
        return Err(ParseError {
            message: format!(
                "Expected targeting_primary in factor, got {:?} (input: '{}')",
                children[0].as_rule(),
                pair.as_str()
            ),
            line: 1,
            column: 1,
        });
    }

    build_targeting_primary(children.remove(0))
}

fn build_targeting_primary(pair: pest::iterators::Pair<Rule>) -> ParseResult<TargetingExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::targeting_primary);
    let mut inner = pair.clone().into_inner();
    let first = inner.next().ok_or_else(|| ParseError {
        message: "Empty targeting primary".to_string(),
        line: 1,
        column: 1,
    })?;

    match first.as_rule() {
        Rule::comparison_expr => build_comparison_expr(first),
        Rule::in_expr => build_in_expr(first),
        Rule::targeting_logic => {
            let expr = build_targeting_logic(first)?;
            Ok(TargetingExpr::Parenthesized {
                expr: Box::new(expr),
            })
        }
        _ => Err(ParseError {
            message: format!(
                "Unexpected rule in targeting_primary: {:?} (input: '{}')",
                first.as_rule(),
                pair.as_str()
            ),
            line: 1,
            column: 1,
        }),
    }
}

fn build_comparison_expr(pair: pest::iterators::Pair<Rule>) -> ParseResult<TargetingExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::comparison_expr);
    let mut children: Vec<_> = pair
        .into_inner()
        .filter(|c| !matches!(c.as_rule(), Rule::WHITESPACE))
        .collect();

    if children.len() < 3 {
        return Err(ParseError {
            message: "Comparison expression requires: field, operator, value".to_string(),
            line: 1,
            column: 1,
        });
    }

    let field = build_field_path(children.remove(0))?;
    let op = build_comparison_op(children.remove(0))?;
    let value = build_targeting_value(children.remove(0))?;

    Ok(TargetingExpr::Comparison { field, op, value })
}

fn build_in_expr(pair: pest::iterators::Pair<Rule>) -> ParseResult<TargetingExpr> {
    debug_assert_eq!(pair.as_rule(), Rule::in_expr);

    let all_children: Vec<_> = pair.clone().into_inner().collect();

    let mut iter = all_children.into_iter();
    let field_pair = iter.next().ok_or_else(|| ParseError {
        message: "IN expression requires field".to_string(),
        line: 1,
        column: 1,
    })?;
    let field = build_field_path(field_pair)?;

    let op_pair = iter.next().ok_or_else(|| ParseError {
        message: "IN expression requires operator".to_string(),
        line: 1,
        column: 1,
    })?;
    let not_in = op_pair.as_str().to_lowercase().contains("not");

    let mut array_items = Vec::new();
    let mut found_open_bracket = false;

    for item in iter {
        match item.as_rule() {
            Rule::WHITESPACE => continue,
            Rule::array_items => {
                for val_pair in item.into_inner() {
                    if !matches!(val_pair.as_rule(), Rule::WHITESPACE) {
                        array_items.push(build_targeting_value(val_pair)?);
                    }
                }
            }
            _ if item.as_str() == "[" => {
                found_open_bracket = true;
            }
            _ if item.as_str() == "]" => {
                break;
            }
            Rule::value => {
                if found_open_bracket {
                    array_items.push(build_targeting_value(item)?);
                }
            }
            _ => {
                if found_open_bracket {
                    continue;
                }
            }
        }
    }

    Ok(TargetingExpr::In {
        field,
        values: array_items,
        not_in,
    })
}

fn build_field_path(pair: pest::iterators::Pair<Rule>) -> ParseResult<FieldPath> {
    debug_assert_eq!(pair.as_rule(), Rule::field);
    let input = pair.as_str();

    let rest = if input.len() >= 2 && input[..2].eq_ignore_ascii_case("g.") {
        &input[2..]
    } else {
        return Err(ParseError {
            message: format!("Field path must start with 'g.' or 'G.': got '{}'", input),
            line: 1,
            column: 1,
        });
    };

    let parts: Vec<&str> = rest.split('.').collect();

    if parts.is_empty() || parts.iter().any(|p| p.is_empty()) {
        return Err(ParseError {
            message: format!("Invalid field path format: '{}'", input),
            line: 1,
            column: 1,
        });
    }

    Ok(FieldPath {
        parts: parts.iter().map(|s| s.to_string()).collect(),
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

fn build_targeting_value(pair: pest::iterators::Pair<Rule>) -> ParseResult<TargetingValue> {
    match pair.as_rule() {
        Rule::number => {
            let s = pair.as_str().trim();
            let value = s.parse::<f64>().map_err(|_| ParseError {
                message: format!("Invalid number format: '{}'", s),
                line: 1,
                column: 1,
            })?;
            Ok(TargetingValue::Number(value))
        }
        Rule::string => {
            let s = pair.as_str();
            let trimmed = if (s.starts_with('"') && s.ends_with('"'))
                || (s.starts_with('\'') && s.ends_with('\''))
            {
                &s[1..s.len() - 1]
            } else {
                return Err(ParseError {
                    message: format!("String value must be quoted: '{}'", s),
                    line: 1,
                    column: 1,
                });
            };
            Ok(TargetingValue::String(trimmed.to_string()))
        }
        Rule::boolean => {
            let s = pair.as_str().trim().to_lowercase();
            match s.as_str() {
                "true" => Ok(TargetingValue::Boolean(true)),
                "false" => Ok(TargetingValue::Boolean(false)),
                _ => Err(ParseError {
                    message: format!("Invalid boolean value: '{}' (expected true/false)", s),
                    line: 1,
                    column: 1,
                }),
            }
        }
        Rule::date => {
            let s = pair.as_str();
            let trimmed = if s.starts_with('"') && s.ends_with('"') {
                &s[1..s.len() - 1]
            } else {
                return Err(ParseError {
                    message: format!("Date value must be quoted: '{}'", s),
                    line: 1,
                    column: 1,
                });
            };
            if !is_valid_date_format(trimmed) {
                return Err(ParseError {
                    message: format!("Invalid date format: '{}' (expected YYYY-MM-DD)", trimmed),
                    line: 1,
                    column: 1,
                });
            }
            Ok(TargetingValue::Date(trimmed.to_string()))
        }
        _ => Err(ParseError {
            message: format!(
                "Unexpected value type: {:?} (input: '{}')",
                pair.as_rule(),
                pair.as_str()
            ),
            line: 1,
            column: 1,
        }),
    }
}

fn is_valid_date_format(s: &str) -> bool {
    if s.len() != 10 {
        return false;
    }
    let chars: Vec<char> = s.chars().collect();
    if chars[4] != '-' || chars[7] != '-' {
        return false;
    }
    for (i, &c) in chars.iter().enumerate() {
        if i == 4 || i == 7 {
            continue;
        }
        if !c.is_ascii_digit() {
            return false;
        }
    }
    true
}

// ==================== TESTS ====================

#[cfg(test)]
mod tests {
    use super::*;

    // ===== Helper assertions =====
    fn assert_field_path(expr: &TargetingExpr, expected_parts: &[&str]) {
        match expr {
            TargetingExpr::Comparison { field, .. } | TargetingExpr::In { field, .. } => {
                assert_eq!(field.parts, expected_parts, "Field path mismatch");
            }
            _ => panic!("Expected Comparison or In expression"),
        }
    }

    // ===== Basic comparisons =====
    #[test]
    fn test_number_comparison() {
        let result = parse_targeting_expr("g.user.age > 25").unwrap();
        assert!(matches!(
            result,
            TargetingExpr::Comparison {
                op: ComparisonOp::Gt,
                value: TargetingValue::Number(25.0),
                ..
            }
        ));
        assert_field_path(&result, &["user", "age"]);
    }

    // #[test]
    // fn test_string_comparison_double_quotes() {
    //     let result = parse_targeting_expr("g.country == \"KZ\"").unwrap();
    //     assert!(matches!(result, TargetingExpr::Comparison {
    //         op: ComparisonOp::Eq,
    //         value: TargetingValue::String(s),
    //         ..
    //     } if s == "KZ"));
    //     assert_field_path(&result, &["country"]);
    // }

    #[test]
    fn test_string_comparison_single_quotes() {
        let result = parse_targeting_expr("g.platform == 'IOS'").unwrap();
        assert!(matches!(result, TargetingExpr::Comparison {
            value: TargetingValue::String(s),
            ..
        } if s == "IOS"));
    }

    #[test]
    fn test_boolean_comparison() {
        let result = parse_targeting_expr("g.user.is_premium == true").unwrap();
        assert!(matches!(
            result,
            TargetingExpr::Comparison {
                value: TargetingValue::Boolean(true),
                ..
            }
        ));
    }

    #[test]
    fn test_boolean_false() {
        let result = parse_targeting_expr("g.user.is_banned == false").unwrap();
        assert!(matches!(
            result,
            TargetingExpr::Comparison {
                value: TargetingValue::Boolean(false),
                ..
            }
        ));
    }

    #[test]
    fn test_date_comparison() {
        let result = parse_targeting_expr("g.user.signup_date >= \"2024-01-01\"").unwrap();
        assert!(matches!(result, TargetingExpr::Comparison {
            op: ComparisonOp::Ge,
            value: TargetingValue::Date(d),
            ..
        } if d == "2024-01-01"));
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
            let input = format!("g.x {} 10", op_str);
            let result = parse_targeting_expr(&input).unwrap();
            assert!(
                matches!(result, TargetingExpr::Comparison {
                op, ..
            } if op == expected_op),
                "Failed for operator: {}",
                op_str
            );
        }
    }

    // ===== IN / NOT IN operators =====
    // #[test]
    // fn test_in_with_strings() {
    //     let result = parse_targeting_expr("g.device_type in ['IOS', 'ANDROID']").unwrap();
    //     assert!(matches!(result, TargetingExpr::In {
    //         values,
    //         not_in: false,
    //         ..
    //     } if values == vec![
    //         TargetingValue::String("IOS".to_string()),
    //         TargetingValue::String("ANDROID".to_string())
    //     ]));
    //     assert_field_path(&result, &["device_type"]);
    // }

    #[test]
    fn test_not_in_with_strings() {
        let result = parse_targeting_expr("g.country not in ['RU', 'BY', 'UA']").unwrap();
        assert!(matches!(result, TargetingExpr::In {
            not_in: true,
            values,
            ..
        } if values.len() == 3));
    }

    #[test]
    fn test_in_with_numbers() {
        let result = parse_targeting_expr("g.user.age in [18, 25, 30, 40]").unwrap();
        assert!(matches!(result, TargetingExpr::In {
            values,
            ..
        } if values.iter().all(|v| matches!(v, TargetingValue::Number(_)))));
    }

    #[test]
    fn test_in_with_mixed_types() {
        // IN with strings and numbers should work (runtime will handle type checks)
        let result = parse_targeting_expr("g.x in [1, 'two', true]").unwrap();
        assert!(matches!(result, TargetingExpr::In {
            values,
            ..
        } if values.len() == 3));
    }

    #[test]
    fn test_empty_array() {
        let result = parse_targeting_expr("g.x in []").unwrap();
        assert!(matches!(result, TargetingExpr::In {
            values,
            ..
        } if values.is_empty()));
    }

    // ===== Logical operators =====
    #[test]
    fn test_and_operator() {
        let result = parse_targeting_expr("g.user.age > 25 AND g.country == \"US\"").unwrap();
        assert!(matches!(
            result,
            TargetingExpr::Binary {
                op: TargetingOp::And,
                ..
            }
        ));
    }

    #[test]
    fn test_or_operator() {
        let result =
            parse_targeting_expr("g.platform == \"IOS\" OR g.platform == \"ANDROID\"").unwrap();
        assert!(matches!(
            result,
            TargetingExpr::Binary {
                op: TargetingOp::Or,
                ..
            }
        ));
    }

    #[test]
    fn test_precedence_and_before_or() {
        // A OR B AND C should parse as A OR (B AND C)
        let result = parse_targeting_expr("g.a > 1 OR g.b < 10 AND g.c == 5").unwrap();
        if let TargetingExpr::Binary {
            op: TargetingOp::Or,
            right,
            ..
        } = result
        {
            assert!(
                matches!(
                    *right,
                    TargetingExpr::Binary {
                        op: TargetingOp::And,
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
        let result = parse_targeting_expr("NOT g.user.age > 18").unwrap();
        assert!(matches!(result, TargetingExpr::Not { .. }));
    }

    #[test]
    fn test_not_with_parentheses() {
        let result = parse_targeting_expr("NOT (g.user.age > 18 OR g.country == \"KZ\")").unwrap();
        assert!(matches!(result, TargetingExpr::Not { ref expr }
            if matches!(**expr, TargetingExpr::Parenthesized { .. })));
    }

    #[test]
    fn test_double_not() {
        let result = parse_targeting_expr("NOT NOT g.x > 5").unwrap();
        assert!(matches!(result, TargetingExpr::Not { ref expr }
            if matches!(**expr, TargetingExpr::Not { .. })));
    }

    // ===== Parentheses and grouping =====
    #[test]
    fn test_parentheses_override_precedence() {
        // (A AND B) OR C
        let result = parse_targeting_expr("(g.a > 1 AND g.b < 10) OR g.c == 5").unwrap();
        assert!(matches!(result, TargetingExpr::Binary {
            op: TargetingOp::Or,
            ref left,
            ..
        } if matches!(**left, TargetingExpr::Parenthesized { .. })));
    }

    #[test]
    fn test_nested_parentheses() {
        let result = parse_targeting_expr("((g.a > 1))").unwrap();
        assert!(matches!(result, TargetingExpr::Parenthesized { ref expr }
            if matches!(**expr, TargetingExpr::Parenthesized { .. })));
    }

    // ===== Complex expressions =====
    #[test]
    fn test_complex_targeting_expression() {
        let input =
            "(g.user.age > 25 AND g.device_type in ['IOS', 'ANDROID']) OR (g.country != \"KZ\")";
        let result = parse_targeting_expr(input).unwrap();

        // Top level should be OR
        assert!(matches!(result, TargetingExpr::Binary {
            op: TargetingOp::Or,
            ref left,
            ref right,
        } if matches!(**left, TargetingExpr::Parenthesized { .. }) 
            && matches!(**right, TargetingExpr::Parenthesized { .. })));
    }

    #[test]
    fn test_deeply_nested_field_path() {
        let result = parse_targeting_expr("g.user.profile.settings.theme == \"dark\"").unwrap();
        assert_field_path(&result, &["user", "profile", "settings", "theme"]);
    }

    #[test]
    fn test_single_field_path() {
        let result = parse_targeting_expr("g.country == \"US\"").unwrap();
        assert_field_path(&result, &["country"]);
    }

    // ===== Whitespace handling =====
    #[test]
    fn test_whitespace_tolerance() {
        let inputs = [
            "g.age>25",
            "g.age > 25",
            "g.age  >  25  ",
            "g.age\t>\t25",
            "g.age>25",
        ];

        for input in inputs {
            let result = parse_targeting_expr(input).unwrap();
            assert!(
                matches!(
                    result,
                    TargetingExpr::Comparison {
                        op: ComparisonOp::Gt,
                        value: TargetingValue::Number(25.0),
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
            "g.x = 1 AND g.y == 0",
            "g.x = 1 and g.y == 0",
            "g.x = 1 AnD g.y == 0",
            "g.x = 1 OR g.y == 0",
            "g.x = 1 or g.y == 0",
            "NOT g.x == 0",
            "not g.x == 0",
            "Not g.x == 0",
        ];

        for input in inputs {
            let result = parse_targeting_expr(input);
            assert!(result.is_ok(), "Failed for case-variant: '{}'", input);
        }
    }

    #[test]
    fn test_case_insensitive_field_prefix() {
        let inputs = ["g.x > 1", "G.x > 1"];
        for input in inputs {
            let result = parse_targeting_expr(input).unwrap();
            assert!(matches!(result, TargetingExpr::Comparison { .. }));
        }
    }

    // ===== Number parsing =====
    #[test]
    fn test_integer_values() {
        let result = parse_targeting_expr("g.x == 42").unwrap();
        assert!(matches!(
            result,
            TargetingExpr::Comparison {
                value: TargetingValue::Number(42.0),
                ..
            }
        ));
    }

    #[test]
    fn test_float_values() {
        let result = parse_targeting_expr("g.x == 5.14159").unwrap();
        assert!(matches!(result, TargetingExpr::Comparison {
            value: TargetingValue::Number(v),
            ..
        } if (v - 5.14159).abs() < f64::EPSILON));
    }

    #[test]
    fn test_negative_numbers() {
        let result = parse_targeting_expr("g.x > -10.5").unwrap();
        assert!(matches!(result, TargetingExpr::Comparison {
            value: TargetingValue::Number(v),
            ..
        } if (v - -10.5).abs() < f64::EPSILON));
    }

    // ===== String parsing =====
    #[test]
    fn test_string_with_spaces() {
        let result = parse_targeting_expr("g.name == \"John Doe\"").unwrap();
        assert!(matches!(result, TargetingExpr::Comparison {
            value: TargetingValue::String(s),
            ..
        } if s == "John Doe"));
    }

    #[test]
    fn test_string_with_special_chars() {
        let result = parse_targeting_expr("g.path == \"/api/v1/users\"").unwrap();
        assert!(matches!(result, TargetingExpr::Comparison {
            value: TargetingValue::String(s),
            ..
        } if s == "/api/v1/users"));
    }

    // ===== Date parsing =====
    #[test]
    fn test_valid_date_formats() {
        let dates = ["2024-01-01", "2023-12-31", "1999-06-15"];
        for date in dates {
            let input = format!("g.date == \"{}\"", date);
            let result = parse_targeting_expr(&input).unwrap();
            assert!(
                matches!(result, TargetingExpr::Comparison {
                value: TargetingValue::Date(d),
                ..
            } if d == date),
                "Failed for date: {}",
                date
            );
        }
    }

    // ===== Error cases =====
    #[test]
    fn test_invalid_field_prefix() {
        let cases = [
            "user.age > 25", // missing g.
            "x.age > 25",    // wrong prefix
            ".age > 25",     // just dot
            "g. > 25",       // empty after g.
        ];
        for input in cases {
            let result = parse_targeting_expr(input);
            assert!(result.is_err(), "Should fail for: '{}'", input);
        }
    }

    #[test]
    fn test_unquoted_string() {
        let result = parse_targeting_expr("g.country == KZ");
        assert!(result.is_err());
    }

    #[test]
    fn test_unquoted_string_in_array() {
        let result = parse_targeting_expr("g.x in [IOS, ANDROID]");
        assert!(result.is_err());
    }

    #[test]
    fn test_invalid_boolean() {
        let cases = ["g.x == yes"];
        for input in cases {
            let result = parse_targeting_expr(input);
            assert!(result.is_err(), "Should fail for: '{}'", input);
        }
    }

    #[test]
    fn test_invalid_comparison_operator() {
        let cases = ["g.x <> 10", "g.x =< 10", "g.x => 10", "g.x === 10"];
        for input in cases {
            let result = parse_targeting_expr(input);
            assert!(result.is_err(), "Should fail for invalid op: '{}'", input);
        }
    }

    #[test]
    fn test_missing_operand_after_not() {
        let result = parse_targeting_expr("NOT");
        assert!(result.is_err());
    }

    #[test]
    fn test_empty_input() {
        let result = parse_targeting_expr("");
        assert!(result.is_err());
    }

    #[test]
    fn test_incomplete_comparison() {
        let cases = ["g.x >", "g.x ==", "> 10"];
        for input in cases {
            let result = parse_targeting_expr(input);
            assert!(result.is_err(), "Should fail for incomplete: '{}'", input);
        }
    }

    #[test]
    fn test_mismatched_quotes() {
        let cases = ["g.x == \"hello'", "g.x == 'hello\""];
        for input in cases {
            let result = parse_targeting_expr(input);
            assert!(
                result.is_err(),
                "Should fail for mismatched quotes: '{}'",
                input
            );
        }
    }

    // ===== Edge cases =====
    #[test]
    fn test_underscore_in_identifiers() {
        let result = parse_targeting_expr("g.user_id > 100 AND g.app_version == \"2.0\"").unwrap();
        assert!(matches!(
            result,
            TargetingExpr::Binary {
                op: TargetingOp::And,
                ..
            }
        ));
    }

    #[test]
    fn test_numeric_field_names() {
        // Field names can contain digits after first char
        let result = parse_targeting_expr("g.v2.enabled == true").unwrap();
        assert_field_path(&result, &["v2", "enabled"]);
    }

    #[test]
    fn test_very_long_field_path() {
        let path = "g.a.b.c.d.e.f.g.h.i.j.k";
        let input = format!("{} == 1", path);
        let result = parse_targeting_expr(&input).unwrap();
        assert_field_path(
            &result,
            &["a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k"],
        );
    }

    #[test]
    fn test_zero_values() {
        let result = parse_targeting_expr("g.count >= 0").unwrap();
        assert!(matches!(
            result,
            TargetingExpr::Comparison {
                value: TargetingValue::Number(0.0),
                op: ComparisonOp::Ge,
                ..
            }
        ));
    }

    #[test]
    fn test_large_numbers() {
        let result = parse_targeting_expr("g.value > 999999999").unwrap();
        assert!(matches!(result, TargetingExpr::Comparison {
            value: TargetingValue::Number(v),
            ..
        } if v > 1e8));
    }

    // ===== Integration-style tests =====
    #[test]
    fn test_realistic_targeting_rule_1() {
        // New iOS users in specific countries
        let input = "g.user.is_new == true AND g.platform == \"IOS\" AND g.country in [\"US\", \"UK\", \"CA\"]";
        let result = parse_targeting_expr(input).unwrap();
        // Should be: (is_new AND platform) AND country IN [...]
        assert!(matches!(
            result,
            TargetingExpr::Binary {
                op: TargetingOp::And,
                ..
            }
        ));
    }

    #[test]
    fn test_realistic_targeting_rule_2() {
        // Exclude certain countries OR target premium users with old app version
        let input = "(g.country not in [\"RU\", \"BY\"]) OR (g.user.is_premium == true AND g.app.version < \"3.0.0\")";
        let result = parse_targeting_expr(input).unwrap();

        assert!(matches!(result, TargetingExpr::Binary {
            op: TargetingOp::Or,
            ref left,
            ref right,
        } if matches!(**left, TargetingExpr::Parenthesized { .. }) 
            && matches!(**right, TargetingExpr::Parenthesized { .. })));
    }

    #[test]
    fn test_realistic_targeting_rule_3() {
        // Age range with device filter
        let input = "g.user.age >= 18 AND g.user.age <= 65 AND g.device_type in [\"IOS\", \"ANDROID\", \"WEB\"]";
        let result = parse_targeting_expr(input).unwrap();
        // Should chain three AND conditions
        assert!(matches!(
            result,
            TargetingExpr::Binary {
                op: TargetingOp::And,
                ..
            }
        ));
    }
}

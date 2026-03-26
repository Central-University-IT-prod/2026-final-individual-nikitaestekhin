use crate::parser::Rule;
use pest::error::Error as PestError;
use pest::error::ErrorVariant;
use std::fmt;

#[derive(Debug, Clone, PartialEq)]
pub struct ParseError {
    pub message: String,
    pub line: usize,
    pub column: usize,
}

impl fmt::Display for ParseError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(
            f,
            "Parse error at {}:{}: {}",
            self.line, self.column, self.message
        )
    }
}

impl std::error::Error for ParseError {}

impl ParseError {
    pub fn from_pest_error(err: &PestError<Rule>, input: &str) -> Self {
        let (line, column) = match err.location {
            pest::error::InputLocation::Pos(pos) => {
                let line = input[..pos].lines().count();
                let col = input[..pos].lines().last().map(|l| l.len()).unwrap_or(0) + 1;
                (line, col)
            }
            pest::error::InputLocation::Span((start, _)) => {
                let line = input[..start].lines().count();
                let col = input[..start].lines().last().map(|l| l.len()).unwrap_or(0) + 1;
                (line, col)
            }
        };

        let message = match &err.variant {
            ErrorVariant::ParsingError {
                positives,
                negatives,
            } => {
                if !positives.is_empty() {
                    format!("Expected one of: {:?}", positives)
                } else if !negatives.is_empty() {
                    format!("Unexpected: {:?}", negatives)
                } else {
                    "Parsing error".to_string()
                }
            }
            ErrorVariant::CustomError { message } => message.clone(),
        };

        ParseError {
            message,
            line,
            column,
        }
    }
}

pub type ParseResult<T> = Result<T, ParseError>;

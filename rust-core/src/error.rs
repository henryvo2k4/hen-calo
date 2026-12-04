use thiserror::Error;

#[derive(Debug, Error, uniffi::Error)]
pub enum CoreError {
    #[error("Invalid input: {reason}")]
    InvalidInput { reason: String },

    #[error("Image processing failed: {reason}")]
    ImageProcessing { reason: String },

    #[error("AI JSON parsing failed: {reason}")]
    AiParseError { reason: String },
}

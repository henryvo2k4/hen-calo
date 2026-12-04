uniffi::setup_scaffolding!();

pub mod activity;
pub mod ai_parser;
pub mod error;
pub mod food_db;
pub mod nutrition;

/// Returns the version string of the Rust core library (useful for diagnostics & About screen).
#[uniffi::export]
pub fn core_engine_version() -> String {
    format!("HenCalo Rust Core v{}", env!("CARGO_PKG_VERSION"))
}

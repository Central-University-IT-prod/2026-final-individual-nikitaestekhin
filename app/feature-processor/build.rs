fn main() -> Result<(), Box<dyn std::error::Error>> {
    tonic_prost_build::configure()
        .compile_protos(&["proto/dsl.proto", "proto/features.proto"], &["proto"])?;

    Ok(())
}

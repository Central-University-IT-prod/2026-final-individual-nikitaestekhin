fn main() -> Result<(), Box<dyn std::error::Error>> {
    // tonic_prost_build::compile_protos("proto/*")?;
    tonic_prost_build::configure().compile_protos(
        &["proto/events-listener.proto", "proto/events-admin.proto"],
        &["proto"],
    )?;
    Ok(())
}

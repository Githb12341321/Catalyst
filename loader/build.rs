use std::env;
use std::path::PathBuf;
use std::process::Command;

fn main() {
    println!("cargo:rerun-if-changed=build.rs");
    let target = env::var("TARGET").unwrap_or_default();
    if target != "x86_64-pc-windows-gnullvm" {
        return;
    }

    let rustc = env::var("RUSTC").unwrap_or_else(|_| "rustc".to_string());
    if let Ok(output) = Command::new(rustc).args(["--print", "sysroot"]).output() {
        if output.status.success() {
            let sysroot = PathBuf::from(String::from_utf8_lossy(&output.stdout).trim());
            let gnullvm_sc = sysroot
                .join("lib")
                .join("rustlib")
                .join("x86_64-pc-windows-gnullvm")
                .join("lib")
                .join("self-contained");
            let gnu_sc = sysroot
                .join("lib")
                .join("rustlib")
                .join("x86_64-pc-windows-gnu")
                .join("lib")
                .join("self-contained");

            if gnullvm_sc.is_dir() {
                println!("cargo:rustc-link-search=native={}", gnullvm_sc.display());
            }
            if gnu_sc.is_dir() {
                println!("cargo:rustc-link-search=native={}", gnu_sc.display());
            }
        }
    }
}

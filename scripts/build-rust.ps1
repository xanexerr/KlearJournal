param(
    [switch]$Release = $true
)

$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$RustDir = Join-Path $ProjectRoot "rust-core"
$JniLibsDir = Join-Path $ProjectRoot "core\rust-bridge\src\main\jniLibs"
$BindingsDir = Join-Path $ProjectRoot "core\rust-bridge\src\main\java"

$cargoBin = Join-Path $env:USERPROFILE ".cargo\bin"
if (Test-Path $cargoBin) { $env:PATH = "$cargoBin;$env:PATH" }

if (-not $env:ANDROID_HOME) {
    $defaultSdk = Join-Path $env:LOCALAPPDATA "Android\Sdk"
    if (Test-Path $defaultSdk) { $env:ANDROID_HOME = $defaultSdk }
}
if (-not $env:ANDROID_NDK_HOME -and $env:ANDROID_HOME) {
    $ndkRoot = Join-Path $env:ANDROID_HOME "ndk"
    if (Test-Path $ndkRoot) {
        $latestNdk = Get-ChildItem $ndkRoot -Directory | Sort-Object Name -Descending | Select-Object -First 1 -ExpandProperty FullName
        if ($latestNdk) { $env:ANDROID_NDK_HOME = $latestNdk }
    }
}

Write-Host "Building journal-core native Android libraries via cargo-ndk..." -ForegroundColor Cyan

Push-Location $RustDir
try {
    $prevRustFlags = $env:RUSTFLAGS
    $env:RUSTFLAGS = ""
    if ($Release) {
        & cargo ndk -t arm64-v8a -t x86_64 -P 29 -o $JniLibsDir build --lib -p journal-core --release
    } else {
        & cargo ndk -t arm64-v8a -t x86_64 -P 29 -o $JniLibsDir build --lib -p journal-core
    }
    if ($LASTEXITCODE -ne 0) { throw "cargo ndk build failed with exit code $LASTEXITCODE" }

    $ndkLlvmBin = Join-Path $env:ANDROID_NDK_HOME "toolchains\llvm\prebuilt\windows-x86_64\bin"
    $llvmDlltool = Join-Path $ndkLlvmBin "llvm-dlltool.exe"
    if (Test-Path $llvmDlltool) { $env:RUSTFLAGS = "-C dlltool=$llvmDlltool" }

    & cargo build --lib -p journal-core
    if ($LASTEXITCODE -ne 0) { throw "Host cdylib build failed with exit code $LASTEXITCODE" }

    $hostLib = Join-Path $RustDir "target\debug\journal_core.dll"
    if (-not (Test-Path $hostLib)) { $hostLib = Join-Path $RustDir "target\debug\libjournal_core.so" }

    & cargo run -p journal-core --features bindgen-cli --bin uniffi-bindgen -- `
        generate --library $hostLib `
        --language kotlin `
        --out-dir $BindingsDir

    $env:RUSTFLAGS = $prevRustFlags
    if ($LASTEXITCODE -ne 0) { throw "uniffi-bindgen failed with exit code $LASTEXITCODE" }

    Write-Host "Done! Native libraries written to $JniLibsDir" -ForegroundColor Green
}
finally {
    Pop-Location
}

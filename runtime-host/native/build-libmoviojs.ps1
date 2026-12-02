# Bangun libmoviojs.so (binding JNI QuickJS) untuk x86_64 dan arm64-v8a.
#
# Sumber di folder ini: movio_js.c (binding JNI) dan quickjs\ (amalgam
# QuickJS-ng 0.18.0). Kompilasi memakai clang dari NDK r27; sesuaikan
# $NdkBin bila letak NDK berbeda. Hasil ditulis ke
# src\main\jniLibs\<abi>\libmoviojs.so relatif terhadap modul runtime-host.
#
# Pemakaian: powershell -ExecutionPolicy Bypass -File build-libmoviojs.ps1 -NdkBin <folder bin clang NDK>
param(
    [string]$NdkBin = "$env:ANDROID_HOME\ndk\27.0.12077973\toolchains\llvm\prebuilt\windows-x86_64\bin"
)
$ErrorActionPreference = "Continue"
$Src = Split-Path -Parent $MyInvocation.MyCommand.Path
$ModuleRoot = Split-Path -Parent $Src
foreach ($abi in @("x86_64", "arm64-v8a")) {
    $target = if ($abi -eq "x86_64") { "x86_64-linux-android26-clang.cmd" } else { "aarch64-linux-android26-clang.cmd" }
    $clang = Join-Path $NdkBin $target
    if (!(Test-Path $clang)) { throw "clang NDK tidak ditemukan: $clang" }
    $outDir = Join-Path $ModuleRoot "src\main\jniLibs\$abi"
    New-Item -ItemType Directory -Force $outDir | Out-Null
    $out = Join-Path $outDir "libmoviojs.so"
    & $clang -O2 -fPIC -shared -std=gnu11 -Wall `
        -I (Join-Path $Src "quickjs") `
        (Join-Path $Src "movio_js.c") (Join-Path $Src "quickjs\quickjs-amalgam.c") `
        -o $out -lm -ldl
    if ($LASTEXITCODE -ne 0) { throw "kompilasi $abi gagal ($LASTEXITCODE)" }
    $hash = (Get-FileHash $out -Algorithm SHA256).Hash.ToLower()
    Write-Host "OK $abi sha256=$hash"
}

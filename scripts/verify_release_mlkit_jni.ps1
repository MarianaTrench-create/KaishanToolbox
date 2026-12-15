param(
    [Parameter(Mandatory = $true)]
    [string]$ApkPath,
    [string]$AndroidHome = $env:ANDROID_HOME
)

$ErrorActionPreference = 'Stop'

if (-not (Test-Path -LiteralPath $ApkPath)) {
    [Console]::Error.WriteLine("FAIL: APK not found: $ApkPath")
    exit 1
}

if (-not $AndroidHome) {
    $AndroidHome = $env:ANDROID_SDK_ROOT
}

$candidates = @()
if ($AndroidHome) {
    $candidates += Join-Path $AndroidHome 'cmdline-tools\latest\bin\apkanalyzer.bat'
    $candidates += Join-Path $AndroidHome 'cmdline-tools\latest\bin\apkanalyzer'
    $candidates += Join-Path $AndroidHome 'cmdline-tools/latest/bin/apkanalyzer'
}
$pathCommand = Get-Command apkanalyzer -ErrorAction SilentlyContinue
if ($pathCommand) {
    $candidates += $pathCommand.Source
}
$apkanalyzer = $candidates | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1

if (-not $apkanalyzer) {
    [Console]::Error.WriteLine('FAIL: apkanalyzer not found under ANDROID_HOME or PATH')
    exit 1
}

$dexTree = & $apkanalyzer dex packages --defined-only $ApkPath 2>&1
if ($LASTEXITCODE -ne 0) {
    [Console]::Error.WriteLine("FAIL: apkanalyzer failed:`n$($dexTree -join "`n")")
    exit 1
}

$nativeMethod = $dexTree | Where-Object {
    $_ -match '^\s*M\s' -and
    $_ -match 'com\.google\.android\.gms\.internal\.mlkit_vision_mediapipe\.zzhr\s+.*zzb\(long\)\s*$'
} | Select-Object -First 1

if (-not $nativeMethod) {
    [Console]::Error.WriteLine(
        'FAIL: mlkit_vision_mediapipe.zzhr.zzb(long) is missing from the release DEX. ' +
        'Keep com.google.android.gms.internal.mlkit_vision_* before building release.'
    )
    exit 1
}

Write-Output "PASS: release DEX keeps $($nativeMethod.Trim())."

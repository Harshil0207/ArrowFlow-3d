param([switch]$Device,[switch]$Benchmarks,[string]$Serial)
$ErrorActionPreference="Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)
function Invoke-Check {
    & .\gradlew.bat --console=plain @args
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed: $args" }
}
Invoke-Check -Pcoverage :app:qaHost
if ($Device -or $Benchmarks) {
    if (!$Serial) { throw "Pass -Serial for a dedicated Android test target" }
    $env:ANDROID_SERIAL=$Serial
    Invoke-Check -Pqa :app:qaDevice
    if ($Benchmarks) {
        Invoke-Check -Pqa :app:installDebug
        & "$PSScriptRoot/phase10-benchmark.ps1" -Serial $Serial -Package dev.arrowflow.qa |
            Tee-Object -FilePath app/build/phase11-benchmark.txt
    }
}

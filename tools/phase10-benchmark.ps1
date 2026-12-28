param([Parameter(Mandatory=$true)][string]$Serial,
      [ValidateSet("dev.arrowflow","dev.arrowflow.qa")][string]$Package="dev.arrowflow",
      [string]$Adb="$env:LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe")
$ErrorActionPreference="Stop"
function Invoke-GameDevice {
    & $Adb -s $Serial @args
    if ($LASTEXITCODE -ne 0) { throw "ADB failed for $Serial" }
}
Invoke-GameDevice shell getprop ro.product.model
Invoke-GameDevice shell getprop ro.build.version.sdk
Invoke-GameDevice shell wm size
Invoke-GameDevice shell nproc
Invoke-GameDevice shell head -1 /proc/meminfo
foreach ($quality in "Economy","Balanced","High") {
    Write-Output $quality
    Invoke-GameDevice shell am start -W -S -n "$Package/dev.arrowflow.renderer.InspectionActivity" --ei level 15 --ez benchmark true --es quality $quality
    $appPid=(Invoke-GameDevice shell pidof $Package).Trim()
    Start-Sleep -Seconds 3
    Invoke-GameDevice shell top -b -n 1 -p $appPid | Select-Object -Last 2
    $metric=$null
    for ($i=0; $i -lt 45 -and !$metric; $i++) {
        Start-Sleep -Seconds 1
        $metric=Invoke-GameDevice logcat -d --pid=$appPid -s ArrowMetric | Select-String "frames=180" | Select-Object -Last 1
    }
    if (!$metric) { throw "No completed sample for $quality" }
    Write-Output $metric.Line
    Invoke-GameDevice shell dumpsys meminfo $Package | Select-String "TOTAL PSS|Native Heap:"
}

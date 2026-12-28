param([Parameter(Mandatory=$true)][string]$Serial,
      [ValidateRange(0,100)][int]$Cycles=0,
      [string]$Adb="$env:LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe")
$ErrorActionPreference="Stop"
$package="dev.arrowflow.qa"
function Invoke-QaDevice {
    & $Adb -s $Serial @args
    if ($LASTEXITCODE -ne 0) { throw "ADB failed: $args" }
}
function Open-QaTask {
    Invoke-QaDevice shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -f 0x10200000 -n "$package/dev.arrowflow.app.MainActivity"
}
function Find-QaNode([string]$xpath) {
    for ($i=0;$i -lt 5;$i++) {
        Start-Sleep -Milliseconds 600
        Invoke-QaDevice shell uiautomator dump /sdcard/arrowflow-qa.xml | Out-Null
        [xml]$tree=Invoke-QaDevice shell cat /sdcard/arrowflow-qa.xml
        $node=$tree.SelectSingleNode("//node[@package='$package' and $xpath]")
        if ($node) { return $node }
    }
    throw "QA screen did not show $xpath"
}
function Tap-QaNode([string]$selector,[double]$fraction) {
    $node=Find-QaNode $selector
    $rect=[regex]::Matches($node.bounds,'\d+') | ForEach-Object { [int]$_.Value }
    $x=[int]($rect[0]+$fraction*($rect[2]-$rect[0]))
    $y=[int](($rect[1]+$rect[3])/2)
    Invoke-QaDevice shell input tap $x $y
}
Invoke-QaDevice shell am force-stop $package
Open-QaTask
Tap-QaNode "@content-desc='Level 1'" 0.5
Tap-QaNode "@content-desc='Puzzle board'" 0.545
Find-QaNode "@text='1 left'" | Out-Null
$before=Invoke-QaDevice shell pidof $package
Invoke-QaDevice shell input keyevent HOME
Start-Sleep -Seconds 2
Invoke-QaDevice shell am send-trim-memory $package RUNNING_LOW
Invoke-QaDevice shell am kill --user current $package
Start-Sleep -Seconds 2
Open-QaTask
Find-QaNode "@text='1 left'" | Out-Null
$after=Invoke-QaDevice shell pidof $package
if ($before -eq $after) { throw "Process did not restart" }
Write-Output "Restored one remaining arrow across process change $before -> $after"
Tap-QaNode "@content-desc='Puzzle board'" 0.20
Find-QaNode "@text='Level 1 cleared'" | Out-Null
Write-Output "Restored board remained playable"
for ($i=1; $i -le $Cycles; $i++) {
    Tap-QaNode "@text='Levels'" 0.5
    Tap-QaNode "@content-desc='Level 1'" 0.5
    Find-QaNode "@content-desc='Puzzle board'" | Out-Null
    Invoke-QaDevice shell input keyevent HOME
    Start-Sleep -Seconds 1
    Open-QaTask
    Tap-QaNode "@content-desc='Puzzle board'" 0.545
    Find-QaNode "@text='1 left'" | Out-Null
    Tap-QaNode "@content-desc='Puzzle board'" 0.20
    Find-QaNode "@text='Level 1 cleared'" | Out-Null
    if ((Invoke-QaDevice shell pidof $package) -ne $after) { throw "Unexpected process change" }
    Invoke-QaDevice shell dumpsys meminfo $package | Select-String 'TOTAL PSS|Native Heap:|Activities:|ViewRootImpl'
}

param([Parameter(Mandatory=$true)][string]$Serial)
$ErrorActionPreference="Stop"
if ($Serial -notmatch '^emulator-\d+$') { throw 'Use a dedicated emulator' }
$adb=Join-Path $env:ANDROID_HOME 'platform-tools/adb.exe'
function Invoke-ScreenDevice {
    & $adb -s $Serial @args
    if ($LASTEXITCODE) { throw "ADB failed: $args" }
}
function Find-Element([string]$query) {
    for ($i=0;$i -lt 4;$i++) {
        Start-Sleep -Milliseconds 750
        Invoke-ScreenDevice shell uiautomator dump /sdcard/arrowflow-store.xml | Out-Null
        [xml]$xml=Invoke-ScreenDevice shell cat /sdcard/arrowflow-store.xml
        $node=$xml.SelectSingleNode("//node[@package='dev.arrowflow' and ($query)]")
        if ($node) {return $node}
    }
    throw "Missing $query"
}
function Press-Element([string]$query) {
    $node=Find-Element $query
    $b=[regex]::Matches($node.bounds,'\d+') | ForEach-Object { [int]$_.Value }
    Invoke-ScreenDevice shell input tap ([int](($b[0]+$b[2])/2)) ([int](($b[1]+$b[3])/2))
}
Add-Type -AssemblyName System.Drawing
$folder=New-Item -ItemType Directory -Force play/en-US/graphics/phoneScreenshots
function Save-StoreFrame([string]$name,[string]$query) {
    Find-Element $query | Out-Null
    Start-Sleep -Seconds 3
    if (!(Invoke-ScreenDevice shell dumpsys activity activities | Select-String 'topResumedActivity=.*dev.arrowflow/')) {
        throw 'Another app is in front'
    }
    Invoke-ScreenDevice shell screencap -p /sdcard/arrowflow-store.png
    $file=Join-Path $PWD "build/production/$name.png"
    Invoke-ScreenDevice pull /sdcard/arrowflow-store.png $file
    # Export identical pixels in the required opaque 24-bit format.
    $src=[Drawing.Bitmap]::FromFile($file)
    try {
        if ($src.Width -ne 1080 -or $src.Height -ne 1920) {throw 'Unexpected capture size'}
        $rgb=[Drawing.Bitmap]::new(1080,1920,[Drawing.Imaging.PixelFormat]::Format24bppRgb)
        $g=[Drawing.Graphics]::FromImage($rgb)
        try {
            $g.DrawImageUnscaled($src,0,0)
            $rgb.Save((Join-Path $folder.FullName "$name.png"),[Drawing.Imaging.ImageFormat]::Png)
        } finally { $g.Dispose(); $rgb.Dispose() }
    } finally { $src.Dispose() }
}
if ((Invoke-ScreenDevice shell wm size) -match 'Override' -or (Invoke-ScreenDevice shell wm density) -match 'Override') {
    throw 'An existing display override is active'
}
try {
    Invoke-ScreenDevice shell wm size 1080x1920
    Invoke-ScreenDevice shell wm density 420
    Invoke-ScreenDevice shell am force-stop dev.arrowflow
    Invoke-ScreenDevice shell am start -W -n dev.arrowflow/.app.MainActivity
    Save-StoreFrame '04-levels' "@text='Levels'"
    Press-Element "@text='Rewards'"
    Save-StoreFrame '05-rewards' "@text='Your record'"
    Press-Element "contains(@text,'Daily puzzle') or contains(@text,'Replay daily puzzle')"
    Save-StoreFrame '01-daily' "@content-desc='Puzzle board'"
    Press-Element "@content-desc='Back to levels'"
    Invoke-ScreenDevice shell input keyevent BACK
    foreach ($level in 1,2) {
        Press-Element "@content-desc='Level $level'"
        Save-StoreFrame "0$($level+1)-level-$level" "@content-desc='Puzzle board'"
        Press-Element "@content-desc='Back to levels'"
    }
} finally {
    & $adb -s $Serial shell wm density reset
    & $adb -s $Serial shell wm size reset
}

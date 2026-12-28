param([switch]$CreateKey)
$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
if (!$env:JAVA_HOME) { $env:JAVA_HOME='C:/Program Files/Android/Android Studio/jbr' }
if (!$env:ANDROID_HOME) { $env:ANDROID_HOME="$env:LOCALAPPDATA/Android/Sdk" }
$keytool=Join-Path $env:JAVA_HOME 'bin/keytool.exe'
$homeDir=Join-Path $env:USERPROFILE '.android/arrowflow-upload'
$store=Join-Path $homeDir 'upload.p12'
$secret=Join-Path $homeDir 'password.dpapi'
$aliasName='arrowflow-upload'
if ($CreateKey) {
    if (Test-Path -LiteralPath $homeDir) { throw 'Upload directory already exists. Refusing to replace any key.' }
    New-Item -ItemType Directory -Path $homeDir | Out-Null
    $sid=[System.Security.Principal.WindowsIdentity]::GetCurrent().User.Value
    & icacls.exe $homeDir /inheritance:r /grant:r "*${sid}:(OI)(CI)F" | Out-Null
    if ($LASTEXITCODE) { throw 'Cannot restrict access to signing directory' }
    $bytes=New-Object byte[] 36
    $rng=[Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    $protected=ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force
    [Array]::Clear($bytes,0,$bytes.Length)
    ConvertFrom-SecureString $protected | Set-Content -LiteralPath $secret -Encoding Ascii
}
if (!(Test-Path -LiteralPath $secret)) { throw 'Missing upload secret. Restore the existing key or initialise once for a new app.' }
$secure=Get-Content -LiteralPath $secret | ConvertTo-SecureString
try {
    $env:ARROWFLOW_STORE_FILE=$store
    $env:ARROWFLOW_KEY_ALIAS=$aliasName
    $env:ARROWFLOW_STORE_PASSWORD=[Net.NetworkCredential]::new('',$secure).Password
    $env:ARROWFLOW_KEY_PASSWORD=$env:ARROWFLOW_STORE_PASSWORD
    if ($CreateKey) {
        & $keytool -genkeypair -keystore $store -storetype PKCS12 -alias $aliasName -keyalg RSA -keysize 3072 -sigalg SHA256withRSA -validity 10950 -dname 'CN=ArrowFlow 3D Upload' -storepass:env ARROWFLOW_STORE_PASSWORD
        if ($LASTEXITCODE) { throw 'Upload key generation failed' }
    }
    if (!(Test-Path -LiteralPath $store)) { throw 'Upload keystore missing' }
    $out=Join-Path $PWD 'build/production'
    New-Item -ItemType Directory -Path $out -Force | Out-Null
    & $keytool -exportcert -rfc -keystore $store -alias $aliasName -storepass:env ARROWFLOW_STORE_PASSWORD -file "$out/upload-certificate.pem"
    if ($LASTEXITCODE) { throw 'Certificate export failed' }
    & .\gradlew.bat --no-daemon --no-configuration-cache --console=plain -Pproduction :app:playCandidate
    if ($LASTEXITCODE) { throw 'Production bundle generation or validation failed' }
    $aab='app/build/outputs/bundle/release/app-release.aab'
    & "$env:JAVA_HOME/bin/jarsigner.exe" -verify -keystore $store -storepass:env ARROWFLOW_STORE_PASSWORD $aab $aliasName
    if ($LASTEXITCODE) { throw 'JAR signature check failed' }
    & "$env:JAVA_HOME/bin/java.exe" tools/VerifyBundle.java $aab "$out/upload-certificate.pem"
    if ($LASTEXITCODE) { throw 'Bundle certificate or content check failed' }
    $candidate="$out/ArrowFlow3D-1.0.0-2.aab"
    Copy-Item -LiteralPath $aab -Destination $candidate
    (Get-FileHash $candidate -Algorithm SHA256).Hash | Set-Content "$candidate.sha256" -Encoding Ascii
    Write-Output "Verified $candidate"
} finally {
    $env:ARROWFLOW_KEY_PASSWORD=$null
    $env:ARROWFLOW_STORE_PASSWORD=$null
    $env:ARROWFLOW_STORE_FILE=$null
    $env:ARROWFLOW_KEY_ALIAS=$null
    $secure.Dispose()
}

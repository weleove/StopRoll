$ErrorActionPreference = 'Stop'
$folder = Join-Path (Split-Path -Parent $PSScriptRoot) 'signing'
$key = Join-Path $folder 'stoproll.p12'
$passwordFile = Join-Path $folder 'password.txt'
if ((Test-Path -LiteralPath $key) -or (Test-Path -LiteralPath $passwordFile)) {
    throw 'Signing files already exist. Keep the original files for updates.'
}

$keytool = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/keytool.exe' } else { 'keytool.exe' }
New-Item -ItemType Directory -Force -Path $folder | Out-Null
$bytes = New-Object byte[] 32
$random = [Security.Cryptography.RandomNumberGenerator]::Create()
try {
    $random.GetBytes($bytes)
    $env:STOPROLL_NEW_KEY_PASSWORD = [Convert]::ToBase64String($bytes)
    & $keytool -genkeypair -keystore $key -storetype PKCS12 -alias stoproll `
        -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=StopRoll' `
        -storepass:env STOPROLL_NEW_KEY_PASSWORD -noprompt
    if ($LASTEXITCODE -ne 0) { throw 'Could not generate signing key.' }
    [IO.File]::WriteAllText($passwordFile, $env:STOPROLL_NEW_KEY_PASSWORD)
} finally {
    $random.Dispose()
    Remove-Item Env:STOPROLL_NEW_KEY_PASSWORD -ErrorAction SilentlyContinue
}

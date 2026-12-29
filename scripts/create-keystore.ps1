# Creates the one release key used by both the phone and Wear OS apps. Run it yourself, once:
#   powershell -ExecutionPolicy Bypass -File scripts\create-keystore.ps1
# The key is stored outside the project. Passwords are typed here and saved only in keystore.properties,
# which Git ignores.
param([string]$KeystorePath = "$env:USERPROFILE\SteadyOn-keys\steadyon-release.jks")
$ErrorActionPreference = 'Stop'

$root = Split-Path $PSScriptRoot -Parent
$properties = Join-Path $root 'keystore.properties'
if ((Test-Path $KeystorePath) -or (Test-Path $properties)) {
    throw "A key or keystore.properties already exists. Nothing was changed. Replacing the key would stop app updates."
}

$keytool = @("$env:JAVA_HOME\bin\keytool.exe", "$env:ProgramFiles\Android\Android Studio\jbr\bin\keytool.exe") |
    Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $keytool) { throw 'keytool was not found. Install Android Studio or set JAVA_HOME.' }

function Read-Password([string]$Prompt) {
    [System.Net.NetworkCredential]::new('', (Read-Host $Prompt -AsSecureString)).Password
}
$password = Read-Password 'New keystore password (letters, digits and . _ - only, at least 12)'
if ($password -notmatch '^[A-Za-z0-9._-]{12,}$') { throw 'Use at least 12 letters, digits, dots, underscores or hyphens.' }
if ($password -cne (Read-Password 'Type it again')) { throw 'The passwords do not match. Nothing was changed.' }

New-Item -ItemType Directory -Force (Split-Path $KeystorePath) | Out-Null
$env:STEADYON_STORE_PASSWORD = $password
try {
    # The password is passed through the environment so it never appears in the process list.
    & $keytool -genkeypair -keystore $KeystorePath -storetype PKCS12 -alias steadyon -keyalg RSA -keysize 4096 `
        -validity 10950 -dname 'CN=SteadyOn' -storepass:env STEADYON_STORE_PASSWORD
    if ($LASTEXITCODE -ne 0) { throw 'keytool failed.' }
} finally {
    Remove-Item Env:STEADYON_STORE_PASSWORD
}

$text = "storeFile=$($KeystorePath -replace '\\', '/')`nstorePassword=$password`nkeyAlias=steadyon`n"
[System.IO.File]::WriteAllText($properties, $text)
Write-Host "Created $KeystorePath"
Write-Host 'Back up that file and its password now. Without both, nobody can update the installed apps.'

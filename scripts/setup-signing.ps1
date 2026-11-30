# Run locally on Windows, never on a public runner. Requires JDK and authenticated GitHub CLI.
param([switch]$RepairExistingSecrets)
$ErrorActionPreference = "Stop"
$repo = "jpmscivil-svg/FutebolDudu"
if (-not (Get-Command gh -ErrorAction SilentlyContinue)) {
    throw "Install GitHub CLI (winget install --id GitHub.cli), then run gh auth login."
}
& gh auth status
if ($LASTEXITCODE -ne 0) { throw "Run gh auth login first." }
$command = Get-Command keytool -ErrorAction SilentlyContinue
if ($command) { $keytool = $command.Source }
else {
    $options = @()
    if ($env:JAVA_HOME) { $options += (Join-Path $env:JAVA_HOME 'bin\keytool.exe') }
    $options += (Join-Path $env:ProgramFiles 'Android\Android Studio\jbr\bin\keytool.exe')
    $keytool = $options | Where-Object { Test-Path $_ } | Select-Object -First 1
}
if (-not $keytool) { throw "Install a JDK or Android Studio first." }
$existing = & gh secret list --repo $repo
if ($LASTEXITCODE -ne 0) { throw "Could not list repository secret names. Authenticate with admin access." }
$folder = Join-Path $env:LOCALAPPDATA 'FutebolDudu\Signing'
$store = Join-Path $folder 'futebol-dudu-test.jks'
if ($existing -match '^DUDU_(KEYSTORE_B64|STORE_PASSWORD|KEY_ALIAS|KEY_PASSWORD)\s') {
    if (-not $RepairExistingSecrets) { throw "Signing secrets already exist. For partial setup only, rerun -RepairExistingSecrets with the original keystore." }
    if (-not (Test-Path $store)) { throw "Original keystore missing. Refusing to replace signing identity." }
}
New-Item -ItemType Directory -Force -Path $folder | Out-Null
$secure = Read-Host "Choose/enter a keystore password (at least 12 characters; save it in your password manager)" -AsSecureString
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
    if ($password.Length -lt 12 -or $password.Contains([char]10) -or $password.Contains([char]13)) { throw "Use at least 12 characters without newlines." }
    $env:DUDU_SETUP_PASSWORD = $password
    if (-not (Test-Path $store)) {
        & $keytool -genkeypair -keystore $store -storetype JKS -alias dudu -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Futebol Dudu Personal Test" -storepass:env DUDU_SETUP_PASSWORD -keypass:env DUDU_SETUP_PASSWORD
        if ($LASTEXITCODE -ne 0) { throw "Key generation failed." }
    }
    & $keytool -list -keystore $store -alias dudu -storepass:env DUDU_SETUP_PASSWORD
    if ($LASTEXITCODE -ne 0) { throw "Keystore password or alias incorrect." }
    $certFile = Join-Path ([IO.Path]::GetTempPath()) ([Guid]::NewGuid().ToString() + '.der')
    try {
        & $keytool -exportcert -alias dudu -keystore $store -storepass:env DUDU_SETUP_PASSWORD -file $certFile
        if ($LASTEXITCODE -ne 0) { throw "Certificate export failed." }
        $fingerprint = (Get-FileHash -Algorithm SHA256 $certFile).Hash.ToLowerInvariant()
    } finally { Remove-Item $certFile -ErrorAction SilentlyContinue }
    $previousFingerprint = & gh variable get EXPECTED_CERT_SHA256 --repo $repo 2>$null
    if ($LASTEXITCODE -eq 0 -and $previousFingerprint.Trim().ToLowerInvariant() -ne $fingerprint) { throw "Existing fingerprint differs. Refusing to replace signing identity." }
    function Set-DuduSecret([string]$name,[string]$value) {
        $value | & gh secret set $name --repo $repo
        if ($LASTEXITCODE -ne 0) { throw "Failed setting $name. Keep the local key; repair using the same key." }
    }
    Set-DuduSecret 'DUDU_KEYSTORE_B64' ([Convert]::ToBase64String([IO.File]::ReadAllBytes($store)))
    Set-DuduSecret 'DUDU_STORE_PASSWORD' $password
    Set-DuduSecret 'DUDU_KEY_ALIAS' 'dudu'
    Set-DuduSecret 'DUDU_KEY_PASSWORD' $password
    & gh variable set EXPECTED_CERT_SHA256 --repo $repo --body $fingerprint
    if ($LASTEXITCODE -ne 0) { throw "Could not set certificate fingerprint. Retry with the same private key." }
    Write-Host "Expected certificate SHA-256: $fingerprint"
    Write-Host "Signing configured. Back up the private keystore securely: $store"
    Write-Host "Do not share the key or password. Verify the certificate in the next CI build."
} finally {
    Remove-Item Env:DUDU_SETUP_PASSWORD -ErrorAction SilentlyContinue
    $password = $null
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
}

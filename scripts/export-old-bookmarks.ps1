# Optional: before uninstalling old debug builds, copy their bookmark data from your own USB-connected phone.
# This cannot read a non-debuggable app; use the new in-app export for release builds.
param([string]$Destination = (Join-Path $HOME 'futebol-dudu-guardados.json'))
$ErrorActionPreference = 'Stop'
if (-not (Get-Command adb -ErrorAction SilentlyContinue)) { throw "Install Android SDK platform-tools and add adb to PATH." }
$raw = & adb shell run-as pt.dudu.futebol cat files/bookmarks.json 2>$null
if ($LASTEXITCODE -ne 0) {
    $xml = & adb shell run-as pt.dudu.futebol cat shared_prefs/news.xml 2>$null
    if ($LASTEXITCODE -ne 0) { throw "Could not read the installed debug app. Do not uninstall if bookmarks matter." }
    [xml]$prefs = ($xml -join [Environment]::NewLine)
    $entry = $prefs.map.string | Where-Object {$_.name -eq 'bookmarks_json'} | Select-Object -First 1
    $raw = if ($entry) { $entry.InnerText } else { '[]' }
}
$json = ($raw -join [Environment]::NewLine)
if (-not $json.Trim().StartsWith('[')) { throw "Not a bookmark array." }
$items = ConvertFrom-Json -InputObject $json
[IO.File]::WriteAllText($Destination,$json,(New-Object Text.UTF8Encoding($false)))
Write-Host "Saved bookmark backup to $Destination. Keep it before uninstalling. Import it using v0.1.4 Settings > Guardados > Importar."

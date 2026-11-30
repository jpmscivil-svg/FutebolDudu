# Run on your Windows PC with adb and one USB-debugging-authorized phone.
param([string]$Output = (Join-Path $HOME 'FutebolDudu-performance'))
$ErrorActionPreference='Stop'
New-Item -ItemType Directory -Force -Path $Output | Out-Null
& adb devices
& adb shell dumpsys package pt.dudu.futebol | Select-String 'versionName|versionCode|pkgFlags' | Set-Content (Join-Path $Output 'version.txt')
$times = @()
1..10 | ForEach-Object {
    $capture = & adb shell am start -W -S -n pt.dudu.futebol/.MainActivity
    $capture | Add-Content (Join-Path $Output 'cold-start.txt')
    $line = $capture | Select-String '^TotalTime:\s+(\d+)'
    if ($line) {$times += [int]$line.Matches[0].Groups[1].Value}
    Start-Sleep -Milliseconds 500
}
if ($times.Count -eq 10) {$sorted=$times|Sort-Object;Write-Host ("Median cold-start TotalTime: "+(($sorted[4]+$sorted[5])/2)+" ms")}
& adb shell dumpsys gfxinfo pt.dudu.futebol reset | Out-Null
Read-Host 'Scroll through the news list on your phone, including photos, for about 30 seconds. Then press Enter'
& adb shell dumpsys gfxinfo pt.dudu.futebol framestats | Set-Content (Join-Path $Output 'frames.txt')
& adb shell dumpsys meminfo pt.dudu.futebol | Set-Content (Join-Path $Output 'memory.txt')
& adb shell dumpsys jobscheduler | Select-String 'pt.dudu.futebol' -Context 2,5 | Set-Content (Join-Path $Output 'jobs.txt')
Write-Host "Results saved to $Output. Startup TotalTime is not time-to-headlines. No battery-life claim follows from this short test."

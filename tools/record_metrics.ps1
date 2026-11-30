<#
.SYNOPSIS
  Ghi log số đo ARVL_METRICS từ điện thoại trong N phút, xuất CSV và in tóm tắt.

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File tools\record_metrics.ps1 -Minutes 10
  Mở app trên điện thoại, đặt máy hướng vào bàn có vật, rồi chạy lệnh trên.
#>
param(
    [int]$Minutes = 10,
    [string]$OutDir = (Join-Path $PSScriptRoot '..\docs\metrics'),
    [string]$Adb = (Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe')
)
$ErrorActionPreference = 'Stop'
if (-not (Test-Path -LiteralPath $Adb)) { throw "Không tìm thấy adb tại $Adb. Truyền -Adb <đường dẫn>." }
$devices = & $Adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\tdevice$' }
if (-not $devices) { throw 'Chưa có điện thoại nào ở trạng thái "device". Cắm cáp và bật USB debugging.' }

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$stamp = Get-Date -Format 'yyyyMMdd_HHmm'
$raw = Join-Path $OutDir "metrics_$stamp.log"
$csv = Join-Path $OutDir "metrics_$stamp.csv"
$model = (& $Adb shell getprop ro.product.model).Trim()
$android = (& $Adb shell getprop ro.build.version.release).Trim()

& $Adb logcat -c
Write-Host "Đang ghi $Minutes phút từ $model (Android $android)... giữ app mở và màn hình sáng."
$proc = Start-Process -FilePath $Adb -ArgumentList @('logcat', '-v', 'epoch', '-s', 'ARVL_METRICS:I') `
    -RedirectStandardOutput $raw -NoNewWindow -PassThru
Start-Sleep -Seconds ($Minutes * 60)
Stop-Process -Id $proc.Id -Force

$rows = foreach ($line in Get-Content -LiteralPath $raw -Encoding UTF8) {
    if ($line -notmatch '^\s*(\d+\.\d+).*ARVL_METRICS.*?:\s*(.+)$') { continue }
    $row = [ordered]@{ epoch = [double]$Matches[1] }
    foreach ($pair in $Matches[2].Trim() -split '\s+') {
        $k, $v = $pair -split '=', 2
        $row[$k] = $v
    }
    [pscustomobject]$row
}
if (-not $rows) { throw "Không có dòng ARVL_METRICS nào trong $raw. App có đang mở và nhận diện không?" }
$rows | Export-Csv -LiteralPath $csv -NoTypeInformation -Encoding UTF8

function Get-Stats([string]$field) {
    $values = $rows | Where-Object { $_.$field -ne 'na' } | ForEach-Object { [double]$_.$field } | Sort-Object
    if (-not $values) { return 'không có dữ liệu' }
    $p95 = $values[[math]::Min($values.Count - 1, [math]::Floor($values.Count * 0.95))]
    $median = $values[[math]::Floor($values.Count / 2)]
    '{0:N1} trung vị · {1:N1} p95 · {2:N1}–{3:N1}' -f $median, $p95, $values[0], $values[-1]
}
$crash = & $Adb logcat -d -b crash
Write-Host ''
Write-Host "Máy: $model · Android $android · $($rows.Count) mẫu (~1 mẫu/giây)"
foreach ($f in 'ai_ms', 'prep_ms', 'results_per_s', 'frame_age_ms') { Write-Host ("{0,-14} {1}" -f $f, (Get-Stats $f)) }
$temps = $rows | Where-Object { $_.battery_c -ne 'na' } | ForEach-Object { [double]$_.battery_c }
if ($temps) { Write-Host ("{0,-14} {1:N1} °C lúc đầu → {2:N1} °C lúc cuối" -f 'battery_c', $temps[0], $temps[-1]) }
$lost = @($rows | Where-Object { $_.tracking -eq 'false' }).Count
Write-Host ("{0,-14} {1} / {2} mẫu không tracking" -f 'tracking', $lost, $rows.Count)
Write-Host ("{0,-14} {1}" -f 'crash', $(if ($crash) { 'CÓ — xem adb logcat -b crash' } else { 'không' }))
Write-Host "CSV: $csv"

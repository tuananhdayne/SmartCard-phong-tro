# ============================================================================================
#  TOOL ĐO TRÊN APP THẬT (chạy trên PC, máy Android / LDPlayer nối qua adb)
# ============================================================================================
#  Mỗi lượt:  adb am force-stop (TẮT HẲN app)  ->  am start -W kèm lệnh đo  ->  app mở màn thật, chờ DỮ LIỆU THẬT
#  từ server hiện lên, tự cuộn, in "[BENCH] {json}" ra logcat  ->  PC đọc kết quả  ->  force-stop.
#  Tình huống "lần đầu": trước khi bật app, PC ra lệnh app xóa SQLite + ảnh lưu trên máy (giữ phiên đăng nhập).
#
#  Cách chạy (cần cài APK profile trước: run_frontend.bat mục 3):
#    powershell -ExecutionPolicy Bypass -File tools\real_bench.ps1                       # mọi loại dữ liệu, 3 lần
#    powershell -ExecutionPolicy Bypass -File tools\real_bench.ps1 -Screens cards -Reps 5
#  Loại dữ liệu: dashboard (khu trọ + phòng) | service (hóa đơn / dịch vụ) | users (khách thuê) | cards (thẻ + ảnh)
#  Kết quả: tools\bench_out\<thời gian>\ runs.jsonl, runs.csv, KET_QUA.md (bảng trung vị + cảnh báo chậm hơn)
# ============================================================================================
param(
    [string[]]$Screens = @('dashboard', 'service', 'users', 'cards'),
    [int]$Reps = 3,
    [int]$Scroll = 8,
    [string]$Device = '',
    [int]$TimeoutSec = 200,
    [string]$OutDir = '',      # dùng lại 1 thư mục để gộp nhiều lần chạy (vd chạy từng loại dữ liệu một)
    [switch]$NoReset,          # không xóa kết quả đã lưu trong app (khi chạy nối tiếp nhiều phần)
    [int]$RepStart = 1,        # đánh số lần lặp bắt đầu từ đây (chạy tiếp các lần lặp sau vào cùng thư mục)
    [switch]$NoWarmup,         # bỏ lượt làm nóng (chỉ khi vừa chạy ngay trước đó)
    [switch]$Shots,            # chụp màn hình cuối mỗi lượt lần 1 (để đưa vào báo cáo)
    [string]$LdConsole = 'D:\LDPlayer\LDPlayer9\ldconsole.exe',  # để tự bật lại LDPlayer nếu máy ảo bị tắt giữa chừng
    [int]$Retries = 2,         # lượt hỏng (app crash / máy rớt kết nối / quá giờ) được đo lại tối đa bấy nhiêu lần
    [switch]$ReportOnly,       # KHÔNG đo, chỉ tạo lại KET_QUA.md từ runs.jsonl có sẵn trong -OutDir
    [switch]$Quick             # ĐO NHANH: mặc định 1 lần lặp, cuộn 4s, 1 lượt làm nóng, bù lượt 1 vòng
)
$swAll = [Diagnostics.Stopwatch]::StartNew()
if ($Quick) {
    if (-not $PSBoundParameters.ContainsKey('Reps')) { $Reps = 1 }
    if (-not $PSBoundParameters.ContainsKey('Scroll')) { $Scroll = 4 }
    if (-not $PSBoundParameters.ContainsKey('Retries')) { $Retries = 1 }
}
if ($ReportOnly -and -not $OutDir) { throw '-ReportOnly cần -OutDir <thư mục kết quả cũ>' }
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$Pkg = 'com.example.qlpt_frontend'
$Adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
if (-not (Test-Path $Adb)) { $Adb = 'adb' }
$Screens = @($Screens | ForEach-Object { $_ -split ',' } | Where-Object { $_ })

if (-not $Device -and -not $ReportOnly) {
    $list = & $Adb devices | Select-String '\tdevice$' | ForEach-Object { ($_ -split "`t")[0] }
    if (-not $list) { throw 'Không thấy máy Android nào (adb devices). Mở LDPlayer hoặc cắm điện thoại.' }
    $Device = @($list)[0]
}
function A { & $Adb -s $Device @args }

# ---- Kiểm tra / tự sửa kết nối trước mỗi lượt (LDPlayer hay rớt adb hoặc tự tắt máy ảo khi PC thiếu RAM) ----
function Test-Device {
    $eap = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    try { $st = (& $Adb -s $Device get-state 2>$null | Out-String).Trim() } catch { $st = '' }
    $ErrorActionPreference = $eap
    return $st -eq 'device'
}
function Wait-Boot([int]$sec) {
    $sw = [Diagnostics.Stopwatch]::StartNew()
    while ($sw.Elapsed.TotalSeconds -lt $sec) {
        if ($Device -match ':') { & $Adb connect $Device 2>$null | Out-Null }
        if (Test-Device) {
            $eap = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
            $b = (& $Adb -s $Device shell getprop sys.boot_completed 2>$null | Out-String).Trim()
            $ErrorActionPreference = $eap
            if ($b -eq '1') { return $true }
        }
        Start-Sleep -Seconds 2
    }
    return $false
}
# adb reverse có giới hạn 10s: máy ảo treo nửa chừng thì lệnh adb treo vĩnh viễn (đã gặp: treo 14 phút)
function Set-Reverse {
    $pr = Start-Process -FilePath $Adb -ArgumentList @('-s', $Device, 'reverse', 'tcp:8080', 'tcp:8080') -NoNewWindow -PassThru
    $null = $pr.Handle   # giữ handle, nếu không PowerShell trả ExitCode rỗng
    if ($pr.WaitForExit(10000)) { $pr.WaitForExit(); return $pr.ExitCode -eq 0 }
    try { $pr.Kill() } catch {}
    return $false
}
function Repair-Device {
    if ((Test-Device) -and (Set-Reverse)) { return }
    Write-Host ''
    Write-Host '  ! Mất kết nối máy đo, đang nối lại...' -ForegroundColor Yellow
    if (-not ((Wait-Boot 20) -and (Set-Reverse))) {
        if (-not (Test-Path $LdConsole)) { throw "Máy $Device mất kết nối và không thấy LDPlayer ($LdConsole) để bật lại." }
        Write-Host '  ! Máy ảo LDPlayer đã tắt -> bật lại (khoảng 30-60s)...' -ForegroundColor Yellow
        & $LdConsole quit --index 0 | Out-Null; Start-Sleep -Seconds 4
        & $LdConsole launch --index 0 | Out-Null
        if (-not (Wait-Boot 150)) { throw 'Không bật lại được LDPlayer.' }
        Start-Sleep -Seconds 15   # đợi Android chạy xong các dịch vụ khởi động rồi mới đo
        if (-not (Set-Reverse)) { throw 'adb reverse không chạy được sau khi bật lại LDPlayer.' }
    }
}
function Test-Backend {
    try { $c = New-Object Net.Sockets.TcpClient; $ok = $c.ConnectAsync('127.0.0.1', 8080).Wait(1500); $c.Close(); return $ok } catch { return $false }
}

Write-Host "Máy đo: $Device" -ForegroundColor Cyan
if (-not $ReportOnly) {
if (-not (Test-Backend)) { throw 'Backend chưa chạy ở cổng 8080 -> mở run_backend.bat, đợi "Started" rồi chạy lại.' }
# Nối máy + adb reverse (đường dự phòng tới backend); máy ảo chết / treo thì tự bật lại
Repair-Device
if (-not ((A shell pm list packages $Pkg) -match $Pkg)) { throw "Máy chưa cài app $Pkg (run_frontend.bat mục 3)" }
}

# UID của app -> đọc byte mạng THẬT từ kernel (mọi request: JSON, ảnh, header, Firebase) trước/sau mỗi lượt
$AppUid = if ($ReportOnly) { $null } elseif (((A shell dumpsys package $Pkg) -join "`n") -match 'userId=(\d+)') { $Matches[1] } else { $null }
function Get-UidRx {
    if (-not $AppUid) { return $null }
    $sum = [long]0; $seen = $false
    foreach ($l in (A shell cat /proc/net/xt_qtaguid/stats 2>$null)) {
        $c = -split $l
        if ($c.Count -gt 5 -and $c[3] -eq $AppUid -and $c[2] -eq '0x0') { $sum += [long]$c[5]; $seen = $true }
    }
    if ($seen) { return $sum } else { return $null }
}

$names = @{ dashboard = 'Khu trọ + phòng'; service = 'Hóa đơn / dịch vụ'; users = 'Khách thuê'; cards = 'Thẻ cư dân + ảnh thẻ' }
$stamp = if ($ReportOnly) { Split-Path $OutDir -Leaf } else { Get-Date -Format 'yyyy-MM-dd_HH-mm-ss' }
if (-not $OutDir) { $OutDir = Join-Path $PSScriptRoot "bench_out\$stamp" }
New-Item -ItemType Directory -Force $OutDir | Out-Null
$jsonl = Join-Path $OutDir 'runs.jsonl'

# Gửi 1 lệnh cho app (app bị tắt trước), chờ dòng [BENCH] có id tương ứng trong logcat.
function Invoke-Bench([hashtable]$extras, [int]$timeout) {
    Repair-Device
    A shell am force-stop $Pkg | Out-Null
    Start-Sleep -Milliseconds $(if ($Quick) { 1200 } else { 2000 })   # cho máy ảo lắng xuống (ghi đĩa, GC của lượt trước) trước khi bật lại
    A logcat -c | Out-Null
    $id = [guid]::NewGuid().ToString('N').Substring(0, 8)
    $args2 = @('shell', 'am', 'start', '-W', '-n', "$Pkg/.MainActivity", '--es', 'bench_id', $id)
    foreach ($k in $extras.Keys) { $args2 += @('--es', $k, "$($extras[$k])") }
    $rx0 = Get-UidRx
    $out = & $Adb -s $Device @args2 2>&1 | Out-String
    $total = if ($out -match 'TotalTime:\s*(\d+)') { [int]$Matches[1] } else { $null }
    $sw = [Diagnostics.Stopwatch]::StartNew()
    while ($sw.Elapsed.TotalSeconds -lt $timeout) {
        Start-Sleep -Milliseconds 300
        if (-not (Test-Device)) { return [pscustomobject]@{ id = $id; ok = $false; reason = 'Máy đo mất kết nối giữa lượt'; retry = $true } }
        $lines = A logcat -d -s flutter:I 2>$null
        foreach ($l in $lines) {
            $i = $l.IndexOf('[BENCH] {')
            if ($i -lt 0) { continue }
            $j = $l.Substring($i + 8) | ConvertFrom-Json
            if ($j.reason -like 'Chưa đăng nhập*') { throw 'App chưa đăng nhập: mở app trên máy, đăng nhập tài khoản CHỦ TRỌ 1 lần rồi chạy lại.' }
            if ($j.id -eq $id) {
                $j | Add-Member -NotePropertyName amTotalMs -NotePropertyValue $total -Force
                $fr = $lines | Where-Object { $_ -match '\[FRAMES\]' } | Select-Object -Last 1
                if ($fr) {
                    $fs = $fr.Substring($fr.IndexOf('[FRAMES]') + 9)
                    $j | Add-Member -NotePropertyName frames -NotePropertyValue $fs -Force
                    if ($fs -match 'raster p50=([\d.]+)') { $j | Add-Member -NotePropertyName rasterP50 -NotePropertyValue ([double]$Matches[1]) -Force }
                }
                $rx1 = Get-UidRx
                $os = if ($rx0 -ne $null -and $rx1 -ne $null) { [math]::Round(($rx1 - $rx0) / 1024, 1) } else { $null }
                $j | Add-Member -NotePropertyName osRxKb -NotePropertyValue $os -Force
                if ($script:ShotName) {
                    Start-Sleep -Milliseconds 400   # đợi dải "XONG: thấy dữ liệu sau ... ms" vẽ xong
                    $eap = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
                    try {
                        cmd /c "`"$Adb`" -s $Device shell screencap -p /sdcard/qlpt_shot.png >nul 2>&1 && `"$Adb`" -s $Device pull /sdcard/qlpt_shot.png `"$(Join-Path $ShotDir $script:ShotName)`" >nul 2>&1"
                    } catch {}
                    $ErrorActionPreference = $eap
                }
                return $j
            }
        }
        $alive = A shell pidof $Pkg
        if (-not $alive -and $sw.Elapsed.TotalSeconds -gt 5) {
            return [pscustomobject]@{ id = $id; ok = $false; reason = 'App bị tắt giữa lượt đo (crash hoặc máy thiếu RAM)'; retry = $true }
        }
    }
    return [pscustomobject]@{ id = $id; ok = $false; reason = "Quá ${timeout}s không có kết quả"; retry = $true }
}

# Cùng kế hoạch với nút trong app: lần lẻ CHƯA -> lần đầu -> mở lại; lần chẵn lần đầu -> mở lại -> CHƯA
# Lượt làm nóng (rep 0, không tính): lượt đầu tiên sau khi cài app / bật server luôn chậm bất thường
# Riêng "service" CHƯA tối ưu không làm nóng: 1 lượt đã ~85s và chính 2800 request của nó làm nóng server rồi.
# Đo nhanh: chỉ 1 lượt làm nóng (bản tối ưu, màn đầu tiên) - đủ để nạp app + server vào RAM
$warm = if ($NoWarmup) { @() } elseif ($Quick) { @(@{ screen = $Screens[0]; opt = $true; scenario = 'cold'; rep = 0 }) } else { foreach ($s in $Screens) { if ($s -ne 'service') { @{ screen = $s; opt = $false; scenario = 'none'; rep = 0 } }; @{ screen = $s; opt = $true; scenario = 'cold'; rep = 0 } } }
$plan = @($warm) + @(foreach ($r in $RepStart..($RepStart + $Reps - 1)) {
    foreach ($s in $Screens) {
        $b = @{ screen = $s; opt = $false; scenario = 'none'; rep = $r }
        $c = @{ screen = $s; opt = $true; scenario = 'cold'; rep = $r }
        $w = @{ screen = $s; opt = $true; scenario = 'warm'; rep = $r }
        if ($r % 2 -eq 1) { $b; $c; $w } else { $c; $w; $b }
    }
})

if (-not $ReportOnly) { Write-Host "Kế hoạch: $($plan.Count) lượt ($($warm.Count) lượt làm nóng không tính + $($Screens.Count) loại dữ liệu x $Reps lần x 3 tình huống)" -ForegroundColor Cyan
if (-not $NoReset) { $ok = Invoke-Bench @{ bench_action = 'reset_results' } 60 } }
$ShotDir = Join-Path $OutDir 'anh'
if ($Shots) { New-Item -ItemType Directory -Force $ShotDir | Out-Null }
function Median($vals) {
    $v = @($vals | Where-Object { $_ -ne $null } | ForEach-Object { [double]$_ } | Sort-Object)
    if ($v.Count -eq 0) { return $null }
    if ($v.Count % 2) { return $v[[math]::Floor($v.Count / 2)] }
    return ($v[$v.Count / 2 - 1] + $v[$v.Count / 2]) / 2
}
# LUẬT LOẠI LƯỢT DO MÁY ẢO (áp dụng y hệt cho CẢ 2 chế độ, không xem chỉ số tối ưu nào):
#  1. Máy nghẽn lúc bật: khung hình đầu (trước khi màn đo mở) chậm hơn trung vị > 350 ms.
#  2. GPU máy ảo kẹt ở trạng thái chậm suốt lần bật đó: raster TRUNG VỊ của lượt > 3x lượt nhanh nhất cùng nhóm
#     (cùng màn + chế độ + tình huống) và > 8 ms. Đã kiểm chứng: cùng code, cùng màn, build p50 ~0,8 ms như nhau
#     nhưng raster p50 nhảy 2,8 -> 14 ms ở MỌI khung (cả khung đơn giản) và FPS vẫn 60 -> lỗi LDPlayer, không phải app.
function Set-Rejects($rs) {
    $bootMed = Median ($rs | Where-Object { $_.ok } | ForEach-Object { $_.bootMs })
    foreach ($r in $rs) {
        if ($r.ok -and $bootMed -and $r.bootMs -gt $bootMed + 350) {
            $r.ok = $false
            $r | Add-Member -NotePropertyName reason -NotePropertyValue "Máy bị nghẽn khi bật app: khung hình đầu $($r.bootMs) ms (trung vị $bootMed ms), thấy dữ liệu $($r.openMs) ms" -Force
        }
    }
    foreach ($g in ($rs | Where-Object { $_.ok -and $_.rasterP50 } | Group-Object screenId, opt, scen)) {
        $min = ($g.Group | Measure-Object rasterP50 -Minimum).Minimum
        foreach ($r in $g.Group) {
            if ($r.rasterP50 -gt 8 -and $r.rasterP50 -gt 3 * $min) {
                $r.ok = $false
                $r | Add-Member -NotePropertyName reason -NotePropertyValue "GPU máy ảo bị kẹt chậm cả lượt: raster trung vị $($r.rasterP50) ms (lượt bình thường $min ms)" -Force
            }
        }
    }
}

function Invoke-Step($st) {
    $script:n++
    $label = "$($names[$st.screen]) - $(if ($st.opt) { "ĐÃ tối ưu ($($st.scenario))" } else { 'CHƯA tối ưu' }) - $(if ($st.rep -eq 0) { 'làm nóng (không tính)' } else { "lần $($st.rep)" })"
    Write-Host ("[{0}/{1}] {2}" -f $script:n, $script:total, $label) -NoNewline
    $script:ShotName = $null
    if ($st.scenario -eq 'cold') { Invoke-Bench @{ bench_action = 'clear_local' } 60 | Out-Null; Start-Sleep -Seconds 2 }
    if ($Shots -and $st.rep -eq $RepStart) { $script:ShotName = "$($st.screen)_$(if ($st.opt) { "toi_uu_$($st.scenario)" } else { 'chua_toi_uu' }).png" }
    $try = 0
    while ($true) {
        $res = Invoke-Bench @{ bench_action = 'run'; bench_screen = $st.screen; bench_opt = "$($st.opt)".ToLower(); bench_scenario = $st.scenario; bench_rep = $st.rep; bench_scroll = $Scroll } $TimeoutSec
        if ($res.ok -or -not $res.retry -or $try -ge $Retries) { break }
        $try++
        Write-Host "  -> hỏng ($($res.reason)), đo lại lần $try..." -ForegroundColor DarkYellow -NoNewline
        if ($st.scenario -eq 'cold') { Invoke-Bench @{ bench_action = 'clear_local' } 60 | Out-Null; Start-Sleep -Seconds 2 }
    }
    $res | Add-Member -NotePropertyName step -NotePropertyValue $label -Force
    $res | Add-Member -NotePropertyName screenId -NotePropertyValue $st.screen -Force
    $res | Add-Member -NotePropertyName opt -NotePropertyValue $st.opt -Force
    $res | Add-Member -NotePropertyName scen -NotePropertyValue $st.scenario -Force
    $res | Add-Member -NotePropertyName warm -NotePropertyValue ($st.rep -eq 0) -Force
    $res | Add-Member -NotePropertyName rep -NotePropertyValue $st.rep -Force
    ($res | ConvertTo-Json -Compress -Depth 4) | Out-File -Append -Encoding utf8 $jsonl
    $script:results += $res
    if ($res.ok) { Write-Host ("  -> thấy dữ liệu {0} ms, FPS {1}, RAM max {2} MB, {3} request, mạng thật {4} KB" -f $res.openMs, $res.avgFps, $res.maxRss, $res.netRequests, $res.osRxKb) -ForegroundColor Green }
    else { Write-Host "  -> LOẠI: $($res.reason)" -ForegroundColor Yellow }
}

if (-not $ReportOnly) {
$script:results = @()
$script:n = 0
$script:total = $plan.Count
foreach ($st in $plan) { Invoke-Step $st }

# BÙ LƯỢT: nhóm nào thiếu lượt hợp lệ (app crash, máy rớt, máy/GPU nghẽn) thì đo thêm cho đủ $Reps (tối đa 2 vòng)
for ($round = 1; $round -le $(if ($Quick) { 1 } else { 2 }); $round++) {
    $chk = @($script:results | Where-Object { -not $_.warm } | ForEach-Object { $_.PSObject.Copy() })
    Set-Rejects $chk
    $extra = @()
    foreach ($s in $Screens) {
        foreach ($m in @(@{ opt = $false; scenario = 'none' }, @{ opt = $true; scenario = 'cold' }, @{ opt = $true; scenario = 'warm' })) {
            $grp = @($chk | Where-Object { $_.screenId -eq $s -and $_.opt -eq $m.opt -and $_.scen -eq $m.scenario })
            $miss = $Reps - @($grp | Where-Object { $_.ok }).Count
            $last = ($grp | ForEach-Object { [int]$_.rep } | Measure-Object -Maximum).Maximum
            for ($k = 1; $k -le $miss; $k++) { $extra += @{ screen = $s; opt = $m.opt; scenario = $m.scenario; rep = [int]$last + $k } }
        }
    }
    if (-not $extra.Count) { break }
    Write-Host "Bù $($extra.Count) lượt bị loại để đủ $Reps lượt hợp lệ mỗi nhóm (vòng $round)..." -ForegroundColor Cyan
    $script:total += $extra.Count
    foreach ($st in $extra) { Invoke-Step $st }
}
A shell am force-stop $Pkg | Out-Null
}

$script:ShotName = $null
# ------------------------------------------------------------------ Tổng hợp
$metrics = @(
    @{ k = 'openMs'; n = 'Bật app tới khi THẤY DỮ LIỆU (ms)'; low = $true; tol = 150 },
    @{ k = 'bootMs'; n = 'Bật app tới khung hình đầu (ms) – đối chứng'; low = $true; tol = 150; ctl = $true },
    @{ k = 'amTotalMs'; n = 'am start TotalTime (ms) – đối chứng'; low = $true; tol = 150; ctl = $true },
    @{ k = 'worstMs'; n = 'Khung hình chậm nhất (ms)'; low = $true; tol = 20 },
    @{ k = 'avgFps'; n = 'FPS trung bình khi cuộn (chỉ pha cuộn)'; low = $false; tol = 3 },
    @{ k = 'minFps'; n = 'FPS thấp nhất'; low = $false; tol = 3 },
    @{ k = 'jankPct'; n = 'Khung hình giật (%)'; low = $true; tol = 1 },
    @{ k = 'maxRss'; n = 'RAM cao nhất (MB)'; low = $true; tol = 15 },
    @{ k = 'avgRss'; n = 'RAM trung bình (MB)'; low = $true; tol = 15 },
    @{ k = 'maxImageMb'; n = 'RAM ảnh cao nhất (MB)'; low = $true; tol = 1 },
    @{ k = 'osRxKb'; n = 'Dữ liệu nhận - PC đọc kernel theo UID (KB)'; low = $true; tol = 20 },
    @{ k = 'netKb'; n = 'Dữ liệu nhận - app đo bằng TrafficStats (KB)'; low = $true; tol = 20 },
    @{ k = 'netRequests'; n = 'Số request tới server'; low = $true; tol = 1 },
    @{ k = 'itemBuilds'; n = 'Số dòng build khi mở màn hình'; low = $true; tol = 5 },
    @{ k = 'updateBuilds'; n = 'Sửa 1 dòng: số dòng phải build lại'; low = $true; tol = 1 },
    @{ k = 'updateMs'; n = 'Sửa 1 dòng: thời gian tới khi vẽ xong (ms)'; low = $true; tol = 5 }
)
# Tổng hợp từ TOÀN BỘ runs.jsonl của thư mục (gộp cả các lần chạy trước vào cùng thư mục)
$results = @(Get-Content -Encoding utf8 $jsonl | Where-Object { $_.Trim() } | ForEach-Object { $_.TrimStart([char]0xFEFF) | ConvertFrom-Json })
$results = @($results | Where-Object { -not $_.warm })   # bỏ lượt làm nóng khỏi tổng hợp
foreach ($r in $results) {
    # Thời gian build trên UI thread (FrameTiming) – bằng chứng cho Isolate / lazy build
    if ($r.frames -match 'build p50=([\d.]+) p90=([\d.]+) p99=([\d.]+) max=([\d.]+)') {
        $r | Add-Member -NotePropertyName buildP99 -NotePropertyValue ([double]$Matches[3]) -Force
        $r | Add-Member -NotePropertyName buildMax -NotePropertyValue ([double]$Matches[4]) -Force
    }
}
$Screens = @('dashboard', 'service', 'users', 'cards' | Where-Object { $results.screenId -contains $_ })
Set-Rejects $results
$good = @($results | Where-Object { $_.ok })
$md = New-Object System.Text.StringBuilder
[void]$md.AppendLine("# Kết quả đo trên app thật – $stamp")
[void]$md.AppendLine()
$devInfo = if ($Device) { try { "$Device ($((A shell getprop ro.product.model).Trim()), Android $((A shell getprop ro.build.version.release).Trim()))" } catch { $Device } } else { '(tạo lại từ runs.jsonl)' }
[void]$md.AppendLine("Máy: $devInfo. Mỗi lượt: force-stop app rồi bật lại. Dữ liệu thật từ server. Ô = trung vị của n lượt hợp lệ.")
[void]$md.AppendLine("Dòng **đối chứng** = đo từ lúc tạo process tới khung hình đầu, TRƯỚC khi màn hình đo được mở -> không phụ thuộc tối ưu, chỉ để chứng minh 2 chế độ khởi động như nhau (chênh lệch = nhiễu máy ảo).")
[void]$md.AppendLine("Hợp lệ: $($good.Count)/$($results.Count) lượt. Chỉ số cả 2 chế độ đều 0 bị ẩn. Ngưỡng nhiễu: chênh ít hơn ngưỡng hoặc dưới 10% = tương đương.")
[void]$md.AppendLine()
# So sánh 2 nhóm lượt -> trung vị + kết luận. TẤT CẢ kết luận trong báo cáo đều đi qua hàm này (không viết tay).
function Get-Group($s, $g) {
    if ($g -eq 'none') { return @($good | Where-Object { $_.screenId -eq $s -and -not $_.opt }) }
    return @($good | Where-Object { $_.screenId -eq $s -and $_.opt -and $_.scen -eq $g })
}
function Compare-Metric($bef, $aft, $k, [bool]$low, [double]$tol) {
    $b = Median ($bef | ForEach-Object { $_.$k }); $a = Median ($aft | ForEach-Object { $_.$k })
    if ($b -eq $null -or $a -eq $null) { return $null }
    $imp = if ($low) { $b - $a } else { $a - $b }
    $gain = if ($low) { if ($a -le 0) { [double]::PositiveInfinity } else { $b / $a } } else { if ($b -le 0) { [double]::PositiveInfinity } else { $a / $b } }
    $r = @{ b = $b; a = $a; nb = $bef.Count; na = $aft.Count; better = $false; worse = $false; ceil = $false; gain = $gain }
    $d = $a - $b
    $ds = if ($d -ge 0) { '+' + [math]::Round($d, 1) } else { [string][math]::Round($d, 1) }
    if ($imp -gt $tol -and $gain -ge 1.1) {
        $r.better = $true
        $r.text = if ([double]::IsInfinity($gain)) { 'giảm về 0' } elseif ($gain -ge 1.95) { 'tốt hơn ×{0:0.0}' -f $gain } else { 'tốt hơn {0:0}%' -f ((1 - 1 / $gain) * 100) }
    } elseif (-$imp -gt $tol -and $gain -le 0.9) {
        $r.worse = $true
        $r.text = if ($gain -le 0) { '⚠ KÉM hơn' } else { '⚠ KÉM hơn ×{0:0.0}' -f (1 / $gain) }
    } elseif ($k -in 'avgFps', 'minFps' -and $b -ge 55 -and $a -ge 55) { $r.ceil = $true; $r.text = "cả 2 đạt trần ~60 FPS (màn 60Hz), chênh $ds" }
    elseif ($k -eq 'jankPct' -and $b -le 0.5 -and $a -le 0.5) { $r.ceil = $true; $r.text = 'cả 2 ≈ 0% giật' }
    elseif ($k -eq 'worstMs' -and $b -le 20 -and $a -le 20) { $r.ceil = $true; $r.text = "cả 2 ≤ 20 ms (mượt), chênh $ds" }
    elseif ([math]::Abs($d) -lt 0.05) { $r.text = 'bằng nhau' }
    else { $r.text = "tương đương (chênh $ds, ngưỡng nhiễu ±$tol)" }
    return $r
}
$regs = @()
$cntBetter = 0; $cntSame = 0; $cntWorse = 0; $cntCeil = 0
foreach ($s in $Screens) {
    $bef = @($good | Where-Object { $_.screenId -eq $s -and -not $_.opt })
    foreach ($sc in @('warm', 'cold')) {
        $aft = @($good | Where-Object { $_.screenId -eq $s -and $_.opt -and $_.scen -eq $sc })
        $scName = if ($sc -eq 'warm') { 'mở lại app (đã có dữ liệu lưu)' } else { 'lần đầu (máy chưa lưu dữ liệu)' }
        [void]$md.AppendLine("## $($names[$s]) · $scName")
        [void]$md.AppendLine()
        if ($bef.Count -eq 0 -or $aft.Count -eq 0) { [void]$md.AppendLine('_Thiếu lượt hợp lệ để so sánh._'); [void]$md.AppendLine(); continue }
        [void]$md.AppendLine("| Chỉ số | Chưa tối ưu (n=$($bef.Count)) | Đã tối ưu (n=$($aft.Count)) | Kết quả |")
        [void]$md.AppendLine('|---|---|---|---|')
        foreach ($m in $metrics) {
            $c = Compare-Metric $bef $aft $m.k $m.low $m.tol
            if ($c -eq $null) { continue }
            if ([math]::Abs($c.b) -lt 0.05 -and [math]::Abs($c.a) -lt 0.05) { continue }
            $verdict = $c.text
            if ($m.ctl) { $verdict = 'đối chứng (đo TRƯỚC khi code tối ưu chạy)' }
            elseif ($c.worse) { $cntWorse++; $regs += "$($names[$s]) · ${scName}: $($m.n) $([math]::Round($c.b,1)) → $([math]::Round($c.a,1))" }
            elseif ($c.better) { $cntBetter++ } elseif ($c.ceil) { $cntCeil++ } else { $cntSame++ }
            [void]$md.AppendLine(('| {0} | {1} | {2} | {3} |' -f $m.n, [math]::Round($c.b, 1), [math]::Round($c.a, 1), $verdict))
        }
        [void]$md.AppendLine()
        [void]$md.AppendLine("Từng lượt, thấy dữ liệu (ms): CHƯA $(($bef | Sort-Object rep | ForEach-Object { $_.openMs }) -join ' / ') · ĐÃ $(($aft | Sort-Object rep | ForEach-Object { $_.openMs }) -join ' / ')")
        [void]$md.AppendLine()
    }
}
# ------------------------------------------------------------------ CÁC ĐIỂM ĐÃ TỐI ƯU (tự sinh từ số đo)
# Mỗi kỹ thuật: mô tả CƠ CHẾ (cố định, = code) + BẰNG CHỨNG lấy từ các lượt đo của CHÍNH lần chạy này.
# Kết luận "đo được tác dụng / không thấy khác biệt / KÉM hơn" do Compare-Metric quyết định, không viết sẵn.
# none = CHƯA tối ưu, cold = ĐÃ tối ưu lần đầu (máy trống), warm = ĐÃ tối ưu mở lại app
$gName = @{ none = 'chưa tối ưu'; cold = 'tối ưu, lần đầu'; warm = 'tối ưu, mở lại' }
$techs = @(
    @{ t = 'ListView.builder – chỉ build dòng đang hiện (lazy render)'; flag = 'listBuilder'
       code = 'lib/Source/scr/Common/PagedListView.dart, Manage_User_Screen.dart, Dashboard_Properti_Screen.dart, ServiceRoomScreen.dart'
       how = 'Bản cũ: Column + SingleChildScrollView build + layout + giữ trong RAM TẤT CẢ dòng ngay khi mở màn. Bản mới: ListView.builder chỉ build các dòng đang nằm trên màn hình (+ vùng đệm nhỏ), cuộn tới đâu build tới đó, dòng ra khỏi màn được thu hồi.'
       ev = @(
        @{ s = 'users'; f = 'none'; to = 'warm'; k = 'itemBuilds'; n = 'Số dòng build khi mở màn'; low = $true; tol = 5 },
        @{ s = 'cards'; f = 'none'; to = 'warm'; k = 'itemBuilds'; n = 'Số dòng build khi mở màn'; low = $true; tol = 5 },
        @{ s = 'dashboard'; f = 'none'; to = 'warm'; k = 'itemBuilds'; n = 'Số dòng build khi mở màn'; low = $true; tol = 5 },
        @{ s = 'users'; f = 'none'; to = 'warm'; k = 'avgRss'; n = 'RAM trung bình (MB)'; low = $true; tol = 15 },
        @{ s = 'cards'; f = 'none'; to = 'warm'; k = 'avgRss'; n = 'RAM trung bình (MB)'; low = $true; tol = 15 },
        @{ s = 'users'; f = 'none'; to = 'warm'; k = 'avgFps'; n = 'FPS khi cuộn'; low = $false; tol = 3 },
        @{ s = 'users'; f = 'none'; to = 'warm'; k = 'jankPct'; n = 'Khung hình giật (%)'; low = $true; tol = 1 },
        @{ s = 'users'; f = 'none'; to = 'warm'; k = 'buildP99'; n = 'Thời gian build UI p99 khi cuộn (ms)'; low = $true; tol = 1 }) },
    @{ t = 'ScrollController load-more – phân trang khi cuộn'; flag = 'paging'
       code = 'lib/Source/scr/Common/PagedListView.dart (_onScroll, _loadMore: còn 400px tới cuối thì tải trang kế, 20 dòng/trang)'
       how = 'Bản cũ tải + dựng toàn bộ dữ liệu ngay khi mở. Bản mới chỉ lấy trang đầu, trang sau chỉ tải khi người dùng cuộn gần cuối -> màn hiện sớm hơn, ít ảnh/dữ liệu phải xử lý lúc mở.'
       ev = @(
        @{ s = 'users'; f = 'none'; to = 'cold'; k = 'openMs'; n = 'Bật app tới khi thấy dữ liệu (ms)'; low = $true; tol = 150 },
        @{ s = 'cards'; f = 'none'; to = 'cold'; k = 'openMs'; n = 'Bật app tới khi thấy dữ liệu (ms)'; low = $true; tol = 150 },
        @{ s = 'cards'; f = 'none'; to = 'cold'; k = 'netRequests'; n = 'Số request (dữ liệu + ảnh)'; low = $true; tol = 1 }) },
    @{ t = 'ValueNotifier cho từng item – chỉ vẽ lại dòng thay đổi'; flag = 'itemNotifier'
       code = 'lib/Source/scr/Common/PagedListView.dart (ValueNotifier + ValueListenableBuilder mỗi dòng); ServiceRoomScreen._cachedRoomTile (dòng không đổi -> dùng lại widget cũ)'
       how = 'Bản cũ: 1 dòng đổi -> setState cả màn -> build lại mọi dòng. Bản mới: mỗi dòng nghe ValueNotifier riêng, chỉ vẽ lại đúng dòng đổi. Đo: sau pha cuộn, tool báo 1 thẻ vừa đổi dữ liệu (như khi khóa/mở thẻ), đếm số dòng phải build lại + thời gian tới khi khung hình vẽ xong.'
       ev = @(
        @{ s = 'cards'; f = 'none'; to = 'warm'; k = 'updateBuilds'; n = 'Sửa 1 thẻ (vd khóa thẻ): số dòng build lại'; low = $true; tol = 1 },
        @{ s = 'cards'; f = 'none'; to = 'warm'; k = 'updateMs'; n = 'Sửa 1 thẻ: thời gian tới khi vẽ xong (ms)'; low = $true; tol = 5 },
        @{ s = 'cards'; f = 'none'; to = 'cold'; k = 'updateBuilds'; n = 'Sửa 1 thẻ: số dòng build lại (lần đầu)'; low = $true; tol = 1 }) },
    @{ t = 'compute() – parse JSON ở Isolate nền'; flag = 'isolateJson'
       code = 'lib/Source/api/JsonIsolate.dart, gọi tại chỗ jsonDecode trong SyncedApi._fetch / các *API.dart'
       how = 'Bản cũ: jsonDecode chạy trên UI thread -> JSON lớn làm đứng khung hình. Bản mới: payload >= 16KB parse bằng compute() ở isolate khác, UI thread rảnh để vẽ; payload nhỏ parse luôn (tạo isolate tốn hơn chính việc parse).'
       ev = @(
        @{ s = 'service'; f = 'none'; to = 'cold'; k = 'worstMs'; n = 'Khung hình chậm nhất (ms)'; low = $true; tol = 5 },
        @{ s = 'users'; f = 'none'; to = 'cold'; k = 'worstMs'; n = 'Khung hình chậm nhất (ms)'; low = $true; tol = 5 },
        @{ s = 'cards'; f = 'none'; to = 'cold'; k = 'worstMs'; n = 'Khung hình chậm nhất (ms)'; low = $true; tol = 5 }) },
    @{ t = 'Gộp request – sửa lỗi N+1 (1 API cho mọi phòng)'; flag = 'batchApi'
       code = 'lib/Source/api/ServiceRoom/ServiceRoomAPI.dart getAllBillingStatus() -> GET .../billing-status'
       how = 'Bản cũ gọi 1 request trạng thái hóa đơn cho TỪNG phòng đang thuê, nối tiếp nhau. Bản mới gọi 1 request trả về trạng thái của tất cả phòng.'
       ev = @(
        @{ s = 'service'; f = 'none'; to = 'cold'; k = 'netRequests'; n = 'Số request tới server'; low = $true; tol = 1 },
        @{ s = 'service'; f = 'none'; to = 'cold'; k = 'openMs'; n = 'Bật app tới khi thấy dữ liệu (ms)'; low = $true; tol = 150 },
        @{ s = 'service'; f = 'none'; to = 'cold'; k = 'osRxKb'; n = 'Dữ liệu nhận (KB, kernel)'; low = $true; tol = 20 }) },
    @{ t = 'ETag (HTTP 304) + database phụ SQLite'; flag = 'etagLocalDb'
       code = 'lib/Source/api/SyncedApi.dart (peek, _fetch, _whenIdle, _protect), lib/Source/local/LocalDb.dart (warmUp lúc khởi động)'
       how = 'Mở màn: đọc bản đã lưu trong SQLite để vẽ ngay, đồng thời hỏi server kèm If-None-Match. Không đổi -> server trả 304 không có body -> khỏi tải + parse lại. Ghi SQLite hoãn tới lúc UI rảnh. Response có SĐT/email/CCCD được mã hóa AES-256 (khóa theo phiên đăng nhập, chỉ trong RAM) trước khi ghi, nên vẫn giữ được ETag. Bằng chứng = so ĐÃ tối ưu lần đầu (máy trống) với mở lại app (đã có dữ liệu lưu).'
       ev = @(
        @{ s = 'service'; f = 'cold'; to = 'warm'; k = 'openMs'; n = 'Bật app tới khi thấy dữ liệu (ms)'; low = $true; tol = 150 },
        @{ s = 'service'; f = 'cold'; to = 'warm'; k = 'osRxKb'; n = 'Dữ liệu nhận (KB, kernel)'; low = $true; tol = 20 },
        @{ s = 'dashboard'; f = 'cold'; to = 'warm'; k = 'openMs'; n = 'Bật app tới khi thấy dữ liệu (ms)'; low = $true; tol = 150 },
        @{ s = 'users'; f = 'cold'; to = 'warm'; k = 'openMs'; n = 'Bật app tới khi thấy dữ liệu (ms)'; low = $true; tol = 150 },
        @{ s = 'dashboard'; f = 'cold'; to = 'warm'; k = 'osRxKb'; n = 'Dữ liệu nhận (KB, kernel)'; low = $true; tol = 20 },
        @{ s = 'users'; f = 'cold'; to = 'warm'; k = 'osRxKb'; n = 'Dữ liệu nhận (KB, kernel)'; low = $true; tol = 20 }) },
    @{ t = 'cached_network_image + ảnh nén + memCacheWidth/memCacheHeight'; flag = 'imageDiskCache + imageResize'
       code = 'lib/Source/cache/AppNetworkImage.dart, AppCacheManager.dart'
       how = 'Ảnh lưu ra đĩa (tải 1 lần); xin server bản thu nhỏ thay vì ảnh gốc; memCacheWidth/Height = kích thước hiển thị x devicePixelRatio nên ảnh chỉ được giải mã đúng cỡ đang vẽ -> ít byte mạng, ít RAM ảnh.'
       ev = @(
        @{ s = 'cards'; f = 'none'; to = 'warm'; k = 'osRxKb'; n = 'Dữ liệu nhận (KB, kernel)'; low = $true; tol = 20 },
        @{ s = 'cards'; f = 'none'; to = 'warm'; k = 'maxImageMb'; n = 'RAM ảnh cao nhất (MB)'; low = $true; tol = 1 },
        @{ s = 'cards'; f = 'none'; to = 'warm'; k = 'maxRss'; n = 'RAM cao nhất (MB)'; low = $true; tol = 15 },
        @{ s = 'cards'; f = 'cold'; to = 'warm'; k = 'osRxKb'; n = 'Dữ liệu nhận lần đầu -> mở lại (KB)'; low = $true; tol = 5 }) }
)
$tm = New-Object System.Text.StringBuilder
[void]$tm.AppendLine('## Các điểm đã tối ưu – bằng chứng tự tính từ lần đo này')
[void]$tm.AppendLine()
[void]$tm.AppendLine('Mỗi kỹ thuật = 1 công tắc trong lib/Source/perf/PerfFlags.dart, 2 chế độ chạy CÙNG 1 APK. Số trong bảng là trung vị các lượt hợp lệ của lần chạy này; dòng "Kết luận" do tool tính, đo lại sẽ ra số mới.')
[void]$tm.AppendLine()
$techSum = @()
$allWins = @()
$i = 0
foreach ($t in $techs) {
    $i++
    [void]$tm.AppendLine("### $i. $($t.t)")
    [void]$tm.AppendLine()
    [void]$tm.AppendLine("- **Code:** $($t.code) (công tắc $($t.flag))")
    [void]$tm.AppendLine("- **Cơ chế:** $($t.how)")
    [void]$tm.AppendLine()
    [void]$tm.AppendLine('| Màn | Chỉ số | So sánh | Trước | Sau | Kết quả |')
    [void]$tm.AppendLine('|---|---|---|---|---|---|')
    $wins = @(); $worse = @(); $rows = 0
    foreach ($e in $t.ev) {
        if ($Screens -notcontains $e.s) { continue }
        $c = Compare-Metric (Get-Group $e.s $e.f) (Get-Group $e.s $e.to) $e.k $e.low $e.tol
        if ($c -eq $null) { continue }
        $rows++
        [void]$tm.AppendLine(('| {0} | {1} | {2} → {3} | {4} | {5} | {6} |' -f $names[$e.s], $e.n, $gName[$e.f], $gName[$e.to], [math]::Round($c.b, 1), [math]::Round($c.a, 1), $c.text))
        if ($c.better) { $allWins += [pscustomobject]@{ gain = $(if ([double]::IsInfinity($c.gain)) { 1e9 } else { $c.gain }); line = "**$($c.text)** – $($names[$e.s]): $($e.n) $([math]::Round($c.b,1)) → $([math]::Round($c.a,1)) ($($gName[$e.f]) → $($gName[$e.to]); kỹ thuật: $($t.t -replace ' –.*$',''))" } }
        if ($c.better) { $wins += "$($names[$e.s]): $($e.n) $([math]::Round($c.b,1)) → $([math]::Round($c.a,1)) ($($c.text))" }
        if ($c.worse) { $worse += "$($names[$e.s]): $($e.n) $([math]::Round($c.b,1)) → $([math]::Round($c.a,1))" }
    }
    [void]$tm.AppendLine()
    if ($rows -eq 0) { $concl = 'Lần chạy này không đo màn hình liên quan -> chưa có số.' }
    elseif ($worse.Count) { $concl = "⚠ Có chỉ số KÉM hơn: $($worse -join '; ')." }
    elseif ($wins.Count) { $concl = "✔ Đo được tác dụng ($($wins.Count)/$rows chỉ số vượt ngưỡng nhiễu): " + ($wins -join '; ') + '.' }
    else { $concl = "Không có chỉ số nào chênh vượt ngưỡng nhiễu ở lần đo này ($rows chỉ số tương đương)." }
    [void]$tm.AppendLine("**Kết luận:** $concl")
    [void]$tm.AppendLine()
    $st = if ($rows -eq 0) { 'chưa đo' } elseif ($worse.Count) { '⚠ có chỉ số kém hơn' } elseif ($wins.Count) { "✔ $($wins.Count)/$rows chỉ số tốt hơn rõ" } else { 'tương đương' }
    $techSum += "| $i. $($t.t) | $st |"
}
[void]$tm.AppendLine('### 8. Chính sách lưu ảnh (90 ngày / đổi chủ 30 ngày / versioning)')
[void]$tm.AppendLine()
[void]$tm.AppendLine('- **Code:** lib/Source/cache/MediaCachePolicy.dart. Tối ưu dung lượng + bảo mật, không đo bằng FPS/RAM: kiểm chứng bằng integration_test/media_policy_test.dart (run_frontend.bat mục 7, tua đồng hồ chính sách).')
[void]$tm.AppendLine()

$total3 = $cntBetter + $cntSame + $cntWorse + $cntCeil
$regTxt = if ($regs.Count) { "**⚠ Chỉ số bản tối ưu kém hơn:**`n" + (($regs | ForEach-Object { "- $_" }) -join "`n") + "`n`n" } else { '' }
$topWins = @($allWins | Sort-Object gain -Descending | ForEach-Object { $_.line } | Select-Object -Unique)
$winTxt = if ($topWins.Count) { "## Lợi ích đo được (xếp theo mức cải thiện, lớn nhất ở trên)`n`n" + (($topWins | ForEach-Object { "1. $_" }) -join "`n") + "`n`n" } else { '' }
$head = $winTxt + "## Kết luận (tự tính từ $($good.Count) lượt đo hợp lệ)`n`n" +
    "So $total3 cặp chỉ số CHƯA tối ưu ↔ ĐÃ tối ưu: **tốt hơn rõ $cntBetter**, cả 2 đã đạt trần (60 FPS / 0% giật - không thể tốt hơn) $cntCeil, tương đương (chênh nhỏ hơn ngưỡng nhiễu) $cntSame, **kém hơn $cntWorse**.`n`n" +
    $regTxt + "| Kỹ thuật | Kết quả lần đo này |`n|---|---|`n" + ($techSum -join "`n") +
    "`n`nChi tiết từng kỹ thuật ở mục **Các điểm đã tối ưu**, bảng đầy đủ từng màn ở cuối."

$bad = @($results | Where-Object { -not $_.ok })
$tail = if ($bad.Count) { "`n## Lượt bị loại`n`n" + (($bad | ForEach-Object { "- $($_.step): $($_.reason)" }) -join "`n") } else { '' }
$body = $md.ToString()
$cut = $body.IndexOf('## ')
$text = $body.Substring(0, $cut) + $head + "`r`n`r`n" + $tm.ToString() + "## Bảng đầy đủ từng màn`r`n`r`n" + ($body.Substring($cut) -replace '(?m)^## ', '### ') + $tail
$mdPath = Join-Path $OutDir 'KET_QUA.md'
$text | Out-File -Encoding utf8 $mdPath
$results | Select-Object step, ok, reason, openMs, bootMs, amTotalMs, avgFps, minFps, jankPct, worstMs, maxRss, avgRss, maxImageMb, osRxKb, netKb, netRequests, itemBuilds |
    Export-Csv -NoTypeInformation -Encoding utf8 (Join-Path $OutDir 'runs.csv')
Write-Host ''
Write-Host $text
# ------------------------------------------------------------------ LỊCH SỬ CÁC LẦN ĐO (mới nhất ở trên)
if (-not $ReportOnly) {
    @{ reps = $Reps; scroll = $Scroll; quick = [bool]$Quick; screens = ($Screens -join ','); seconds = [int]$swAll.Elapsed.TotalSeconds } |
        ConvertTo-Json -Compress | Out-File -Encoding utf8 (Join-Path $OutDir 'meta.json')
}
$root = Split-Path $OutDir -Parent
$hist = New-Object System.Text.StringBuilder
[void]$hist.AppendLine('# Lịch sử các lần đo (mới nhất ở trên)')
[void]$hist.AppendLine()
[void]$hist.AppendLine('Tự tạo lại sau mỗi lần chạy tools\real_bench.ps1. Mỗi dòng = 1 thư mục kết quả; số liệu đọc từ KET_QUA.md của thư mục đó.')
[void]$hist.AppendLine()
[void]$hist.AppendLine('| Ngày giờ đo | Kiểu | Màn | Lặp | Lượt hợp lệ | Tốt hơn rõ | Đạt trần | Tương đương | Kém hơn | Thời gian chạy | Báo cáo |')
[void]$hist.AppendLine('|---|---|---|---|---|---|---|---|---|---|---|')
$dirs = Get-ChildItem $root -Directory | Where-Object { $_.Name -match '^\d{4}-\d{2}-\d{2}_\d{2}-\d{2}-\d{2}$' -and (Test-Path (Join-Path $_.FullName 'KET_QUA.md')) } | Sort-Object Name -Descending
foreach ($d in $dirs) {
    $k = Get-Content -Raw -Encoding utf8 (Join-Path $d.FullName 'KET_QUA.md')
    $when = [datetime]::ParseExact($d.Name, 'yyyy-MM-dd_HH-mm-ss', $null).ToString('dd/MM/yyyy HH:mm:ss')
    $valid = if ($k -match 'Hợp lệ: (\d+/\d+)') { $Matches[1] } else { '?' }
    $better = if ($k -match 'tốt hơn rõ (\d+)') { $Matches[1] } else { '?' }
    $ceil = if ($k -match 'đạt trần \([^)]*\) (\d+)') { $Matches[1] } else { '-' }
    $same = if ($k -match 'tương đương \(chênh nhỏ hơn ngưỡng nhiễu\) (\d+)') { $Matches[1] } else { '?' }
    $worse = if ($k -match 'kém hơn (\d+)') { $Matches[1] } else { '?' }
    $mf = Join-Path $d.FullName 'meta.json'
    $m = if (Test-Path $mf) { Get-Content -Raw -Encoding utf8 $mf | ConvertFrom-Json } else { $null }
    $kind = if ($m -eq $null) { '?' } elseif ($m.quick) { 'nhanh' } else { 'đầy đủ' }
    $scr = if ($m) { (($m.screens -split ',') | ForEach-Object { $names[$_] }) -join ', ' } else { '?' }
    $rp = if ($m) { $m.reps } else { '?' }
    $dur = if ($m) { '{0}m{1:00}s' -f [math]::Floor($m.seconds / 60), ($m.seconds % 60) } else { '?' }
    [void]$hist.AppendLine("| $when | $kind | $scr | $rp | $valid | $better | $ceil | $same | $worse | $dur | [KET_QUA]($($d.Name)/KET_QUA.md) |")
}
$hist.ToString() | Out-File -Encoding utf8 (Join-Path $root 'LICH_SU.md')
Write-Host "`nĐã lưu: $OutDir" -ForegroundColor Cyan
Write-Host "Lịch sử mọi lần đo (mới nhất ở trên): $(Join-Path $root 'LICH_SU.md')  -  thời gian chạy lần này: $([int]$swAll.Elapsed.TotalMinutes) phút $($swAll.Elapsed.Seconds) giây" -ForegroundColor Cyan
Write-Host 'Kết quả cũng đã lưu trong app: Hồ sơ > Hiệu năng & Demo > Đo trên app thật (có biểu đồ).'

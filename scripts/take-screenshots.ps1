# 生成运行截图（docs/screenshots）
# 依赖：backend 已启动（8080）、frontend/dist 已构建、shot-server.mjs 已启动（4180）
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$outDir = Join-Path $root "docs\screenshots"
$profileRoot = Join-Path $root ".tmp-shots"
New-Item -ItemType Directory -Force -Path $outDir, $profileRoot | Out-Null

$edge = "C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"
$base = "http://127.0.0.1:4180/"

function Login($user, $pwd) {
    $tmp = Join-Path $env:TEMP ("login-" + $user + ".json")
    [IO.File]::WriteAllText($tmp, (@{username = $user; password = $pwd} | ConvertTo-Json), [Text.UTF8Encoding]::new($false))
    $out = Join-Path $env:TEMP ("login-" + $user + ".out")
    & curl.exe -s -o $out -X POST "http://127.0.0.1:8080/api/auth/login" -H "Content-Type: application/json; charset=utf-8" --data-binary "@$tmp" | Out-Null
    # 用 UTF-8 读响应，避免 PowerShell 5.1 把中文按 Latin-1 解码成乱码
    $r = [IO.File]::ReadAllText($out, [Text.UTF8Encoding]::new($false)) | ConvertFrom-Json
    if ($r.code -ne 0) { throw "登录失败：$user $($r.message)" }
    return $r.data
}

Write-Host "[shots] 登录演示账号 ..."
$student = Login "t01" "123456"
$admin = Login "admin" "123456"

$shots = @(
    @{file = "01-login.png";            token = "";                user = "";                                   hash = "/login";           wait = 1200},
    @{file = "02-devices.png";          token = $student.token;    user = ($student.user | ConvertTo-Json -Compress); hash = "/devices";    wait = 2600},
    @{file = "03-device-detail.png";    token = $student.token;    user = ($student.user | ConvertTo-Json -Compress); hash = "/devices/1";  wait = 3000},
    @{file = "04-my-reservations.png";  token = $student.token;    user = ($student.user | ConvertTo-Json -Compress); hash = "/my";         wait = 2800},
    @{file = "05-notifications.png";    token = $student.token;    user = ($student.user | ConvertTo-Json -Compress); hash = "/notifications"; wait = 2400},
    @{file = "06-admin-dashboard.png";  token = $admin.token;      user = ($admin.user | ConvertTo-Json -Compress);   hash = "/admin/dashboard"; wait = 3000},
    @{file = "07-admin-approvals.png";  token = $admin.token;      user = ($admin.user | ConvertTo-Json -Compress);   hash = "/admin/approvals"; wait = 2600},
    @{file = "08-admin-devices.png";    token = $admin.token;      user = ($admin.user | ConvertTo-Json -Compress);   hash = "/admin/devices";   wait = 2600},
    @{file = "09-admin-repairs.png";    token = $admin.token;      user = ($admin.user | ConvertTo-Json -Compress);   hash = "/admin/repairs";   wait = 2800},
    @{file = "10-admin-maintenance.png";token = $admin.token;      user = ($admin.user | ConvertTo-Json -Compress);   hash = "/admin/maintenance"; wait = 2600},
    @{file = "11-admin-appeals.png";    token = $admin.token;      user = ($admin.user | ConvertTo-Json -Compress);   hash = "/admin/appeals";   wait = 2600},
    @{file = "12-admin-users.png";      token = $admin.token;      user = ($admin.user | ConvertTo-Json -Compress);   hash = "/admin/users";     wait = 2800},
    @{file = "13-admin-policies.png";   token = $admin.token;      user = ($admin.user | ConvertTo-Json -Compress);   hash = "/admin/policies";  wait = 2600},
    @{file = "14-admin-audit.png";      token = $admin.token;      user = ($admin.user | ConvertTo-Json -Compress);   hash = "/admin/audit";     wait = 2600}
)

$i = 0
foreach ($s in $shots) {
    $i++
    $png = Join-Path $outDir $s.file
    if (Test-Path $png) { Remove-Item $png -Force }
    $profile = Join-Path $profileRoot ("p" + $i)
    if (Test-Path $profile) { Remove-Item $profile -Recurse -Force -ErrorAction SilentlyContinue }
    New-Item -ItemType Directory -Force -Path $profile | Out-Null

    $q = ""
    if ($s.token) {
        $q = "?token=" + [uri]::EscapeDataString($s.token) + "&user=" + [uri]::EscapeDataString($s.user)
    } else {
        $q = "?token=&user="
    }
    $url = "$base$q#$($s.hash)"

    $args = @(
        "--headless=new", "--no-sandbox", "--disable-gpu", "--disable-crash-reporter",
        "--disable-breakpad", "--no-first-run", "--hide-scrollbars",
        "--window-size=1440,900", "--force-device-scale-factor=1",
        "--virtual-time-budget=$($s.wait)",
        "--user-data-dir=$profile",
        "--screenshot=$png",
        $url
    )
    $p = Start-Process -FilePath $edge -ArgumentList $args -PassThru -Wait -WindowStyle Hidden
    $ok = Test-Path $png
    Write-Host ("[{0}/{1}] {2} -> {3}" -f $i, $shots.Count, $s.file, $(if ($ok) { "OK" } else { "FAIL(exit=$($p.ExitCode))" }))
}

Write-Host "[shots] 完成，输出目录：$outDir"

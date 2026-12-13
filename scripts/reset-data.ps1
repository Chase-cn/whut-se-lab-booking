# 重置演示数据：删库 -> 重启后端 -> 按固定种子重建整套演示数据
#
# 演示过程中新增的预约、通知、改过的策略、扣掉的信用分都会写进数据库，
# 需要回到“原始丰富数据”时执行本脚本即可（种子固定，每次重建的规模和分布基本一致）。
#
# 用法：
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts\reset-data.ps1
#   powershell -File scripts\reset-data.ps1 -Force          # 跳过确认
#   powershell -File scripts\reset-data.ps1 -KeepBackend    # 只删库，不重启后端（下次启动时自动重建）
#   powershell -File scripts\reset-data.ps1 -Rebuild        # 先重新打包后端再重置
#
# 前置：MySQL 已安装（默认 C:\Program Files\MySQL\MySQL Server 8.4）、JDK 17+

param(
  [string]$MysqlBase = 'C:\Program Files\MySQL\MySQL Server 8.4',
  [string]$DbHost = '127.0.0.1',
  [int]$DbPort = 3307,
  [string]$DbUser = 'root',
  [string]$DbPassword = '123456',
  [string]$DbName = 'lab_booking',
  [string]$DataDir = '',
  [switch]$KeepBackend,
  [switch]$Rebuild,
  [switch]$Force
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$backendDir = Join-Path $root 'backend'
$jar = Join-Path $backendDir 'target\lab-booking-0.1.0.jar'

$mysqlExe = Join-Path $MysqlBase 'bin\mysql.exe'
if (-not (Test-Path $mysqlExe)) { $mysqlExe = 'mysql' }   # 交给 PATH

function Invoke-Mysql {
  param([string]$Sql)
  # 密码走环境变量，避免命令行明文密码在 PowerShell 里触发 NativeCommandError
  $env:MYSQL_PWD = $DbPassword
  $cliArgs = @('--no-defaults', "-h$DbHost", "-P$DbPort", "-u$DbUser", '-N', '-B', '-e', $Sql)
  $out = & $mysqlExe @cliArgs 2>$null
  $code = $LASTEXITCODE
  if ($code -ne 0) { throw "MySQL 执行失败（退出码 $code）：$Sql" }
  return $out
}

function Test-Mysql {
  try { Invoke-Mysql 'SELECT 1' | Out-Null; return $true } catch { return $false }
}

Write-Host '[1/4] 检查 MySQL ...'
if (-not (Test-Mysql)) {
  if (-not $DataDir) { $DataDir = Join-Path $env:TEMP 'labdb-mysql\data' }
  if (-not (Test-Path (Join-Path $DataDir 'mysql'))) {
    throw "MySQL 未运行，且找不到数据目录：$DataDir。请先执行 scripts\start-dev.ps1 或手动启动 MySQL。"
  }
  $dataRoot = Split-Path -Parent $DataDir
  Write-Host "      MySQL 未运行，尝试启动并挂载数据目录 $DataDir ..."
  Start-Process -FilePath (Join-Path $MysqlBase 'bin\mysqld.exe') -WindowStyle Hidden -ArgumentList @(
    '--no-defaults', "--basedir=$MysqlBase", "--datadir=$DataDir",
    "--port=$DbPort", "--bind-address=$DbHost",
    "--log-error=$dataRoot\server.err", "--pid-file=$dataRoot\mysqld.pid"
  )
  $started = $false
  for ($i = 0; $i -lt 30; $i++) {
    Start-Sleep -Seconds 1
    if (Test-Mysql) { $started = $true; break }
  }
  if (-not $started) { throw 'MySQL 启动超时，请检查是否已有实例占用 3307 端口。' }
}
Write-Host '      MySQL 连接正常。'

if (-not $Force) {
  $ans = Read-Host "将删除数据库 $DbName 的全部数据并重建演示数据，是否继续？(y/N)"
  if ($ans -notmatch '^(y|yes)$') { Write-Host '已取消，未做任何修改。'; exit 0 }
}

if (-not $KeepBackend) {
  Write-Host '[2/4] 停止后端 ...'
  # 用 netstat 找监听 8080 的进程（比 Get-NetTCPConnection 在受限环境更可靠）
  $pids = netstat -ano | Select-String ':8080\s+.*LISTENING' | ForEach-Object { ($_ -split '\s+')[-1] } | Sort-Object -Unique
  if ($pids) {
    foreach ($existingPid in $pids) {
      if ($existingPid -match '^\d+$' -and [int]$existingPid -ne 0) {
        Stop-Process -Id ([int]$existingPid) -Force -ErrorAction SilentlyContinue
      }
    }
    Start-Sleep -Seconds 3
    Write-Host '      后端已停止。'
  } else {
    Write-Host '      后端未在运行，跳过。'
  }
} else {
  Write-Host '[2/4] 保留后端进程（-KeepBackend），直接删库 ...'
}

Write-Host "[3/4] 删除数据库 $DbName ..."
Invoke-Mysql "DROP DATABASE IF EXISTS ``$DbName``;" | Out-Null
Write-Host '      已删除。'

if ($KeepBackend) {
  Write-Host ''
  Write-Host '完成（仅删库）。下次启动后端时会自动建表并重建演示数据：' -ForegroundColor Green
  Write-Host '  powershell -File scripts\start-dev.ps1'
  exit 0
}

if ($Rebuild -or -not (Test-Path $jar)) {
  Write-Host '[4/4] 重新打包后端 ...'
  Push-Location $backendDir
  & mvn -B -s (Join-Path $root '.maven\settings.xml') clean package -DskipTests
  $code = $LASTEXITCODE
  Pop-Location
  if ($code -ne 0 -or -not (Test-Path $jar)) { throw '后端打包失败，请检查 Maven 输出。' }
} else {
  Write-Host '[4/4] 启动后端，等待自动建表并铺入演示数据 ...'
}

$outLog = Join-Path $backendDir 'target\run.log'
$errLog = Join-Path $backendDir 'target\run.err.log'
Start-Process -FilePath 'java' -WorkingDirectory $backendDir -WindowStyle Hidden `
  -RedirectStandardOutput $outLog -RedirectStandardError $errLog `
  -ArgumentList @('-Dfile.encoding=UTF-8', '-jar', $jar) | Out-Null

$up = $false
for ($i = 0; $i -lt 90; $i++) {
  Start-Sleep -Seconds 1
  try {
    $h = Invoke-RestMethod "http://127.0.0.1:8080/api/health" -TimeoutSec 2
    if ($h.data.status -eq 'UP') { $up = $true; break }
  } catch { }
}
if (-not $up) { throw "后端启动超时，日志：$outLog" }

# 健康检查通过时种子可能还在写入，等预约数达到演示规模再汇总
$ready = $false
for ($i = 0; $i -lt 120; $i++) {
  try {
    $n = Invoke-Mysql "SELECT COUNT(*) FROM $DbName.reservation;"
    if ([int]$n -ge 300) { $ready = $true; break }
  } catch { }
  Start-Sleep -Seconds 1
}
if (-not $ready) { Write-Warning "等待数据铺入超时（预约数未达 300），请查看日志 $outLog" }

$countSql = "SELECT 'users',COUNT(*) FROM $DbName.sys_user
UNION ALL SELECT 'devices',COUNT(*) FROM $DbName.device
UNION ALL SELECT 'reservations',COUNT(*) FROM $DbName.reservation
UNION ALL SELECT 'blocks',COUNT(*) FROM $DbName.reservation_block
UNION ALL SELECT 'waitlist',COUNT(*) FROM $DbName.waitlist
UNION ALL SELECT 'notifications',COUNT(*) FROM $DbName.notification
UNION ALL SELECT 'audit',COUNT(*) FROM $DbName.audit_log
UNION ALL SELECT 'favorites',COUNT(*) FROM $DbName.favorite
UNION ALL SELECT 'appeals',COUNT(*) FROM $DbName.appeal
UNION ALL SELECT 'repairs',COUNT(*) FROM $DbName.repair_ticket
UNION ALL SELECT 'maintenance',COUNT(*) FROM $DbName.maintenance_plan
UNION ALL SELECT 'policies',COUNT(*) FROM $DbName.policy"
$rows = Invoke-Mysql $countSql

Write-Host ''
Write-Host '演示数据已重建：' -ForegroundColor Green
$dict = @{}
foreach ($r in $rows) {
  $p = "$r" -split "`t"
  if ($p.Count -ge 2) { $dict[$p[0]] = [int]$p[1] }
}
$labels = [ordered]@{
  users = '账号'; devices = '设备'; reservations = '预约'; blocks = '占用块'
  waitlist = '候补'; notifications = '通知'; audit = '审计'; favorites = '收藏'
  appeals = '申诉'; repairs = '报修'; maintenance = '维护计划'; policies = '策略'
}
foreach ($k in $labels.Keys) {
  if ($dict.ContainsKey($k)) { Write-Host ("      {0,-8}{1}" -f $labels[$k], $dict[$k]) }
}

if ($dict['reservations'] -lt 300) {
  Write-Warning "预约数只有 $($dict['reservations']) 条，未达到预期的演示规模，请检查后端日志 $outLog"
} else {
  Write-Host ''
  Write-Host '完成。演示账号 admin / t01..t06 / 20223101 等，密码均为 123456' -ForegroundColor Green
  Write-Host '前端如已打开，刷新页面即可；未启动则执行 scripts\start-dev.ps1'
}

# 一键启动开发环境（数据库 + 后端 + 前端）
# 用法：pwsh -File scripts\start-dev.ps1
# 前置：已安装 MySQL 8.4（默认路径 C:\Program Files\MySQL\MySQL Server 8.4）、JDK 17+、Node 18+

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$mysqlBase = 'C:\Program Files\MySQL\MySQL Server 8.4'
$dataRoot = Join-Path $env:TEMP 'labdb-mysql'
$dataDir = Join-Path $dataRoot 'data'

# 1) 数据库：数据目录放在 ASCII 临时路径，规避 MySQL 对中文路径的参数解析问题
if (-not (Test-Path (Join-Path $dataDir 'mysql'))) {
  Write-Host '[1/4] 初始化 MySQL 数据目录 ...'
  New-Item -ItemType Directory -Force -Path $dataRoot | Out-Null
  & "$mysqlBase\bin\mysqld.exe" --no-defaults --basedir="$mysqlBase" --datadir="$dataDir" --initialize-insecure --log-error="$dataRoot\init.err"
}

$portOpen = (Test-NetConnection 127.0.0.1 -Port 3307 -WarningAction SilentlyContinue).TcpTestSucceeded
if (-not $portOpen) {
  Write-Host '[2/4] 启动 MySQL(3307) ...'
  Start-Process -FilePath "$mysqlBase\bin\mysqld.exe" -WindowStyle Hidden -ArgumentList @(
    "--no-defaults", "--basedir=$mysqlBase", "--datadir=$dataDir",
    "--port=3307", "--bind-address=127.0.0.1",
    "--log-error=$dataRoot\server.err", "--pid-file=$dataRoot\mysqld.pid"
  )
  Start-Sleep -Seconds 8
  & "$mysqlBase\bin\mysql.exe" -u root -h 127.0.0.1 -P 3307 -e "CREATE DATABASE IF NOT EXISTS lab_booking DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;" 2>$null
  if ($LASTEXITCODE -ne 0) {
    & "$mysqlBase\bin\mysql.exe" -u root -p123456 -h 127.0.0.1 -P 3307 -e "CREATE DATABASE IF NOT EXISTS lab_booking DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
  }
}

# 3) 后端
Write-Host '[3/4] 启动后端 http://127.0.0.1:8080/api ...'
$jar = Join-Path $root 'backend\target\lab-booking-0.1.0.jar'
if (-not (Test-Path $jar)) {
  Push-Location (Join-Path $root 'backend')
  & mvn -B -s (Join-Path $root '.maven\settings.xml') -DskipTests package
  Pop-Location
}
Start-Process -FilePath 'java' -WindowStyle Hidden -WorkingDirectory (Join-Path $root 'backend') `
  -ArgumentList @('-Dfile.encoding=UTF-8', '-jar', $jar)
Start-Sleep -Seconds 10

# 4) 前端
Write-Host '[4/4] 启动前端 http://127.0.0.1:5173 ...'
Push-Location (Join-Path $root 'frontend')
if (-not (Test-Path 'node_modules')) {
  & npm install --cache (Join-Path $root '.npm-cache') --no-audit --no-fund
}
Start-Process -FilePath 'npm' -WindowStyle Hidden -WorkingDirectory (Get-Location) -ArgumentList @('run', 'dev')
Pop-Location

Write-Host ''
Write-Host '启动完成：' -ForegroundColor Green
Write-Host '  前端 http://127.0.0.1:5173    演示账号 t01..t06 / admin ，密码均 123456'
Write-Host '  后端 http://127.0.0.1:8080/api'
Write-Host "  数据库 127.0.0.1:3307 root/123456，库名 lab_booking，数据目录 $dataDir"

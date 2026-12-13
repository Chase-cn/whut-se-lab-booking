# ASCII-only launcher: run a UTF-8 (no BOM) PowerShell script without mojibake.
# Usage: powershell -NoProfile -ExecutionPolicy Bypass -File scripts\run-ps1.ps1 -Path scripts\smoke-test.ps1
param([Parameter(Mandatory = $true)][string]$Path)
$ErrorActionPreference = 'Stop'
$full = (Resolve-Path $Path).Path
$text = Get-Content -Raw -Path $full -Encoding UTF8
& ([scriptblock]::Create($text))

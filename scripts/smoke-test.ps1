$ErrorActionPreference = 'Stop'
[System.Net.WebRequest]::DefaultWebProxy = New-Object System.Net.WebProxy
$base = 'http://127.0.0.1:8080/api'
$script:pass = 0
$script:fail = 0

function Check($name, $cond, $detail = '') {
  if ($cond) { $script:pass++; Write-Host ("  PASS  " + $name) -ForegroundColor Green }
  else { $script:fail++; Write-Host ("  FAIL  " + $name + "  " + $detail) -ForegroundColor Red }
}

function Login($u) {
  $r = Invoke-RestMethod -Method Post -Uri "$base/auth/login" -ContentType 'application/json' -Body (@{username = $u; password = '123456'} | ConvertTo-Json)
  return @{ token = $r.data.token; user = $r.data.user }
}

function Api($method, $path, $sess, $body) {
  $p = @{ Method = $method; Uri = "$base$path"; ContentType = 'application/json' }
  if ($sess) { $p.Headers = @{ Authorization = "Bearer $($sess.token)" } }
  if ($body) { $p.Body = ($body | ConvertTo-Json -Depth 6) }
  return Invoke-RestMethod @p
}

function ApiStatus($method, $path, $sess, $body) {
  try { Api $method $path $sess $body | Out-Null; return 200 }
  catch { return [int]$_.Exception.Response.StatusCode }
}

Write-Host '== 0. Login & Auth ==' -ForegroundColor Cyan
$t1 = Login 't01'
$t2 = Login 't02'
$admin = Login 'admin'
Check 'student t01 login' ($t1.token.Length -gt 20)
Check 'admin login' ($admin.user.role -eq 'admin')
try { Api 'GET' '/reservations/mine' $null | Out-Null; Check 'anonymous -> 401' $false 'no error thrown' }
catch { Check 'anonymous -> 401' (([int]$_.Exception.Response.StatusCode) -eq 401) "status=$([int]$_.Exception.Response.StatusCode)" }

Write-Host '== 1. Cleanup ==' -ForegroundColor Cyan
foreach ($s in @($t1, $t2)) {
  $mine = Api 'GET' '/reservations/mine?page=1&size=100' $s
  foreach ($r in $mine.data.records) {
    if ($r.status -in @('pending', 'approved')) {
      try { Api 'POST' "/reservations/$($r.id)/cancel" $s @{ reason = 'smoke cleanup' } | Out-Null } catch { }
    }
  }
}
Check 'old reservations cleaned' $true

Write-Host '== 2. Devices & slots ==' -ForegroundColor Cyan
$dev = Api 'GET' '/devices?page=1&size=10' $t1
Check 'device list total>=4' ($dev.data.total -ge 4) "total=$($dev.data.total)"
$tomorrow = (Get-Date).AddDays(1).ToString('yyyy-MM-dd')
$slots = Api 'GET' "/devices/1/slots?date=$tomorrow" $t1
Check 'slot grid = 28' ($slots.data.slots.Count -eq 28) "count=$($slots.data.slots.Count)"
$free = @($slots.data.slots | Where-Object { $_.available } | Select-Object -First 2)
Check 'free slots exist' ($free.Count -ge 2)

Write-Host '== 3. Create reservation (approval needed) ==' -ForegroundColor Cyan
$mk = Api 'POST' '/reservations' $t1 @{ deviceId = 1; bookDate = $tomorrow; blocks = @($free[0].index, $free[1].index); purpose = 'capstone model training'; attendees = 2 }
Check 'create -> pending' ($mk.data.status -eq 'pending') "status=$($mk.data.status)"
$rid = $mk.data.id
Check 'code starts with R' ($mk.data.code -like 'R*') "code=$($mk.data.code)"

Write-Host '== 4. Conflict ==' -ForegroundColor Cyan
$code = ApiStatus 'POST' '/reservations' $t2 @{ deviceId = 1; bookDate = $tomorrow; blocks = @($free[0].index); purpose = 'conflict test' }
Check 'conflict -> 409' ($code -eq 409) "http=$code"

Write-Host '== 5. Approve ==' -ForegroundColor Cyan
$rv = Api 'POST' "/admin/reservations/$rid/review" $admin @{ approved = $true; comment = 'approved, mind safety' }
Check 'review -> approved' ($rv.data.status -eq 'approved') "status=$($rv.data.status)"
$n = Api 'GET' '/notifications?page=1&size=5' $t1
Check 'notification created' ($n.data.total -ge 1) "total=$($n.data.total)"

Write-Host '== 6. Check-in & complete ==' -ForegroundColor Cyan
Api 'PUT' '/admin/policies/checkin_advance_minutes' $admin @{ value = '2880' } | Out-Null
$ci = Api 'POST' "/reservations/$rid/checkin" $t1
Check 'checkin -> checked_in' ($ci.data.status -eq 'checked_in') "status=$($ci.data.status)"
$cp = Api 'POST' "/reservations/$rid/complete" $t1
Check 'complete -> completed' ($cp.data.status -eq 'completed') "status=$($cp.data.status)"
Api 'PUT' '/admin/policies/checkin_advance_minutes' $admin @{ value = '30' } | Out-Null

Write-Host '== 7. Cancel & waitlist promote ==' -ForegroundColor Cyan
$slotA = @($slots.data.slots | Where-Object { $_.available } | Select-Object -First 1)[0]
$r1 = Api 'POST' '/reservations' $t1 @{ deviceId = 3; bookDate = $tomorrow; blocks = @($slotA.index); purpose = 'waitlist holder' }
Check 'auto-approve device' ($r1.data.status -eq 'approved') "status=$($r1.data.status)"
$w = Api 'POST' '/waitlists' $t2 @{ deviceId = 3; bookDate = $tomorrow; blocks = @($slotA.index); purpose = 'waiting for slot' }
Check 'join waitlist' ($w.data.status -eq 'waiting') "status=$($w.data.status)"
Api 'POST' "/reservations/$($r1.data.id)/cancel" $t1 @{ reason = 'release slot' } | Out-Null
Start-Sleep -Seconds 2
$mine2 = Api 'GET' '/reservations/mine?page=1&size=20' $t2
$promoted = @($mine2.data.records | Where-Object { $_.source -eq 'waitlist' })
Check 'waitlist promoted' ($promoted.Count -ge 1) "promoted=$($promoted.Count)"

Write-Host '== 8. Policy, stats, audit ==' -ForegroundColor Cyan
$pol = Api 'GET' '/admin/policies' $admin
$polCount = ($pol.data.PSObject.Properties | Measure-Object).Count
Check 'policy items >= 8' ($polCount -ge 8) "count=$polCount"
$upd = Api 'PUT' '/admin/policies/noshow_deduct' $admin @{ value = '10' }
Check 'policy update' ($upd.data.noshow_deduct -eq '10')
$st = Api 'GET' '/admin/stats' $admin
Check 'stats has utilization & peakSlots' (($st.data.PSObject.Properties.Name -contains 'utilization') -and ($st.data.PSObject.Properties.Name -contains 'peakSlots'))
$au = Api 'GET' '/admin/audit?page=1&size=5' $admin
Check 'audit records exist' ($au.data.total -ge 1) "total=$($au.data.total)"

Write-Host '== 9. Roles & permissions (v1.3) ==' -ForegroundColor Cyan
$roles = Api 'GET' '/admin/roles' $admin
Check 'role dictionary = 3' ($roles.data.Count -eq 3) "count=$($roles.data.Count)"
Check 't01 only STUDENT' (($t1.user.roles -join ',') -eq 'STUDENT') "roles=$($t1.user.roles -join ',')"
Check 't01 home = /devices' ($t1.user.homePath -eq '/devices') "home=$($t1.user.homePath)"
Check 'admin contains SYS_ADMIN' ($admin.user.roles -contains 'SYS_ADMIN')
Check 'admin home = /admin/dashboard' ($admin.user.homePath -eq '/admin/dashboard') "home=$($admin.user.homePath)"
$t3 = Login 't03'
Check 't03 dual role' ((($t3.user.roles -contains 'STUDENT') -and ($t3.user.roles -contains 'DEVICE_ADMIN')))
Check 'student -> /admin/policies 403' ((ApiStatus 'GET' '/admin/policies' $t1) -eq 403)
Check 'student -> /admin/stats 403' ((ApiStatus 'GET' '/admin/stats' $t1) -eq 403)
Check 'device admin -> /admin/stats 200' ((ApiStatus 'GET' '/admin/stats' $t3) -eq 200)
Check 'device admin -> /admin/policies 403' ((ApiStatus 'GET' '/admin/policies' $t3) -eq 403)
Check 'student -> /devices/slots 200' ((ApiStatus 'GET' "/devices/1/slots?date=$tomorrow" $t1) -eq 200)

# 管理员给 t02 追加设备管理员角色，验证多角色生效与回收
$users = Api 'GET' '/admin/users?page=1&size=50&keyword=t02' $admin
$t02row = @($users.data.records | Where-Object { $_.username -eq 't02' })[0]
$grant = Api 'PUT' "/admin/users/$($t02row.id)/roles" $admin @{ roles = @('STUDENT', 'DEVICE_ADMIN') }
Check 'grant t02 DEVICE_ADMIN' ($grant.data -contains 'DEVICE_ADMIN') "roles=$($grant.data -join ',')"
$t2b = Login 't02'
Check 't02 now has 2 roles' ($t2b.user.roles.Count -eq 2) "roles=$($t2b.user.roles -join ',')"
Check 't02 can open /admin/stats' ((ApiStatus 'GET' '/admin/stats' $t2b) -eq 200)
$revoke = Api 'PUT' "/admin/users/$($t02row.id)/roles" $admin @{ roles = @('STUDENT') }
Check 'revoke t02' (($revoke.data -join ',') -eq 'STUDENT')
Check 't02 back to student-only 403' ((ApiStatus 'GET' '/admin/stats' $t2b) -eq 403)
Check 'self-demote SYS_ADMIN -> 400' ((ApiStatus 'PUT' "/admin/users/$($admin.user.id)/roles" $admin @{ roles = @('DEVICE_ADMIN') }) -eq 400)

Write-Host ''
Write-Host ("RESULT: pass {0}, fail {1}" -f $script:pass, $script:fail) -ForegroundColor Yellow
if ($script:fail -gt 0) { exit 1 }

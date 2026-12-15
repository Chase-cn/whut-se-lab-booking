# `.mysql/` —— 演示数据库快照

这里是带预置模拟数据的 **MySQL 8.4 数据目录**（`data/`），入库目的是让仓库自带一份可直接起用的演示库，对应 `docs/04-部署与运行手册.md` 第 9 节「演示数据（v1.2）」。

## 快照内容

- 数据库：`lab_booking`（16 张表：`sys_user`、`sys_role`、`user_role`、`device`、`reservation`、`reservation_block`、`slot_template`、`waitlist`、`notification`、`favorite`、`appeal`、`repair_ticket`、`maintenance_plan`、`policy`、`audit_log`、`idempotency`）
- 模拟数据量：26 个账号、12 台设备、457 条预约、11 条候补、518 条通知（快照导出时实测）
- 连接约定：`127.0.0.1:3307`，`root` / `123456`，与 `docs/04` 及 `scripts/*.ps1` 一致

## 使用方式

`data/` 是 MySQL 数据目录，**不能直接从含中文的仓库路径启动**（mysqld 的参数会被截断，排障见 `docs/04`）。请先复制到纯 ASCII 路径：

```powershell
$dst = Join-Path $env:TEMP 'labdb-mysql\data'
robocopy .mysql\data $dst /E
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\start-dev.ps1
```

`scripts/start-dev.ps1` 发现 `%TEMP%\labdb-mysql\data\mysql` 已存在时不会重新初始化，而是直接挂载这份快照启动 3307 实例。

若数据被改乱，可用 `scripts/reset-data.ps1` 删库重建（`DataSeeder` 重新铺演示数据）。

> 说明：`data/` 下的日志、PID、`ibtmp1`、`#innodb_temp/` 属于运行产物，已在 `.gitignore` 中忽略。

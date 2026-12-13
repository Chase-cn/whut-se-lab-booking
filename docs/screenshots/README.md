# 运行截图（docs/screenshots）

本目录是**真实运行的界面截图**，用于答辩演示、验收记录与文档插图；不是设计稿或手绘原型。
截图由脚本生成，可随时重现：同一个版本重新跑一次，页面与数据一致。

## 1. 生成方式

```powershell
# 前置：后端在 8080 运行、前端 dist 已构建（node build.mjs）、API 与数据库已就绪
node scripts/shot-server.mjs 4180        # 静态托管 dist，并把 /api 反代到 8080，注入演示 token
powershell -NoProfile -File scripts/take-screenshots.ps1   # 无头 Edge 逐页截图到本目录
```

说明：
- 截图必须注入登录态，否则会被路由守卫挡回登录页。`shot-server.mjs` 在返回 `index.html` 时注入
  `localStorage.lab_token / lab_user`，等价于"用户已登录"，不修改任何业务代码。
- 前端以相对路径 `/api` 发请求，静态服务因此把 `/api/*` 反代到后端，保证页面能拿到真实数据（否则会出现 404 空列表）。
- 无头 Edge 需要写浏览器沙箱 ACL，在受限沙箱中会以 `0x5 拒绝访问` 退出；本机截图时需在具备相应权限的终端执行。

## 2. 截图清单

| 文件 | 页面 | 演示账号 | 展示要点 |
| --- | --- | --- | --- |
| `01-login.png` | 登录 | — | 统一身份入口、演示账号说明、品牌与定位 |
| `02-devices.png` | 设备发现 | t01 张明（学生） | 搜索/分类/状态筛选、收藏星标、卡片承载"是否需审批/单次上限/可提前天数" |
| `03-device-detail.png` | 设备详情与预约 | t01 | 30 分钟时段网格、已占用置灰、时段图例、用途与人数字段、候补入口 |
| `04-my-reservations.png` | 我的预约 | t01 | 待审批/已通过/已完成状态、取消与签到、预约时间线 |
| `05-notifications.png` | 通知中心 | t01 | 审批结果、提醒、违约扣分通知、未读角标 |
| `06-admin-dashboard.png` | 统计概览 | admin（系统管理员） | 预约总量/违约率/低信用人数、设备利用率、时段热度 Top10、热力图 |
| `07-admin-approvals.png` | 预约审批 | admin | 待审批列表、通过/驳回与意见 |
| `08-admin-devices.png` | 设备台账 | admin | 设备 CRUD、需审批开关、单次上限、每日时段数 |
| `09-admin-repairs.png` | 报修管理 | admin | 学生报修、管理员受理与闭环 |
| `10-admin-maintenance.png` | 维护计划 | admin | 维护窗口与原因，维护期自动阻断预约 |
| `11-admin-appeals.png` | 违约申诉 | admin | 学生申诉 → 管理员裁定 → 恢复预约 |
| `12-admin-users.png` | 用户与角色 | admin | 多角色展示（admin 同时是 SYS_ADMIN/DEVICE_ADMIN/STUDENT）、角色调整、封禁、信用分修正 |
| `13-admin-policies.png` | 策略配置 | admin | 8 个业务策略项热更新（无需改代码） |
| `14-admin-audit.png` | 审计日志 | admin | 管理操作留痕（操作人/对象/详情） |

## 3. 与"多角色"的对应关系

- `admin` 账号同时持有 `SYS_ADMIN` + `DEVICE_ADMIN` + `STUDENT`，因此侧栏同时出现"实验室"与"管理台"两组菜单，
  顶栏显示三枚角色标签——这正是 FR-28「一个账号多角色、界面取并集」的可视证据。
- `t03` 王磊是「学生 + 设备管理员」的双角色样例：能看到学生区，也能看到管理台的设备/报修/维护/统计，但进不了用户/策略/审计。

## 4. 重新生成时的注意事项

1. 截图依赖演示数据（`DataSeeder` 分层种子）；若数据库被清空，先跑 `scripts/reset-data.ps1` 或重启后端让种子重铺。
2. 演示账号口令统一为 `123456`（`admin` 也是），页面上的账号提示与种子保持一致。
3. 页面数据随日期变化（"今天/明天"的时段图），因此截图带生成日期；答辩若换日期重拍，需同步更新本表引用。

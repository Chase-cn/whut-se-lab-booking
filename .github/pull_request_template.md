## 变更说明

<!-- 一句话说明本 PR 做了什么、解决哪个需求/缺陷 -->

- 关联需求：`FR-__` / `NFR-__`（对应 `docs/01-需求规格说明书.md`）
- 关联用例：`UC-__`（对应 `docs/07-用例模型.md`）
- 分支：`feature/____`

## 提交前自检（全部勾选）

- [ ] **1. AI 参与登记**：本次是否使用 AI？若是，已在 `docs/AI参与记录.md` 新增 `AI-xx` 条目（含提示词摘要、产出范围、人工修改点、验证方式）。
- [ ] **2. 需求与边界**：改动范围未超出关联需求；新增能力已同步更新需求编号与用例；删除/改变既有行为已说明影响面。
- [ ] **3. 类型、异常、并发、资源**：入参已校验（长度/范围/必填）；异常统一走 `BizException` 与 `GlobalExceptionHandler`；涉及并发写入的路径有唯一约束或状态 CAS；事务、连接、文件句柄无泄漏。
- [ ] **4. 设计模式与接口契约**：新增依赖注入而非 hardcode；接口路径/方法/字段与 `docs/02-概要设计.md` 的接口清单一致；返回值统一 `{code, message, data}`。
- [ ] **5. 来源与依赖**：新增第三方依赖已更新锁文件与直接依赖清单，许可证为 MIT/Apache-2.0 等可商用协议，无高危 CVE（`mvn dependency:list` / `npm ls` 输出附在下方）。
- [ ] **6. 测试与易错分支**：本地 `mvn -o -q package` 通过；`scripts/smoke-test.ps1` 结果为 `pass __, fail 0`；易错分支（空值、越权、并发、边界时间）至少命中一条。

## 测试结果

```
# mvn -o -q package
BUILD SUCCESS

# scripts/smoke-test.ps1
RESULT: pass 38, fail 0
```

## 依赖变更（如有）

<!-- mvn dependency:list 或 npm ls --depth=0 的关键行 -->

## 截图 / 证据（可选）

<!-- 接口返回、页面截图、日志片段 -->

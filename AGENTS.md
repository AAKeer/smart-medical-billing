# 智慧医疗收费平台 — 后端开发编码规约（AGENTS）

> 所有模块副 Agent 须在编码前通读并严格遵守。参考设计文档位于上级目录 `../智慧医疗收费平台-详细设计说明书.md`、`../智慧医疗收费平台-概要设计说明书.md`、`../智慧医疗收费平台-数据库设计说明书.docx`。

## 1. 模块目录与冻结边界（严禁越权修改）
- **只读冻结区（仅主 Agent 可修改，副 Agent 严禁修改）**：
  - `pom.xml`、`.mvn/`、`AGENTS.md`、`docs/任务规划文档.md`
  - `src/main/resources/db/schema.sql`、`src/main/resources/db/init.sql`
  - `src/main/resources/application*.yml`
  - `src/main/java/cn/edu/hebeu/smbp/SmartMedicalBillingApplication.java`
  - `src/main/java/cn/edu/hebeu/smbp/common/`（M0 底座：`Result`、`PageResult`、`PageQuery`、`ErrorCode`、`BizException`、`GlobalExceptionHandler`、`SecurityConfig`、`JwtAuthenticationFilter`、`@AntiRepeat`、`DesensitizeUtil`、`BizNoGenerator`、`TimeSlotUtil` 等）
  - `src/main/java/cn/edu/hebeu/smbp/entity/` 与 `src/main/java/cn/edu/hebeu/smbp/mapper/`（20 张核心表 + 1 只读视图基础实体与 Mapper；其中 `PatientBillingDetailViewMapper` 仅限只读查询，严禁调用任何写入方法）
  - `src/main/java/cn/edu/hebeu/smbp/api/`（跨模块 Java Interface、事件与共享 DTO）
- **模块专属开发区**：各副 Agent 仅允许新增/编辑各自所属模块路径：
  - `src/main/java/cn/edu/hebeu/smbp/module/{mX}/`（Controller、ServiceImpl、专用 DTO/VO、定时任务/监听器等）
  - `src/main/resources/mapper/{mX}/*.xml`（如需要复杂关联 XML SQL，避免改动 `mapper/*.java`）
  - `src/test/java/cn/edu/hebeu/smbp/module/{mX}/`（JUnit 5 + Mockito 单元测试）
  - `docs/模块进度文档_{模块名}.md`
- **契约矛盾熔断机制**：若发现冻结接口签名、DTO 字段、公共工具或数据库表结构不足以支持业务，**立即暂停本模块编码并通过汇报上报主 Agent**，严禁擅自绕过或私改冻结区文件。

## 2. 全局序列化、分页与响应规范
1. **统一返回壳**：普通 REST 接口一律返回 `Result<T>{ code, message, data }`；成功固定使用 `Result.ok(data)`（`code = 0`）。文件导出接口（`EasyExcel`）校验失败抛 `BizException` 返回 JSON，校验通过后直接写入 `HttpServletResponse` 文件流。
2. **分页统一入参与返回壳**：
   - 分页请求参数继承或使用 `PageQuery`：`pageNum`（默认 `1`，最小 `1`）、`pageSize`（默认 `10`，范围 `1 ~ 100`）；
   - 分页返回实体统一使用 `PageResult<T>{ records, total, pageNum, pageSize }`。
3. **时间与金额序列化**：
   - 日期时间统一格式：`yyyy-MM-dd HH:mm:ss`（`LocalDateTime`）；纯日期：`yyyy-MM-dd`（`LocalDate`）；
   - 所有金额与比例统一使用 `BigDecimal`，保留 **2 位小数**（`RoundingMode.HALF_UP`），禁止使用 `double` / `float` 参与金额计算。

## 3. 全局业务常量与命名铁律
1. **字段小驼峰严格对齐数据库 V1.2**：患者与员工姓名在 Entity 与标准共享 DTO 中统一使用 `fullName`（`PatientBillingDetailView.patientName` 视图映射字段与 `maskedPatientName` 等显式脱敏派生字段例外），以及 `idCard`、`birthDate`、`insuranceType`、`payExpireAt`、`personalAccountAmount`、`resultContent`、`auditRemark`。
2. **业务单号生成前缀（调用 `BizNoGenerator.nextNo(...)`）**：
   - 挂号单：`REG`｜检查单：`EXAM`｜处方单：`RX`｜缴费单：`PAY`｜退费单：`REF`｜医疗卡：`CARD`｜卡流水：`TXN`
3. **排班时段 `time_slot` 固定截止时刻（复用 `TimeSlotUtil`）**：
   - `1`（上午）：`12:00:00`｜`2`（下午）：`18:00:00`｜`3`（晚间）：`22:00:00`
4. **核心状态枚举（全部复用 `BizStatus` 常量，严禁自造魔法数字）**：
   - `doctor_schedule.status`：`1 出诊`、`2 停诊`
   - `registration.status`：`0 待缴费`、`1 待就诊`、`2 已就诊`、`3 退号待退费`、`4 已退号/取消`、`5 爽约`
   - `prescription.status`：`0 待缴费`、`1 已缴费待发药`、`2 已发药`、`3 待退费作废（审核退回）`、`4 已退费/作废`
   - `exam_order.status`：`0 待缴费`、`1 已缴费待执行`、`2 已执行`、`3 已退费取消`
   - `insurance_audit_alert.risk_type`：`1 虚假就医`、`2 冒名顶替`、`3 过度医疗`、`4 高频异常`；`audit_status`：`0 待复核`、`1 正常放行`、`2 异常退回`
5. **16 项统一错误码（仅使用 `ErrorCode` 枚举）**：`0, 1001~1006, 1099, 2001~2008`；查询角色 ID 一律按 `role_code`（`RoleCode`）动态查库，严禁硬编码 `role_id`。

## 4. 跨模块协作边界、并发安全与编码规范
1. **跨模块写走冻结 API、纯只读查询允许跨表 XML**：
   - 各模块对自己主表拥有独占写权限，**任何跨模块业务写入与状态流转必须调用冻结 `api/` 接口**；
   - 对于纯只读联查（如 M2 `hasActiveSchedule` 只读检查 `registration`、M6 `/billing/pending` 待缴检索、`/billing/orders` 返回 `bizStatus`、注销卡检查可退费缴费单、以及 M7 统计/日结/预测与导出），允许模块在各自的 `src/main/resources/mapper/{mX}/*.xml` 中直接只读联查相关表，但必须严格执行 `@PreAuthorize`、行级归属拦截（`2002`）及 `DesensitizeUtil` 脱敏。M7 智能审核聚合上下文统一调用 M6 实现的 `BillingAuditReadApi`。
2. **禁止循环注入（M4 ↔ M5 Bean 拆分约束）**：
   - M4 提供给 M5 的 `PrescriptionPharmacyApi` 必须由独立的门面/状态服务实现，**只依赖 M4 自身 Mapper，严禁注入 M5 接口**；
   - M5 提供给 M4 的 `MedicineStockApi` / `MedicineQueryApi` 必须由独立的库存/查询服务实现，**只依赖 M5 自身 Mapper，严禁注入 M4 接口**；
   - M4 处方开方服务注入 M5 库存接口、M5 药房发药/药品效期维护服务注入 M4 处方接口，形成无环依赖图。
3. **事务、行锁与幂等防重**：
   - 写 Service 方法标注 `@Transactional(rollbackFor = Exception.class)`；
   - **患者级并发排重与金额锁定**：M3 挂号/改约判重、M6 发卡判重须在写事务初期锁定对应 `patient` 行（`FOR UPDATE`）；M3 改约与 M6 正式挂号结算（`markRegPaid(regId, expectedFee)`）须对目标挂号单执行一致的并发控制；**仅未缴费挂号改约及正式挂号结算须校验 `pay_expire_at > NOW()`**，已缴费挂号改约不受原缴费截止时间限制，但须保证原费用与目标费用一致（费用不同时引导先退费再挂号）；
   - 号源、库存、医疗卡余额扣减及关键状态流转均须采用带原状态/余量条件的 `UPDATE` 并检查影响行数 `> 0`，否则抛出 `1006`、`2004` 或 `2005`；
   - 关键写操作 Controller 方法统一标注 `@AntiRepeat(biz = "...", key = "#...")`，显式指定稳定的业务主键/请求主键，避免传入包含完整身份证号/手机号的原始对象。
   - **安全提示与缓存失效**：异常处理与业务日志严禁输出完整身份证号、手机号、密码原文；M1 在**账号启停、员工启停、角色变更及密码修改**事务成功提交后，必须主动删除对应的 `smbp:auth:user:{userId}` 缓存并补充缓存失效测试（缓存删除异常须记录告警日志，避免旧权限持续生效）；用户改密后原有 JWT 按课设简化自然过期，账号或员工停用（`status=0`）清除缓存后立即由 `JwtAuthenticationFilter` 拦截返回 `2002`。
4. **跨事务事件**：M6 在主收费事务内 `publishEvent(PaymentCompletedEvent)`，M7 在 `@TransactionalEventListener(AFTER_COMMIT)` 内通过注入的 `TransactionTemplate(REQUIRES_NEW)` + 外层 `try-catch` 执行智能审核。
5. **小步开发与 Commit 规范**：每完成一个子任务即补齐对应 JUnit 5 + Mockito 单元测试并保证 `mvn test` 全绿后执行 `git commit`（严禁推送主分支）；提交信息格式为 `feat(mX): 中文简述变更内容` 或 `test(mX): 补充XX单元测试`，并同步更新 `docs/模块进度文档_{模块}.md`。

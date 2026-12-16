# 智慧医疗收费平台 — 后端开发编码规约（AGENTS）

> 所有模块副 Agent 须在编码前通读并严格遵守。参考设计文档位于上级目录 `../智慧医疗收费平台-详细设计说明书.md`、`../智慧医疗收费平台-概要设计说明书.md`、`../智慧医疗收费平台-数据库设计说明书.docx`。

## 1. 模块目录（方案 A 全局分层）与冻结边界
本项目采用经典 Spring Boot 全局分层结构（`controller / service / impl / dto / vo / mapper / entity / event / task / common`），按业务模块（`m1 ~ m7`）划分子包。

- **只读冻结区（仅主 Agent 可修改，副 Agent 严禁修改）**：
  - `pom.xml`、`.mvn/`、`AGENTS.md`、`docs/任务规划文档.md`
  - `src/main/resources/db/schema.sql`、`src/main/resources/db/init.sql`
  - `src/main/resources/application*.yml`
  - `src/main/java/cn/edu/hebeu/smbp/SmartMedicalBillingApplication.java`
  - `src/main/java/cn/edu/hebeu/smbp/common/**`（M0 底座）
  - `src/main/java/cn/edu/hebeu/smbp/entity/**`（20 张核心表 + 1 只读视图实体）
  - `src/main/java/cn/edu/hebeu/smbp/mapper/*.java`（21 个基础 Mapper；`PatientBillingDetailViewMapper` 仅限查询，严禁写入）
  - `src/main/java/cn/edu/hebeu/smbp/event/**`（领域事件，如 `PaymentCompletedEvent`）
  - `src/main/java/cn/edu/hebeu/smbp/service/m1/**` ~ `service/m6/**`（11 个冻结跨模块接口契约）
  - 已冻结跨模块共享 DTO/VO（如 `dto/m2/*Snapshot|*DTO`, `dto/m3/*Snapshot`, `dto/m4/*Snapshot|*DTO|*Result`, `dto/m5/*Snapshot|*DTO`, `vo/m4/*VO`, `vo/m6/*VO`）以及已合入主干的其他模块代码。
- **模块专属开发区**：各副 Agent 仅允许新增/编辑各自所属模块路径（例 `m3`）：
  - `src/main/java/cn/edu/hebeu/smbp/controller/{mX}/**`（仅放 `@RestController`，禁止服务层反向引用 Controller）
  - `src/main/java/cn/edu/hebeu/smbp/service/impl/{mX}/**`（业务 ServiceImpl 与冻结接口实现）
  - `src/main/java/cn/edu/hebeu/smbp/dto/{mX}/**`（仅新增本模块请求/内部 DTO，严禁改动已冻结共享 DTO）
  - `src/main/java/cn/edu/hebeu/smbp/vo/{mX}/**`（仅新增本模块响应 VO，严禁改动已冻结共享 VO）
  - `src/main/java/cn/edu/hebeu/smbp/mapper/{mX}/**` 与 `src/main/resources/mapper/{mX}/*.xml`（模块自定义只读联查 Mapper 与 XML）
  - `src/main/java/cn/edu/hebeu/smbp/task/**`（仅新增本模块所属定时任务类）
  - `src/test/java/cn/edu/hebeu/smbp/controller/{mX}/**` 与 `src/test/java/cn/edu/hebeu/smbp/service/impl/{mX}/**`
  - `docs/模块进度文档_{模块名}.md`
- **契约矛盾熔断机制**：若发现冻结接口签名、DTO 字段、公共工具或数据库表结构不足以支持业务，**立即暂停本模块开发并上报主 Agent**，严禁私自改动冻结区文件。

## 2. 代码精简原则与统一方法注释规范
1. **精简可读、禁止过度防御与繁琐兜底**：
   - 保持代码简洁直观、逻辑清晰，不引入与课设规模不匹配的复杂设计模式或重型抽象层；
   - **唯一键冲突处理**：数据库已建唯一约束的字段（如用户名、工号、身份证、药品编码、排班主键等），统一由数据库唯一索引 + 全局 `GlobalExceptionHandler` 返回 `1005`，禁止在服务层堆叠多余的 `exists/selectCount` 预查 + 重复 `try-catch DuplicateKeyException` 翻译（排班同日同时段冲突等明确业务码 `2003` 例外）；
   - **分层校验不重复**：Controller 入参请求 DTO 使用 `@Valid` 注解（`@NotBlank/@NotNull/@Min/@Max` 等）承担格式与必填校验；仅供 REST 调用的 Service 方法不重复堆砌相同的参数判空（跨模块 `service/m*` 契约实现入口保留必要参数保护）。
2. **统一方法注释格式**（所有新写或修改的 Controller、Service、Task 核心公共方法必须补齐，默认作者 `刘斌`，无入参可省略 `@param`，`void` 返回写 `@return: void`）：
```java
/**
 * 方法描述: <简洁说明方法职责>
 * @param <参数名> <参数说明>
 * @author: 刘斌
 * @date: 2026/12/16 12:00
 * @return: <返回值说明>
 **/
```

## 3. 全局序列化、分页与响应规范
1. **统一返回壳**：普通 REST 接口一律返回 `Result<T>{ code, message, data }`；成功固定使用 `Result.ok(data)`（`code = 0`）。文件导出接口（`EasyExcel`）校验失败抛 `BizException` 返回 JSON，校验通过后直接写入 `HttpServletResponse` 文件流。
2. **分页统一入参与返回壳**：
   - 分页请求参数继承或使用 `PageQuery`：`pageNum`（默认 `1`，最小 `1`）、`pageSize`（默认 `10`，范围 `1 ~ 100`）；
   - 分页返回实体统一使用 `PageResult<T>{ records, total, pageNum, pageSize }`。
3. **时间与金额序列化**：
   - 日期时间统一格式：`yyyy-MM-dd HH:mm:ss`（`LocalDateTime`）；纯日期：`yyyy-MM-dd`（`LocalDate`）；
   - 所有金额与比例统一使用 `BigDecimal`，保留 **2 位小数**（`RoundingMode.HALF_UP`），禁止使用 `double` / `float` 参与金额计算。

## 4. 全局业务常量与命名铁律
1. **字段命名与脱敏例外**：
   - 患者与员工姓名在 Entity 与标准共享 DTO 中统一使用 `fullName`（`PatientBillingDetailView.patientName` 视图映射字段与 `maskedPatientName` 等显式脱敏派生字段例外）；
   - 列表与外部展示中的敏感个人信息（患者姓名、手机号、身份证号；员工/部门联系电话等）须经 `DesensitizeUtil` 脱敏。**例外口径**：医生公开可预约排班接口（`/api/v1/schedules/available`）中的医生姓名、以及登录接口返回的当前用户本人姓名，按正常业务展示不脱敏。
2. **业务单号生成前缀（调用 `BizNoGenerator.nextNo(...)`）**：
   - 挂号单：`REG`｜检查单：`EXAM`｜处方单：`RX`｜缴费单：`PAY`｜退费单：`REF`｜医疗卡：`CARD`｜卡流水：`TXN`
3. **排班时段 `time_slot` 固定截止时刻（复用 `TimeSlotUtil`）**：
   - `1`（上午）：`12:00:00`｜`2`（下午）：`18:00:00`｜`3`（晚间）：`22:00:00`
4. **核心状态枚举（全部复用 `BizStatus` 常量）**：
   - `doctor_schedule.status`：`1 出诊`、`2 停诊`
   - `registration.status`：`0 待缴费`、`1 待就诊`、`2 已就诊`、`3 退号待退费`、`4 已退号/取消`、`5 爽约`
   - `prescription.status`：`0 待缴费`、`1 已缴费待发药`、`2 已发药`、`3 待退费作废（审核退回）`、`4 已退费/作废`
   - `exam_order.status`：`0 待缴费`、`1 已缴费待执行`、`2 已执行`、`3 已退费取消`
   - `insurance_audit_alert.risk_type`：`1 虚假就医`、`2 冒名顶替`、`3 过度医疗`、`4 高频异常`；`audit_status`：`0 待复核`、`1 正常放行`、`2 异常退回`
5. **16 项统一错误码（仅使用 `ErrorCode` 枚举）**：`0, 1001~1006, 1099, 2001~2008`；查询角色 ID 一律按 `role_code`（`RoleCode`）动态查库，严禁硬编码 `role_id`。

## 5. 跨模块协作、并发锁顺序与提交规范
1. **跨模块写走冻结接口、纯只读查询允许跨表 XML**：
   - 各模块对自己主表拥有独占写权限，**任何跨模块业务写入与状态流转必须调用冻结 `service/m*` 接口**；
   - 纯只读联查允许模块在各自 `mapper/{mX}` 与 `resources/mapper/{mX}/*.xml` 中直接只读联查相关表，但必须严格执行 `@PreAuthorize`、行级归属拦截（`2002`）及 `DesensitizeUtil` 脱敏。M7 智能审核上下文统一调用 M6 的 `BillingAuditReadApi`。
2. **禁止循环注入（M4 ↔ M5 Bean 拆分约束）**：
   - M4 提供给 M5 的 `PrescriptionPharmacyApi` 必须由独立的门面/状态服务实现，**只依赖 M4 自身 Mapper，严禁注入 M5 接口**；
   - M5 `MedicineStockServiceImpl`（实现 `MedicineStockApi` / `MedicineQueryApi`）只依赖 M5 Mapper，**严禁注入 M4 接口**。
3. **事务、统一锁顺序与幂等防重**：
   - 写 Service 方法标注 `@Transactional(rollbackFor = Exception.class)`；
   - **统一跨模块锁顺序**：涉及处方与药品库存的操作（开方、药房发药、整单退费），**统一遵循“先锁 `prescription`（含 `getRxForPharmacy` 使用 `FOR UPDATE`），再按 `drug_id` 升序锁 `medicine`”**，杜绝交叉死锁；
   - **患者级并发排重与改约金额锁定**：M3 挂号/改约判重、M6 发卡判重须在写事务初期锁定对应 `patient` 行（`FOR UPDATE`）；M3 改约与 M6 正式挂号结算（`markRegPaid(regId, expectedFee)`）须对目标挂号单执行一致并发控制；**仅未缴费挂号改约及正式结算校验 `pay_expire_at > NOW()`**，已缴费挂号改约不受原缴费截止时间限制但须同价（不同价引导先退费再挂号）；
   - 关键写操作 Controller 方法统一标注 `@AntiRepeat(biz = "...", key = "#...")`；日志严禁打印完整身份证号、手机号、密码原文；M1 账号/员工启停、角色变更及改密提交后主动删除 `smbp:auth:user:{userId}` 缓存。
4. **跨事务事件**：M6 在主收费事务内 `publishEvent(PaymentCompletedEvent)`，M7 在 `@TransactionalEventListener(AFTER_COMMIT)` 内通过注入的 `TransactionTemplate(REQUIRES_NEW)` + 外层 `try-catch` 执行智能审核。
5. **小步开发与 Commit 规范**：每完成一个子任务即补齐对应 JUnit 5 + Mockito 单元测试并保证 `mvn test` 全绿后执行 `git commit`（严禁推送主分支）；同步更新 `docs/模块进度文档_{模块}.md`。

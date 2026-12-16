-- ============================================================================
-- 智慧医疗收费平台 MySQL 8.0.16+ 数据库建表脚本
-- 说明：按外键拓扑依赖顺序排列，含主键、唯一约束、CHECK检查约束、外键及查询索引
-- ============================================================================

CREATE DATABASE IF NOT EXISTS smart_medical_billing
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;
USE smart_medical_billing;

-- 1. 角色表
CREATE TABLE sys_role (
  role_id     BIGINT       NOT NULL AUTO_INCREMENT COMMENT '角色主键',
  role_code   VARCHAR(32)  NOT NULL COMMENT '角色编码',
  role_name   VARCHAR(50)  NOT NULL COMMENT '角色名称',
  description VARCHAR(200) NULL     COMMENT '角色职责说明',
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  PRIMARY KEY (role_id),
  UNIQUE KEY uk_sys_role_code (role_code),
  CONSTRAINT chk_sys_role_status CHECK (status IN (0, 1))
) ENGINE=InnoDB COMMENT='角色表';

-- 2. 系统用户表
CREATE TABLE sys_user (
  user_id       BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户主键',
  username      VARCHAR(50)  NOT NULL COMMENT '登录账号',
  password_hash VARCHAR(100) NOT NULL COMMENT '加密密码哈希',
  role_id       BIGINT       NOT NULL COMMENT '所属角色ID',
  status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1正常 0禁用',
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (user_id),
  UNIQUE KEY uk_sys_user_username (username),
  CONSTRAINT chk_sys_user_status CHECK (status IN (0, 1)),
  CONSTRAINT fk_sys_user_role FOREIGN KEY (role_id) REFERENCES sys_role (role_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='系统用户表';

-- 3. 部门与科室表
CREATE TABLE department (
  dept_id       BIGINT      NOT NULL AUTO_INCREMENT COMMENT '科室主键',
  dept_code     VARCHAR(32) NOT NULL COMMENT '科室编码',
  dept_name     VARCHAR(50) NOT NULL COMMENT '科室名称',
  dept_type     TINYINT     NOT NULL COMMENT '1临床 2医技 3药房 4行政收费',
  leader_name   VARCHAR(50) NULL     COMMENT '负责人',
  contact_phone VARCHAR(20) NULL     COMMENT '联系电话',
  status        TINYINT     NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  PRIMARY KEY (dept_id),
  UNIQUE KEY uk_department_code (dept_code),
  UNIQUE KEY uk_department_name (dept_name),
  CONSTRAINT chk_department_type CHECK (dept_type IN (1, 2, 3, 4)),
  CONSTRAINT chk_department_status CHECK (status IN (0, 1))
) ENGINE=InnoDB COMMENT='部门与科室表';

-- 4. 员工表（身份角色统一由 sys_user.role_id 决定）
CREATE TABLE employee (
  emp_id     BIGINT      NOT NULL AUTO_INCREMENT COMMENT '员工主键',
  user_id    BIGINT      NOT NULL COMMENT '登录账号ID',
  emp_no     VARCHAR(32) NOT NULL COMMENT '员工工号',
  dept_id    BIGINT      NOT NULL COMMENT '所属科室ID',
  full_name  VARCHAR(50) NOT NULL COMMENT '员工姓名',
  gender     TINYINT     NOT NULL DEFAULT 0 COMMENT '0未知 1男 2女',
  phone      VARCHAR(20) NOT NULL COMMENT '手机号',
  title      VARCHAR(50) NULL     COMMENT '职称',
  status     TINYINT     NOT NULL DEFAULT 1 COMMENT '1在职 0离职/停用',
  created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (emp_id),
  UNIQUE KEY uk_employee_user (user_id),
  UNIQUE KEY uk_employee_no (emp_no),
  CONSTRAINT chk_employee_gender CHECK (gender IN (0, 1, 2)),
  CONSTRAINT chk_employee_status CHECK (status IN (0, 1)),
  CONSTRAINT fk_employee_user FOREIGN KEY (user_id) REFERENCES sys_user (user_id) ON DELETE RESTRICT,
  CONSTRAINT fk_employee_dept FOREIGN KEY (dept_id) REFERENCES department (dept_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='员工表';

-- 5. 医院公告表
CREATE TABLE notice (
  notice_id    BIGINT       NOT NULL AUTO_INCREMENT COMMENT '公告主键',
  title        VARCHAR(120) NOT NULL COMMENT '标题',
  content      TEXT         NOT NULL COMMENT '正文',
  publisher_id BIGINT       NOT NULL COMMENT '发布人ID',
  status       TINYINT      NOT NULL DEFAULT 1 COMMENT '0草稿 1已发布 2已下架',
  published_at DATETIME     NULL     COMMENT '发布时间',
  created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (notice_id),
  CONSTRAINT chk_notice_status CHECK (status IN (0, 1, 2)),
  CONSTRAINT fk_notice_publisher FOREIGN KEY (publisher_id) REFERENCES employee (emp_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='医院公告表';

-- 6. 患者表
CREATE TABLE patient (
  patient_id     BIGINT      NOT NULL AUTO_INCREMENT COMMENT '患者主键',
  user_id        BIGINT      NULL     COMMENT '线上登录账号ID（可空）',
  full_name      VARCHAR(50) NOT NULL COMMENT '姓名',
  gender         TINYINT     NOT NULL DEFAULT 0 COMMENT '0未知 1男 2女',
  id_card        CHAR(18)    NOT NULL COMMENT '身份证号',
  phone          VARCHAR(20) NOT NULL COMMENT '手机号',
  birth_date     DATE        NULL     COMMENT '出生日期',
  insurance_type TINYINT     NOT NULL DEFAULT 0 COMMENT '0自费 1职工医保 2居民医保',
  created_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '建档时间',
  updated_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (patient_id),
  UNIQUE KEY uk_patient_user (user_id),
  UNIQUE KEY uk_patient_id_card (id_card),
  CONSTRAINT chk_patient_gender CHECK (gender IN (0, 1, 2)),
  CONSTRAINT chk_patient_ins CHECK (insurance_type IN (0, 1, 2)),
  CONSTRAINT fk_patient_user FOREIGN KEY (user_id) REFERENCES sys_user (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='患者表';

-- 7. 医疗卡表
CREATE TABLE medical_card (
  card_id    BIGINT        NOT NULL AUTO_INCREMENT COMMENT '医疗卡主键',
  card_no    VARCHAR(32)   NOT NULL COMMENT '卡号',
  patient_id BIGINT        NOT NULL COMMENT '患者ID',
  balance    DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '余额',
  status     TINYINT       NOT NULL DEFAULT 1 COMMENT '1正常 2挂失 3已注销',
  issued_by  BIGINT        NOT NULL COMMENT '发卡员工ID',
  issued_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发卡时间',
  updated_at DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (card_id),
  UNIQUE KEY uk_medical_card_no (card_no),
  CONSTRAINT chk_card_balance CHECK (balance >= 0),
  CONSTRAINT chk_card_status CHECK (status IN (1, 2, 3)),
  CONSTRAINT fk_card_patient FOREIGN KEY (patient_id) REFERENCES patient (patient_id) ON DELETE RESTRICT,
  CONSTRAINT fk_card_issuer FOREIGN KEY (issued_by) REFERENCES employee (emp_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='医疗卡表';

-- 8. 医生出诊排班表
CREATE TABLE doctor_schedule (
  schedule_id     BIGINT        NOT NULL AUTO_INCREMENT COMMENT '排班主键',
  doctor_id       BIGINT        NOT NULL COMMENT '出诊医生ID',
  dept_id         BIGINT        NOT NULL COMMENT '出诊科室ID',
  work_date       DATE          NOT NULL COMMENT '出诊日期',
  time_slot       TINYINT       NOT NULL COMMENT '1上午 2下午 3晚间',
  reg_fee         DECIMAL(10,2) NOT NULL COMMENT '挂号费',
  total_slots     INT           NOT NULL COMMENT '总号源数',
  remaining_slots INT           NOT NULL COMMENT '剩余号源数',
  status          TINYINT       NOT NULL DEFAULT 1 COMMENT '1出诊 2停诊',
  PRIMARY KEY (schedule_id),
  UNIQUE KEY uk_schedule_doc_slot (doctor_id, work_date, time_slot),
  KEY idx_sched_dept_date_status (dept_id, work_date, status),
  CONSTRAINT chk_sched_slot CHECK (time_slot IN (1, 2, 3)),
  CONSTRAINT chk_sched_fee CHECK (reg_fee >= 0),
  CONSTRAINT chk_sched_total CHECK (total_slots > 0),
  CONSTRAINT chk_sched_rem CHECK (remaining_slots >= 0 AND remaining_slots <= total_slots),
  CONSTRAINT chk_sched_status CHECK (status IN (1, 2)),
  CONSTRAINT fk_sched_doctor FOREIGN KEY (doctor_id) REFERENCES employee (emp_id) ON DELETE RESTRICT,
  CONSTRAINT fk_sched_dept FOREIGN KEY (dept_id) REFERENCES department (dept_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='医生出诊排班表';

-- 9. 挂号单表
CREATE TABLE registration (
  reg_id        BIGINT        NOT NULL AUTO_INCREMENT COMMENT '挂号主键',
  reg_no        VARCHAR(32)   NOT NULL COMMENT '挂号单号',
  patient_id    BIGINT        NOT NULL COMMENT '患者ID',
  schedule_id   BIGINT        NOT NULL COMMENT '排班ID',
  queue_no      INT           NOT NULL COMMENT '排队序号',
  reg_channel   TINYINT       NOT NULL COMMENT '1在线预约 2窗口挂号',
  reg_fee       DECIMAL(10,2) NOT NULL COMMENT '挂号费快照',
  status        TINYINT       NOT NULL DEFAULT 0 COMMENT '0待缴费 1待就诊 2已就诊 3退号待退费 4已退号/取消 5爽约',
  pay_expire_at DATETIME      NOT NULL COMMENT '缴费截止时间',
  operator_id   BIGINT        NULL     COMMENT '窗口经办人ID',
  created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '挂号时间',
  updated_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (reg_id),
  UNIQUE KEY uk_reg_no (reg_no),
  UNIQUE KEY uk_reg_schedule_queue (schedule_id, queue_no),
  KEY idx_reg_patient_status (patient_id, status),
  KEY idx_reg_status_expire (status, pay_expire_at),
  KEY idx_reg_pat_sched_status (patient_id, schedule_id, status),
  CONSTRAINT chk_reg_queue CHECK (queue_no > 0),
  CONSTRAINT chk_reg_channel CHECK (reg_channel IN (1, 2)),
  CONSTRAINT chk_reg_fee CHECK (reg_fee >= 0),
  CONSTRAINT chk_reg_status CHECK (status IN (0, 1, 2, 3, 4, 5)),
  CONSTRAINT fk_reg_patient FOREIGN KEY (patient_id) REFERENCES patient (patient_id) ON DELETE RESTRICT,
  CONSTRAINT fk_reg_schedule FOREIGN KEY (schedule_id) REFERENCES doctor_schedule (schedule_id) ON DELETE RESTRICT,
  CONSTRAINT fk_reg_operator FOREIGN KEY (operator_id) REFERENCES employee (emp_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='挂号单表';

-- 10. 医疗项目表
CREATE TABLE medical_item (
  item_id         BIGINT        NOT NULL AUTO_INCREMENT COMMENT '项目主键',
  item_code       VARCHAR(32)   NOT NULL COMMENT '项目编码',
  item_name       VARCHAR(100)  NOT NULL COMMENT '项目名称',
  category        TINYINT       NOT NULL COMMENT '1检查 2检验 3治疗',
  dept_id         BIGINT        NOT NULL COMMENT '执行科室ID',
  unit_price      DECIMAL(10,2) NOT NULL COMMENT '单价',
  is_reimbursable TINYINT       NOT NULL DEFAULT 1 COMMENT '0自费 1甲类 2乙类',
  reimburse_ratio DECIMAL(4,2)  NOT NULL DEFAULT 0.00 COMMENT '报销比例',
  status          TINYINT       NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  PRIMARY KEY (item_id),
  UNIQUE KEY uk_item_code (item_code),
  CONSTRAINT chk_item_cat CHECK (category IN (1, 2, 3)),
  CONSTRAINT chk_item_price CHECK (unit_price >= 0),
  CONSTRAINT chk_item_reimb CHECK (is_reimbursable IN (0, 1, 2)),
  CONSTRAINT chk_item_ratio CHECK (reimburse_ratio >= 0 AND reimburse_ratio <= 1),
  CONSTRAINT chk_item_status CHECK (status IN (0, 1)),
  CONSTRAINT fk_item_dept FOREIGN KEY (dept_id) REFERENCES department (dept_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='医疗项目表';

-- 11. 病历表
CREATE TABLE medical_record (
  record_id       BIGINT        NOT NULL AUTO_INCREMENT COMMENT '病历主键',
  reg_id          BIGINT        NOT NULL COMMENT '挂号单ID（1:0..1）',
  chief_complaint VARCHAR(500)  NOT NULL COMMENT '主诉',
  diagnosis       VARCHAR(500)  NOT NULL COMMENT '诊断结果',
  treatment_plan  VARCHAR(1000) NULL     COMMENT '处置意见',
  is_locked       TINYINT       NOT NULL DEFAULT 0 COMMENT '0可编辑 1已归档锁定',
  created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (record_id),
  UNIQUE KEY uk_record_reg (reg_id),
  CONSTRAINT chk_record_locked CHECK (is_locked IN (0, 1)),
  CONSTRAINT fk_record_reg FOREIGN KEY (reg_id) REFERENCES registration (reg_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='病历表';

-- 12. 检查治疗申请单表
CREATE TABLE exam_order (
  exam_id        BIGINT        NOT NULL AUTO_INCREMENT COMMENT '检查单主键',
  exam_no        VARCHAR(32)   NOT NULL COMMENT '申请单号',
  record_id      BIGINT        NOT NULL COMMENT '病历ID',
  item_id        BIGINT        NOT NULL COMMENT '医疗项目ID',
  quantity       INT           NOT NULL DEFAULT 1 COMMENT '数量',
  unit_price     DECIMAL(10,2) NOT NULL COMMENT '单价快照',
  total_amount   DECIMAL(10,2) NOT NULL COMMENT '总金额',
  result_content TEXT          NULL     COMMENT '检查检验结果',
  executed_at    DATETIME      NULL     COMMENT '实际执行时间',
  status         TINYINT       NOT NULL DEFAULT 0 COMMENT '0待缴费 1已缴费待执行 2已执行 3已退费取消',
  created_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (exam_id),
  UNIQUE KEY uk_exam_no (exam_no),
  CONSTRAINT chk_exam_qty CHECK (quantity > 0),
  CONSTRAINT chk_exam_price CHECK (unit_price >= 0),
  CONSTRAINT chk_exam_total CHECK (total_amount >= 0),
  CONSTRAINT chk_exam_total_eq CHECK (total_amount = quantity * unit_price),
  CONSTRAINT chk_exam_status CHECK (status IN (0, 1, 2, 3)),
  CONSTRAINT fk_exam_record FOREIGN KEY (record_id) REFERENCES medical_record (record_id) ON DELETE RESTRICT,
  CONSTRAINT fk_exam_item FOREIGN KEY (item_id) REFERENCES medical_item (item_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='检查治疗申请单表';

-- 13. 药品表
CREATE TABLE medicine (
  drug_id         BIGINT        NOT NULL AUTO_INCREMENT COMMENT '药品主键',
  drug_code       VARCHAR(32)   NOT NULL COMMENT '药品编码',
  drug_name       VARCHAR(100)  NOT NULL COMMENT '药品名称',
  category        VARCHAR(50)   NOT NULL COMMENT '药品分类',
  spec            VARCHAR(80)   NOT NULL COMMENT '规格',
  unit            VARCHAR(20)   NOT NULL COMMENT '计价单位',
  supplier_name   VARCHAR(100)  NOT NULL COMMENT '供应商',
  purchase_price  DECIMAL(10,2) NOT NULL COMMENT '进价',
  retail_price    DECIMAL(10,2) NOT NULL COMMENT '零售价',
  stock_qty       INT           NOT NULL DEFAULT 0 COMMENT '实时库存',
  min_stock       INT           NOT NULL DEFAULT 10 COMMENT '库存下限',
  max_stock       INT           NOT NULL DEFAULT 1000 COMMENT '库存上限',
  expiry_date     DATE          NOT NULL COMMENT '有效期至',
  is_reimbursable TINYINT       NOT NULL DEFAULT 1 COMMENT '0自费 1甲类 2乙类',
  reimburse_ratio DECIMAL(4,2)  NOT NULL DEFAULT 0.00 COMMENT '报销比例',
  status          TINYINT       NOT NULL DEFAULT 1 COMMENT '1在售 0停用',
  PRIMARY KEY (drug_id),
  UNIQUE KEY uk_drug_code (drug_code),
  CONSTRAINT chk_med_pprice CHECK (purchase_price >= 0),
  CONSTRAINT chk_med_rprice CHECK (retail_price >= 0),
  CONSTRAINT chk_med_stock CHECK (stock_qty >= 0),
  CONSTRAINT chk_med_min CHECK (min_stock >= 0),
  CONSTRAINT chk_med_max CHECK (max_stock >= min_stock),
  CONSTRAINT chk_med_reimb CHECK (is_reimbursable IN (0, 1, 2)),
  CONSTRAINT chk_med_ratio CHECK (reimburse_ratio >= 0 AND reimburse_ratio <= 1),
  CONSTRAINT chk_med_status CHECK (status IN (0, 1))
) ENGINE=InnoDB COMMENT='药品表';

-- 14. 药品处方表
CREATE TABLE prescription (
  rx_id        BIGINT        NOT NULL AUTO_INCREMENT COMMENT '处方主键',
  rx_no        VARCHAR(32)   NOT NULL COMMENT '处方号',
  record_id    BIGINT        NOT NULL COMMENT '病历ID',
  total_amount DECIMAL(10,2) NOT NULL COMMENT '处方总金额',
  expire_at    DATETIME      NOT NULL COMMENT '有效期截止时间',
  status       TINYINT       NOT NULL DEFAULT 0 COMMENT '0待缴费 1已缴费待发药 2已发药 3待退费作废 4已退费/作废',
  dispensed_by BIGINT        NULL     COMMENT '发药药师ID',
  dispensed_at DATETIME      NULL     COMMENT '发药时间',
  created_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '开方时间',
  updated_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (rx_id),
  UNIQUE KEY uk_rx_no (rx_no),
  KEY idx_rx_status_expire (status, expire_at),
  CONSTRAINT chk_rx_total CHECK (total_amount >= 0),
  CONSTRAINT chk_rx_status CHECK (status IN (0, 1, 2, 3, 4)),
  CONSTRAINT fk_rx_record FOREIGN KEY (record_id) REFERENCES medical_record (record_id) ON DELETE RESTRICT,
  CONSTRAINT fk_rx_dispenser FOREIGN KEY (dispensed_by) REFERENCES employee (emp_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='药品处方表';

-- 15. 处方药品明细表
CREATE TABLE prescription_item (
  id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '明细主键',
  rx_id        BIGINT        NOT NULL COMMENT '处方ID',
  drug_id      BIGINT        NOT NULL COMMENT '药品ID',
  quantity     INT           NOT NULL COMMENT '数量',
  dosage_usage VARCHAR(120)  NOT NULL COMMENT '用法用量',
  unit_price   DECIMAL(10,2) NOT NULL COMMENT '零售单价快照',
  PRIMARY KEY (id),
  UNIQUE KEY uk_rx_drug (rx_id, drug_id),
  CONSTRAINT chk_rxi_qty CHECK (quantity > 0),
  CONSTRAINT chk_rxi_price CHECK (unit_price >= 0),
  CONSTRAINT fk_rxi_rx FOREIGN KEY (rx_id) REFERENCES prescription (rx_id) ON DELETE RESTRICT,
  CONSTRAINT fk_rxi_drug FOREIGN KEY (drug_id) REFERENCES medicine (drug_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='处方药品明细表';

-- 16. 药品库存变动流水表
CREATE TABLE medicine_stock_log (
  log_id      BIGINT       NOT NULL AUTO_INCREMENT COMMENT '流水主键',
  drug_id     BIGINT       NOT NULL COMMENT '药品ID',
  change_type TINYINT      NOT NULL COMMENT '1入库 2开方扣减 3作废/退费回补 4盘点调整',
  change_qty  INT          NOT NULL COMMENT '变动数量',
  stock_after INT          NOT NULL COMMENT '变动后库存',
  rx_id       BIGINT       NULL     COMMENT '关联处方ID',
  operator_id BIGINT       NULL     COMMENT '操作员工ID（系统自动可空）',
  remark      VARCHAR(200) NULL     COMMENT '备注',
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (log_id),
  KEY idx_stocklog_drug_time (drug_id, created_at),
  CONSTRAINT chk_stocklog_type CHECK (change_type IN (1, 2, 3, 4)),
  CONSTRAINT chk_stocklog_qty CHECK (change_qty <> 0),
  CONSTRAINT chk_stocklog_after CHECK (stock_after >= 0),
  CONSTRAINT chk_stocklog_rx CHECK ((change_type IN (2, 3) AND rx_id IS NOT NULL) OR (change_type IN (1, 4) AND rx_id IS NULL)),
  CONSTRAINT chk_stocklog_sign CHECK ((change_type = 2 AND change_qty < 0) OR (change_type IN (1, 3) AND change_qty > 0) OR change_type = 4),
  CONSTRAINT fk_stocklog_drug FOREIGN KEY (drug_id) REFERENCES medicine (drug_id) ON DELETE RESTRICT,
  CONSTRAINT fk_stocklog_rx FOREIGN KEY (rx_id) REFERENCES prescription (rx_id) ON DELETE RESTRICT,
  CONSTRAINT fk_stocklog_op FOREIGN KEY (operator_id) REFERENCES employee (emp_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='药品库存变动流水表';

-- 17. 门诊缴费单表
CREATE TABLE payment_order (
  pay_id                  BIGINT        NOT NULL AUTO_INCREMENT COMMENT '缴费单主键',
  pay_no                  VARCHAR(32)   NOT NULL COMMENT '缴费单号',
  patient_id              BIGINT        NOT NULL COMMENT '患者ID',
  biz_type                TINYINT       NOT NULL COMMENT '1挂号 2处方 3检查',
  reg_id                  BIGINT        NULL     COMMENT '挂号单ID',
  rx_id                   BIGINT        NULL     COMMENT '处方ID',
  exam_id                 BIGINT        NULL     COMMENT '检查单ID',
  total_amount            DECIMAL(10,2) NOT NULL COMMENT '总金额',
  insurance_amount        DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '医保统筹支付',
  personal_account_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '医保个人账户支付',
  self_pay_amount         DECIMAL(10,2) NOT NULL COMMENT '个人自付金额',
  pay_method              TINYINT       NOT NULL COMMENT '0全额医保 1医疗卡 2现金 3微信 4支付宝 5银行卡',
  status                  TINYINT       NOT NULL DEFAULT 1 COMMENT '1已缴费 2已退费',
  cashier_id              BIGINT        NULL     COMMENT '收费员ID',
  paid_at                 DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '缴费时间',
  PRIMARY KEY (pay_id),
  UNIQUE KEY uk_pay_no (pay_no),
  UNIQUE KEY uk_pay_reg (reg_id),
  UNIQUE KEY uk_pay_rx (rx_id),
  UNIQUE KEY uk_pay_exam (exam_id),
  KEY idx_pay_patient_time (patient_id, paid_at),
  KEY idx_pay_cashier_time (cashier_id, paid_at),
  CONSTRAINT chk_pay_biz CHECK (biz_type IN (1, 2, 3)),
  CONSTRAINT chk_pay_total CHECK (total_amount >= 0),
  CONSTRAINT chk_pay_ins CHECK (insurance_amount >= 0),
  CONSTRAINT chk_pay_acct CHECK (personal_account_amount >= 0),
  CONSTRAINT chk_pay_self CHECK (self_pay_amount >= 0),
  CONSTRAINT chk_pay_sum CHECK (insurance_amount + personal_account_amount + self_pay_amount = total_amount),
  CONSTRAINT chk_pay_method CHECK ((self_pay_amount = 0 AND pay_method = 0) OR (self_pay_amount > 0 AND pay_method IN (1, 2, 3, 4, 5))),
  CONSTRAINT chk_pay_status CHECK (status IN (1, 2)),
  CONSTRAINT chk_pay_mutex CHECK (
    (biz_type = 1 AND reg_id IS NOT NULL AND rx_id IS NULL AND exam_id IS NULL) OR
    (biz_type = 2 AND rx_id IS NOT NULL AND reg_id IS NULL AND exam_id IS NULL) OR
    (biz_type = 3 AND exam_id IS NOT NULL AND reg_id IS NULL AND rx_id IS NULL)
  ),
  CONSTRAINT fk_pay_patient FOREIGN KEY (patient_id) REFERENCES patient (patient_id) ON DELETE RESTRICT,
  CONSTRAINT fk_pay_reg FOREIGN KEY (reg_id) REFERENCES registration (reg_id) ON DELETE RESTRICT,
  CONSTRAINT fk_pay_rx FOREIGN KEY (rx_id) REFERENCES prescription (rx_id) ON DELETE RESTRICT,
  CONSTRAINT fk_pay_exam FOREIGN KEY (exam_id) REFERENCES exam_order (exam_id) ON DELETE RESTRICT,
  CONSTRAINT fk_pay_cashier FOREIGN KEY (cashier_id) REFERENCES employee (emp_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='门诊缴费单表';

-- 18. 医疗卡交易流水表
CREATE TABLE medical_card_txn (
  txn_id        BIGINT        NOT NULL AUTO_INCREMENT COMMENT '流水主键',
  txn_no        VARCHAR(32)   NOT NULL COMMENT '流水号',
  card_id       BIGINT        NOT NULL COMMENT '医疗卡ID',
  txn_type      TINYINT       NOT NULL COMMENT '1充值 2消费 3退费入账 4注销退余',
  amount        DECIMAL(10,2) NOT NULL COMMENT '金额',
  balance_after DECIMAL(10,2) NOT NULL COMMENT '交易后余额',
  pay_id        BIGINT        NULL     COMMENT '关联缴费单ID',
  operator_id   BIGINT        NULL     COMMENT '经办人ID',
  created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '交易时间',
  PRIMARY KEY (txn_id),
  UNIQUE KEY uk_card_txn_no (txn_no),
  UNIQUE KEY uk_card_txn_pay_type (pay_id, txn_type),
  CONSTRAINT chk_txn_type CHECK (txn_type IN (1, 2, 3, 4)),
  CONSTRAINT chk_txn_amount CHECK (amount > 0),
  CONSTRAINT chk_txn_bal CHECK (balance_after >= 0),
  CONSTRAINT chk_txn_pay_link CHECK ((txn_type IN (2, 3) AND pay_id IS NOT NULL) OR (txn_type IN (1, 4) AND pay_id IS NULL)),
  CONSTRAINT fk_txn_card FOREIGN KEY (card_id) REFERENCES medical_card (card_id) ON DELETE RESTRICT,
  CONSTRAINT fk_txn_pay FOREIGN KEY (pay_id) REFERENCES payment_order (pay_id) ON DELETE RESTRICT,
  CONSTRAINT fk_txn_op FOREIGN KEY (operator_id) REFERENCES employee (emp_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='医疗卡交易流水表';

-- 19. 退费记录表
CREATE TABLE refund_record (
  refund_id     BIGINT        NOT NULL AUTO_INCREMENT COMMENT '退费主键',
  refund_no     VARCHAR(32)   NOT NULL COMMENT '退费单号',
  pay_id        BIGINT        NOT NULL COMMENT '原缴费单ID（1:0..1防重）',
  refund_amount DECIMAL(10,2) NOT NULL COMMENT '整单撤销总金额',
  reason        VARCHAR(200)  NOT NULL COMMENT '退费原因',
  operator_id   BIGINT        NOT NULL COMMENT '经办人ID',
  refunded_at   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '退费时间',
  PRIMARY KEY (refund_id),
  UNIQUE KEY uk_refund_no (refund_no),
  UNIQUE KEY uk_refund_pay (pay_id),
  CONSTRAINT chk_refund_amt CHECK (refund_amount >= 0),
  CONSTRAINT fk_refund_pay FOREIGN KEY (pay_id) REFERENCES payment_order (pay_id) ON DELETE RESTRICT,
  CONSTRAINT fk_refund_op FOREIGN KEY (operator_id) REFERENCES employee (emp_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='退费记录表';

-- 20. 医保报销异常审核表
CREATE TABLE insurance_audit_alert (
  alert_id     BIGINT       NOT NULL AUTO_INCREMENT COMMENT '预警主键',
  pay_id       BIGINT       NOT NULL COMMENT '关联缴费单ID',
  risk_type    TINYINT      NOT NULL COMMENT '1虚假就医 2冒名顶替 3过度医疗 4高频异常',
  risk_score   DECIMAL(5,2) NOT NULL COMMENT '风险评分',
  risk_detail  VARCHAR(500) NOT NULL COMMENT '异常依据',
  audit_status TINYINT      NOT NULL DEFAULT 0 COMMENT '0待复核 1正常放行 2异常退回',
  auditor_id   BIGINT       NULL     COMMENT '复核管理员ID',
  audit_remark VARCHAR(200) NULL     COMMENT '复核备注',
  audited_at   DATETIME     NULL     COMMENT '复核时间',
  created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
  PRIMARY KEY (alert_id),
  CONSTRAINT chk_audit_type CHECK (risk_type IN (1, 2, 3, 4)),
  CONSTRAINT chk_audit_score CHECK (risk_score >= 0 AND risk_score <= 100),
  CONSTRAINT chk_audit_status CHECK (audit_status IN (0, 1, 2)),
  CONSTRAINT fk_audit_pay FOREIGN KEY (pay_id) REFERENCES payment_order (pay_id) ON DELETE RESTRICT,
  CONSTRAINT fk_audit_auditor FOREIGN KEY (auditor_id) REFERENCES employee (emp_id) ON DELETE RESTRICT
) ENGINE=InnoDB COMMENT='医保报销异常审核表';

-- 不可更新只读视图（ALGORITHM=TEMPTABLE）：患者缴费明细综合视图
CREATE OR REPLACE ALGORITHM=TEMPTABLE VIEW v_patient_billing_detail AS
SELECT p.pay_id, p.pay_no, p.patient_id, pt.full_name AS patient_name,
       p.biz_type, p.total_amount, p.insurance_amount, p.personal_account_amount,
       p.self_pay_amount, p.pay_method, p.status, p.paid_at
FROM payment_order p
JOIN patient pt ON p.patient_id = pt.patient_id;

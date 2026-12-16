-- ============================================================================
-- 智慧医疗收费平台 MySQL 8.0.16+ 初始化数据脚本（开发环境单次执行示例，未做幂等）
-- 说明：请先执行 schema.sql 创建库表后，再执行本脚本导入基础字典与管理员账号。
-- 开发环境默认管理员账号：admin / admin123（生产环境部署前务必修改密码）
-- ============================================================================

USE smart_medical_billing;

-- 1. 基础角色初始化（5 类固定角色）
INSERT INTO sys_role (role_code, role_name, description) VALUES
('PATIENT',    '患者',     '自助注册、预约挂号、查病历与缴费'),
('CASHIER',    '收费员',   '窗口建档、医疗卡办理、挂号收费与退费'),
('DOCTOR',     '医生',     '接诊、病历撰写、检查与处方开具'),
('PHARMACIST', '开药药师', '药品库存维护与已缴费处方审方发药'),
('ADMIN',      '管理员',   '系统运维、排班与科室管理、统计与异常复核');

-- 2. 示例部门科室初始化
INSERT INTO department (dept_code, dept_name, dept_type, leader_name) VALUES
('D001', '内科门诊',   1, '张主任'),
('D002', '外科门诊',   1, '李主任'),
('D003', '医学检验科', 2, '王主任'),
('D004', '门诊西药房', 3, '陈药师'),
('D005', '信息收费处', 4, '刘主管');

-- 3. 默认管理员账号（开发环境示例密码 admin123，部署前务必修改）
INSERT INTO sys_user (username, password_hash, role_id)
SELECT 'admin', '$2a$10$hChSXujvOeTyMVKGZzeoTOu4uuD6A7ZugzyAwfBG95gmGCBp2DSZ6', role_id
FROM sys_role WHERE role_code = 'ADMIN';

INSERT INTO employee (user_id, emp_no, dept_id, full_name, gender, phone, title)
SELECT u.user_id, 'EMP0001', d.dept_id, '系统管理员', 1, '13800000000', '信息科主管'
FROM sys_user u, department d
WHERE u.username = 'admin' AND d.dept_code = 'D005';

-- 4. 示例医疗项目初始化
INSERT INTO medical_item (item_code, item_name, category, dept_id, unit_price, is_reimbursable, reimburse_ratio)
SELECT 'ITEM001', '血常规检查', 2, dept_id, 35.00, 1, 0.80 FROM department WHERE dept_code = 'D003';

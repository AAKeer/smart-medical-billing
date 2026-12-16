package cn.edu.hebeu.smbp.common.constant;

/**
 * 数据库 V1.2 状态与业务枚举常量（严格对应 CHECK 约束）。
 */
public final class BizStatus {

    private BizStatus() {
    }

    /** 通用启停状态：0 停用/禁用，1 启用/正常 */
    public static final int DISABLE = 0;
    public static final int ENABLE = 1;

    /** 医生排班状态：1 出诊，2 停诊 */
    public static final class ScheduleStatus {
        public static final int OPEN = 1;
        public static final int CLOSED = 2;
        private ScheduleStatus() {}
    }

    /** 挂号渠道：1 在线预约，2 窗口挂号 */
    public static final class RegChannel {
        public static final int ONLINE = 1;
        public static final int WINDOW = 2;
        private RegChannel() {}
    }

    /** 挂号单状态：0 待缴费，1 待就诊，2 已就诊，3 退号待退费，4 已退号/取消，5 爽约 */
    public static final class RegStatus {
        public static final int UNPAID = 0;
        public static final int WAIT_VISIT = 1;
        public static final int VISITED = 2;
        public static final int CANCEL_WAIT_REFUND = 3;
        public static final int CANCELLED = 4;
        public static final int NO_SHOW = 5;
        private RegStatus() {}
    }

    /** 处方状态：0 待缴费，1 已缴费待发药，2 已发药，3 待退费作废（审核退回），4 已退费/作废 */
    public static final class RxStatus {
        public static final int UNPAID = 0;
        public static final int PAID_WAIT_DISPENSE = 1;
        public static final int DISPENSED = 2;
        public static final int REJECTED_WAIT_REFUND = 3;
        public static final int REFUNDED_OR_VOID = 4;
        private RxStatus() {}
    }

    /** 检查治疗申请单状态：0 待缴费，1 已缴费待执行，2 已执行，3 已退费取消 */
    public static final class ExamStatus {
        public static final int UNPAID = 0;
        public static final int PAID_WAIT_EXEC = 1;
        public static final int EXECUTED = 2;
        public static final int REFUNDED = 3;
        private ExamStatus() {}
    }

    /** 医疗卡状态：1 正常，2 挂失，3 已注销 */
    public static final class CardStatus {
        public static final int NORMAL = 1;
        public static final int LOST = 2;
        public static final int CANCELLED = 3;
        private CardStatus() {}
    }

    /** 医疗卡流水类型：1 充值，2 消费，3 退费入账，4 注销退余 */
    public static final class CardTxnType {
        public static final int RECHARGE = 1;
        public static final int CONSUME = 2;
        public static final int REFUND_IN = 3;
        public static final int CANCEL_REFUND = 4;
        private CardTxnType() {}
    }

    /** 缴费业务类型：1 挂号，2 处方，3 检查 */
    public static final class PayBizType {
        public static final int REGISTRATION = 1;
        public static final int PRESCRIPTION = 2;
        public static final int EXAM = 3;
        private PayBizType() {}
    }

    /** 支付渠道：0 全额医保，1 医疗卡，2 现金，3 微信，4 支付宝，5 银行卡 */
    public static final class PayMethod {
        public static final int FULL_INSURANCE = 0;
        public static final int MEDICAL_CARD = 1;
        public static final int CASH = 2;
        public static final int WECHAT = 3;
        public static final int ALIPAY = 4;
        public static final int BANK_CARD = 5;
        private PayMethod() {}
    }

    /** 缴费单状态：1 已缴费，2 已退费 */
    public static final class PayStatus {
        public static final int PAID = 1;
        public static final int REFUNDED = 2;
        private PayStatus() {}
    }

    /** 库存变动类型：1 入库，2 开方扣减，3 作废/退费回补，4 盘点调整 */
    public static final class StockChangeType {
        public static final int INBOUND = 1;
        public static final int RX_DEDUCT = 2;
        public static final int RX_RESTORE = 3;
        public static final int STOCKTAKE = 4;
        private StockChangeType() {}
    }

    /** 公告状态：0 草稿，1 已发布，2 已下架 */
    public static final class NoticeStatus {
        public static final int DRAFT = 0;
        public static final int PUBLISHED = 1;
        public static final int OFFLINE = 2;
        private NoticeStatus() {}
    }

    /** 患者参保类型：0 自费，1 职工医保，2 居民医保 */
    public static final class InsuranceType {
        public static final int SELF_PAY = 0;
        public static final int EMPLOYEE = 1;
        public static final int RESIDENT = 2;
        private InsuranceType() {}
    }

    /** 医保报销等级：0 自费，1 甲类，2 乙类 */
    public static final class ReimburseLevel {
        public static final int SELF_PAY = 0;
        public static final int CLASS_A = 1;
        public static final int CLASS_B = 2;
        private ReimburseLevel() {}
    }

    /** 医保异常风险类型：1 虚假就医，2 冒名顶替，3 过度医疗，4 高频异常 */
    public static final class AuditRiskType {
        public static final int FAKE_VISIT = 1;
        public static final int IMPERSONATION = 2;
        public static final int OVER_TREATMENT = 3;
        public static final int HIGH_FREQUENCY = 4;
        private AuditRiskType() {}
    }

    /** 医保异常复核状态：0 待复核，1 正常放行，2 异常退回 */
    public static final class AuditStatus {
        public static final int PENDING = 0;
        public static final int PASS = 1;
        public static final int REJECT = 2;
        private AuditStatus() {}
    }
}

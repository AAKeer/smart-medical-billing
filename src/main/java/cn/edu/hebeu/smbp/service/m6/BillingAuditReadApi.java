package cn.edu.hebeu.smbp.service.m6;
import cn.edu.hebeu.smbp.vo.m6.AuditBillingContextVO;

/**
 * INT-M7-READ：M6 向 M7 提供的智能审核只读上下文读取契约（由 M6 实现，M7 在独立 REQUIRES_NEW 事务中只读调用）。
 */
public interface BillingAuditReadApi {

    AuditBillingContextVO loadAuditBillingContext(Long payId);
}

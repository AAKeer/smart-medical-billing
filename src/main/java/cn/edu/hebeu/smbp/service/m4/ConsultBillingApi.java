package cn.edu.hebeu.smbp.service.m4;
import cn.edu.hebeu.smbp.dto.m4.ExamBillingSnapshot;
import cn.edu.hebeu.smbp.dto.m4.PrescriptionBillingSnapshot;
import cn.edu.hebeu.smbp.dto.m4.RxRefundResult;

/**
 * INT-M4-02：M4 向 M6 提供的处方与检查单收费/整单退费状态流转契约。
 */
public interface ConsultBillingApi {

    /**
     * 查询待缴费处方并实时校验 status=0 且 expire_at 未过期。
     */
    PrescriptionBillingSnapshot getUnpaidRxForBilling(Long rxId);

    /**
     * 查询待缴费检查单（status=0）。
     */
    ExamBillingSnapshot getUnpaidExamForBilling(Long examId);

    /**
     * 原子更新处方（WHERE rx_id=? AND status=0 AND expire_at > NOW()）为 status=1（已缴费待发药）。
     */
    void markRxPaid(Long rxId);

    /**
     * 原子将 exam_order.status 由 0 流转为 1（已缴费待执行）。
     */
    void markExamPaid(Long examId);

    /**
     * 原子将 prescription.status 由 1 或 3 流转为 4（已退费/作废），并返回需回补库存的药品明细。
     */
    RxRefundResult markRxRefunded(Long rxId);

    /**
     * 原子将 exam_order.status 由 1 流转为 3（已退费取消）。
     */
    void markExamRefunded(Long examId);
}

package cn.edu.hebeu.smbp.service.m4;
import cn.edu.hebeu.smbp.dto.m4.PrescriptionDispenseSnapshot;
import cn.edu.hebeu.smbp.vo.m4.PaidPrescriptionVO;

import cn.edu.hebeu.smbp.common.result.PageResult;

/**
 * INT-M4-01：M4 向 M5 提供的药房审方队列查询、发药置态、驳回退回及未完结处方校验契约。
 * 实现约束：M4 实现该接口的 Bean 仅可依赖 M4 自身 Mapper，严禁反向注入 M5 接口，避免 Spring 循环依赖。
 */
public interface PrescriptionPharmacyApi {

    PageResult<PaidPrescriptionVO> listPaidRxForDispense(int pageNum, int pageSize, String keyword);

    PrescriptionDispenseSnapshot getRxForPharmacy(Long rxId);

    /**
     * 原子流转 prescription.status：1 -> 2（已发药），写入 dispensed_by 与 dispensed_at（不二次扣库）。
     */
    void markRxDispensed(Long rxId, Long pharmacistEmpId);

    /**
     * 审方驳回：原子流转 prescription.status：1 -> 3（待退费作废（审核退回）），引导收费员整单退费后再重开。
     */
    void rejectRxForModify(Long rxId, Long pharmacistEmpId, String reason);

    /**
     * 供 M5 修改药品有效期前校验是否存在未完结处方（status IN (0, 1, 3)）。
     */
    boolean hasUnfinishedRxForDrug(Long drugId);
}

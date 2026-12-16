package cn.edu.hebeu.smbp.service.impl.m5;

import cn.edu.hebeu.smbp.vo.m4.PaidPrescriptionVO;
import cn.edu.hebeu.smbp.dto.m4.PrescriptionDispenseSnapshot;
import cn.edu.hebeu.smbp.service.m4.PrescriptionPharmacyApi;
import cn.edu.hebeu.smbp.dto.m4.RxItemSnapshotDTO;
import cn.edu.hebeu.smbp.common.constant.BizStatus;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.result.PageQuery;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.common.util.DesensitizeUtil;
import cn.edu.hebeu.smbp.mapper.MedicineMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.TreeSet;

import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static cn.edu.hebeu.smbp.service.impl.m5.MedicineRules.*;

@Service
@RequiredArgsConstructor
public class PharmacyServiceImpl {
    private final PrescriptionPharmacyApi prescriptions;
    private final MedicineMapper medicines;

    /**
     * 方法描述: 查询待发药队列并脱敏患者与医生姓名
     * @param query 分页参数
     * @param keyword 可选检索关键词
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 已脱敏的待发药处方分页结果
     **/
    public PageResult<PaidPrescriptionVO> pending(PageQuery query, String keyword) {
        var page = query.toPage();
        var result = prescriptions.listPaidRxForDispense((int) page.getCurrent(), (int) page.getSize(), keyword);
        for (PaidPrescriptionVO rx : result.getRecords()) {
            rx.setFullName(DesensitizeUtil.maskName(rx.getFullName()));
            rx.setDoctorName(DesensitizeUtil.maskName(rx.getDoctorName()));
        }
        return result;
    }

    /**
     * 方法描述: 核验处方状态及药品在售状态与效期后通知 M4 发药，不重复扣库
     * @param rxId 处方 ID
     * @param empId 操作药师员工 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void dispense(Long rxId, Long empId) {
        PrescriptionDispenseSnapshot rx = prescriptions.getRxForPharmacy(rxId);
        if (rx == null) {
            throw new BizException(NOT_FOUND, "处方不存在");
        }
        if (!Integer.valueOf(BizStatus.RxStatus.PAID_WAIT_DISPENSE).equals(rx.getStatus())
                || rx.getItems() == null || rx.getItems().isEmpty()) {
            throw new BizException(BIZ_STATUS_INVALID, "处方不在待发药状态或缺少明细");
        }
        var drugIds = new TreeSet<Long>();
        for (RxItemSnapshotDTO item : rx.getItems()) {
            if (item == null || item.getDrugId() == null) {
                throw new BizException(BIZ_STATUS_INVALID, "处方药品明细不完整");
            }
            drugIds.add(item.getDrugId());
        }
        // 开方已扣库存，发药只锁定并核验在售状态与效期，允许余量为零。
        for (Long id : drugIds) {
            checkSale(lock(medicines, id));
        }
        prescriptions.markRxDispensed(rxId, empId);
    }

    /**
     * 方法描述: 通知 M4 将审方驳回的处方转为待退费作废状态
     * @param rxId 处方 ID
     * @param empId 操作药师员工 ID
     * @param reason 审方驳回原因
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void reject(Long rxId, Long empId, String reason) {
        prescriptions.rejectRxForModify(rxId, empId, reason);
    }
}

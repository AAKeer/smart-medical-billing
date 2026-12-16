package cn.edu.hebeu.smbp.module.m5;

import cn.edu.hebeu.smbp.api.m4.PaidPrescriptionVO;
import cn.edu.hebeu.smbp.api.m4.PrescriptionDispenseSnapshot;
import cn.edu.hebeu.smbp.api.m4.PrescriptionPharmacyApi;
import cn.edu.hebeu.smbp.api.m4.RxItemSnapshotDTO;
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
import static cn.edu.hebeu.smbp.module.m5.MedicineRules.*;

@Service
@RequiredArgsConstructor
public class PharmacyServiceImpl {
    private final PrescriptionPharmacyApi prescriptions;
    private final MedicineMapper medicines;

    public PageResult<PaidPrescriptionVO> pending(PageQuery query, String keyword) {
        var page = query.toPage();
        var result = prescriptions.listPaidRxForDispense((int) page.getCurrent(), (int) page.getSize(), keyword);
        for (PaidPrescriptionVO rx : result.getRecords()) {
            rx.setFullName(DesensitizeUtil.maskName(rx.getFullName()));
            rx.setDoctorName(DesensitizeUtil.maskName(rx.getDoctorName()));
        }
        return result;
    }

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

    @Transactional(rollbackFor = Exception.class)
    public void reject(Long rxId, Long empId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BizException(PARAM_INVALID, "请填写审方驳回原因");
        }
        prescriptions.rejectRxForModify(rxId, empId, reason);
    }
}

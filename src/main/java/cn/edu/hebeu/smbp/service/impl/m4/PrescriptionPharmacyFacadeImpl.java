package cn.edu.hebeu.smbp.service.impl.m4;

import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.common.util.DesensitizeUtil;
import cn.edu.hebeu.smbp.dto.m4.PrescriptionDispenseSnapshot;
import cn.edu.hebeu.smbp.service.m4.PrescriptionPharmacyApi;
import cn.edu.hebeu.smbp.vo.m4.PaidPrescriptionVO;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.constant.BizStatus.*;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import cn.edu.hebeu.smbp.mapper.m4.ConsultReadMapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static cn.edu.hebeu.smbp.service.impl.m4.ConsultRules.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class PrescriptionPharmacyFacadeImpl implements PrescriptionPharmacyApi {
    private final PrescriptionMapper prescriptions;
    private final ConsultReadMapper reads;

    /**
     * 方法描述: 分页查询待发药处方和用药明细
     * @param pageNum 页码
     * @param pageSize 每页条数
     * @param keyword 单号或患者姓名
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 脱敏审方队列
     **/
    @Override
    @Transactional(readOnly = true)
    public PageResult<PaidPrescriptionVO> listPaidRxForDispense(int pageNum, int pageSize, String keyword) {
        if (pageNum < 1 || pageSize < 1 || pageSize > 100) throw new BizException(PARAM_INVALID);
        var page = reads.pending(new Page<>(pageNum, pageSize), keyword);
        for (var row : page.getRecords()) {
            row.setFullName(DesensitizeUtil.maskName(row.getFullName()));
            row.setDoctorName(DesensitizeUtil.maskName(row.getDoctorName()));
            row.setItems(reads.items(row.getRxId()));
        }
        return PageResult.from(page);
    }

    /**
     * 方法描述: 在药房事务内先锁处方再读取明细
     * @param rxId 处方主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 处方审方快照
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public PrescriptionDispenseSnapshot getRxForPharmacy(Long rxId) {
        var rx = lockRx(prescriptions, rxId);
        return new PrescriptionDispenseSnapshot(rxId, rx.getRxNo(), rx.getRecordId(), rx.getTotalAmount(),
                rx.getExpireAt(), rx.getStatus(), reads.items(rxId));
    }

    /**
     * 方法描述: 登记发药人和发药时间
     * @param rxId 处方主键
     * @param pharmacistEmpId 药师员工编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markRxDispensed(Long rxId, Long pharmacistEmpId) {
        checkId(pharmacistEmpId);
        checkId(rxId);
        changed(prescriptions.update(null, pending(rxId).set("status", RxStatus.DISPENSED)
                .set("dispensed_by", pharmacistEmpId).setSql("dispensed_at = NOW()")));
    }

    /**
     * 方法描述: 将退回处方置为待退费并记录审方原因
     * @param rxId 处方主键
     * @param pharmacistEmpId 药师员工编号
     * @param reason 退回原因
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectRxForModify(Long rxId, Long pharmacistEmpId, String reason) {
        checkId(pharmacistEmpId);
        if (reason == null || reason.isBlank()) throw new BizException(PARAM_INVALID);
        if (lockRx(prescriptions, rxId).getStatus() != RxStatus.PAID_WAIT_DISPENSE) {
            throw new BizException(BIZ_STATUS_INVALID);
        }
        changed(prescriptions.update(null, pending(rxId).set("status", RxStatus.REJECTED_WAIT_REFUND)));
        log.info("审方退回 rxId={} pharmacist={} reason={}", rxId, pharmacistEmpId,
                reason.replaceAll("[\\p{Cntrl}\\p{N}]+", "*").replaceAll("(?i)(密码|password).*", "***"));
    }

    private UpdateWrapper<Prescription> pending(Long id) {
        return new UpdateWrapper<Prescription>().eq("rx_id", id).eq("status", RxStatus.PAID_WAIT_DISPENSE);
    }

    /**
     * 方法描述: 检查药品是否关联未完结处方
     * @param drugId 药品主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 是否存在未完结处方
     **/
    @Override
    public boolean hasUnfinishedRxForDrug(Long drugId) {
        checkId(drugId);
        return reads.unfinished(drugId);
    }
}

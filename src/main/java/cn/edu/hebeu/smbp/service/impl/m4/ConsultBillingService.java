package cn.edu.hebeu.smbp.service.impl.m4;

import cn.edu.hebeu.smbp.dto.m4.*;
import cn.edu.hebeu.smbp.service.m4.ConsultBillingApi;
import java.time.LocalDateTime;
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
@RequiredArgsConstructor
public class ConsultBillingService implements ConsultBillingApi {
    private final PrescriptionMapper prescriptions;
    private final ExamOrderMapper exams;
    private final ConsultReadMapper reads;

    /**
     * 方法描述: 校验处方有效期并读取开方单价和医保信息
     * @param rxId 处方主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 待缴处方快照
     **/
    @Override
    @Transactional(readOnly = true)
    public PrescriptionBillingSnapshot getUnpaidRxForBilling(Long rxId) {
        checkId(rxId);
        var rx = require(reads.rxBilling(rxId));
        if (rx.getStatus() != RxStatus.UNPAID || !rx.getExpireAt().isAfter(LocalDateTime.now())) {
            throw new BizException(BIZ_STATUS_INVALID);
        }
        rx.setItems(reads.billingItems(rxId));
        return rx;
    }

    /**
     * 方法描述: 读取待缴检查单和医保信息
     * @param examId 检查单主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 检查收费快照
     **/
    @Override
    public ExamBillingSnapshot getUnpaidExamForBilling(Long examId) {
        checkId(examId);
        var exam = require(reads.examBilling(examId));
        if (exam.getStatus() != ExamStatus.UNPAID) throw new BizException(BIZ_STATUS_INVALID);
        return exam;
    }

    /**
     * 方法描述: 结算时再次校验处方有效期并置为待发药
     * @param rxId 处方主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markRxPaid(Long rxId) {
        checkId(rxId);
        changed(prescriptions.update(null, new UpdateWrapper<Prescription>().eq("rx_id", rxId)
                .eq("status", RxStatus.UNPAID).apply("expire_at > NOW()").set("status", RxStatus.PAID_WAIT_DISPENSE)));
    }

    /**
     * 方法描述: 登记检查缴费
     * @param examId 检查单主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markExamPaid(Long examId) {
        transition(examId, ExamStatus.UNPAID, ExamStatus.PAID_WAIT_EXEC);
    }

    /**
     * 方法描述: 锁定未发药处方并退费，由收费模块负责调用库存回补
     * @param rxId 处方主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 按药品编号升序的回补明细
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public RxRefundResult markRxRefunded(Long rxId) {
        var rx = lockRx(prescriptions, rxId);
        if (rx.getStatus() != RxStatus.PAID_WAIT_DISPENSE && rx.getStatus() != RxStatus.REJECTED_WAIT_REFUND) {
            throw new BizException(BIZ_STATUS_INVALID);
        }
        changed(prescriptions.update(null, new UpdateWrapper<Prescription>().eq("rx_id", rxId)
                .eq("status", rx.getStatus()).set("status", RxStatus.REFUNDED_OR_VOID)));
        return new RxRefundResult(rxId, rx.getRxNo(), reads.items(rxId));
    }

    /**
     * 方法描述: 退费取消尚未执行的检查单
     * @param examId 检查单主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markExamRefunded(Long examId) {
        transition(examId, ExamStatus.PAID_WAIT_EXEC, ExamStatus.REFUNDED);
    }

    private void transition(Long id, int from, int to) {
        checkId(id);
        changed(exams.update(null, new UpdateWrapper<ExamOrder>().eq("exam_id", id)
                .eq("status", from).set("status", to)));
    }
}

package cn.edu.hebeu.smbp.service.impl.m4;

import cn.edu.hebeu.smbp.common.util.BizNoGenerator;
import cn.edu.hebeu.smbp.service.m2.BaseDataQueryApi;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import cn.edu.hebeu.smbp.dto.m4.ConsultForm.*;
import java.util.List;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.constant.BizStatus.*;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static cn.edu.hebeu.smbp.service.impl.m4.ConsultRules.*;

@Service
@RequiredArgsConstructor
public class ExamOrderService {
    private final MedicalRecordService records;
    private final BaseDataQueryApi baseData;
    private final ExamOrderMapper exams;

    /**
     * 方法描述: 逐项锁定价格并生成独立检查申请单
     * @param form 检查项目
     * @param doctorId 医生员工编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 已创建的检查申请
     **/
    @Transactional(rollbackFor = Exception.class)
    public List<ExamOrder> createExamOrders(Exams form, Long doctorId) {
        MedicalRecordService.editable(records.lockOwned(form.recordId(), doctorId));
        List<ExamOrder> orders = new ArrayList<>();
        for (var item : form.items()) {
            var snapshot = baseData.getActiveItemSnapshot(item.itemId());
            var order = new ExamOrder();
            order.setExamNo(BizNoGenerator.nextNo(BizNoGenerator.EXAM));
            order.setRecordId(form.recordId());
            order.setItemId(item.itemId());
            order.setQuantity(item.quantity());
            order.setUnitPrice(snapshot.getUnitPrice().setScale(2, RoundingMode.HALF_UP));
            order.setTotalAmount(order.getUnitPrice().multiply(BigDecimal.valueOf(item.quantity())));
            if (order.getTotalAmount().precision() > 10) throw new BizException(PARAM_INVALID, "检查金额超限");
            order.setStatus(ExamStatus.UNPAID);
            changed(exams.insert(order));
            orders.add(order);
        }
        return orders;
    }

    /**
     * 方法描述: 录入已付费检查的执行时间和结果
     * @param examId 检查单主键
     * @param doctorId 医生员工编号
     * @param form 检查结果
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void submitExamResult(Long examId, Long doctorId, ExamResult form) {
        var exam = require(exams.selectById(examId));
        records.lockOwned(exam.getRecordId(), doctorId);
        if (exam.getStatus() != ExamStatus.PAID_WAIT_EXEC) throw new BizException(BIZ_STATUS_INVALID);
        changed(exams.update(null, new UpdateWrapper<ExamOrder>().eq("exam_id", examId)
                .eq("status", ExamStatus.PAID_WAIT_EXEC).set("status", ExamStatus.EXECUTED)
                .set("result_content", form.resultContent()).setSql("executed_at = NOW()")));
    }
}

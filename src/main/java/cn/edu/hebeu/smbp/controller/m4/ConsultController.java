package cn.edu.hebeu.smbp.controller.m4;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.Result;
import cn.edu.hebeu.smbp.dto.m4.ConsultForm.*;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.service.impl.m4.*;
import cn.edu.hebeu.smbp.vo.m4.VisitDetailVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.edu.hebeu.smbp.common.security.SecurityContextUtil.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ConsultController {
    private final MedicalRecordService records;
    private final ExamOrderService exams;
    private final PrescriptionService prescriptions;

    /**
     * 方法描述: 开始接诊或加载草稿
     * @param regId 挂号主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 病历草稿
     **/
    @PostMapping("/visits/{regId}/start")
    @PreAuthorize("hasRole('DOCTOR')")
    @AntiRepeat(biz = "visit_start", key = "#regId")
    public Result<MedicalRecord> start(@PathVariable Long regId) {
        return Result.ok(records.startVisit(regId, getCurrentEmpId()));
    }

    /**
     * 方法描述: 保存接诊病历
     * @param regId 挂号主键
     * @param form 病历内容
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 保存结果
     **/
    @PostMapping("/visits/{regId}/record")
    @PreAuthorize("hasRole('DOCTOR')")
    @AntiRepeat(biz = "visit_record", key = "#regId")
    public Result<Void> save(@PathVariable Long regId, @Valid @RequestBody Draft form) {
        records.saveMedicalRecord(regId, getCurrentEmpId(), form);
        return Result.ok();
    }

    /**
     * 方法描述: 完成接诊并锁定病历
     * @param regId 挂号主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 归档结果
     **/
    @PostMapping("/visits/{regId}/finish")
    @PreAuthorize("hasRole('DOCTOR')")
    @AntiRepeat(biz = "visit_finish", key = "#regId")
    public Result<Void> finish(@PathVariable Long regId) {
        records.finishVisit(regId, getCurrentEmpId());
        return Result.ok();
    }

    /**
     * 方法描述: 查看本人诊疗记录
     * @param regId 挂号主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 病历、检查、处方与明细
     **/
    @GetMapping("/visits/{regId}/detail")
    @PreAuthorize("hasAnyRole('DOCTOR','PATIENT')")
    public Result<VisitDetailVO> detail(@PathVariable Long regId) {
        return Result.ok(records.detail(regId, getCurrentUser()));
    }

    /**
     * 方法描述: 申请检查治疗项目
     * @param form 检查申请内容
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 逐项生成的检查单
     **/
    @PostMapping("/exam-orders")
    @PreAuthorize("hasRole('DOCTOR')")
    @AntiRepeat(biz = "exam_create", key = "#form.recordId")
    public Result<List<ExamOrder>> createExams(@Valid @RequestBody Exams form) {
        return Result.ok(exams.createExamOrders(form, getCurrentEmpId()));
    }

    /**
     * 方法描述: 提交检查结果
     * @param examId 检查单主键
     * @param form 结果内容
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 执行结果
     **/
    @PutMapping("/exam-orders/{examId}/result")
    @PreAuthorize("hasRole('DOCTOR')")
    @AntiRepeat(biz = "exam_result", key = "#examId")
    public Result<Void> result(@PathVariable Long examId, @Valid @RequestBody ExamResult form) {
        exams.submitExamResult(examId, getCurrentEmpId(), form);
        return Result.ok();
    }

    /**
     * 方法描述: 开具药品处方
     * @param form 处方内容
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 待缴费处方
     **/
    @PostMapping("/prescriptions")
    @PreAuthorize("hasRole('DOCTOR')")
    @AntiRepeat(biz = "rx_create", key = "#form.recordId")
    public Result<Prescription> create(@Valid @RequestBody Rx form) {
        return Result.ok(prescriptions.createPrescription(form, getCurrentEmpId()));
    }

    /**
     * 方法描述: 为已退费或作废处方重开替代处方
     * @param oldRxId 原处方主键
     * @param form 替代药品明细
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 新处方
     **/
    @PostMapping("/prescriptions/{oldRxId}/reissue")
    @PreAuthorize("hasRole('DOCTOR')")
    @AntiRepeat(biz = "rx_reissue", key = "#oldRxId")
    public Result<Prescription> reissue(@PathVariable Long oldRxId, @Valid @RequestBody Reissue form) {
        return Result.ok(prescriptions.reissuePrescription(oldRxId, form, getCurrentEmpId()));
    }

    /**
     * 方法描述: 作废本人开具的未缴费处方
     * @param rxId 处方主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 作废结果
     **/
    @PostMapping("/prescriptions/{rxId}/void")
    @PreAuthorize("hasRole('DOCTOR')")
    @AntiRepeat(biz = "rx_void", key = "#rxId")
    public Result<Void> voidRx(@PathVariable Long rxId) {
        prescriptions.voidUnpaidRx(rxId, getCurrentEmpId());
        return Result.ok();
    }
}

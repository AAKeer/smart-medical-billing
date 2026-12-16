package cn.edu.hebeu.smbp.service.impl.m4;

import cn.edu.hebeu.smbp.common.constant.RoleCode;
import cn.edu.hebeu.smbp.common.security.LoginUser;
import cn.edu.hebeu.smbp.common.util.DesensitizeUtil;
import cn.edu.hebeu.smbp.service.m3.RegistrationConsultApi;
import cn.edu.hebeu.smbp.vo.m4.VisitDetailVO;
import cn.edu.hebeu.smbp.dto.m4.ConsultForm.*;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import cn.edu.hebeu.smbp.common.exception.BizException;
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
public class MedicalRecordService {
    private final RegistrationConsultApi registrations;
    private final MedicalRecordMapper records;
    private final ExamOrderMapper exams;
    private final PrescriptionMapper prescriptions;
    private final ConsultReadMapper reads;

    /**
     * 方法描述: 载入已有草稿或调用挂号模块开始接诊并新建草稿
     * @param regId 挂号主键
     * @param doctorId 医生员工编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 病历草稿
     **/
    @Transactional(rollbackFor = Exception.class)
    public MedicalRecord startVisit(Long regId, Long doctorId) {
        var record = records.selectOne(new QueryWrapper<MedicalRecord>().eq("reg_id", regId));
        if (record != null) {
            checkDoctor(record, doctorId);
            editable(record);
            return record;
        }
        registrations.startVisit(regId, doctorId);
        record = new MedicalRecord();
        record.setRegId(regId);
        record.setChiefComplaint("");
        record.setDiagnosis("");
        record.setIsLocked(0);
        changed(records.insert(record));
        return record;
    }

    /**
     * 方法描述: 保存尚未归档的病历字段
     * @param regId 挂号主键
     * @param doctorId 医生员工编号
     * @param form 病历内容
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void saveMedicalRecord(Long regId, Long doctorId, Draft form) {
        var record = draft(regId, doctorId);
        changed(records.update(null, current(record)
                .set(form.chiefComplaint() != null, "chief_complaint", form.chiefComplaint())
                .set(form.diagnosis() != null, "diagnosis", form.diagnosis())
                .set(form.treatmentPlan() != null, "treatment_plan", form.treatmentPlan())
                .setSql("updated_at = NOW()")));
    }

    /**
     * 方法描述: 核验主诉与诊断并归档病历
     * @param regId 挂号主键
     * @param doctorId 医生员工编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void finishVisit(Long regId, Long doctorId) {
        var record = draft(regId, doctorId);
        if (record.getChiefComplaint().isBlank() || record.getDiagnosis().isBlank()) {
            throw new BizException(BIZ_RULE_INVALID, "完成接诊前请填写主诉和诊断");
        }
        changed(records.update(null, current(record).set("is_locked", 1)));
    }

    private UpdateWrapper<MedicalRecord> current(MedicalRecord record) {
        return new UpdateWrapper<MedicalRecord>().eq("record_id", record.getRecordId()).eq("is_locked", 0);
    }

    private MedicalRecord draft(Long regId, Long doctorId) {
        var record = require(records.selectOne(new QueryWrapper<MedicalRecord>().eq("reg_id", regId).last("FOR UPDATE")));
        checkDoctor(record, doctorId);
        editable(record);
        return record;
    }

    MedicalRecord lockOwned(Long recordId, Long doctorId) {
        var record = require(records.selectOne(new QueryWrapper<MedicalRecord>().eq("record_id", recordId).last("FOR UPDATE")));
        checkDoctor(record, doctorId);
        return record;
    }

    private void checkDoctor(MedicalRecord record, Long doctorId) {
        if (!doctorId.equals(require(registrations.getRegBasic(record.getRegId())).getDoctorId())) {
            throw new BizException(ACCOUNT_DISABLED_OR_FORBIDDEN);
        }
    }

    static void editable(MedicalRecord record) {
        if (record.getIsLocked() != 0) throw new BizException(BIZ_STATUS_INVALID, "病历已锁定");
    }

    /**
     * 方法描述: 验证接诊医生或患者本人身份并读取诊疗详情
     * @param regId 挂号主键
     * @param user 登录身份
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 脱敏诊疗详情
     **/
    @Transactional(readOnly = true)
    public VisitDetailVO detail(Long regId, LoginUser user) {
        var reg = require(registrations.getRegBasic(regId));
        boolean owner = switch (user.getRoleCode()) {
            case RoleCode.DOCTOR -> user.getEmpId() != null && user.getEmpId().equals(reg.getDoctorId());
            case RoleCode.PATIENT -> user.getPatientId() != null && user.getPatientId().equals(reg.getPatientId());
            default -> false;
        };
        if (!owner) throw new BizException(ACCOUNT_DISABLED_OR_FORBIDDEN);
        var record = require(records.selectOne(new QueryWrapper<MedicalRecord>().eq("reg_id", regId)));
        var orders = exams.selectList(new QueryWrapper<ExamOrder>().eq("record_id", record.getRecordId())
                .orderByAsc("exam_id")).stream()
                .map(a -> new VisitDetailVO.ExamDetail(a, reads.examBilling(a.getExamId()).getItemName())).toList();
        var rx = prescriptions.selectList(new QueryWrapper<Prescription>().eq("record_id", record.getRecordId())
                .orderByAsc("rx_id")).stream()
                .map(x -> new VisitDetailVO.RxDetail(x, reads.items(x.getRxId()))).toList();
        return new VisitDetailVO(reg.getRegNo(), DesensitizeUtil.maskName(reg.getFullName()),
                DesensitizeUtil.maskName(reg.getDoctorName()), reg.getDeptName(), record, orders, rx);
    }
}

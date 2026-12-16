package cn.edu.hebeu.smbp.service.impl.m3;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.dto.m3.PatientQuery;
import cn.edu.hebeu.smbp.dto.m3.PatientRequests.*;
import cn.edu.hebeu.smbp.entity.Patient;
import cn.edu.hebeu.smbp.mapper.PatientMapper;
import cn.edu.hebeu.smbp.service.m1.AccountProvisionApi;
import cn.edu.hebeu.smbp.vo.m3.PatientVO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;

@Service
@RequiredArgsConstructor
public class PatientService {
    private final PatientMapper patients;
    private final AccountProvisionApi accounts;

    /**
     * 方法描述: 创建登录账号并建档
     * @param req 注册资料
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 患者编号
     **/
    @Transactional(rollbackFor = Exception.class)
    public Long register(Register req) {
        return insert(req, accounts.createPatientAccount(req.getUsername(), req.getPassword()));
    }

    /**
     * 方法描述: 窗口建档
     * @param req 患者信息
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 患者编号
     **/
    @Transactional(rollbackFor = Exception.class)
    public Long create(Create req) {
        return insert(req, null);
    }

    private Long insert(Create req, Long userId) {
        Patient patient = new Patient();
        patient.setIdCard(req.getIdCard());
        patient.setUserId(userId);
        patient.setFullName(req.getFullName());
        patient.setPhone(req.getPhone());
        patient.setGender(req.getGender());
        patient.setBirthDate(req.getBirthDate());
        patient.setInsuranceType(req.getInsuranceType());
        patients.insert(patient);
        return patient.getPatientId();
    }

    Patient lock(Long patientId) {
        Patient patient = patients.selectOne(new QueryWrapper<Patient>().eq("patient_id", patientId).last("FOR UPDATE"));
        if (patient == null) throw new BizException(NOT_FOUND);
        return patient;
    }

    /**
     * 方法描述: 为未绑定的档案创建账号
     * @param patientId 患者编号
     * @param req 账号资料
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void bind(Long patientId, Account req) {
        if (lock(patientId).getUserId() != null) throw new BizException(BIZ_ALREADY_EXISTS, "档案已绑定账号");
        Patient patch = new Patient();
        patch.setUserId(accounts.createPatientAccount(req.username(), req.password()));
        save(patientId, patch);
    }

    /**
     * 方法描述: 窗口仅更新非空的基本资料和参保类型
     * @param patientId 患者编号
     * @param req 基本资料
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void update(Long patientId, Profile req) {
        UpdateWrapper<Patient> changes = new UpdateWrapper<Patient>().eq("patient_id", patientId)
                .set(req.getFullName() != null, "full_name", req.getFullName())
                .set(req.getPhone() != null, "phone", req.getPhone())
                .set(req.getGender() != null, "gender", req.getGender())
                .set(req.getBirthDate() != null, "birth_date", req.getBirthDate())
                .set(req.getInsuranceType() != null, "insurance_type", req.getInsuranceType());
        if (changes.getSqlSet() == null) {
            if (patients.selectById(patientId) == null) throw new BizException(NOT_FOUND);
            return;
        }
        if (patients.update(null, changes) != 1) throw new BizException(NOT_FOUND);
    }

    /**
     * 方法描述: 更新本人手机号
     * @param patientId 当前患者编号
     * @param phone 新手机号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void contact(Long patientId, String phone) {
        Patient patch = new Patient();
        patch.setPhone(phone);
        save(patientId, patch);
    }

    private void save(Long patientId, Patient patch) {
        patch.setPatientId(patientId);
        if (patients.updateById(patch) != 1) throw new BizException(NOT_FOUND);
    }

    /**
     * 方法描述: 读取脱敏患者档案
     * @param patientId 患者编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 患者详情
     **/
    public PatientVO detail(Long patientId) {
        Patient patient = patients.selectById(patientId);
        if (patient == null) throw new BizException(NOT_FOUND);
        return PatientVO.from(patient);
    }

    /**
     * 方法描述: 分页检索患者档案
     * @param query 筛选条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 脱敏档案分页
     **/
    public PageResult<PatientVO> search(PatientQuery query) {
        Page<Patient> page = patients.selectPage(query.toPage(), new QueryWrapper<Patient>()
                .eq(query.getPatientId() != null, "patient_id", query.getPatientId())
                .eq(query.getPhone() != null, "phone", query.getPhone())
                .eq(query.getIdCard() != null, "id_card", query.getIdCard())
                .like(query.getFullName() != null, "full_name", query.getFullName())
                .orderByDesc("patient_id"));
        return PageResult.of(page.getRecords().stream().map(PatientVO::from).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }
}

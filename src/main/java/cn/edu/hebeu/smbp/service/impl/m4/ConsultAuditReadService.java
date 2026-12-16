package cn.edu.hebeu.smbp.service.impl.m4;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.util.DesensitizeUtil;
import cn.edu.hebeu.smbp.mapper.m4.ConsultReadMapper;
import cn.edu.hebeu.smbp.service.m4.ConsultAuditReadApi;
import cn.edu.hebeu.smbp.vo.m4.ReadonlyConsultDetailVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.PayBizType.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.PARAM_INVALID;
import static cn.edu.hebeu.smbp.service.impl.m4.ConsultRules.*;

@Service
@RequiredArgsConstructor
public class ConsultAuditReadService implements ConsultAuditReadApi {
    private final ConsultReadMapper reads;

    /**
     * 方法描述: 按复核业务类型读取对应单据及关联病历
     * @param bizType 挂号、处方或检查
     * @param bizId 业务主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 脱敏复核详情
     **/
    @Override
    @Transactional(readOnly = true)
    public ReadonlyConsultDetailVO getReadonlyConsultDetail(int bizType, Long bizId) {
        checkId(bizId);
        if (bizType != REGISTRATION && bizType != PRESCRIPTION && bizType != EXAM) {
            throw new BizException(PARAM_INVALID);
        }
        var detail = require(reads.audit(bizType, bizId));
        detail.setBizType(bizType);
        detail.setBizId(bizId);
        detail.setMaskedPatientName(DesensitizeUtil.maskName(detail.getMaskedPatientName()));
        detail.setDoctorName(DesensitizeUtil.maskName(detail.getDoctorName()));
        if (bizType == PRESCRIPTION) detail.setRxItems(reads.items(bizId));
        return detail;
    }
}

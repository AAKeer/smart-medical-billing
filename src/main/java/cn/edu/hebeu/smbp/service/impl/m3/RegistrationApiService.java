package cn.edu.hebeu.smbp.service.impl.m3;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;
import cn.edu.hebeu.smbp.dto.m3.RegistrationBillingSnapshot;
import cn.edu.hebeu.smbp.dto.m3.RegistrationSnapshot;
import cn.edu.hebeu.smbp.entity.Registration;
import cn.edu.hebeu.smbp.mapper.RegistrationMapper;
import cn.edu.hebeu.smbp.mapper.m3.RegistrationReadMapper;
import cn.edu.hebeu.smbp.service.m3.RegistrationBillingApi;
import cn.edu.hebeu.smbp.service.m3.RegistrationConsultApi;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.RegStatus.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;

@Service
@RequiredArgsConstructor
public class RegistrationApiService implements RegistrationConsultApi, RegistrationBillingApi {
    private final RegistrationMapper registrations;
    private final RegistrationReadMapper reads;

    /**
     * 方法描述: 读取供跨模块归属校验的挂号快照
     * @param regId 挂号编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 挂号快照
     **/
    @Override
    public RegistrationSnapshot getRegBasic(Long regId) {
        if (regId == null) throw new BizException(PARAM_INVALID);
        RegistrationSnapshot reg = reads.basic(regId);
        if (reg == null) throw new BizException(NOT_FOUND);
        return reg;
    }

    /**
     * 方法描述: 校验当前医生与待诊状态
     * @param regId 挂号编号
     * @param doctorEmpId 当前医生员工编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 待诊快照
     **/
    @Override
    public RegistrationSnapshot getRegForConsult(Long regId, Long doctorEmpId) {
        if (doctorEmpId == null) throw new BizException(PARAM_INVALID);
        var current = SecurityContextUtil.getCurrentUserOrNull();
        if (current != null && !doctorEmpId.equals(current.getEmpId())) {
            throw new BizException(ACCOUNT_DISABLED_OR_FORBIDDEN);
        }
        RegistrationSnapshot reg = getRegBasic(regId);
        if (!doctorEmpId.equals(reg.getDoctorId())) throw new BizException(ACCOUNT_DISABLED_OR_FORBIDDEN);
        if (reg.getStatus() != WAIT_VISIT) throw new BizException(BIZ_STATUS_INVALID);
        return reg;
    }

    /**
     * 方法描述: 在病历事务中将当前医生的待诊挂号置为已就诊
     * @param regId 挂号编号
     * @param doctorEmpId 当前医生员工编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 接诊后的挂号快照
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public RegistrationSnapshot startVisit(Long regId, Long doctorEmpId) {
        RegistrationSnapshot reg = getRegForConsult(regId, doctorEmpId);
        // 同价改约不会改变待诊状态，必须同时匹配校验归属时的排班。
        if (registrations.update(null, transition(regId, WAIT_VISIT, VISITED)
                .eq("schedule_id", reg.getScheduleId())) != 1) throw new BizException(CONCURRENT_CONFLICT);
        reg.setStatus(VISITED);
        return reg;
    }

    /**
     * 方法描述: 读取尚未过期的挂号缴费快照
     * @param regId 挂号编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 收费快照
     **/
    @Override
    public RegistrationBillingSnapshot getUnpaidRegForBilling(Long regId) {
        if (regId == null) throw new BizException(PARAM_INVALID);
        RegistrationBillingSnapshot reg = reads.billing(regId);
        if (reg == null) throw new BizException(NOT_FOUND);
        if (reg.getStatus() != UNPAID || !reg.getPayExpireAt().isAfter(LocalDateTime.now())) {
            throw new BizException(BIZ_STATUS_INVALID);
        }
        return reg;
    }

    /**
     * 方法描述: 按结算金额和数据库时间原子确认挂号缴费
     * @param regId 挂号编号
     * @param expectedFee 本次结算挂号费
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markRegPaid(Long regId, BigDecimal expectedFee) {
        if (expectedFee == null || expectedFee.signum() < 0) throw new BizException(PARAM_INVALID);
        if (registrations.update(null, transition(regId, UNPAID, WAIT_VISIT)
                .eq("reg_fee", expectedFee).apply("pay_expire_at > NOW()")) != 1) {
            throw new BizException(BIZ_STATUS_INVALID, "挂号状态或费用已变化，或缴费已超时");
        }
    }

    /**
     * 方法描述: 确认已退号的挂号单退款完成，不再释号
     * @param regId 挂号编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markRegRefunded(Long regId) {
        if (registrations.update(null, transition(regId, CANCEL_WAIT_REFUND, CANCELLED)) != 1) {
            throw new BizException(BIZ_STATUS_INVALID);
        }
    }

    static UpdateWrapper<Registration> transition(Long regId, int from, int to) {
        if (regId == null) throw new BizException(PARAM_INVALID);
        return new UpdateWrapper<Registration>().eq("reg_id", regId).eq("status", from).set("status", to);
    }
}

package cn.edu.hebeu.smbp.service.impl.m7;

import cn.edu.hebeu.smbp.common.constant.BizStatus.AuditStatus;
import cn.edu.hebeu.smbp.common.constant.BizStatus.PayBizType;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.dto.m7.AlertQuery;
import cn.edu.hebeu.smbp.dto.m7.ReviewRequest;
import cn.edu.hebeu.smbp.entity.InsuranceAuditAlert;
import cn.edu.hebeu.smbp.mapper.InsuranceAuditAlertMapper;
import cn.edu.hebeu.smbp.service.m4.ConsultAuditReadApi;
import cn.edu.hebeu.smbp.service.m6.BillingAuditReadApi;
import cn.edu.hebeu.smbp.vo.m7.AlertDetailVO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AuditAlertService {
    private final InsuranceAuditAlertMapper alerts;
    private final BillingAuditReadApi billing;
    private final ConsultAuditReadApi consult;

    AuditAlertService(InsuranceAuditAlertMapper alerts, @Lazy BillingAuditReadApi billing, ConsultAuditReadApi consult) {
        this.alerts = alerts;
        this.billing = billing;
        this.consult = consult;
    }

    /**
     * 方法描述: 按缴费单、风险类型和复核状态分页查询
     * @param query 筛选条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 预警分页
     **/
    public PageResult<InsuranceAuditAlert> page(AlertQuery query) {
        var filter = new QueryWrapper<InsuranceAuditAlert>()
                .eq(query.getPayId() != null, "pay_id", query.getPayId())
                .eq(query.getRiskType() != null, "risk_type", query.getRiskType())
                .eq(query.getAuditStatus() != null, "audit_status", query.getAuditStatus())
                .orderByDesc("created_at", "alert_id");
        return PageResult.from(alerts.selectPage(query.toPage(), filter));
    }

    /**
     * 方法描述: 获取预警与收费上下文，仅处方和检查调阅诊疗明细
     * @param alertId 预警主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 预警详情
     **/
    public AlertDetailVO detail(Long alertId) {
        var alert = alerts.selectById(alertId);
        if (alert == null) {
            throw new BizException(ErrorCode.NOT_FOUND);
        }
        var context = billing.loadAuditBillingContext(alert.getPayId());
        int type = context.getBizType();
        var detail = type == PayBizType.PRESCRIPTION || type == PayBizType.EXAM
                ? consult.getReadonlyConsultDetail(type, context.getBizId()) : null;
        return new AlertDetailVO(alert, context, detail);
    }

    /**
     * 方法描述: 仅对待复核记录写入一次复核结论
     * @param alertId 预警主键
     * @param request 复核结论
     * @param auditorId 管理员员工主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void review(Long alertId, ReviewRequest request, Long auditorId) {
        if (!StringUtils.hasText(request.auditRemark())) {
            throw new BizException(ErrorCode.BIZ_RULE_INVALID, "审核备注不能为空");
        }
        int changed = alerts.update(null, new UpdateWrapper<InsuranceAuditAlert>()
                .eq("alert_id", alertId).eq("audit_status", AuditStatus.PENDING)
                .set("audit_status", request.auditStatus()).set("audit_remark", request.auditRemark().strip())
                .set("auditor_id", auditorId).setSql("audited_at = NOW()"));
        if (changed == 0) {
            throw new BizException(alerts.selectById(alertId) == null
                    ? ErrorCode.NOT_FOUND : ErrorCode.CONCURRENT_CONFLICT);
        }
    }
}

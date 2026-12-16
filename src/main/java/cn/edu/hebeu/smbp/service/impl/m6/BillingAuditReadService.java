package cn.edu.hebeu.smbp.service.impl.m6;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import cn.edu.hebeu.smbp.mapper.m6.BillingReadMapper;
import cn.edu.hebeu.smbp.service.m6.BillingAuditReadApi;
import cn.edu.hebeu.smbp.vo.m6.AuditBillingContextVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BillingAuditReadService implements BillingAuditReadApi {
    private final BillingReadMapper reads;

    /**
     * 方法描述: 读取缴费时点的医保审核上下文
     * @param payId 缴费单编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 缴费和风险统计
     **/
    @Override
    @Transactional(readOnly = true)
    public AuditBillingContextVO loadAuditBillingContext(Long payId) {
        if (payId == null || payId <= 0) throw new BizException(ErrorCode.PARAM_INVALID);
        var context = reads.audit(payId);
        if (context == null) throw new BizException(ErrorCode.NOT_FOUND, "审核缴费单不存在");
        return context;
    }
}

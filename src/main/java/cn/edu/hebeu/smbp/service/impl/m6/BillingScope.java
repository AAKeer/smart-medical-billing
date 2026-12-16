package cn.edu.hebeu.smbp.service.impl.m6;

import cn.edu.hebeu.smbp.common.constant.RoleCode;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;

final class BillingScope {
    private BillingScope() {}

    static Long check(Long patientId) {
        if (SecurityContextUtil.hasRole(RoleCode.CASHIER)) return patientId;
        Long owner = SecurityContextUtil.getCurrentPatientId();
        if (patientId != null && !owner.equals(patientId)) throw new BizException(ErrorCode.ACCOUNT_DISABLED_OR_FORBIDDEN);
        return owner;
    }
}

package cn.edu.hebeu.smbp.common.security;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 当前请求登录身份上下文读取工具。
 */
public final class SecurityContextUtil {

    private SecurityContextUtil() {
    }

    public static LoginUser getCurrentUserOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        Object principal = auth.getPrincipal();
        if (principal instanceof LoginUser loginUser) {
            return loginUser;
        }
        return null;
    }

    public static LoginUser getCurrentUser() {
        LoginUser user = getCurrentUserOrNull();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return user;
    }

    public static Long getCurrentUserId() {
        return getCurrentUser().getUserId();
    }

    public static String getCurrentRoleCode() {
        return getCurrentUser().getRoleCode();
    }

    public static Long getCurrentEmpId() {
        Long empId = getCurrentUser().getEmpId();
        if (empId == null) {
            throw new BizException(ErrorCode.ACCOUNT_DISABLED_OR_FORBIDDEN, "当前账号未绑定员工档案");
        }
        return empId;
    }

    public static Long getCurrentPatientId() {
        Long patientId = getCurrentUser().getPatientId();
        if (patientId == null) {
            throw new BizException(ErrorCode.ACCOUNT_DISABLED_OR_FORBIDDEN, "当前账号未绑定患者档案");
        }
        return patientId;
    }

    public static boolean hasRole(String roleCode) {
        LoginUser user = getCurrentUserOrNull();
        return user != null && roleCode != null && roleCode.equals(user.getRoleCode());
    }
}

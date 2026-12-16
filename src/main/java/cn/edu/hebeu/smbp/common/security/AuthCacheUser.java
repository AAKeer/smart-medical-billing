package cn.edu.hebeu.smbp.common.security;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Redis 认证态缓存对象（smbp:auth:user:{userId}）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuthCacheUser {

    private Long userId;
    private String username;
    private String roleCode;
    private Integer userStatus;
    private Integer roleStatus;
    private Long empId;
    private Long patientId;

    public LoginUser toLoginUser() {
        return new LoginUser(userId, username, roleCode, empId, patientId);
    }
}

package cn.edu.hebeu.smbp.common.security;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 当前已认证登录用户上下文主体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginUser {

    private Long userId;
    private String username;
    private String roleCode;
    private Long empId;
    private Long patientId;
}

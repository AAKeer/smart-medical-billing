package cn.edu.hebeu.smbp.service.impl.m1;

import cn.edu.hebeu.smbp.service.m1.AccountProvisionApi;
import cn.edu.hebeu.smbp.common.constant.RoleCode;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.security.AuthCacheUser;
import cn.edu.hebeu.smbp.common.security.JwtTokenUtil;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import cn.edu.hebeu.smbp.dto.m1.LoginRequest;
import cn.edu.hebeu.smbp.dto.m1.UpdatePwdReq;
import cn.edu.hebeu.smbp.vo.m1.LoginVO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.ENABLE;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;

@Service
@RequiredArgsConstructor
public class AuthService implements AccountProvisionApi {
    private final SysUserMapper users;
    private final SysRoleMapper roles;
    private final EmployeeMapper employees;
    private final PatientMapper patients;
    private final PasswordEncoder passwords;
    private final JwtTokenUtil jwt;
    private final AuthCache cache;

    /**
     * 方法描述: 按患者角色创建启用账号
     * @param username 登录名
     * @param rawPassword 原始密码
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 新账号 ID
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPatientAccount(String username, String rawPassword) {
        if (username == null || username.isBlank() || username.length() > 50
                || rawPassword == null || rawPassword.isBlank()) throw new BizException(PARAM_INVALID);
        return createAccount(username, rawPassword, activeRole(RoleCode.PATIENT));
    }

    /**
     * 方法描述: 按角色编码查询启用角色
     * @param code 角色编码
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 启用的角色记录
     **/
    SysRole activeRole(String code) {
        SysRole role = roles.selectOne(new QueryWrapper<SysRole>().eq("role_code", code));
        if (role == null || role.getStatus() != ENABLE || !code.equals(role.getRoleCode())) {
            throw new BizException(BIZ_RULE_INVALID, "角色无效或已停用");
        }
        return role;
    }

    /**
     * 方法描述: 加密密码并保存指定角色的账号
     * @param username 登录名
     * @param password 原始密码
     * @param role 已校验的角色
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 新账号 ID
     **/
    @Transactional(rollbackFor = Exception.class)
    public Long createAccount(String username, String password, SysRole role) {
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(encode(password));
        user.setStatus(ENABLE);
        user.setRoleId(role.getRoleId());
        if (users.insert(user) != 1) throw new BizException(CONCURRENT_CONFLICT);
        return user.getUserId();
    }

    private String encode(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BizException(PARAM_INVALID, "密码不能超过 72 字节");
        }
        return passwords.encode(password);
    }

    /**
     * 方法描述: 核验凭据与关联身份，签发令牌并缓存认证信息
     * @param req 登录凭据
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 令牌及用户身份信息
     **/
    @Transactional(rollbackFor = Exception.class)
    public LoginVO login(LoginRequest req) {
        // 共享锁使并发停用或改角色的提交后删除晚于本次缓存写入。
        SysUser user = users.selectOne(new QueryWrapper<SysUser>().eq("username", req.username()).last("FOR SHARE"));
        checkPassword(user, req.password());
        SysRole role = roles.selectById(user.getRoleId());
        if (user.getStatus() != ENABLE || role == null || role.getStatus() != ENABLE) {
            throw new BizException(ACCOUNT_DISABLED_OR_FORBIDDEN);
        }
        Long id = user.getUserId();
        Long empId = null;
        Long patientId = null;
        String name;
        if (RoleCode.PATIENT.equals(role.getRoleCode())) {
            Patient patient = patients.selectOne(new QueryWrapper<Patient>().eq("user_id", id));
            if (patient == null) throw new BizException(ACCOUNT_DISABLED_OR_FORBIDDEN);
            patientId = patient.getPatientId();
            name = patient.getFullName();
        } else {
            Employee emp = employees.selectOne(new QueryWrapper<Employee>().eq("user_id", id));
            if (emp == null || emp.getStatus() != ENABLE) throw new BizException(ACCOUNT_DISABLED_OR_FORBIDDEN);
            empId = emp.getEmpId();
            name = emp.getFullName();
        }
        AuthCacheUser identity = new AuthCacheUser(id, user.getUsername(), role.getRoleCode(),
                user.getStatus(), role.getStatus(), empId, patientId);
        String token = jwt.generateToken(identity.toLoginUser());
        cache.put(identity);
        return new LoginVO(token, id, user.getUsername(), role.getRoleCode(), empId, patientId, name);
    }

    private void checkPassword(SysUser user, String raw) {
        if (user == null || raw.getBytes(StandardCharsets.UTF_8).length > 72
                || !passwords.matches(raw, user.getPasswordHash())) throw new BizException(LOGIN_FAILED);
    }

    /**
     * 方法描述: 验证旧密码并更新密码，提交后清除认证缓存
     * @param userId 当前账号 ID
     * @param req 原密码与新密码
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void updatePassword(Long userId, UpdatePwdReq req) {
        SysUser user = users.selectById(userId);
        checkPassword(user, req.oldPassword());
        int changed = users.update(null, new UpdateWrapper<SysUser>().eq("user_id", userId)
                .eq("password_hash", user.getPasswordHash()).set("password_hash", encode(req.newPassword())));
        if (changed != 1) throw new BizException(CONCURRENT_CONFLICT);
        cache.evictAfterCommit(userId);
    }
}

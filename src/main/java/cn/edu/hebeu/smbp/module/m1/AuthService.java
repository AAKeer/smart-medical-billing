package cn.edu.hebeu.smbp.module.m1;

import cn.edu.hebeu.smbp.api.m1.AccountProvisionApi;
import cn.edu.hebeu.smbp.common.constant.RoleCode;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.security.AuthCacheUser;
import cn.edu.hebeu.smbp.common.security.JwtTokenUtil;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import cn.edu.hebeu.smbp.module.m1.AuthController.*;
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

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPatientAccount(String username, String rawPassword) {
        return createAccount(username, rawPassword, activeRole(RoleCode.PATIENT));
    }

    SysRole activeRole(String code) {
        SysRole role = roles.selectOne(new QueryWrapper<SysRole>().eq("role_code", code));
        if (role == null || role.getStatus() != ENABLE || !code.equals(role.getRoleCode())) {
            throw new BizException(BIZ_RULE_INVALID, "角色无效或已停用");
        }
        return role;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createAccount(String username, String password, SysRole role) {
        if (username == null || username.isBlank() || username.length() > 50) {
            throw new BizException(PARAM_INVALID);
        }
        if (users.exists(new QueryWrapper<SysUser>().eq("username", username))) {
            throw new BizException(BIZ_ALREADY_EXISTS);
        }
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(encode(password));
        user.setStatus(ENABLE);
        user.setRoleId(role.getRoleId());
        if (users.insert(user) != 1) throw new BizException(CONCURRENT_CONFLICT);
        return user.getUserId();
    }

    private String encode(String password) {
        if (password == null || password.isBlank() || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BizException(PARAM_INVALID, "密码不能为空且不能超过 72 字节");
        }
        return passwords.encode(password);
    }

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

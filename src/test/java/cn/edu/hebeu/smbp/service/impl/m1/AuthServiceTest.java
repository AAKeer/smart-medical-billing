package cn.edu.hebeu.smbp.service.impl.m1;

import cn.edu.hebeu.smbp.dto.m1.LoginRequest;
import cn.edu.hebeu.smbp.dto.m1.UpdatePwdReq;
import cn.edu.hebeu.smbp.vo.m1.LoginVO;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.GlobalExceptionHandler;
import cn.edu.hebeu.smbp.common.security.*;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthServiceTest {
    final SysUserMapper users = mock();
    final SysRoleMapper roles = mock();
    final EmployeeMapper employees = mock();
    final PatientMapper patients = mock();
    final JwtTokenUtil jwt = mock();
    final StringRedisTemplate redis = mock(StringRedisTemplate.class, RETURNS_DEEP_STUBS);
    final ObjectMapper json = new ObjectMapper();
    final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    final AuthService auth = new AuthService(users, roles, employees, patients, encoder, jwt, new AuthCache(redis, json));
    final SysUser user = new SysUser();
    final SysRole role = new SysRole();
    final Employee emp = new Employee();
    final LoginRequest req = new LoginRequest("test", "secret");

    @BeforeEach
    void setup() {
        user.setUserId(7L);
        user.setUsername("test");
        user.setPasswordHash(encoder.encode("secret"));
        user.setRoleId(42L);
        user.setStatus(1);
        role.setRoleId(42L);
        role.setRoleCode("DOCTOR");
        role.setStatus(1);
        emp.setEmpId(9L);
        emp.setStatus(1);
        when(users.selectOne(any())).thenReturn(user);
        when(roles.selectById(42L)).thenReturn(role);
        when(employees.selectOne(any())).thenReturn(emp);
        when(jwt.generateToken(any())).thenReturn("token");
    }

    @Test
    void patientRoleIsQueriedByCodeAndPasswordIsHashed() {
        role.setRoleCode("PATIENT");
        when(roles.selectOne(any())).thenAnswer(call -> {
            QueryWrapper<SysRole> q = call.getArgument(0);
            assertTrue(q.getSqlSegment().contains("role_code"));
            assertTrue(q.getParamNameValuePairs().containsValue("PATIENT"));
            return role;
        });
        when(users.insert(any(SysUser.class))).thenAnswer(call -> {
            SysUser account = call.getArgument(0);
            assertEquals(42L, account.getRoleId());
            assertEquals(1, account.getStatus());
            assertTrue(encoder.matches("secret", account.getPasswordHash()));
            account.setUserId(18L);
            return 1;
        });
        assertEquals(18L, auth.createPatientAccount("new", "secret"));
    }

    @Test
    void duplicateUsernameUsesGlobalConflictCode() {
        role.setRoleCode("PATIENT");
        when(roles.selectOne(any())).thenReturn(role);
        when(users.insert(any(SysUser.class))).thenThrow(new DuplicateKeyException("uk_sys_user_username"));
        var conflict = assertThrows(DuplicateKeyException.class, () -> auth.createPatientAccount("new", "secret"));
        assertEquals(1005, new GlobalExceptionHandler().handleDuplicateKey(conflict).getBody().getCode());
        verify(users, never()).exists(any());
    }

    @Test
    void badCredentials() {
        assertEquals(2001, assertThrows(BizException.class,
                () -> auth.login(new LoginRequest("test", "wrong"))).getErrorCode().getCode());
        when(users.selectOne(any())).thenReturn(null);
        assertEquals(2001, assertThrows(BizException.class, () -> auth.login(req)).getErrorCode().getCode());
        verifyNoInteractions(jwt);
    }

    @ParameterizedTest
    @ValueSource(strings = {"user", "role", "employee"})
    void disabled(String target) {
        switch (target) {
            case "user" -> user.setStatus(0);
            case "role" -> role.setStatus(0);
            case "employee" -> emp.setStatus(0);
        }
        assertEquals(2002, assertThrows(BizException.class, () -> auth.login(req)).getErrorCode().getCode());
        verifyNoInteractions(jwt);
    }

    @Test
    void loginLockUsesWritableTransaction() throws Exception {
        var method = AuthService.class.getMethod("login", LoginRequest.class);
        var tx = method.getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        assertNotNull(tx);
        assertFalse(tx.readOnly());
        auth.login(req);
        verify(users).selectOne(argThat(query -> query.getSqlSegment().endsWith("FOR SHARE")));
    }

    @Test
    void loginWritesFilterCompatibleCache() throws Exception {
        assertEquals(9L, auth.login(req).empId());
        var expected = new AuthCacheUser(7L, "test", "DOCTOR", 1, 1, 9L, null);
        verify(jwt).generateToken(expected.toLoginUser());
        verify(redis.opsForValue()).set("smbp:auth:user:7", json.writeValueAsString(expected), Duration.ofMinutes(30));
    }

    @Test
    void patientLoginSurvivesRedisFailure() {
        role.setRoleCode("PATIENT");
        Patient patient = new Patient();
        patient.setPatientId(20L);
        patient.setFullName("李明");
        when(patients.selectOne(any())).thenReturn(patient);
        when(redis.opsForValue()).thenThrow(new IllegalStateException());
        assertEquals(new LoginVO("token", 7L, "test", "PATIENT", null, 20L, "李明"), auth.login(req));
    }

    @Test
    void passwordChangeEvictsOnlyAfterCommit() {
        when(users.selectById(7L)).thenReturn(user);
        when(users.update(isNull(), any())).thenReturn(1);
        TransactionSynchronizationManager.initSynchronization();
        try {
            assertThrows(BizException.class, () -> auth.updatePassword(7L, new UpdatePwdReq("bad", "new")));
            assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
            auth.updatePassword(7L, new UpdatePwdReq("secret", "new"));
            verify(redis, never()).delete(anyString());
            TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCommit());
            verify(redis).delete("smbp:auth:user:7");
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}

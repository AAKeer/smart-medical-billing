package cn.edu.hebeu.smbp.common;

import cn.edu.hebeu.smbp.common.constant.BizStatus;
import cn.edu.hebeu.smbp.common.constant.RoleCode;
import cn.edu.hebeu.smbp.common.security.AuthCacheUser;
import cn.edu.hebeu.smbp.common.security.JwtAuthenticationFilter;
import cn.edu.hebeu.smbp.common.security.JwtProperties;
import cn.edu.hebeu.smbp.common.security.JwtTokenUtil;
import cn.edu.hebeu.smbp.common.security.LoginUser;
import cn.edu.hebeu.smbp.entity.Employee;
import cn.edu.hebeu.smbp.entity.SysRole;
import cn.edu.hebeu.smbp.entity.SysUser;
import cn.edu.hebeu.smbp.mapper.EmployeeMapper;
import cn.edu.hebeu.smbp.mapper.PatientMapper;
import cn.edu.hebeu.smbp.mapper.SysRoleMapper;
import cn.edu.hebeu.smbp.mapper.SysUserMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    private JwtTokenUtil jwtTokenUtil;
    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private ObjectMapper objectMapper;
    private SysUserMapper sysUserMapper;
    private SysRoleMapper sysRoleMapper;
    private EmployeeMapper employeeMapper;
    private PatientMapper patientMapper;
    private JwtAuthenticationFilter filter;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        JwtProperties props = new JwtProperties();
        props.setSecret("smbp-filter-test-secret-key-for-unit-tests-2026");
        props.setExpireSeconds(3600L);
        jwtTokenUtil = new JwtTokenUtil(props);

        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        objectMapper = new ObjectMapper();
        sysUserMapper = mock(SysUserMapper.class);
        sysRoleMapper = mock(SysRoleMapper.class);
        employeeMapper = mock(EmployeeMapper.class);
        patientMapper = mock(PatientMapper.class);

        filter = new JwtAuthenticationFilter(
                jwtTokenUtil, redisTemplate, objectMapper,
                sysUserMapper, sysRoleMapper, employeeMapper, patientMapper
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void authenticatesFromRedisCacheWhenValid() throws Exception {
        String token = jwtTokenUtil.generateToken(new LoginUser(1L, "admin", RoleCode.ADMIN, 10L, null));
        AuthCacheUser cached = new AuthCacheUser(1L, "admin", RoleCode.ADMIN, BizStatus.ENABLE, BizStatus.ENABLE, 10L, null);
        when(valueOps.get("smbp:auth:user:1")).thenReturn(objectMapper.writeValueAsString(cached));

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        filter.doFilter(req, resp, new MockFilterChain());

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        LoginUser principal = (LoginUser) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertEquals(1L, principal.getUserId());
        assertEquals(RoleCode.ADMIN, principal.getRoleCode());
    }

    @Test
    void fallsBackToDbWhenRedisFailsAndWritesCache() throws Exception {
        String token = jwtTokenUtil.generateToken(new LoginUser(2L, "doc1", RoleCode.DOCTOR, 20L, null));
        when(valueOps.get(anyString())).thenThrow(new RedisConnectionFailureException("redis down"));

        SysUser user = new SysUser();
        user.setUserId(2L);
        user.setUsername("doc1");
        user.setRoleId(3L);
        user.setStatus(BizStatus.ENABLE);
        when(sysUserMapper.selectById(2L)).thenReturn(user);

        SysRole role = new SysRole();
        role.setRoleId(3L);
        role.setRoleCode(RoleCode.DOCTOR);
        role.setStatus(BizStatus.ENABLE);
        when(sysRoleMapper.selectById(3L)).thenReturn(role);

        Employee emp = new Employee();
        emp.setEmpId(20L);
        emp.setUserId(2L);
        emp.setStatus(BizStatus.ENABLE);
        when(employeeMapper.selectOne(any())).thenReturn(emp);

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        filter.doFilter(req, resp, new MockFilterChain());

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        verify(valueOps).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void rejectsDisabledAccountWith403AndCode2002() throws Exception {
        String token = jwtTokenUtil.generateToken(new LoginUser(3L, "cashier", RoleCode.CASHIER, 30L, null));
        AuthCacheUser disabled = new AuthCacheUser(3L, "cashier", RoleCode.CASHIER, BizStatus.DISABLE, BizStatus.ENABLE, 30L, null);
        when(valueOps.get("smbp:auth:user:3")).thenReturn(objectMapper.writeValueAsString(disabled));

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        filter.doFilter(req, resp, new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(403, resp.getStatus());
        assertTrue(resp.getContentAsString().contains("\"code\":2002"));
    }

    @Test
    void returns500AndCode1099WhenDbQueryThrows() throws Exception {
        String token = jwtTokenUtil.generateToken(new LoginUser(4L, "pat", RoleCode.PATIENT, null, 40L));
        when(valueOps.get("smbp:auth:user:4")).thenReturn(null);
        when(sysUserMapper.selectById(4L)).thenThrow(new RuntimeException("db connection lost"));

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        filter.doFilter(req, resp, new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(500, resp.getStatus());
        assertTrue(resp.getContentAsString().contains("\"code\":1099"));
    }

    @Test
    void ignoresInvalidTokenWithoutSettingAuthentication() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer invalid.jwt.token");
        MockHttpServletResponse resp = new MockHttpServletResponse();
        filter.doFilter(req, resp, new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(200, resp.getStatus());
    }
}

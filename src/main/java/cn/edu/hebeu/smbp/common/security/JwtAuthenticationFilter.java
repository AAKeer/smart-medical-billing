package cn.edu.hebeu.smbp.common.security;

import cn.edu.hebeu.smbp.common.constant.BizStatus;
import cn.edu.hebeu.smbp.common.constant.RedisKeys;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import cn.edu.hebeu.smbp.common.result.Result;
import cn.edu.hebeu.smbp.entity.Employee;
import cn.edu.hebeu.smbp.entity.Patient;
import cn.edu.hebeu.smbp.entity.SysRole;
import cn.edu.hebeu.smbp.entity.SysUser;
import cn.edu.hebeu.smbp.mapper.EmployeeMapper;
import cn.edu.hebeu.smbp.mapper.PatientMapper;
import cn.edu.hebeu.smbp.mapper.SysRoleMapper;
import cn.edu.hebeu.smbp.mapper.SysUserMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * JWT 无状态认证过滤器：优先读 Redis 认证态，未命中或 Redis 异常回源 MySQL 校验启停状态。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenUtil jwtTokenUtil;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;
    private final SysUserMapper sysUserMapper;
    private final SysRoleMapper sysRoleMapper;
    private final EmployeeMapper employeeMapper;
    private final PatientMapper patientMapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        Long userId;
        try {
            Claims claims = jwtTokenUtil.parseClaims(token);
            userId = jwtTokenUtil.extractUserId(claims);
        } catch (JwtException | IllegalArgumentException ex) {
            log.warn("[traceId={}] JWT 解析或验签失败: {}", MDC.get("traceId"), ex.getClass().getSimpleName());
            SecurityContextHolder.clearContext();
            filterChain.doFilter(request, response);
            return;
        }

        AuthCacheUser authUser;
        try {
            authUser = loadAuthCacheUser(userId);
        } catch (Exception ex) {
            log.error("[traceId={}] 认证信息回源查询异常, userId={}, ex={}",
                    MDC.get("traceId"), userId, ex.getClass().getSimpleName(), ex);
            SecurityContextHolder.clearContext();
            writeErrorResponse(response, ErrorCode.INTERNAL_ERROR);
            return;
        }

        if (authUser == null) {
            SecurityContextHolder.clearContext();
            filterChain.doFilter(request, response);
            return;
        }

        if (!Integer.valueOf(BizStatus.ENABLE).equals(authUser.getUserStatus())
                || !Integer.valueOf(BizStatus.ENABLE).equals(authUser.getRoleStatus())) {
            SecurityContextHolder.clearContext();
            writeErrorResponse(response, ErrorCode.ACCOUNT_DISABLED_OR_FORBIDDEN);
            return;
        }

        LoginUser loginUser = authUser.toLoginUser();
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                loginUser,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + loginUser.getRoleCode()))
        );
        SecurityContextHolder.getContext().setAuthentication(authentication);
        filterChain.doFilter(request, response);
    }

    private AuthCacheUser loadAuthCacheUser(Long userId) {
        String cacheKey = RedisKeys.AUTH_USER_PREFIX + userId;
        try {
            String cachedJson = stringRedisTemplate.opsForValue().get(cacheKey);
            if (cachedJson != null && !cachedJson.isBlank()) {
                return objectMapper.readValue(cachedJson, AuthCacheUser.class);
            }
        } catch (Exception ex) {
            log.warn("[traceId={}] 读取 Redis 认证缓存失败，降级回源 MySQL, userId={}, err={}",
                    MDC.get("traceId"), userId, ex.getClass().getSimpleName());
        }

        SysUser sysUser = sysUserMapper.selectById(userId);
        if (sysUser == null) {
            return null;
        }
        SysRole sysRole = sysRoleMapper.selectById(sysUser.getRoleId());
        if (sysRole == null) {
            return null;
        }

        Employee employee = employeeMapper.selectOne(new LambdaQueryWrapper<Employee>()
                .eq(Employee::getUserId, userId)
                .last("LIMIT 1"));
        Patient patient = patientMapper.selectOne(new LambdaQueryWrapper<Patient>()
                .eq(Patient::getUserId, userId)
                .last("LIMIT 1"));

        Integer effectiveUserStatus = sysUser.getStatus();
        if (employee != null && !Integer.valueOf(BizStatus.ENABLE).equals(employee.getStatus())) {
            effectiveUserStatus = BizStatus.DISABLE;
        }

        AuthCacheUser fresh = new AuthCacheUser(
                sysUser.getUserId(),
                sysUser.getUsername(),
                sysRole.getRoleCode(),
                effectiveUserStatus,
                sysRole.getStatus(),
                employee != null ? employee.getEmpId() : null,
                patient != null ? patient.getPatientId() : null
        );

        try {
            String json = objectMapper.writeValueAsString(fresh);
            stringRedisTemplate.opsForValue().set(cacheKey, json, Duration.ofMinutes(RedisKeys.AUTH_USER_TTL_MINUTES));
        } catch (Exception ex) {
            log.warn("[traceId={}] 回写 Redis 认证缓存失败, userId={}, err={}",
                    MDC.get("traceId"), userId, ex.getClass().getSimpleName());
        }
        return fresh;
    }

    private void writeErrorResponse(HttpServletResponse response, ErrorCode errorCode) throws IOException {
        response.setStatus(errorCode.getHttpStatus().value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(errorCode)));
    }
}

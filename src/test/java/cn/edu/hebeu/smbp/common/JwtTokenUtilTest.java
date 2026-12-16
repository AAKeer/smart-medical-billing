package cn.edu.hebeu.smbp.common;

import cn.edu.hebeu.smbp.common.constant.RoleCode;
import cn.edu.hebeu.smbp.common.security.JwtProperties;
import cn.edu.hebeu.smbp.common.security.JwtTokenUtil;
import cn.edu.hebeu.smbp.common.security.LoginUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtTokenUtilTest {

    @Test
    void generateAndParseRoundTripAndRejectTamperedToken() {
        JwtProperties props = new JwtProperties();
        props.setSecret("smbp-test-secret-key-for-unit-tests-2026");
        props.setExpireSeconds(3600L);
        JwtTokenUtil tokenUtil = new JwtTokenUtil(props);

        LoginUser user = new LoginUser(1001L, "doctor_zhang", RoleCode.DOCTOR, 2001L, null);
        String token = tokenUtil.generateToken(user);

        Claims claims = tokenUtil.parseClaims(token);
        assertEquals(1001L, tokenUtil.extractUserId(claims));
        assertEquals("doctor_zhang", claims.get("username", String.class));
        assertEquals(RoleCode.DOCTOR, claims.get("roleCode", String.class));
        assertEquals(2001L, claims.get("empId", Long.class));

        String tampered = token.substring(0, token.length() - 2) + "xx";
        assertThrows(JwtException.class, () -> tokenUtil.parseClaims(tampered));
    }
}

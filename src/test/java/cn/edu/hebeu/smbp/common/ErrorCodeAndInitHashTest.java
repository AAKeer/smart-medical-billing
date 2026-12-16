package cn.edu.hebeu.smbp.common;

import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ErrorCodeAndInitHashTest {

    @Test
    void errorCodesMatchExact16FrozenCodesAndHttpStatuses() {
        ErrorCode[] values = ErrorCode.values();
        assertEquals(16, values.length);
        Set<Integer> uniqueCodes = Arrays.stream(values).map(ErrorCode::getCode).collect(Collectors.toSet());
        assertEquals(Set.of(0, 1001, 1002, 1003, 1004, 1005, 1006, 1099,
                2001, 2002, 2003, 2004, 2005, 2006, 2007, 2008), uniqueCodes);

        assertEquals(HttpStatus.OK, ErrorCode.SUCCESS.getHttpStatus());
        assertEquals(HttpStatus.BAD_REQUEST, ErrorCode.PARAM_INVALID.getHttpStatus());
        assertEquals(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED.getHttpStatus());
        assertEquals(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN.getHttpStatus());
        assertEquals(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND.getHttpStatus());
        assertEquals(HttpStatus.CONFLICT, ErrorCode.DUPLICATE_CONFLICT.getHttpStatus());
        assertEquals(HttpStatus.CONFLICT, ErrorCode.CONCURRENT_CONFLICT.getHttpStatus());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR.getHttpStatus());
        assertEquals(HttpStatus.BAD_REQUEST, ErrorCode.LOGIN_FAILED.getHttpStatus());
        assertEquals(HttpStatus.FORBIDDEN, ErrorCode.ACCOUNT_DISABLED_OR_FORBIDDEN.getHttpStatus());
        assertEquals(HttpStatus.CONFLICT, ErrorCode.BIZ_ALREADY_EXISTS.getHttpStatus());
        assertEquals(HttpStatus.CONFLICT, ErrorCode.BIZ_STATUS_INVALID.getHttpStatus());
        assertEquals(HttpStatus.CONFLICT, ErrorCode.RESOURCE_INSUFFICIENT.getHttpStatus());
        assertEquals(HttpStatus.BAD_REQUEST, ErrorCode.BIZ_RULE_INVALID.getHttpStatus());
        assertEquals(HttpStatus.BAD_REQUEST, ErrorCode.QUERY_OR_EXPORT_EXCEEDED.getHttpStatus());
        assertEquals(HttpStatus.BAD_GATEWAY, ErrorCode.CHANNEL_ERROR.getHttpStatus());
    }

    @Test
    void initSqlAdminPasswordHashMatchesAdmin123() throws Exception {
        String initSql = Files.readString(Path.of("src/main/resources/db/init.sql"), StandardCharsets.UTF_8);
        Matcher matcher = Pattern.compile("\\$2a\\$10\\$[A-Za-z0-9./]{53}").matcher(initSql);
        assertTrue(matcher.find(), "init.sql 必须包含有效的 admin BCrypt 哈希");
        String hash = matcher.group();
        assertTrue(new BCryptPasswordEncoder(10).matches("admin123", hash));
    }
}

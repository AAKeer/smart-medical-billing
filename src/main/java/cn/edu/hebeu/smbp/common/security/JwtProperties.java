package cn.edu.hebeu.smbp.common.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * JWT 配置属性绑定（密钥统一由 application.yml 或环境变量 smbp.jwt.secret 提供）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "smbp.jwt")
public class JwtProperties {

    private String secret;
    private long expireSeconds = 7200L;
}

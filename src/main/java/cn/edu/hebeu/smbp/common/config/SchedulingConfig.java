package cn.edu.hebeu.smbp.common.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Spring Task 定时任务开关配置（可通过 smbp.scheduling.enabled=false 在测试中关闭）。
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "smbp.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}

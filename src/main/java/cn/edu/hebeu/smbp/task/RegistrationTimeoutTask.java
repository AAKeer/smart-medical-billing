package cn.edu.hebeu.smbp.task;

import cn.edu.hebeu.smbp.common.constant.BizStatus.RegStatus;
import cn.edu.hebeu.smbp.entity.Registration;
import cn.edu.hebeu.smbp.mapper.RegistrationMapper;
import cn.edu.hebeu.smbp.service.impl.m3.RegistrationTimeoutService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "smbp.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class RegistrationTimeoutTask {
    private final RegistrationMapper registrations;
    private final RegistrationTimeoutService service;

    /**
     * 方法描述: 每分钟扫描超时挂号，逐单独立处理
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Scheduled(cron = "0 * * * * *")
    public void scan() {
        var expired = registrations.selectList(new QueryWrapper<Registration>().select("reg_id", "schedule_id")
                .eq("status", RegStatus.UNPAID).apply("pay_expire_at <= NOW()"));
        for (Registration reg : expired) {
            try {
                service.expire(reg.getRegId(), reg.getScheduleId());
            } catch (Exception ex) {
                log.error("挂号超时处理失败，挂号编号={}，异常类型={}", reg.getRegId(), ex.getClass().getSimpleName());
            }
        }
    }
}

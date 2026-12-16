package cn.edu.hebeu.smbp.task;

import cn.edu.hebeu.smbp.service.impl.m5.MedicineReadService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class MedicineWarningTask {
    private final MedicineReadService service;

    /**
     * 方法描述: 每日 07:00 只读巡检药品库存与效期并记录告警摘要
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Scheduled(cron = "0 0 7 * * ?")
    public void scan() {
        try {
            var warnings = service.warnings();
            log.warn("药品巡检：低库存 {}，超上限 {}，30 天内到期或已过期 {}",
                    warnings.lowStock().size(), warnings.highStock().size(), warnings.expiring().size());
        } catch (Exception ex) {
            log.error("药品巡检失败，异常类型 {}", ex.getClass().getSimpleName());
        }
    }
}

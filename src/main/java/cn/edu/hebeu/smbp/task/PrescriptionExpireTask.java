package cn.edu.hebeu.smbp.task;

import cn.edu.hebeu.smbp.service.impl.m4.PrescriptionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PrescriptionExpireTask {
    private final PrescriptionService prescriptions;

    /**
     * 方法描述: 每五分钟逐单回收过期处方，单笔回滚后继续处理下一笔
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Scheduled(cron = "0 */5 * * * ?")
    public void recycle() {
        for (Long id : prescriptions.expiredIds()) {
            try {
                prescriptions.expire(id);
            } catch (Exception ex) {
                log.error("过期处方回收失败 rxId={} error={}", id, ex.getClass().getSimpleName());
            }
        }
    }
}

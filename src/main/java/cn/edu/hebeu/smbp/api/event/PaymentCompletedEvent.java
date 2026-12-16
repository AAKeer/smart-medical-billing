package cn.edu.hebeu.smbp.api.event;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * INT-M7-01：门诊收费成功事件（在 M6 @Transactional 事务内发布，M7 @TransactionalEventListener(AFTER_COMMIT) 监听）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentCompletedEvent {

    private Long payId;
    private Long patientId;
    private Integer bizType;
}

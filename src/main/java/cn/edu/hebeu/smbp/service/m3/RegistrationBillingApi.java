package cn.edu.hebeu.smbp.service.m3;
import cn.edu.hebeu.smbp.dto.m3.RegistrationBillingSnapshot;

import java.math.BigDecimal;

/**
 * INT-M3-02 & INT-M3-03：M3 向 M6 提供的挂号收费与整单退费流转契约。
 */
public interface RegistrationBillingApi {

    /**
     * INT-M3-02：查询待缴费挂号单并实时校验 status=0 且 pay_expire_at 未超期。
     * 注：正式结算应在结算事务内于锁患者后读取最新快照，再由 markRegPaid 校验金额一致性。
     */
    RegistrationBillingSnapshot getUnpaidRegForBilling(Long regId);

    /**
     * INT-M3-02：挂号缴费成功后原子更新（WHERE reg_id=? AND status=0 AND reg_fee=? AND pay_expire_at > NOW()）为 status=1，
     * 防止与并发改约导致费用不一致或超时后被缴费。
     */
    void markRegPaid(Long regId, BigDecimal expectedFee);

    /**
     * INT-M3-03：挂号退费成功后原子将 status 由 3（退号待退费）流转为 4（已退号/取消），不重复释放号源。
     */
    void markRegRefunded(Long regId);
}

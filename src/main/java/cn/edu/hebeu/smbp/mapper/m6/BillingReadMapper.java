package cn.edu.hebeu.smbp.mapper.m6;

import cn.edu.hebeu.smbp.dto.m6.BillingQuery;
import cn.edu.hebeu.smbp.vo.m6.*;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;

public interface BillingReadMapper {
    Long billOwner(@Param("bizType") int bizType, @Param("bizId") Long bizId);

    Long lockRegistrationPatient(@Param("regId") Long regId);

    Integer businessStatus(@Param("payId") Long payId);

    Page<PendingBillVO> pending(Page<PendingBillVO> page, @Param("patientId") Long patientId,
                                @Param("bizType") Integer bizType);

    Page<BillingOrderVO> orders(Page<BillingOrderVO> page, @Param("q") BillingQuery query);

    AuditBillingContextVO audit(@Param("payId") Long payId);
}

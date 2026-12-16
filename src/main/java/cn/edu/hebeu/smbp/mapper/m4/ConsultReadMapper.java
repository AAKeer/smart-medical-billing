package cn.edu.hebeu.smbp.mapper.m4;

import cn.edu.hebeu.smbp.dto.m4.*;
import cn.edu.hebeu.smbp.vo.m4.PaidPrescriptionVO;
import cn.edu.hebeu.smbp.vo.m4.ReadonlyConsultDetailVO;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface ConsultReadMapper {
    Page<PaidPrescriptionVO> pending(Page<PaidPrescriptionVO> page, @Param("keyword") String keyword);

    List<RxItemSnapshotDTO> items(Long rxId);

    boolean unfinished(Long drugId);

    PrescriptionBillingSnapshot rxBilling(Long rxId);

    List<RxBillingItemDTO> billingItems(Long rxId);

    ExamBillingSnapshot examBilling(Long examId);

    ReadonlyConsultDetailVO audit(@Param("bizType") int bizType, @Param("bizId") Long bizId);
}

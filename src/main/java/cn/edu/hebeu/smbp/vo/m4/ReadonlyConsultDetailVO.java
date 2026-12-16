package cn.edu.hebeu.smbp.vo.m4;
import cn.edu.hebeu.smbp.dto.m4.RxItemSnapshotDTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 管理员复核医保异常预警时只读调阅的关联挂号/病历/处方/检查明细。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReadonlyConsultDetailVO {

    private Integer bizType;
    private Long bizId;
    private String bizNo;
    private Long regId;
    private String regNo;
    private String deptName;
    private String doctorName;
    private Long patientId;
    private String maskedPatientName;
    private String chiefComplaint;
    private String diagnosis;
    private String treatmentPlan;
    private BigDecimal bizTotalAmount;
    private LocalDateTime bizCreatedAt;
    private List<RxItemSnapshotDTO> rxItems;
    private String examItemName;
    private Integer examQuantity;
    private String examResultContent;
}

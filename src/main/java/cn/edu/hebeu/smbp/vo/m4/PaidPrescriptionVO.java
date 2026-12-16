package cn.edu.hebeu.smbp.vo.m4;
import cn.edu.hebeu.smbp.dto.m4.RxItemSnapshotDTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 已缴费待发药处方分页列表 VO（供 M5 药房队列展示，fullName 需脱敏后返回）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaidPrescriptionVO {

    private Long rxId;
    private String rxNo;
    private Long recordId;
    private Long regId;
    private Long patientId;
    private String fullName;
    private String doctorName;
    private BigDecimal totalAmount;
    private LocalDateTime expireAt;
    private Integer status;
    private LocalDateTime createdAt;
    private List<RxItemSnapshotDTO> items;
}

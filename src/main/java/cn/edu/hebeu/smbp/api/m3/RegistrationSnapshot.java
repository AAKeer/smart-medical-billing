package cn.edu.hebeu.smbp.api.m3;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 挂号就诊快照（供 M4 接诊与查看病历校验医生/患者归属及参保类型）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RegistrationSnapshot {

    private Long regId;
    private String regNo;
    private Long patientId;
    private String fullName;
    private Integer insuranceType;
    private Long doctorId;
    private String doctorName;
    private Long deptId;
    private String deptName;
    private Long scheduleId;
    private LocalDate workDate;
    private Integer timeSlot;
    private Integer queueNo;
    private BigDecimal regFee;
    private Integer status;
}

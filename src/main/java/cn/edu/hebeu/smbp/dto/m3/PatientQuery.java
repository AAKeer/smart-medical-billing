package cn.edu.hebeu.smbp.dto.m3;

import cn.edu.hebeu.smbp.common.result.PageQuery;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PatientQuery extends PageQuery {
    private String fullName;
    private String phone;
    private String idCard;
    private Long patientId;
}

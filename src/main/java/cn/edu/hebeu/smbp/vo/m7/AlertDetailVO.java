package cn.edu.hebeu.smbp.vo.m7;

import cn.edu.hebeu.smbp.entity.InsuranceAuditAlert;
import cn.edu.hebeu.smbp.vo.m4.ReadonlyConsultDetailVO;
import cn.edu.hebeu.smbp.vo.m6.AuditBillingContextVO;

public record AlertDetailVO(InsuranceAuditAlert alert, AuditBillingContextVO billing,
                            ReadonlyConsultDetailVO consult) {}

package cn.edu.hebeu.smbp.service.m4;
import cn.edu.hebeu.smbp.vo.m4.ReadonlyConsultDetailVO;

/**
 * INT-M4-03：仅限 M7 管理员异常报销复核时只读查看关联业务明细（无 M3 -> M4 依赖）。
 */
public interface ConsultAuditReadApi {

    ReadonlyConsultDetailVO getReadonlyConsultDetail(int bizType, Long bizId);
}

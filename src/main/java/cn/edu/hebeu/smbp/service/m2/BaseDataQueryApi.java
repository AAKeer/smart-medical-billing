package cn.edu.hebeu.smbp.service.m2;
import cn.edu.hebeu.smbp.dto.m2.DeptBaseInfoDTO;
import cn.edu.hebeu.smbp.dto.m2.MedicalItemSnapshot;

import java.util.List;

/**
 * INT-M2-02：医疗项目快照与科室摘要只读查询契约（M2 -> M4 / M6 / M7）。
 */
public interface BaseDataQueryApi {

    MedicalItemSnapshot getActiveItemSnapshot(Long itemId);

    List<DeptBaseInfoDTO> getDeptStatsSummary();
}

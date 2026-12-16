package cn.edu.hebeu.smbp.api.m2;

import java.util.List;

/**
 * INT-M2-02：医疗项目快照与科室摘要只读查询契约（M2 -> M4 / M6 / M7）。
 */
public interface BaseDataQueryApi {

    MedicalItemSnapshot getActiveItemSnapshot(Long itemId);

    List<DeptBaseInfoDTO> getDeptStatsSummary();
}

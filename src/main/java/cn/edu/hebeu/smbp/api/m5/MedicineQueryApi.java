package cn.edu.hebeu.smbp.api.m5;

/**
 * INT-M5-03：M5 药品快照查询契约（M5 -> M4 / M6）。
 */
public interface MedicineQueryApi {

    MedicineSnapshot getMedicineSnapshot(Long drugId);
}

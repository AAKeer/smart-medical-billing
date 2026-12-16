package cn.edu.hebeu.smbp.vo.m5;

import cn.edu.hebeu.smbp.entity.Medicine;

import java.util.List;

public record MedicineWarningsVO(List<Medicine> lowStock, List<Medicine> highStock, List<Medicine> expiring) {
}

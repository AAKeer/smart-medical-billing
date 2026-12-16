package cn.edu.hebeu.smbp.vo.m4;

import cn.edu.hebeu.smbp.dto.m4.RxItemSnapshotDTO;
import cn.edu.hebeu.smbp.entity.ExamOrder;
import cn.edu.hebeu.smbp.entity.MedicalRecord;
import cn.edu.hebeu.smbp.entity.Prescription;
import java.util.List;

public record VisitDetailVO(String regNo, String maskedPatientName, String doctorName, String deptName,
                            MedicalRecord record, List<ExamDetail> exams, List<RxDetail> prescriptions) {
    public record ExamDetail(ExamOrder order, String itemName) {}
    public record RxDetail(Prescription prescription, List<RxItemSnapshotDTO> items) {}
}

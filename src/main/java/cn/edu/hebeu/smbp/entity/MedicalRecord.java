package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("medical_record")
public class MedicalRecord {

    @TableId(type = IdType.AUTO)
    private Long recordId;
    private Long regId;
    private String chiefComplaint;
    private String diagnosis;
    private String treatmentPlan;
    private Integer isLocked;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

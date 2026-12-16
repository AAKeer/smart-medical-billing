package cn.edu.hebeu.smbp.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("medical_card_txn")
public class MedicalCardTxn {

    @TableId(type = IdType.AUTO)
    private Long txnId;
    private String txnNo;
    private Long cardId;
    private Integer txnType;
    private BigDecimal amount;
    private BigDecimal balanceAfter;
    private Long payId;
    private Long operatorId;
    private LocalDateTime createdAt;
}

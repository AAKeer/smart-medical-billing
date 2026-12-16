package cn.edu.hebeu.smbp.vo.m7;

import cn.edu.hebeu.smbp.common.util.DesensitizeUtil;
import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class ExportRow {
    @ExcelProperty("发生时间")
    private String occurredAt;
    @ExcelProperty("收退类型")
    private String direction;
    @ExcelProperty("流水号")
    private String flowNo;
    @ExcelProperty("缴费单号")
    private String payNo;
    @ExcelProperty("经办员工ID")
    private Long cashierId;
    @ExcelProperty("科室")
    private String deptName;
    @ExcelProperty("业务类型")
    private Integer bizType;
    @ExcelProperty("支付渠道")
    private Integer payMethod;
    @ExcelProperty("金额（元）")
    private BigDecimal amount;
    @ExcelProperty("患者姓名")
    private String fullName;
    @ExcelProperty("手机号")
    private String phone;
    @ExcelProperty("身份证号")
    private String idCard;

    public void mask() {
        fullName = DesensitizeUtil.maskName(fullName);
        phone = DesensitizeUtil.maskPhone(phone);
        idCard = DesensitizeUtil.maskIdCard(idCard);
    }
}

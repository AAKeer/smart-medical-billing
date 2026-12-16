package cn.edu.hebeu.smbp.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * 全局冻结错误码枚举（15 个异常码 + 成功码 0，共 16 项，1 对 1 映射 HTTP 状态）。
 */
@Getter
public enum ErrorCode {

    SUCCESS(0, HttpStatus.OK, "操作成功"),

    PARAM_INVALID(1001, HttpStatus.BAD_REQUEST, "参数格式或必填校验失败"),
    UNAUTHORIZED(1002, HttpStatus.UNAUTHORIZED, "未登录或登录令牌失效"),
    FORBIDDEN(1003, HttpStatus.FORBIDDEN, "角色权限不足"),
    NOT_FOUND(1004, HttpStatus.NOT_FOUND, "目标业务记录不存在"),
    DUPLICATE_CONFLICT(1005, HttpStatus.CONFLICT, "短时重复提交或数据已存在"),
    CONCURRENT_CONFLICT(1006, HttpStatus.CONFLICT, "并发更新冲突或状态已变更"),
    INTERNAL_ERROR(1099, HttpStatus.INTERNAL_SERVER_ERROR, "系统内部未知异常"),

    LOGIN_FAILED(2001, HttpStatus.BAD_REQUEST, "登录账号或密码错误"),
    ACCOUNT_DISABLED_OR_FORBIDDEN(2002, HttpStatus.FORBIDDEN, "账号/角色已停用或越权访问数据"),
    BIZ_ALREADY_EXISTS(2003, HttpStatus.CONFLICT, "业务数据已存在或排班/挂号冲突"),
    BIZ_STATUS_INVALID(2004, HttpStatus.CONFLICT, "业务单据状态不允许或已过期"),
    RESOURCE_INSUFFICIENT(2005, HttpStatus.CONFLICT, "号源、药品库存或医疗卡余额不足"),
    BIZ_RULE_INVALID(2006, HttpStatus.BAD_REQUEST, "业务规则前置不合法"),
    QUERY_OR_EXPORT_EXCEEDED(2007, HttpStatus.BAD_REQUEST, "查询条件或导出规模超限"),
    CHANNEL_ERROR(2008, HttpStatus.BAD_GATEWAY, "模拟支付或医保计算通道异常");

    private final int code;
    private final HttpStatus httpStatus;
    private final String message;

    ErrorCode(int code, HttpStatus httpStatus, String message) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.message = message;
    }
}

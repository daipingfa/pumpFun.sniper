package com.pump.common.exception;

/**
 * 业务异常类
 * 用于处理可预见的业务逻辑异常
 */
public class BusinessException extends RuntimeException {
    
    private static final long serialVersionUID = 1L;
    
    /** 错误码 */
    private final int code;
    
    /** 错误详情 */
    private final String detail;
    
    public BusinessException(String message) {
        super(message);
        this.code = 500;
        this.detail = null;
    }
    
    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
        this.detail = null;
    }
    
    public BusinessException(int code, String message, String detail) {
        super(message);
        this.code = code;
        this.detail = detail;
    }
    
    public BusinessException(String message, Throwable cause) {
        super(message, cause);
        this.code = 500;
        this.detail = cause != null ? cause.getMessage() : null;
    }
    
    public int getCode() {
        return code;
    }
    
    public String getDetail() {
        return detail;
    }
}


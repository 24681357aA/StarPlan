package com.tqls.biguint;

/**
 * 混宽算术异常：同宽运算（add / subtract 等）收到不同位宽的操作数时抛出。
 */
public final class WidthMismatchException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    public WidthMismatchException(String message) {
        super(message);
    }

    public WidthMismatchException(String message, Throwable cause) {
        super(message, cause);
    }
}

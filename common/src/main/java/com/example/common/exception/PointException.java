package com.example.common.exception;

public class PointException extends RuntimeException {
    public PointException() {
    }

    public PointException(String message) {
        super(message);
    }

    public PointException(String message, Throwable cause) {
        super(message, cause);
    }

    public PointException(Throwable cause) {
        super(cause);
    }
}

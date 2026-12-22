package com.example.common.lock;

public class LockAcquisitionException extends RuntimeException {

    public LockAcquisitionException(String key) {
        super("락획득에 실패하였습니다. key=" + key);
    }

    public LockAcquisitionException(String key, Throwable cause) {
        super("락획득에 실패하였습니다. key=" + key, cause);
    }
}

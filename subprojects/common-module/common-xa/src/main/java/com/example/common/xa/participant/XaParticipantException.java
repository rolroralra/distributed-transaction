package com.example.common.xa.participant;

import javax.transaction.xa.XAException;

/**
 * 참여자의 XA 명령(start / end / prepare / commit / rollback / recover) 실패.
 */
public class XaParticipantException extends RuntimeException {

    private final int xaErrorCode;

    public XaParticipantException(String message, XAException cause) {
        super(message + " (xaErrorCode=" + cause.errorCode + ")", cause);
        this.xaErrorCode = cause.errorCode;
    }

    public XaParticipantException(String message, Throwable cause) {
        super(message, cause);
        this.xaErrorCode = XAException.XAER_RMERR;
    }

    public int getXaErrorCode() {
        return xaErrorCode;
    }

    /**
     * 존재하지 않는 브랜치(이미 commit / rollback 되었거나 prepare 되지 않음)에 대한 요청인지.
     */
    public boolean isUnknownBranch() {
        return xaErrorCode == XAException.XAER_NOTA;
    }
}

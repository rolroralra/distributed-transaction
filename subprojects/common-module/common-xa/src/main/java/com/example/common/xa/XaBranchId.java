package com.example.common.xa;

import java.util.Arrays;
import java.util.HexFormat;
import javax.transaction.xa.Xid;

/**
 * HTTP 로 주고받는 XA 브랜치 식별자. {@link Xid} 의 global transaction id / branch qualifier 를 hex 문자열로 표현한다.
 */
public record XaBranchId(int formatId, String globalTransactionId, String branchQualifier) {

    private static final HexFormat HEX = HexFormat.of();

    public XaBranchId {
        requireHex("globalTransactionId", globalTransactionId, Xid.MAXGTRIDSIZE);
        requireHex("branchQualifier", branchQualifier, Xid.MAXBQUALSIZE);
    }

    public static XaBranchId from(Xid xid) {
        return new XaBranchId(
            xid.getFormatId(),
            HEX.formatHex(xid.getGlobalTransactionId()),
            HEX.formatHex(xid.getBranchQualifier())
        );
    }

    public Xid toXid() {
        return new SimpleXid(formatId, HEX.parseHex(globalTransactionId), HEX.parseHex(branchQualifier));
    }

    private static void requireHex(String name, String value, int maxBytes) {
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException(name + " 는 필수입니다.");
        }
        if (value.length() % 2 != 0 || value.length() / 2 > maxBytes) {
            throw new IllegalArgumentException(name + " 의 길이가 올바르지 않습니다. length=" + value.length());
        }
        if (!value.chars().allMatch(HexFormat::isHexDigit)) {
            throw new IllegalArgumentException(name + " 는 hex 문자열이어야 합니다.");
        }
    }

    /**
     * 값 기반 {@link Xid} 구현. byte 배열은 방어적으로 복사한다.
     */
    private record SimpleXid(int formatId, byte[] globalTransactionId, byte[] branchQualifier) implements Xid {

        private SimpleXid {
            globalTransactionId = globalTransactionId.clone();
            branchQualifier = branchQualifier.clone();
        }

        @Override
        public int getFormatId() {
            return formatId;
        }

        @Override
        public byte[] getGlobalTransactionId() {
            return globalTransactionId.clone();
        }

        @Override
        public byte[] getBranchQualifier() {
            return branchQualifier.clone();
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof SimpleXid other
                && formatId == other.formatId
                && Arrays.equals(globalTransactionId, other.globalTransactionId)
                && Arrays.equals(branchQualifier, other.branchQualifier);
        }

        @Override
        public int hashCode() {
            return 31 * (31 * formatId + Arrays.hashCode(globalTransactionId)) + Arrays.hashCode(branchQualifier);
        }

        @Override
        public String toString() {
            return "Xid[" + formatId + ":" + HEX.formatHex(globalTransactionId) + ":" + HEX.formatHex(branchQualifier) + "]";
        }
    }
}

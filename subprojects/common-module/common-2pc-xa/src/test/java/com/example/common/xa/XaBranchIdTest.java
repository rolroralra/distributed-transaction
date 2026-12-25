package com.example.common.xa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import javax.transaction.xa.Xid;
import org.junit.jupiter.api.Test;

class XaBranchIdTest {

    @Test
    void Xid_와_서로_변환해도_값이_유지된다() {
        XaBranchId branchId = new XaBranchId(4660, "0a0b0c", "ff01");

        Xid xid = branchId.toXid();

        assertThat(xid.getFormatId()).isEqualTo(4660);
        assertThat(xid.getGlobalTransactionId()).containsExactly(0x0a, 0x0b, 0x0c);
        assertThat(xid.getBranchQualifier()).containsExactly((byte) 0xff, 0x01);
        assertThat(XaBranchId.from(xid)).isEqualTo(branchId);
    }

    @Test
    void 같은_값의_Xid_는_동등하다() {
        assertThat(new XaBranchId(1, "aa", "bb").toXid()).isEqualTo(new XaBranchId(1, "aa", "bb").toXid());
    }

    @Test
    void hex_가_아니거나_비어있거나_너무_길면_예외가_발생한다() {
        assertThatThrownBy(() -> new XaBranchId(1, "zz", "aa")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new XaBranchId(1, "", "aa")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new XaBranchId(1, "abc", "aa")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new XaBranchId(1, "aa".repeat(Xid.MAXGTRIDSIZE + 1), "aa"))
            .isInstanceOf(IllegalArgumentException.class);
    }
}

package com.example.point.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.common.exception.PointException;
import org.junit.jupiter.api.Test;

class PointTest {

    @Test
    void 잔액_내에서_사용하면_차감된다() {
        Point point = new Point(1L, 1_000L);

        point.use(1_000L);

        assertThat(point.getAmount()).isZero();
    }

    @Test
    void 잔액보다_많이_사용하면_예외가_발생하고_잔액은_유지된다() {
        Point point = new Point(1L, 1_000L);

        assertThatThrownBy(() -> point.use(1_001L))
            .isInstanceOf(PointException.class)
            .hasMessage("잔액이 부족합니다.");
        assertThat(point.getAmount()).isEqualTo(1_000L);
    }
}

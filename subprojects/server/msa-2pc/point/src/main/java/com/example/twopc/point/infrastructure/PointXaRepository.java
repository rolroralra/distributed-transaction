package com.example.twopc.point.infrastructure;

import com.example.common.exception.NotFoundException;
import com.example.common.exception.PointException;
import com.example.twopc.point.domain.Point;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * XA 브랜치 커넥션에서 실행하는 포인트 SQL. 조건부 UPDATE 로 잔액 검증과 차감을 한 번에 수행한다.
 */
public final class PointXaRepository {

    private PointXaRepository() {
    }

    public static void use(JdbcTemplate jdbcTemplate, Long userId, Long amount) {
        int updated = jdbcTemplate.update(
            "UPDATE points SET amount = amount - ?, version = version + 1 WHERE user_id = ? AND amount >= ?",
            amount, userId, amount);
        if (updated > 0) {
            return;
        }
        Integer exists = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM points WHERE user_id = ?", Integer.class, userId);
        if (exists == null || exists == 0) {
            throw new NotFoundException(Point.class);
        }
        throw new PointException("잔액이 부족합니다.");
    }
}

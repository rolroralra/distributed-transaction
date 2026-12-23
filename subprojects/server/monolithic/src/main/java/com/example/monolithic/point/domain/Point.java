package com.example.monolithic.point.domain;

import com.example.common.exception.PointException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.ColumnDefault;

@Entity
@Table(name = "points")
public class Point {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;

    private Long amount;

    @Version
    @ColumnDefault("0")
    private Long version;

    public Point() {
    }

    public Point(Long userId, Long amount) {
        this.userId = userId;
        this.amount = amount;
        this.version = 0L;
    }

    public void use(Long amount) {
        if (this.amount < amount) {
            throw new PointException("잔액이 부족합니다.");
        }

        this.amount = this.amount - amount;
    }
}

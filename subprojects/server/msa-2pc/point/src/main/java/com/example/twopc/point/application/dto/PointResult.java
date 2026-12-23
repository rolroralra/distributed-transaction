package com.example.twopc.point.application.dto;

import com.example.twopc.point.domain.Point;

public record PointResult(Long userId, Long amount) {

    public static PointResult from(Point point) {
        return new PointResult(point.getUserId(), point.getAmount());
    }
}

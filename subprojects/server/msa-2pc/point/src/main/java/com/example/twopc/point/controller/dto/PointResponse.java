package com.example.twopc.point.controller.dto;

import com.example.twopc.point.application.dto.PointResult;

public record PointResponse(Long userId, Long amount) {

    public static PointResponse from(PointResult result) {
        return new PointResponse(result.userId(), result.amount());
    }
}

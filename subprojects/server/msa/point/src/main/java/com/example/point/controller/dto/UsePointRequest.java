package com.example.point.controller.dto;

import com.example.point.application.dto.UsePointCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UsePointRequest(
    @NotNull @Positive Long userId,
    @NotNull @Positive Long amount
) {

    public UsePointCommand toCommand() {
        return new UsePointCommand(userId, amount);
    }
}

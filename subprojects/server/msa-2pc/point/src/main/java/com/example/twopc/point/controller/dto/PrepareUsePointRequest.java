package com.example.twopc.point.controller.dto;

import com.example.common.xa.XaBranchId;
import com.example.twopc.point.application.dto.UsePointCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record PrepareUsePointRequest(
    @NotNull XaBranchId xid,
    @NotNull @Positive Long userId,
    @NotNull @Positive Long amount
) {

    public UsePointCommand toCommand() {
        return new UsePointCommand(userId, amount);
    }
}

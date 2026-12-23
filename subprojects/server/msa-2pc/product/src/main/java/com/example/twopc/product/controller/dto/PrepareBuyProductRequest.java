package com.example.twopc.product.controller.dto;

import com.example.common.xa.XaBranchId;
import com.example.twopc.product.application.dto.BuyProductCommand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record PrepareBuyProductRequest(
    @NotNull XaBranchId xid,
    @NotEmpty List<@Valid Item> items
) {

    public BuyProductCommand toCommand() {
        return new BuyProductCommand(
            items.stream()
                .map(item -> new BuyProductCommand.Item(item.productId(), item.quantity()))
                .toList()
        );
    }

    public record Item(
        @NotNull @Positive Long productId,
        @NotNull @Positive Long quantity
    ) {

    }
}

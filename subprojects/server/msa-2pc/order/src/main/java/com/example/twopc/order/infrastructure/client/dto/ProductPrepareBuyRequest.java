package com.example.twopc.order.infrastructure.client.dto;

import com.example.common.xa.XaBranchId;
import java.util.List;

public record ProductPrepareBuyRequest(XaBranchId xid, List<Item> items) {

    public ProductPrepareBuyRequest {
        items = List.copyOf(items);
    }

    public record Item(Long productId, Long quantity) {

    }
}

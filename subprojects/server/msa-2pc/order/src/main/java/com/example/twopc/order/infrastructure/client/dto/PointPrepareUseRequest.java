package com.example.twopc.order.infrastructure.client.dto;

import com.example.common.xa.XaBranchId;

public record PointPrepareUseRequest(XaBranchId xid, Long userId, Long amount) {

}

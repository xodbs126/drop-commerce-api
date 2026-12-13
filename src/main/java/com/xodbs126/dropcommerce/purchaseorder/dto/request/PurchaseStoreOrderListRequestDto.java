package com.xodbs126.dropcommerce.purchaseorder.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record PurchaseStoreOrderListRequestDto(Long orderId, @Min(0) Integer page, @Min(1) @Max(100) Integer size) {

    public PurchaseStoreOrderListRequestDto {
        if (page == null) {
            page = 0;
        }

        if (size == null) {
            size = 20;
        }
    }
}

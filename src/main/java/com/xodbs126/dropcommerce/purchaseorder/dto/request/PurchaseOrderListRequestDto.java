package com.xodbs126.dropcommerce.purchaseorder.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record PurchaseOrderListRequestDto(@Min(0) Integer page, @Min(1) @Max(100) Integer size) {

    public PurchaseOrderListRequestDto {
        if (page == null) {
            page = 0;
        }

        if (size == null) {
            size = 20;
        }
    }
}

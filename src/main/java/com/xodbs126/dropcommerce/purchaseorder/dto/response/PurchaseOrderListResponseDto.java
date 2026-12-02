package com.xodbs126.dropcommerce.purchaseorder.dto.response;

import com.xodbs126.dropcommerce.purchaseorder.entity.PurchaseOrder;
import org.springframework.data.domain.Slice;

import java.util.List;

public record PurchaseOrderListResponseDto(List<PurchaseOrderSummaryResponseDto> content, int page, int size, boolean hasNext) {

    public PurchaseOrderListResponseDto(Slice<PurchaseOrder> purchaseOrders) {
        this(
                purchaseOrders.stream()
                        .map(PurchaseOrderSummaryResponseDto::new)
                        .toList(),
                purchaseOrders.getPageable().getPageNumber(),
                purchaseOrders.getPageable().getPageSize(),
                purchaseOrders.hasNext()
        );
    }
}

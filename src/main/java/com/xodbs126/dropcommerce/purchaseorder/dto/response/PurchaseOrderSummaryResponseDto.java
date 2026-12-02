package com.xodbs126.dropcommerce.purchaseorder.dto.response;

import com.xodbs126.dropcommerce.purchaseorder.entity.OrderStatus;
import com.xodbs126.dropcommerce.purchaseorder.entity.PurchaseOrder;

import java.time.LocalDateTime;

public record PurchaseOrderSummaryResponseDto(Long orderId, Long dropId, String productName,
                                              int quantity, int unitPrice, int totalPrice, OrderStatus status,
                                              LocalDateTime paymentExpiresAt, LocalDateTime createdAt) {
    public PurchaseOrderSummaryResponseDto(PurchaseOrder purchaseOrder) {
        this(
                purchaseOrder.getId(), purchaseOrder.getProductDrop().getId(), purchaseOrder.getProductDrop().getProduct().getName(),
                purchaseOrder.getQuantity(), purchaseOrder.getUnitPrice(), purchaseOrder.getQuantity()*purchaseOrder.getUnitPrice(),
                purchaseOrder.getStatus(), purchaseOrder.getPaymentExpiresAt(), purchaseOrder.getCreatedAt()
        );
    }
}

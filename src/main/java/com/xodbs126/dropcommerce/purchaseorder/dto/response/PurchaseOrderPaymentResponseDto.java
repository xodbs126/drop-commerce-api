package com.xodbs126.dropcommerce.purchaseorder.dto.response;

import org.springframework.http.HttpStatus;

public record PurchaseOrderPaymentResponseDto(Long orderId, HttpStatus status) {
}

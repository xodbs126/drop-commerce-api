package com.xodbs126.dropcommerce.payment;

import com.xodbs126.dropcommerce.purchaseorder.dto.response.PurchaseOrderPaymentResponseDto;

public interface PaymentGateway {

    PurchaseOrderPaymentResponseDto pay(int totalPrice);
}

package com.xodbs126.dropcommerce.payment;

import com.xodbs126.dropcommerce.purchaseorder.dto.response.PurchaseOrderPaymentResponseDto;
import org.springframework.stereotype.Component;

@Component
public class TemporaryPaymentGateway implements PaymentGateway {

    @Override
    public PurchaseOrderPaymentResponseDto pay(int totalPrice) {

        return null;
    }
}

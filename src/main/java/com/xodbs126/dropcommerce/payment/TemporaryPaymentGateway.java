package com.xodbs126.dropcommerce.payment;

import org.springframework.stereotype.Component;

@Component
public class TemporaryPaymentGateway implements PaymentGateway {

    @Override
    public boolean pay(long totalPrice) {
        return true;
    }
}

package com.xodbs126.dropcommerce.payment;

public interface PaymentGateway {

    boolean pay(long totalPrice);
}

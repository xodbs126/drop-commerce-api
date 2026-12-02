package com.xodbs126.dropcommerce.payment.exception;

import com.xodbs126.dropcommerce.global.exception.GlobalException;

public class PaymentException extends GlobalException {
    public PaymentException(PaymentErrorCode paymentErrorCode) {
        super(paymentErrorCode);
    }
}

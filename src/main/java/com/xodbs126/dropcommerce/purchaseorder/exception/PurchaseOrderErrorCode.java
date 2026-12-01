package com.xodbs126.dropcommerce.purchaseorder.exception;

import com.xodbs126.dropcommerce.global.exception.errorcode.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum PurchaseOrderErrorCode implements ErrorCode {
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "해당 주문은 존재하지 않습니다."),
    ORDER_NOT_PAYABLE(HttpStatus.CONFLICT, "ORDER_NOT_PAYABLE", "해당 주문을 결제 할 수 없습니다."),
    PAYMENT_EXPIRED(HttpStatus.CONFLICT, "PAYMENT_EXPIRED", "해당 주문의 결제 기한이 유효하지 않습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}

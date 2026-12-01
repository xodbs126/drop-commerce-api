package com.xodbs126.dropcommerce.purchaseorder.exception;

import com.xodbs126.dropcommerce.global.exception.GlobalException;

public class PurchaseOrderException extends GlobalException {
    public PurchaseOrderException(PurchaseOrderErrorCode purchaseOrderErrorCode) {
        super(purchaseOrderErrorCode);
    }
}

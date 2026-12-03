
package com.xodbs126.dropcommerce.purchaseorder.entity;

import com.xodbs126.dropcommerce.productdrop.entity.ProductDrop;
import com.xodbs126.dropcommerce.purchaseorder.exception.PurchaseOrderErrorCode;
import com.xodbs126.dropcommerce.purchaseorder.exception.PurchaseOrderException;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Duration;
import java.time.LocalDateTime;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
public class PurchaseOrder {

    private static final Duration PAYMENT_TIMEOUT =
            Duration.ofMinutes(10);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long appUserId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_drop_id")
    private ProductDrop productDrop;

    private int quantity;

    private int unitPrice;

    @Column(nullable = false, length = 150)
    private String productName;

    @Enumerated(EnumType.STRING)
    private OrderStatus status;

    private LocalDateTime paymentExpiresAt;

    private LocalDateTime createdAt;

    public PurchaseOrder(
            Long appUserId, ProductDrop productDrop, int quantity, LocalDateTime createdAt) {
        this.appUserId = appUserId;
        this.productDrop = productDrop;
        this.quantity = quantity;

        this.unitPrice = productDrop.getProduct().getPrice();
        this.productName = productDrop.getProduct().getName();
        this.status = OrderStatus.PAYMENT_PENDING;

        this.createdAt = createdAt;
        this.paymentExpiresAt = createdAt.plus(PAYMENT_TIMEOUT);
    }

    public void validatePayable(LocalDateTime now) {
        if (this.getStatus() != OrderStatus.PAYMENT_PENDING) {
            throw new PurchaseOrderException(PurchaseOrderErrorCode.ORDER_NOT_PAYABLE);
        }
        if (now.isAfter(this.getPaymentExpiresAt())) {
            throw new PurchaseOrderException(PurchaseOrderErrorCode.PAYMENT_EXPIRED);
        }
    }

    public void changeStatusComplete() {
        this.status = OrderStatus.COMPLETED;
    }
}

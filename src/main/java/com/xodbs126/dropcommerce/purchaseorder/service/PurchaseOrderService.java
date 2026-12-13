package com.xodbs126.dropcommerce.purchaseorder.service;

import com.xodbs126.dropcommerce.payment.PaymentGateway;
import com.xodbs126.dropcommerce.payment.exception.PaymentErrorCode;
import com.xodbs126.dropcommerce.payment.exception.PaymentException;
import com.xodbs126.dropcommerce.productdrop.entity.DropPhase;
import com.xodbs126.dropcommerce.productdrop.entity.ProductDrop;
import com.xodbs126.dropcommerce.productdrop.exception.ProductDropErrorCode;
import com.xodbs126.dropcommerce.productdrop.exception.ProductDropException;
import com.xodbs126.dropcommerce.productdrop.repository.ProductDropRepository;
import com.xodbs126.dropcommerce.purchaseorder.dto.request.PurchaseOrderListRequestDto;
import com.xodbs126.dropcommerce.purchaseorder.dto.request.PurchaseOrderRequestDto;
import com.xodbs126.dropcommerce.purchaseorder.dto.request.PurchaseStoreOrderListRequestDto;
import com.xodbs126.dropcommerce.purchaseorder.dto.response.PurchaseOrderListResponseDto;
import com.xodbs126.dropcommerce.purchaseorder.dto.response.PurchaseOrderPaymentResponseDto;
import com.xodbs126.dropcommerce.purchaseorder.dto.response.PurchaseOrderResponseDto;
import com.xodbs126.dropcommerce.purchaseorder.entity.OrderStatus;
import com.xodbs126.dropcommerce.purchaseorder.entity.PurchaseOrder;
import com.xodbs126.dropcommerce.purchaseorder.exception.PurchaseOrderErrorCode;
import com.xodbs126.dropcommerce.purchaseorder.exception.PurchaseOrderException;
import com.xodbs126.dropcommerce.purchaseorder.repository.PurchaseOrderRepository;
import com.xodbs126.dropcommerce.purchaseorder.repository.PurchaseOrderSearchCondition;
import com.xodbs126.dropcommerce.store.entity.Store;
import com.xodbs126.dropcommerce.store.service.StoreService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional
public class PurchaseOrderService {

    private final StoreService storeService;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final ProductDropRepository productDropRepository;
    private final PaymentGateway paymentGateway;
    private final Clock clock;

    public PurchaseOrderResponseDto createOrder(Long dropId, Long appUserId, PurchaseOrderRequestDto requestDto) {
        LocalDateTime now = LocalDateTime.now(clock);
        ProductDrop productDrop = productDropRepository.findByIdAndApprovedAtIsNotNull(dropId).orElseThrow(() -> new ProductDropException(ProductDropErrorCode.DROP_NOT_FOUND));
        DropPhase phase = productDrop.getPhase(now);
        if (phase != DropPhase.ONGOING) {
            throw new ProductDropException(ProductDropErrorCode.DROP_NOT_ORDERABLE);
        }

        int cumulativeAmount = (int) purchaseOrderRepository.sumQuantityByAppUserIdAndProductDrop(appUserId, productDrop, OrderStatus.CANCELLED);

        productDrop.decreaseRemainingQuantity(requestDto.quantity(), cumulativeAmount);
        PurchaseOrder savedPurchaseOrder = purchaseOrderRepository.save(new PurchaseOrder(appUserId, productDrop, requestDto.quantity(), now));
        return new PurchaseOrderResponseDto(savedPurchaseOrder.getId(), savedPurchaseOrder.getPaymentExpiresAt());
    }

    public PurchaseOrderPaymentResponseDto payOrder(Long appUserId, Long orderId) {
        LocalDateTime now = LocalDateTime.now(clock);
        PurchaseOrder purchaseOrder = purchaseOrderRepository.findByAppUserIdAndId(appUserId, orderId).orElseThrow(() -> new PurchaseOrderException(PurchaseOrderErrorCode.ORDER_NOT_FOUND));

        purchaseOrder.validatePayable(now);

        long totalPrice = (long) purchaseOrder.getQuantity() * purchaseOrder.getUnitPrice();

        if (!paymentGateway.pay(totalPrice)) {
            throw new PaymentException(PaymentErrorCode.PAYMENT_FAILED);
        }
        purchaseOrder.changeStatusComplete();

        return new PurchaseOrderPaymentResponseDto(purchaseOrder.getId());
    }

    @Transactional(readOnly = true)
    public PurchaseOrderListResponseDto getMyPurchaseOrder(Long appUserId, PurchaseOrderListRequestDto requestDto) {
        Pageable pageable = PageRequest.of(requestDto.page(), requestDto.size(), Sort.by("id").descending());

        Slice<PurchaseOrder> purchaseOrders = purchaseOrderRepository.findByAppUserId(appUserId, pageable);

        return new PurchaseOrderListResponseDto(purchaseOrders);
    }

    @Transactional(readOnly = true)
    public PurchaseOrderListResponseDto getStoreOrders(Long appUserId, PurchaseStoreOrderListRequestDto requestDto) {
        Store store = storeService.findByAppUserId(appUserId);
        Pageable pageable = PageRequest.of(requestDto.page(), requestDto.size());
        PurchaseOrderSearchCondition condition = new PurchaseOrderSearchCondition(requestDto.orderId());
        Slice<PurchaseOrder> orders = purchaseOrderRepository.search(store, condition, pageable);

        return new PurchaseOrderListResponseDto(orders);
    }
}

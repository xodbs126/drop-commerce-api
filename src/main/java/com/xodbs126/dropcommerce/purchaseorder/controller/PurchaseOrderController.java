package com.xodbs126.dropcommerce.purchaseorder.controller;

import com.xodbs126.dropcommerce.purchaseorder.dto.request.PurchaseOrderListRequestDto;
import com.xodbs126.dropcommerce.purchaseorder.dto.request.PurchaseOrderRequestDto;
import com.xodbs126.dropcommerce.purchaseorder.dto.request.PurchaseStoreOrderListRequestDto;
import com.xodbs126.dropcommerce.purchaseorder.dto.response.PurchaseOrderListResponseDto;
import com.xodbs126.dropcommerce.purchaseorder.dto.response.PurchaseOrderPaymentResponseDto;
import com.xodbs126.dropcommerce.purchaseorder.dto.response.PurchaseOrderResponseDto;
import com.xodbs126.dropcommerce.purchaseorder.service.PurchaseOrderService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static com.xodbs126.dropcommerce.global.session.SessionConst.SESSION_KEY_APP_USER_ID;

@RestController
@RequiredArgsConstructor
public class PurchaseOrderController {

    private final PurchaseOrderService purchaseOrderService;

    @PostMapping("/drops/{dropId}/orders")
    public ResponseEntity<PurchaseOrderResponseDto> createOrder(HttpServletRequest request,
                                                                @RequestBody @Valid PurchaseOrderRequestDto requestDto,
                                                                @PathVariable Long dropId) {
        Long appUserId = (Long) request.getSession(false).getAttribute(SESSION_KEY_APP_USER_ID);

        PurchaseOrderResponseDto responseDto = purchaseOrderService.createOrder(dropId, appUserId, requestDto);

        return ResponseEntity.status(HttpStatus.CREATED).body(responseDto);
    }

    @PostMapping("/orders/{orderId}/payment")
    public ResponseEntity<PurchaseOrderPaymentResponseDto> payOrder(HttpServletRequest request,
                                                                    @PathVariable Long orderId) {
        Long appUserId = (Long) request.getSession(false).getAttribute(SESSION_KEY_APP_USER_ID);

        PurchaseOrderPaymentResponseDto responseDto = purchaseOrderService.payOrder(appUserId, orderId);

        return ResponseEntity.status(HttpStatus.OK).body(responseDto);
    }

    @GetMapping("/users/me/orders")
    public ResponseEntity<PurchaseOrderListResponseDto> getOrdersList(HttpServletRequest request, @ModelAttribute @Valid PurchaseOrderListRequestDto requestDto) {
        Long appUserId = (Long) request.getSession(false).getAttribute(SESSION_KEY_APP_USER_ID);
        PurchaseOrderListResponseDto dto = purchaseOrderService.getMyPurchaseOrder(appUserId, requestDto);

        return ResponseEntity.status(HttpStatus.OK).body(dto);
    }

    @GetMapping("/stores/me/orders")
    public ResponseEntity<PurchaseOrderListResponseDto> getStoreOrders(HttpServletRequest request,
                                                                       @ModelAttribute @Valid PurchaseStoreOrderListRequestDto requestDto) {
        Long appUserId = (Long) request.getSession(false).getAttribute(SESSION_KEY_APP_USER_ID);
        PurchaseOrderListResponseDto dto = purchaseOrderService.getStoreOrders(appUserId, requestDto);

        return ResponseEntity.status(HttpStatus.OK).body(dto);
    }
}

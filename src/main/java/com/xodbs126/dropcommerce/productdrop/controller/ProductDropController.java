package com.xodbs126.dropcommerce.productdrop.controller;

import com.xodbs126.dropcommerce.productdrop.dto.request.ProductDropRegisterRequestDto;
import com.xodbs126.dropcommerce.productdrop.dto.request.ProductDropSearchRequestDto;
import com.xodbs126.dropcommerce.productdrop.dto.response.*;
import com.xodbs126.dropcommerce.productdrop.service.ProductDropService;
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
public class ProductDropController {

    private final ProductDropService productDropService;

    @GetMapping("/drops/{dropId}")
    public ResponseEntity<ProductDropDetailResponseDto> getProductDropDetail(@PathVariable Long dropId) {
        ProductDropDetailResponseDto responseDto = productDropService.getProductDropDetail(dropId);

        return ResponseEntity.status(HttpStatus.OK).body(responseDto);
    }

    @GetMapping("/drops")
    public ResponseEntity<ProductDropListResponseDto> getProductDropList(@ModelAttribute @Valid ProductDropSearchRequestDto requestDto) {
        ProductDropListResponseDto responseDtos = productDropService.getProductDropList(requestDto);

        return ResponseEntity.status(HttpStatus.OK).body(responseDtos);
    }

    @PostMapping("/stores/me/drops")
    public ResponseEntity<ProductDropRegisterResponseDto> registerProductDrop(HttpServletRequest request, @Valid @RequestBody ProductDropRegisterRequestDto requestDto) {
        Long appUserId = (Long) request.getSession(false).getAttribute(SESSION_KEY_APP_USER_ID);

        ProductDropRegisterResponseDto responseDto = productDropService.registerProductDrop(appUserId, requestDto);

        return ResponseEntity.status(HttpStatus.CREATED).body(responseDto);
    }

    @PostMapping("/admin/drops/{dropId}/approval")
    public ResponseEntity<ApproveProductDropResponseDto> approveProductDrop(@PathVariable Long dropId) {

        ApproveProductDropResponseDto responseDto = productDropService.approveProductDrop(dropId);

        return ResponseEntity.status(HttpStatus.OK).body(responseDto);
    }

    @PostMapping("/admin/drops/{dropId}/rejection")
    public ResponseEntity<RejectProductDropResponseDto> rejectProductDrop(@PathVariable Long dropId) {

        RejectProductDropResponseDto responseDto = productDropService.rejectProductDrop(dropId);

        return ResponseEntity.status(HttpStatus.OK).body(responseDto);
    }
}

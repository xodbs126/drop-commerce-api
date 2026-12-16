package com.xodbs126.dropcommerce.productdrop.dto.response;

import com.xodbs126.dropcommerce.productdrop.entity.DropStatus;

public record ProductDropRegisterResponseDto(Long dropId, DropStatus status) {
}

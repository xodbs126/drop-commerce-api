package com.xodbs126.dropcommerce.productdrop.dto.response;

import java.time.LocalDateTime;

public record ApproveProductDropResponseDto(Long dropId, LocalDateTime approvedAt) {
}

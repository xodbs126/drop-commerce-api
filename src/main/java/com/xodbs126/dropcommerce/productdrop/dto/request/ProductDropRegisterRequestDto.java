package com.xodbs126.dropcommerce.productdrop.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

public record ProductDropRegisterRequestDto(@NotNull Long productId, @Min(1) int limitedQuantity, @Min(1) int maxQuantityPerUser,
                                            @NotNull LocalDateTime startAt, @NotNull LocalDateTime endAt) {
}

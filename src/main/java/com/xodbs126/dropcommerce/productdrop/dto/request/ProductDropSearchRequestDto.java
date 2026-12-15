package com.xodbs126.dropcommerce.productdrop.dto.request;

import com.xodbs126.dropcommerce.product.entity.ProductCategory;
import com.xodbs126.dropcommerce.productdrop.entity.DropPhase;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

public record ProductDropSearchRequestDto(String keyword, ProductCategory category, DropPhase phase,
                                          @Min(0) Integer page, @Min(1) @Max(100) Integer size,
                                          @Pattern(regexp = "(price|startAt|limitedQuantity|remainingQuantity),(asc|desc)") String sort,
                                          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime cursorStartAt,
                                          Long cursorId) {
    public ProductDropSearchRequestDto {
        if (page == null) {
            page = 0;
        }

        if (size == null) {
            size = 20;
        }
    }

    @AssertTrue
    public boolean isCursorPaired() {
        return (cursorStartAt == null) == (cursorId == null);
    }
}

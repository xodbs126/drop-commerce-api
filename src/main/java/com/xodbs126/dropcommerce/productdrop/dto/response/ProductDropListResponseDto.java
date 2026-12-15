package com.xodbs126.dropcommerce.productdrop.dto.response;

import com.xodbs126.dropcommerce.productdrop.entity.ProductDrop;
import org.springframework.data.domain.Slice;

import java.time.LocalDateTime;
import java.util.List;

public record ProductDropListResponseDto(List<ProductDropSummaryResponseDto> content, int page, int size, boolean hasNext,
                                         LocalDateTime nextCursorStartAt, Long nextCursorId) {
    public ProductDropListResponseDto(Slice<ProductDrop> drops, LocalDateTime now, boolean cursorPaging) {
        this(
                drops.stream()
                        .map(drop -> new ProductDropSummaryResponseDto(drop, now))
                        .toList(),
                drops.getPageable().getPageNumber(),
                drops.getPageable().getPageSize(),
                drops.hasNext(),
                nextCursorStartAt(drops, cursorPaging),
                nextCursorId(drops, cursorPaging)
        );
    }

    private static LocalDateTime nextCursorStartAt(Slice<ProductDrop> drops, boolean cursorPaging) {
        ProductDrop last = nextCursorDrop(drops, cursorPaging);
        return last == null ? null : last.getStartAt();
    }

    private static Long nextCursorId(Slice<ProductDrop> drops, boolean cursorPaging) {
        ProductDrop last = nextCursorDrop(drops, cursorPaging);
        return last == null ? null : last.getId();
    }

    private static ProductDrop nextCursorDrop(Slice<ProductDrop> drops, boolean cursorPaging) {
        if (!cursorPaging || !drops.hasNext()) {
            return null;
        }
        return drops.getContent().getLast();
    }
}

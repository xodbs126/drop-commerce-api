package com.xodbs126.dropcommerce.productdrop.service;

import com.xodbs126.dropcommerce.global.exception.GlobalException;
import com.xodbs126.dropcommerce.global.exception.errorcode.CommonErrorCode;
import com.xodbs126.dropcommerce.productdrop.dto.request.ProductDropSearchRequestDto;
import com.xodbs126.dropcommerce.productdrop.dto.response.ProductDropDetailResponseDto;
import com.xodbs126.dropcommerce.productdrop.dto.response.ProductDropListResponseDto;
import com.xodbs126.dropcommerce.productdrop.entity.DropPhase;
import com.xodbs126.dropcommerce.productdrop.entity.ProductDrop;
import com.xodbs126.dropcommerce.productdrop.exception.ProductDropException;
import com.xodbs126.dropcommerce.productdrop.repository.DropSortField;
import com.xodbs126.dropcommerce.productdrop.repository.ProductDropRepository;
import com.xodbs126.dropcommerce.productdrop.repository.ProductDropSearchCondition;
import com.xodbs126.dropcommerce.productdrop.repository.ProductDropSort;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

import static com.xodbs126.dropcommerce.productdrop.exception.ProductDropErrorCode.DROP_NOT_FOUND;

@Service
@RequiredArgsConstructor
@Transactional
public class ProductDropService {

    private final ProductDropRepository productDropRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ProductDropDetailResponseDto getProductDropDetail(Long dropId) {
        ProductDrop drop = productDropRepository.findByIdAndApprovedAtIsNotNull(dropId).orElseThrow(() -> new ProductDropException(DROP_NOT_FOUND));
        LocalDateTime now = LocalDateTime.now(clock);

        return new ProductDropDetailResponseDto(drop, now);
    }

    @Transactional(readOnly = true)
    public ProductDropListResponseDto getProductDropList(ProductDropSearchRequestDto requestDto) {
        LocalDateTime now = LocalDateTime.now(clock);
        ProductDropSort productDropSort = toSort(requestDto.sort(), requestDto.phase());
        boolean cursorPaging = isCursorPaging(requestDto.phase(), productDropSort);
        validateCursor(requestDto, cursorPaging);

        int page = cursorPaging ? 0 : requestDto.page();
        Pageable pageable = PageRequest.of(page, requestDto.size());
        ProductDropSearchCondition condition = new ProductDropSearchCondition(requestDto.keyword(), requestDto.category(), requestDto.phase(), now,
                requestDto.cursorStartAt(), requestDto.cursorId());
        Slice<ProductDrop> productDropList = productDropRepository.search(condition, productDropSort, pageable);

        return new ProductDropListResponseDto(productDropList, now, cursorPaging);
    }

    private boolean isCursorPaging(DropPhase phase, ProductDropSort sort) {
        return phase == DropPhase.ENDED
                && sort.field() == DropSortField.START_AT
                && sort.direction() == Sort.Direction.DESC;
    }

    private void validateCursor(ProductDropSearchRequestDto requestDto, boolean cursorPaging) {
        boolean hasCursor = requestDto.cursorId() != null;

        if (!cursorPaging && hasCursor) {
            throw new GlobalException(CommonErrorCode.INVALID_INPUT);
        }

        if (cursorPaging && !hasCursor && requestDto.page() > 0) {
            throw new GlobalException(CommonErrorCode.INVALID_INPUT);
        }
    }

    private ProductDropSort toSort(String sort, DropPhase phase) {
        if (sort == null) {
            Sort.Direction direction = phase == DropPhase.ENDED ? Sort.Direction.DESC : Sort.Direction.ASC;
            return new ProductDropSort(DropSortField.START_AT, direction);
        }

        String[] split = sort.split(",");
        DropSortField field = DropSortField.from(split[0]);
        Sort.Direction direction = split[1].equals("asc") ? Sort.Direction.ASC : Sort.Direction.DESC;
        return new ProductDropSort(field, direction);
    }
}

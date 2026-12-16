package com.xodbs126.dropcommerce.productdrop.service;

import com.xodbs126.dropcommerce.global.exception.GlobalException;
import com.xodbs126.dropcommerce.global.exception.errorcode.CommonErrorCode;
import com.xodbs126.dropcommerce.product.entity.Product;
import com.xodbs126.dropcommerce.product.exception.ProductErrorCode;
import com.xodbs126.dropcommerce.product.exception.ProductException;
import com.xodbs126.dropcommerce.product.repository.ProductRepository;
import com.xodbs126.dropcommerce.productdrop.dto.request.ProductDropRegisterRequestDto;
import com.xodbs126.dropcommerce.productdrop.dto.request.ProductDropSearchRequestDto;
import com.xodbs126.dropcommerce.productdrop.dto.response.*;
import com.xodbs126.dropcommerce.productdrop.entity.DropPhase;
import com.xodbs126.dropcommerce.productdrop.entity.ProductDrop;
import com.xodbs126.dropcommerce.productdrop.exception.ProductDropException;
import com.xodbs126.dropcommerce.productdrop.repository.DropSortField;
import com.xodbs126.dropcommerce.productdrop.repository.ProductDropRepository;
import com.xodbs126.dropcommerce.productdrop.repository.ProductDropSearchCondition;
import com.xodbs126.dropcommerce.productdrop.repository.ProductDropSort;
import com.xodbs126.dropcommerce.store.entity.Store;
import com.xodbs126.dropcommerce.store.exception.StoreErrorCode;
import com.xodbs126.dropcommerce.store.exception.StoreException;
import com.xodbs126.dropcommerce.store.repository.StoreRepository;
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

    private final StoreRepository storeRepository;
    private final ProductRepository productRepository;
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
        Pageable pageable = PageRequest.of(requestDto.page(), requestDto.size());
        ProductDropSearchCondition condition = new ProductDropSearchCondition(requestDto.keyword(), requestDto.category(), requestDto.phase(), now);
        Slice<ProductDrop> productDropList = productDropRepository.search(condition, productDropSort, pageable);

        return new ProductDropListResponseDto(productDropList, now);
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

    public ProductDropRegisterResponseDto registerProductDrop(Long appUserId, ProductDropRegisterRequestDto requestDto) {
        Store targetStore = storeRepository.findStoreByOwnerAppUserId(appUserId).orElseThrow(() -> new StoreException(StoreErrorCode.STORE_NOT_FOUND));
        Product targetProduct = productRepository.findByIdAndStoreAndDeletedAtIsNull(requestDto.productId(), targetStore).orElseThrow(() -> new ProductException(ProductErrorCode.PRODUCT_NOT_FOUND));
        validateRegisterRequest(requestDto, LocalDateTime.now(clock));

        if (targetProduct.getStock() < requestDto.limitedQuantity()) {
            throw new ProductException(ProductErrorCode.STOCK_INSUFFICIENT);
        }
        ProductDrop savedDrop = productDropRepository.save(new ProductDrop(targetProduct, requestDto.limitedQuantity(), requestDto.maxQuantityPerUser(), requestDto.startAt(), requestDto.endAt()));

        return new ProductDropRegisterResponseDto(savedDrop.getId(), savedDrop.getStatus());
    }

    private void validateRegisterRequest(ProductDropRegisterRequestDto requestDto, LocalDateTime now) {
        boolean startNotBeforeEnd = !requestDto.startAt().isBefore(requestDto.endAt());
        boolean startAlreadyPassed = requestDto.startAt().isBefore(now);
        boolean perUserLimitOverLimited = requestDto.maxQuantityPerUser() > requestDto.limitedQuantity();

        if (startNotBeforeEnd || startAlreadyPassed || perUserLimitOverLimited) {
            throw new GlobalException(CommonErrorCode.INVALID_INPUT);
        }
    }

    @Transactional
    public ApproveProductDropResponseDto approveProductDrop(Long dropId) {
        LocalDateTime now = LocalDateTime.now(clock);
        ProductDrop targetDrop = productDropRepository.findById(dropId).orElseThrow(() -> new ProductDropException(DROP_NOT_FOUND));

        targetDrop.approve(now);

        return new ApproveProductDropResponseDto(targetDrop.getId(), targetDrop.getApprovedAt());
    }

    @Transactional
    public RejectProductDropResponseDto rejectProductDrop(Long dropId) {
        ProductDrop targetDrop = productDropRepository.findById(dropId).orElseThrow(() -> new ProductDropException(DROP_NOT_FOUND));

        targetDrop.reject();

        return new RejectProductDropResponseDto(targetDrop.getId());
    }
}

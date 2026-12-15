package com.xodbs126.dropcommerce.productdrop.repository;

import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.ComparableExpressionBase;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import com.xodbs126.dropcommerce.product.entity.ProductCategory;
import com.xodbs126.dropcommerce.productdrop.entity.DropPhase;
import com.xodbs126.dropcommerce.productdrop.entity.DropStatus;
import com.xodbs126.dropcommerce.productdrop.entity.ProductDrop;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.SliceImpl;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

import static com.xodbs126.dropcommerce.product.entity.QProduct.product;
import static com.xodbs126.dropcommerce.productdrop.entity.QProductDrop.productDrop;
import static com.xodbs126.dropcommerce.store.entity.QStore.store;

@RequiredArgsConstructor
public class ProductDropRepositoryImpl implements ProductDropRepositoryCustom {

    private final JPAQueryFactory jpaQueryFactory;

    @Override
    public Slice<ProductDrop> search(ProductDropSearchCondition condition, ProductDropSort sort, Pageable pageable) {
        JPAQuery<ProductDrop> query = jpaQueryFactory.selectFrom(productDrop)
                .join(productDrop.product, product);

        if (StringUtils.hasText(condition.keyword())) {
            query.join(product.store, store);
        }

        List<ProductDrop> content = query
                .where(product.deletedAt.isNull(),
                        phaseCondition(condition.phase(), condition.now()),
                        categoryCondition(condition.category()),
                        keywordCondition(condition.keyword()),
                        cursorCondition(condition.cursorStartAt(), condition.cursorId()))
                .orderBy(sortCondition(sort))
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize() + 1)
                .fetch();

        boolean hasNext = content.size() > pageable.getPageSize();

        if (hasNext) {
            content.remove(pageable.getPageSize());
        }

        return new SliceImpl<>(content, pageable, hasNext);
    }

    private OrderSpecifier<?>[] sortCondition(ProductDropSort sort) {
        ComparableExpressionBase<?> column = switch (sort.field()) {
            case PRICE -> product.price;
            case START_AT -> productDrop.startAt;
            case LIMITED_QUANTITY -> productDrop.limitedQuantity;
            case REMAINING_QUANTITY -> productDrop.remainingQuantity;
        };
        OrderSpecifier<?> order = sort.direction().isAscending() ? column.asc() : column.desc();

        return new OrderSpecifier<?>[]{order, productDrop.id.asc()};
    }

    private BooleanExpression keywordCondition(String keyword) {
        if (!StringUtils.hasText(keyword)) return null;
        return product.name.contains(keyword)
                .or(product.description.contains(keyword))
                .or(store.name.contains(keyword));
    }

    private BooleanExpression cursorCondition(LocalDateTime cursorStartAt, Long cursorId) {
        if (cursorStartAt == null) return null;
        return productDrop.startAt.lt(cursorStartAt)
                .or(productDrop.startAt.eq(cursorStartAt).and(productDrop.id.gt(cursorId)));
    }

    private BooleanExpression categoryCondition(ProductCategory category) {
        return category != null ? product.category.eq(category) : null;
    }

    private BooleanExpression phaseCondition(DropPhase phase, LocalDateTime now) {
        return switch (phase) {
            case null -> productDrop.approvedAt.isNotNull().and(productDrop.endAt.gt(now));
            case UPCOMING -> productDrop.status.eq(DropStatus.APPROVED)
                    .and(productDrop.startAt.gt(now));
            case ONGOING -> productDrop.status.eq(DropStatus.APPROVED)
                    .and(productDrop.startAt.loe(now))
                    .and(productDrop.endAt.gt(now));
            case ENDED -> productDrop.approvedAt.isNotNull()
                    .and(productDrop.endAt.loe(now));
        };
    }
}

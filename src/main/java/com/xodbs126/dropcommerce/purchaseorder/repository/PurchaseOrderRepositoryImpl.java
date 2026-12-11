package com.xodbs126.dropcommerce.purchaseorder.repository;

import com.querydsl.core.types.OrderSpecifier;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.jpa.impl.JPAQueryFactory;
import com.xodbs126.dropcommerce.purchaseorder.entity.PurchaseOrder;
import com.xodbs126.dropcommerce.store.entity.QStore;
import com.xodbs126.dropcommerce.store.entity.Store;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.SliceImpl;

import java.util.List;

import static com.xodbs126.dropcommerce.product.entity.QProduct.product;
import static com.xodbs126.dropcommerce.productdrop.entity.QProductDrop.productDrop;
import static com.xodbs126.dropcommerce.purchaseorder.entity.QPurchaseOrder.purchaseOrder;

@RequiredArgsConstructor
public class PurchaseOrderRepositoryImpl implements PurchaseOrderRepositoryCustom {

    private final JPAQueryFactory jpaQueryFactory;

    @Override
    public Slice<PurchaseOrder> search(Store store, PurchaseOrderSearchCondition condition, Pageable pageable) {
        List<PurchaseOrder> content = jpaQueryFactory.selectFrom(purchaseOrder)
                .join(purchaseOrder.productDrop, productDrop)
                .join(productDrop.product, product)
                .join(product.store, QStore.store)
                .where(QStore.store.eq(store),
                        orderIdCondition(condition.orderId()))
                .orderBy(new OrderSpecifier<?>[]{purchaseOrder.createdAt.desc(), purchaseOrder.id.desc()})
                .offset(pageable.getOffset())
                .limit(pageable.getPageSize() + 1)
                .fetch();

        boolean hasNext = content.size() > pageable.getPageSize();

        if (hasNext) {
            content.remove(pageable.getPageSize());
        }

        return new SliceImpl<>(content, pageable, hasNext);
    }

    private BooleanExpression orderIdCondition(Long orderId) {
        return orderId != null ? purchaseOrder.id.eq(orderId) : null;
    }
}

package com.xodbs126.dropcommerce.purchaseorder.repository;

import com.xodbs126.dropcommerce.purchaseorder.entity.PurchaseOrder;
import com.xodbs126.dropcommerce.store.entity.Store;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;

public interface PurchaseOrderRepositoryCustom {
    Slice<PurchaseOrder> search(Store store, PurchaseOrderSearchCondition condition, Pageable pageable);
}

package com.xodbs126.dropcommerce.purchaseOrder;

import com.xodbs126.dropcommerce.IntegrationTest;
import com.xodbs126.dropcommerce.appuser.entity.AppUser;
import com.xodbs126.dropcommerce.appuser.repository.AppUserRepository;
import com.xodbs126.dropcommerce.payment.PaymentGateway;
import com.xodbs126.dropcommerce.product.entity.Product;
import com.xodbs126.dropcommerce.product.entity.ProductCategory;
import com.xodbs126.dropcommerce.product.repository.ProductRepository;
import com.xodbs126.dropcommerce.productdrop.entity.ProductDrop;
import com.xodbs126.dropcommerce.productdrop.repository.ProductDropRepository;
import com.xodbs126.dropcommerce.purchaseorder.entity.OrderStatus;
import com.xodbs126.dropcommerce.purchaseorder.entity.PurchaseOrder;
import com.xodbs126.dropcommerce.purchaseorder.repository.PurchaseOrderRepository;
import com.xodbs126.dropcommerce.store.entity.Store;
import com.xodbs126.dropcommerce.store.repository.StoreRepository;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class PurchaseOrderPayFailTest extends IntegrationTest {

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductDropRepository productDropRepository;

    @Autowired
    private PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @TestBean
    private Clock clock;

    static Clock clock() {
        return Clock.fixed(Instant.parse("2026-12-02T02:00:00Z"), ZoneId.of("Asia/Seoul"));
    }

    @TestBean
    private PaymentGateway paymentGateway;

    static PaymentGateway paymentGateway() {
        return new FailingPaymentGateway();
    }

    static class FailingPaymentGateway implements PaymentGateway {
        @Override
        public boolean pay(long totalPrice) {
            return false;
        }
    }

    @Test
    void 게이트웨이가_결제를_거절하면_402를_응답하고_주문은_결제_대기로_남는다() throws Exception {
        //given
        LocalDateTime now = LocalDateTime.now(clock);
        AppUser seller = saveUser("testuser1");
        AppUser buyer = saveUser("testuser2");
        Store store = saveStore(seller, "testStore1");
        Product product = saveProduct(store, 1);
        ProductDrop drop = saveApprovedDrop(product, now);
        PurchaseOrder order = purchaseOrderRepository.save(new PurchaseOrder(buyer.getId(), drop, 2, now));

        MockHttpSession session = login(buyer.getUsername());

        //when
        mockMvc.perform(post("/orders/{orderId}/payment", order.getId())
                        .header("Origin", "http://localhost:3000")
                        .session(session))
                .andDo(print())
                //then
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("PAYMENT_FAILED"));

        OrderStatus orderStatus = jdbcTemplate.queryForObject("SELECT status FROM purchase_order WHERE id = ?", OrderStatus.class, order.getId());
        assertThat(orderStatus).isEqualTo(OrderStatus.PAYMENT_PENDING);
    }

    private @NonNull ProductDrop saveApprovedDrop(Product product, LocalDateTime now) {
        ProductDrop savedDrop = productDropRepository.save(new ProductDrop(product, 20, 2, now.minusMinutes(10), now.plusMinutes(10)));
        jdbcTemplate.update("UPDATE product_drop SET approved_at = ?, status = ? WHERE id = ?", now, "APPROVED", savedDrop.getId());
        return savedDrop;
    }

    private @NonNull Product saveProduct(Store store, int num) {
        return productRepository.save(new Product(store, "testProduct" + num, "testDescription" + num, 1000 * num, ProductCategory.BOOK));
    }

    private @NonNull Store saveStore(AppUser seller, String storeName) {
        return storeRepository.save(new Store(seller.getId(), storeName));
    }

    private @NonNull AppUser saveUser(String username) {
        return appUserRepository.save(new AppUser(username, passwordEncoder.encode(username)));
    }

    private MockHttpSession login(String username) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/login")
                        .header("Origin", "http://localhost:3000")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                "username" : "%s",
                                "password" : "%s"
                                }
                                """
                                .formatted(username, username)))
                .andExpect(status().isNoContent())
                .andReturn().getRequest().getSession(false);
    }
}

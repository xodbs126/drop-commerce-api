package com.xodbs126.dropcommerce.purchaseOrder;

import com.xodbs126.dropcommerce.IntegrationTest;
import com.xodbs126.dropcommerce.appuser.entity.AppUser;
import com.xodbs126.dropcommerce.appuser.repository.AppUserRepository;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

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
public class PurchaseOrderPayTest extends IntegrationTest {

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

    private LocalDateTime now;
    private AppUser buyer;
    private ProductDrop drop;
    private PurchaseOrder order;

    @BeforeEach
    void setUp() {
        now = LocalDateTime.now(clock);
        AppUser seller = saveUser("testuser1");
        buyer = saveUser("testuser2");
        Store store = saveStore(seller, "testStore1");
        Product product = saveProduct(store, 1);
        drop = saveApprovedDrop(product);
        order = saveOrder(buyer, drop);
    }

    @Test
    void 결제_대기_주문을_결제하면_주문_완료가_된다() throws Exception {
        //given
        MockHttpSession session = login(buyer.getUsername());

        //when
        pay(order.getId(), session)
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(order.getId()));

        assertThat(findOrderStatus(order.getId())).isEqualTo(OrderStatus.COMPLETED);
    }

    @Test
    void 결제_기한이_1초_지난_주문은_결제가_거부된다() throws Exception {
        //given
        jdbcTemplate.update("UPDATE purchase_order SET payment_expires_at = ? WHERE id = ?", now.minusSeconds(1), order.getId());
        MockHttpSession session = login(buyer.getUsername());

        //when
        pay(order.getId(), session)
                //then
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_EXPIRED"));

        assertThat(findOrderStatus(order.getId())).isEqualTo(OrderStatus.PAYMENT_PENDING);
    }

    @Test
    void 결제_기한_정각에는_결제할_수_있다() throws Exception {
        //given
        jdbcTemplate.update("UPDATE purchase_order SET payment_expires_at = ? WHERE id = ?", now, order.getId());
        MockHttpSession session = login(buyer.getUsername());

        //when
        pay(order.getId(), session)
                //then
                .andExpect(status().isOk());

        assertThat(findOrderStatus(order.getId())).isEqualTo(OrderStatus.COMPLETED);
    }

    @Test
    void 이미_완료된_주문은_결제가_거부된다() throws Exception {
        //given
        jdbcTemplate.update("UPDATE purchase_order SET status = ? WHERE id = ?", "COMPLETED", order.getId());
        MockHttpSession session = login(buyer.getUsername());

        //when
        pay(order.getId(), session)
                //then
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_PAYABLE"));

        assertThat(findOrderStatus(order.getId())).isEqualTo(OrderStatus.COMPLETED);
    }

    @Test
    void 취소된_주문은_결제가_거부된다() throws Exception {
        //given
        jdbcTemplate.update("UPDATE purchase_order SET status = ? WHERE id = ?", "CANCELLED", order.getId());
        MockHttpSession session = login(buyer.getUsername());

        //when
        pay(order.getId(), session)
                //then
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_PAYABLE"));

        assertThat(findOrderStatus(order.getId())).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void 없는_주문을_결제하면_주문을_찾을_수_없다() throws Exception {
        //given
        MockHttpSession session = login(buyer.getUsername());

        //when
        pay(order.getId() + 1, session)
                //then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void 남의_주문을_결제하면_주문을_찾을_수_없다() throws Exception {
        //given
        AppUser otherBuyer = saveUser("testuser3");
        MockHttpSession session = login(otherBuyer.getUsername());

        //when
        pay(order.getId(), session)
                //then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));

        assertThat(findOrderStatus(order.getId())).isEqualTo(OrderStatus.PAYMENT_PENDING);
    }

    @Test
    void 남의_완료된_주문은_상태보다_소유를_먼저_검사해_주문을_찾을_수_없다() throws Exception {
        //given
        jdbcTemplate.update("UPDATE purchase_order SET status = ? WHERE id = ?", "COMPLETED", order.getId());
        AppUser otherBuyer = saveUser("testuser3");
        MockHttpSession session = login(otherBuyer.getUsername());

        //when
        pay(order.getId(), session)
                //then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));

        assertThat(findOrderStatus(order.getId())).isEqualTo(OrderStatus.COMPLETED);
    }

    @Test
    void 기한이_지난_완료_주문은_기한보다_상태를_먼저_검사해_결제할_수_없는_주문이_된다() throws Exception {
        //given
        jdbcTemplate.update("UPDATE purchase_order SET status = ?, payment_expires_at = ? WHERE id = ?", "COMPLETED", now.minusMinutes(10), order.getId());
        MockHttpSession session = login(buyer.getUsername());

        //when
        pay(order.getId(), session)
                //then
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_PAYABLE"));

        assertThat(findOrderStatus(order.getId())).isEqualTo(OrderStatus.COMPLETED);
    }

    private ResultActions pay(Long orderId, MockHttpSession session) throws Exception {
        return mockMvc.perform(post("/orders/{orderId}/payment", orderId)
                        .header("Origin", "http://localhost:3000")
                        .session(session))
                .andDo(print());
    }

    private OrderStatus findOrderStatus(Long orderId) {
        return jdbcTemplate.queryForObject("SELECT status FROM purchase_order WHERE id = ?", OrderStatus.class, orderId);
    }

    private @NonNull PurchaseOrder saveOrder(AppUser buyer, ProductDrop drop) {
        return purchaseOrderRepository.save(new PurchaseOrder(buyer.getId(), drop, 2, now));
    }

    private @NonNull ProductDrop saveApprovedDrop(Product product) {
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

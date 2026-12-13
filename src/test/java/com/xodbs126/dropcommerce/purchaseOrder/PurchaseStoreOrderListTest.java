package com.xodbs126.dropcommerce.purchaseOrder;

import com.xodbs126.dropcommerce.IntegrationTest;
import com.xodbs126.dropcommerce.appuser.entity.AppUser;
import com.xodbs126.dropcommerce.appuser.repository.AppUserRepository;
import com.xodbs126.dropcommerce.product.entity.Product;
import com.xodbs126.dropcommerce.product.entity.ProductCategory;
import com.xodbs126.dropcommerce.product.repository.ProductRepository;
import com.xodbs126.dropcommerce.productdrop.entity.ProductDrop;
import com.xodbs126.dropcommerce.productdrop.repository.ProductDropRepository;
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
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class PurchaseStoreOrderListTest extends IntegrationTest {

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
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @TestBean
    private Clock clock;

    static Clock clock() {
        return Clock.fixed(Instant.parse("2026-11-19T02:00:00Z"), ZoneId.of("Asia/Seoul"));
    }

    @Test
    public void 내_판매점_주문만_조회() throws Exception {
        //given
        LocalDateTime now = LocalDateTime.now(clock);
        AppUser sellerA = saveUser("sellerA");
        AppUser sellerB = saveUser("sellerB");
        AppUser buyer1 = saveUser("buyer1");
        AppUser buyer2 = saveUser("buyer2");

        Store storeA = saveStore(sellerA, "storeA");
        Store storeB = saveStore(sellerB, "storeB");

        ProductDrop dropA1 = saveApprovedDrop(saveProduct(storeA, 1), now);
        ProductDrop dropA2 = saveApprovedDrop(saveProduct(storeA, 2), now);
        ProductDrop dropB = saveApprovedDrop(saveProduct(storeB, 3), now);

        PurchaseOrder orderA1 = saveOrder(buyer1, dropA1, now);
        PurchaseOrder orderA2 = saveOrder(buyer2, dropA2, now);
        saveOrder(buyer1, dropB, now);
        saveOrder(sellerA, dropB, now);

        MockHttpSession session = login(sellerA.getUsername());

        //when
        mockMvc.perform(get("/stores/me/orders")
                        .session(session))
                .andDo(print())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(2))
                .andExpect(jsonPath("$.content[*].orderId", containsInAnyOrder(orderA1.getId().intValue(), orderA2.getId().intValue())));
    }

    @Test
    public void 로그인_안함() throws Exception {
        //when
        mockMvc.perform(get("/stores/me/orders"))
                .andDo(print())
                //then
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    @Test
    public void 판매점_없음() throws Exception {
        //given
        AppUser user = saveUser("userA");

        MockHttpSession session = login(user.getUsername());

        //when
        mockMvc.perform(get("/stores/me/orders")
                        .session(session))
                .andDo(print())
                //then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STORE_NOT_FOUND"));
    }

    @Test
    public void 다른_판매점_주문번호는_빈_목록() throws Exception {
        //given
        LocalDateTime now = LocalDateTime.now(clock);
        AppUser sellerA = saveUser("sellerA");
        AppUser sellerB = saveUser("sellerB");
        AppUser buyer = saveUser("buyer1");

        Store storeA = saveStore(sellerA, "storeA");
        Store storeB = saveStore(sellerB, "storeB");

        ProductDrop dropA = saveApprovedDrop(saveProduct(storeA, 1), now);
        ProductDrop dropB = saveApprovedDrop(saveProduct(storeB, 2), now);

        saveOrder(buyer, dropA, now);
        PurchaseOrder orderB = saveOrder(buyer, dropB, now);

        MockHttpSession session = login(sellerA.getUsername());

        //when
        mockMvc.perform(get("/stores/me/orders")
                        .session(session)
                        .param("orderId", String.valueOf(orderB.getId())))
                .andDo(print())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(0))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    public void 주문번호로_조회() throws Exception {
        //given
        LocalDateTime now = LocalDateTime.now(clock);
        AppUser seller = saveUser("sellerA");
        AppUser buyer = saveUser("buyer1");

        Store store = saveStore(seller, "storeA");
        ProductDrop drop = saveApprovedDrop(saveProduct(store, 1), now);

        saveOrder(buyer, drop, now);
        PurchaseOrder target = saveOrder(buyer, drop, now);
        saveOrder(buyer, drop, now);

        MockHttpSession session = login(seller.getUsername());

        //when
        mockMvc.perform(get("/stores/me/orders")
                        .session(session)
                        .param("orderId", String.valueOf(target.getId())))
                .andDo(print())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(1))
                .andExpect(jsonPath("$.content[0].orderId").value(target.getId()));
    }

    @Test
    public void 최신순_조회() throws Exception {
        //given
        LocalDateTime now = LocalDateTime.now(clock);
        AppUser seller = saveUser("sellerA");
        AppUser buyer = saveUser("buyer1");

        Store store = saveStore(seller, "storeA");
        ProductDrop drop = saveApprovedDrop(saveProduct(store, 1), now);

        // id 순서와 주문 시각 순서를 일부러 어긋나게 저장한다. order1과 order4는 주문 시각이 같다.
        PurchaseOrder order1 = saveOrder(buyer, drop, now.minusMinutes(1));
        PurchaseOrder order2 = saveOrder(buyer, drop, now.minusMinutes(3));
        PurchaseOrder order3 = saveOrder(buyer, drop, now.minusMinutes(2));
        PurchaseOrder order4 = saveOrder(buyer, drop, now.minusMinutes(1));

        MockHttpSession session = login(seller.getUsername());

        //when
        mockMvc.perform(get("/stores/me/orders")
                        .session(session))
                .andDo(print())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(4))
                .andExpect(jsonPath("$.content[0].orderId").value(order4.getId()))
                .andExpect(jsonPath("$.content[1].orderId").value(order1.getId()))
                .andExpect(jsonPath("$.content[2].orderId").value(order3.getId()))
                .andExpect(jsonPath("$.content[3].orderId").value(order2.getId()));
    }

    @Test
    public void 잘못된_페이징_값() throws Exception {
        //given
        AppUser seller = saveUser("sellerA");
        saveStore(seller, "storeA");

        MockHttpSession session = login(seller.getUsername());

        //when
        mockMvc.perform(get("/stores/me/orders")
                        .session(session)
                        .param("page", "-1"))
                .andDo(print())
                //then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    public void 잘못된_사이즈_값() throws Exception {
        //given
        AppUser seller = saveUser("sellerA");
        saveStore(seller, "storeA");

        MockHttpSession session = login(seller.getUsername());

        //when
        mockMvc.perform(get("/stores/me/orders")
                        .session(session)
                        .param("size", "-1"))
                .andDo(print())
                //then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        //when
        mockMvc.perform(get("/stores/me/orders")
                        .session(session)
                        .param("size", "0"))
                .andDo(print())
                //then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    public void 사이즈_상한_초과() throws Exception {
        //given
        AppUser seller = saveUser("sellerA");
        saveStore(seller, "storeA");

        MockHttpSession session = login(seller.getUsername());

        //when
        mockMvc.perform(get("/stores/me/orders")
                        .session(session)
                        .param("size", "101"))
                .andDo(print())
                //then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    public void 주문수가_사이즈와_같으면_다음_페이지_없음() throws Exception {
        //given
        LocalDateTime now = LocalDateTime.now(clock);
        AppUser seller = saveUser("sellerA");
        AppUser buyer = saveUser("buyer1");

        Store store = saveStore(seller, "storeA");
        ProductDrop drop = saveApprovedDrop(saveProduct(store, 1), now);

        List<PurchaseOrder> orders = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            orders.add(new PurchaseOrder(buyer.getId(), drop, 1, now));
        }
        purchaseOrderRepository.saveAll(orders);

        MockHttpSession session = login(seller.getUsername());

        //when
        mockMvc.perform(get("/stores/me/orders")
                        .session(session)
                        .param("size", "100"))
                .andDo(print())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(100))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    public void 다음_페이지_있음() throws Exception {
        //given
        LocalDateTime now = LocalDateTime.now(clock);
        AppUser seller = saveUser("sellerA");
        AppUser buyer = saveUser("buyer1");

        Store store = saveStore(seller, "storeA");
        ProductDrop drop = saveApprovedDrop(saveProduct(store, 1), now);

        List<PurchaseOrder> orders = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            orders.add(saveOrder(buyer, drop, now.plusSeconds(i)));
        }

        MockHttpSession session = login(seller.getUsername());

        //when
        mockMvc.perform(get("/stores/me/orders")
                        .session(session)
                        .param("size", "2"))
                .andDo(print())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(2))
                .andExpect(jsonPath("$.content[0].orderId").value(orders.get(9).getId()))
                .andExpect(jsonPath("$.content[1].orderId").value(orders.get(8).getId()))
                .andExpect(jsonPath("$.hasNext").value(true));
    }

    private @NonNull PurchaseOrder saveOrder(AppUser user, ProductDrop drop, LocalDateTime createdAt) {
        return purchaseOrderRepository.save(new PurchaseOrder(user.getId(), drop, 1, createdAt));
    }

    private @NonNull ProductDrop saveApprovedDrop(Product product, LocalDateTime now) {
        ProductDrop drop = productDropRepository.save(new ProductDrop(product, 200, 3, now.minusMinutes(10), now.minusMinutes(10)));
        jdbcTemplate.update("UPDATE product_drop SET approved_at = ?, status = ? WHERE id = ?", now, "APPROVED", drop.getId());
        return drop;
    }

    private @NonNull Product saveProduct(Store store, int n) {
        return productRepository.save(new Product(store, "testProduct" + n, "testDescription" + n, n * 1000, ProductCategory.FOOD));
    }

    private @NonNull AppUser saveUser(String username) {
        return appUserRepository.save(new AppUser(username, passwordEncoder.encode(username)));
    }

    private @NonNull Store saveStore(AppUser owner, String storeName) {
        return storeRepository.save(new Store(owner.getId(), storeName));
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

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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class PurchaseOrderListTest extends IntegrationTest {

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
    public void 내_주문만_조회() throws Exception {
        //given
        LocalDateTime now = LocalDateTime.now(clock);
        AppUser storeUser = saveUser("testuser1");
        AppUser userA = saveUser("userA");
        AppUser userB = saveUser("userB");

        Store savedStore = saveStore(storeUser, "testStore1");
        Product savedProduct1 = saveProduct(savedStore, 1);
        Product savedProduct2 = saveProduct(savedStore, 2);

        ProductDrop savedDrop1 = saveDrop(savedProduct1, 20, 3, now.minusMinutes(10), now.minusMinutes(10));
        ProductDrop savedDrop2 = saveDrop(savedProduct2, 20, 3, now.minusMinutes(10), now.minusMinutes(10));

        jdbcTemplate.update("UPDATE product_drop SET approved_at = ?, status = ? WHERE id = ?", now, "APPROVED", savedDrop1.getId());
        jdbcTemplate.update("UPDATE product_drop SET approved_at = ?, status = ? WHERE id = ?", now, "APPROVED", savedDrop2.getId());

        PurchaseOrder savedOrder1 = saveOrder(userA, savedDrop1, 1, now);
        PurchaseOrder savedOrder2 = saveOrder(userA, savedDrop2, 1, now);
        saveOrder(userB, savedDrop1, 1, now);

        MockHttpSession session = login(userA.getUsername());

        //when
        mockMvc.perform(get("/users/me/orders")
                        .session(session))
                .andDo(print())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(2))
                .andExpect(jsonPath("$.content[*].orderId", containsInAnyOrder(savedOrder1.getId().intValue(), savedOrder2.getId().intValue())));
    }

    @Test
    public void 최신순_조회() throws Exception {
        //given
        LocalDateTime now = LocalDateTime.now(clock);
        AppUser storeUser = saveUser("testuser1");
        AppUser userA = saveUser("userA");

        Store savedStore = saveStore(storeUser, "testStore1");
        Product savedProduct1 = saveProduct(savedStore, 1);

        ProductDrop savedDrop1 = saveDrop(savedProduct1, 20, 3, now.minusMinutes(10), now.minusMinutes(10));

        jdbcTemplate.update("UPDATE product_drop SET approved_at = ?, status = ? WHERE id = ?", now, "APPROVED", savedDrop1.getId());

        PurchaseOrder savedOrder1 = saveOrder(userA, savedDrop1, 1, now);
        PurchaseOrder savedOrder2 = saveOrder(userA, savedDrop1, 1, now);
        PurchaseOrder savedOrder3 = saveOrder(userA, savedDrop1, 1, now);

        MockHttpSession session = login(userA.getUsername());

        //when
        mockMvc.perform(get("/users/me/orders")
                        .session(session))
                .andDo(print())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(3))
                .andExpect(jsonPath("$.content[0].orderId").value(savedOrder3.getId()))
                .andExpect(jsonPath("$.content[1].orderId").value(savedOrder2.getId()))
                .andExpect(jsonPath("$.content[2].orderId").value(savedOrder1.getId()));
    }

    @Test
    public void 다음_페이지_여부() throws Exception {
        //given
        LocalDateTime now = LocalDateTime.now(clock);
        AppUser storeUser = saveUser("testuser1");
        AppUser userA = saveUser("userA");

        Store savedStore = saveStore(storeUser, "testStore1");
        Product savedProduct1 = saveProduct(savedStore, 1);

        ProductDrop savedDrop1 = saveDrop(savedProduct1, 20, 3, now.minusMinutes(10), now.minusMinutes(10));

        jdbcTemplate.update("UPDATE product_drop SET approved_at = ?, status = ? WHERE id = ?", now, "APPROVED", savedDrop1.getId());

        PurchaseOrder savedOrder1 = saveOrder(userA, savedDrop1, 1, now);
        PurchaseOrder savedOrder2 = saveOrder(userA, savedDrop1, 1, now);
        PurchaseOrder savedOrder3 = saveOrder(userA, savedDrop1, 1, now);

        MockHttpSession session = login(userA.getUsername());

        //when
        mockMvc.perform(get("/users/me/orders")
                        .session(session)
                        .param("page", "0")
                        .param("size", "2"))
                .andDo(print())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(2))
                .andExpect(jsonPath("$.content[0].orderId").value(savedOrder3.getId()))
                .andExpect(jsonPath("$.content[1].orderId").value(savedOrder2.getId()))
                .andExpect(jsonPath("$.hasNext").value(true));

        //when
        mockMvc.perform(get("/users/me/orders")
                        .session(session)
                        .param("page", "1")
                        .param("size", "2"))
                .andDo(print())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(1))
                .andExpect(jsonPath("$.content[0].orderId").value(savedOrder1.getId()))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    public void 금액_필드() throws Exception {
        //given
        LocalDateTime now = LocalDateTime.now(clock);
        AppUser storeUser = saveUser("testuser1");
        AppUser userA = saveUser("userA");

        Store savedStore = saveStore(storeUser, "testStore1");
        Product savedProduct = saveProduct(savedStore, 1);

        ProductDrop savedDrop = saveDrop(savedProduct, 20, 3, now.minusMinutes(10), now.minusMinutes(10));

        jdbcTemplate.update("UPDATE product_drop SET approved_at = ?, status = ? WHERE id = ?", now, "APPROVED", savedDrop.getId());

        saveOrder(userA, savedDrop, 2, now);

        jdbcTemplate.update("UPDATE product SET price = ? WHERE id = ?", 5000, savedProduct.getId());

        MockHttpSession session = login(userA.getUsername());

        //when
        mockMvc.perform(get("/users/me/orders")
                        .session(session))
                .andDo(print())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].quantity").value(2))
                .andExpect(jsonPath("$.content[0].unitPrice").value(1000))
                .andExpect(jsonPath("$.content[0].totalPrice").value(2000));

        Integer targetPrice = jdbcTemplate.queryForObject("SELECT price FROM product WHERE id = ?", Integer.class, savedProduct.getId());
        assertThat(targetPrice).isEqualTo(5000);
    }

    @Test
    public void 로그인_안함() throws Exception {
        //when
        mockMvc.perform(get("/users/me/orders"))
                .andDo(print())
                //then
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    @Test
    public void 잘못된_페이징_값() throws Exception {
        //given
        AppUser userA = saveUser("userA");

        MockHttpSession session = login(userA.getUsername());

        //when
        mockMvc.perform(get("/users/me/orders")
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
        AppUser userA = saveUser("userA");

        MockHttpSession session = login(userA.getUsername());

        //when
        mockMvc.perform(get("/users/me/orders")
                        .session(session)
                        .param("size", "101"))
                .andDo(print())
                //then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    public void 주문_없음() throws Exception {
        //given
        AppUser userA = saveUser("userA");

        MockHttpSession session = login(userA.getUsername());

        //when
        mockMvc.perform(get("/users/me/orders")
                        .session(session))
                .andDo(print())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.size()").value(0))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    public void 상품이름_변경되어도_구매_당시_이름은_안바뀐다() throws Exception {
        //given
        LocalDateTime now = LocalDateTime.now(clock);
        AppUser storeUser = saveUser("testuser1");
        AppUser userA = saveUser("userA");

        Store savedStore = saveStore(storeUser, "testStore1");
        Product savedProduct = saveProduct(savedStore, 1);

        ProductDrop savedDrop = saveDrop(savedProduct, 20, 3, now.minusMinutes(10), now.minusMinutes(10));

        jdbcTemplate.update("UPDATE product_drop SET approved_at = ?, status = ? WHERE id = ?", now, "APPROVED", savedDrop.getId());

        saveOrder(userA, savedDrop, 1, now);

        jdbcTemplate.update("UPDATE product SET name = ? WHERE id = ?", "아무이름", savedProduct.getId());

        MockHttpSession session = login(userA.getUsername());

        //when
        mockMvc.perform(get("/users/me/orders")
                        .session(session))
                .andDo(print())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].productName").value("testProduct1"));

        String productName = jdbcTemplate.queryForObject("SELECT name FROM product WHERE id = ?", String.class, savedProduct.getId());
        assertThat(productName).isEqualTo("아무이름");
    }

    private @NonNull PurchaseOrder saveOrder(AppUser user, ProductDrop drop, int quantity, LocalDateTime now) {
        return purchaseOrderRepository.save(new PurchaseOrder(user.getId(), drop, quantity, now));
    }

    private @NonNull ProductDrop saveDrop(Product savedProduct, int limitedQuantity, int maxQuantityPerUser, LocalDateTime startAt, LocalDateTime endAt) {
        return productDropRepository.save(new ProductDrop(savedProduct, limitedQuantity, maxQuantityPerUser, startAt, endAt));
    }

    private @NonNull Product saveProduct(Store savedStore, int n) {
        return productRepository.save(new Product(savedStore, "testProduct" + n, "testDescription" + n, n * 1000, ProductCategory.FOOD));
    }

    private @NonNull AppUser saveUser(String username) {
        return appUserRepository.save(new AppUser(username, passwordEncoder.encode(username)));
    }

    private @NonNull Store saveStore(AppUser savedUser, String storeName) {
        return storeRepository.save(new Store(savedUser.getId(), storeName));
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

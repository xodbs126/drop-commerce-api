package com.xodbs126.dropcommerce.productDrop;

import com.xodbs126.dropcommerce.IntegrationTest;
import com.xodbs126.dropcommerce.appuser.entity.AppUser;
import com.xodbs126.dropcommerce.appuser.repository.AppUserRepository;
import com.xodbs126.dropcommerce.product.entity.Product;
import com.xodbs126.dropcommerce.product.entity.ProductCategory;
import com.xodbs126.dropcommerce.product.repository.ProductRepository;
import com.xodbs126.dropcommerce.productdrop.entity.DropStatus;
import com.xodbs126.dropcommerce.productdrop.entity.ProductDrop;
import com.xodbs126.dropcommerce.productdrop.repository.ProductDropRepository;
import com.xodbs126.dropcommerce.store.entity.Store;
import com.xodbs126.dropcommerce.store.repository.StoreRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class ProductDropRegisterTest extends IntegrationTest {

    // 고정 시각: 2026-11-19 11:00 (Asia/Seoul)
    private static final String VALID_START_AT = "2026-11-20T20:00:00";
    private static final String VALID_END_AT = "2026-11-20T21:00:00";

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductDropRepository productDropRepository;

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
    public void 드롭_신청_성공() throws Exception {
        //given
        Store store = saveStore(saveUser("sellerA"), "storeA");
        Product product = saveProduct(store, 100);
        MockHttpSession session = login("sellerA");

        //when
        ResultActions result = register(session, body(product.getId(), 10, 2, VALID_START_AT, VALID_END_AT));

        //then
        assertThat(productDropRepository.count()).isEqualTo(1L);
        ProductDrop savedDrop = productDropRepository.findAll().getFirst();

        result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.dropId").value(savedDrop.getId().intValue()))
                .andExpect(jsonPath("$.status").value("PENDING"));

        assertThat(savedDrop.getProduct().getId()).isEqualTo(product.getId());
        assertThat(savedDrop.getLimitedQuantity()).isEqualTo(10);
        assertThat(savedDrop.getRemainingQuantity()).isEqualTo(10);
        assertThat(savedDrop.getMaxQuantityPerUser()).isEqualTo(2);
        assertThat(savedDrop.getStartAt()).isEqualTo(LocalDateTime.parse(VALID_START_AT));
        assertThat(savedDrop.getEndAt()).isEqualTo(LocalDateTime.parse(VALID_END_AT));
        assertThat(savedDrop.getStatus()).isEqualTo(DropStatus.PENDING);
        assertThat(savedDrop.getApprovedAt()).isNull();
        assertThat(productRepository.findById(product.getId()).orElseThrow().getStock()).isEqualTo(100);
    }

    @Test
    public void 한정수량이_실제_재고와_같으면_성공() throws Exception {
        //given
        Store store = saveStore(saveUser("sellerA"), "storeA");
        Product product = saveProduct(store, 10);
        MockHttpSession session = login("sellerA");

        //when
        register(session, body(product.getId(), 10, 2, VALID_START_AT, VALID_END_AT))
                //then
                .andExpect(status().isCreated());

        assertThat(productDropRepository.count()).isEqualTo(1L);
    }

    @Test
    public void 일인_제한이_한정수량과_같으면_성공() throws Exception {
        //given
        Store store = saveStore(saveUser("sellerA"), "storeA");
        Product product = saveProduct(store, 100);
        MockHttpSession session = login("sellerA");

        //when
        register(session, body(product.getId(), 3, 3, VALID_START_AT, VALID_END_AT))
                //then
                .andExpect(status().isCreated());

        assertThat(productDropRepository.count()).isEqualTo(1L);
    }

    @Test
    public void 로그인_안함() throws Exception {
        //when
        mockMvc.perform(post("/stores/me/drops")
                        .header("Origin", "http://localhost:3000")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(1L, 10, 2, VALID_START_AT, VALID_END_AT)))
                .andDo(print())
                //then
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));

        assertThat(productDropRepository.count()).isZero();
    }

    @Test
    public void 판매점_없음() throws Exception {
        //given
        AppUser user = saveUser("userA");
        MockHttpSession session = login(user.getUsername());

        //when
        register(session, body(1L, 10, 2, VALID_START_AT, VALID_END_AT))
                //then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("STORE_NOT_FOUND"));

        assertThat(productDropRepository.count()).isZero();
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
            "productId 없음, productId, REQUIRED",
            "한정수량 0, limitedQuantity, OUT_OF_RANGE",
            "1인 제한 0, maxQuantityPerUser, OUT_OF_RANGE",
            "시작 시각 없음, startAt, REQUIRED",
            "종료 시각 없음, endAt, REQUIRED"
    })
    public void 요청_값_형식_오류(String description, String field, String reason) throws Exception {
        //given
        Store store = saveStore(saveUser("sellerA"), "storeA");
        Product product = saveProduct(store, 100);
        MockHttpSession session = login("sellerA");

        String content = switch (field) {
            case "productId" -> body(null, 10, 2, VALID_START_AT, VALID_END_AT);
            case "limitedQuantity" -> body(product.getId(), 0, 2, VALID_START_AT, VALID_END_AT);
            case "maxQuantityPerUser" -> body(product.getId(), 10, 0, VALID_START_AT, VALID_END_AT);
            case "startAt" -> body(product.getId(), 10, 2, null, VALID_END_AT);
            case "endAt" -> body(product.getId(), 10, 2, VALID_START_AT, null);
            default -> throw new IllegalArgumentException(field);
        };

        //when
        register(session, content)
                //then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.errors[?(@.field=='%s')].reason".formatted(field), hasItem(reason)));

        assertThat(productDropRepository.count()).isZero();
    }

    @Test
    public void 다른_판매점_상품() throws Exception {
        //given
        saveStore(saveUser("sellerA"), "storeA");
        Store storeB = saveStore(saveUser("sellerB"), "storeB");
        Product productOfB = saveProduct(storeB, 100);
        MockHttpSession session = login("sellerA");

        //when
        register(session, body(productOfB.getId(), 10, 2, VALID_START_AT, VALID_END_AT))
                //then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));

        assertThat(productDropRepository.count()).isZero();
    }

    @Test
    public void 삭제된_상품() throws Exception {
        //given
        Store store = saveStore(saveUser("sellerA"), "storeA");
        Product product = saveProduct(store, 100);
        jdbcTemplate.update("UPDATE product SET deleted_at = ? WHERE id = ?", LocalDateTime.now(clock), product.getId());
        MockHttpSession session = login("sellerA");

        //when
        register(session, body(product.getId(), 10, 2, VALID_START_AT, VALID_END_AT))
                //then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));

        assertThat(productDropRepository.count()).isZero();
    }

    @Test
    public void 시작_시각과_종료_시각이_같음() throws Exception {
        //given
        Store store = saveStore(saveUser("sellerA"), "storeA");
        Product product = saveProduct(store, 100);
        MockHttpSession session = login("sellerA");

        //when
        register(session, body(product.getId(), 10, 2, VALID_START_AT, VALID_START_AT))
                //then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        assertThat(productDropRepository.count()).isZero();
    }

    @Test
    public void 시작_시각이_종료_시각보다_늦음() throws Exception {
        //given
        Store store = saveStore(saveUser("sellerA"), "storeA");
        Product product = saveProduct(store, 100);
        MockHttpSession session = login("sellerA");

        //when
        register(session, body(product.getId(), 10, 2, "2026-11-20T21:00:00", "2026-11-20T20:00:00"))
                //then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        assertThat(productDropRepository.count()).isZero();
    }

    @Test
    public void 시작_시각이_이미_지남() throws Exception {
        //given
        Store store = saveStore(saveUser("sellerA"), "storeA");
        Product product = saveProduct(store, 100);
        MockHttpSession session = login("sellerA");

        //when: 지금 11:00, 시작 10:00 (종료 12:00은 시작보다 뒤라 정상)
        register(session, body(product.getId(), 10, 2, "2026-11-19T10:00:00", "2026-11-19T12:00:00"))
                //then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        assertThat(productDropRepository.count()).isZero();
    }

    @Test
    public void 일인_제한이_한정수량보다_큼() throws Exception {
        //given
        Store store = saveStore(saveUser("sellerA"), "storeA");
        Product product = saveProduct(store, 100);
        MockHttpSession session = login("sellerA");

        //when
        register(session, body(product.getId(), 2, 3, VALID_START_AT, VALID_END_AT))
                //then
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        assertThat(productDropRepository.count()).isZero();
    }

    @Test
    public void 한정수량이_실제_재고보다_많음() throws Exception {
        //given
        Store store = saveStore(saveUser("sellerA"), "storeA");
        Product product = saveProduct(store, 10);
        MockHttpSession session = login("sellerA");

        //when
        register(session, body(product.getId(), 11, 2, VALID_START_AT, VALID_END_AT))
                //then
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STOCK_INSUFFICIENT"));

        assertThat(productDropRepository.count()).isZero();
    }

    private ResultActions register(MockHttpSession session, String content) throws Exception {
        return mockMvc.perform(post("/stores/me/drops")
                        .header("Origin", "http://localhost:3000")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(content))
                .andDo(print());
    }

    private String body(Long productId, int limitedQuantity, int maxQuantityPerUser, String startAt, String endAt) {
        return """
                {
                "productId" : %s,
                "limitedQuantity" : %d,
                "maxQuantityPerUser" : %d,
                "startAt" : %s,
                "endAt" : %s
                }
                """.formatted(productId, limitedQuantity, maxQuantityPerUser, quote(startAt), quote(endAt));
    }

    private String quote(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private Product saveProduct(Store store, int stock) {
        Product product = new Product(store, "testProduct", "testDescription", 1000, ProductCategory.FOOD);
        product.adjustStock(stock);
        return productRepository.save(product);
    }

    private AppUser saveUser(String username) {
        return appUserRepository.save(new AppUser(username, passwordEncoder.encode(username)));
    }

    private Store saveStore(AppUser owner, String storeName) {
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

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
import org.junit.jupiter.params.provider.EnumSource;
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
public class ProductDropApproveTest extends IntegrationTest {

    // 고정 시각: 2026-11-19 11:00 (Asia/Seoul)
    private static final LocalDateTime NOW = LocalDateTime.parse("2026-11-19T11:00:00");
    private static final LocalDateTime START_AT = LocalDateTime.parse("2026-11-20T20:00:00");
    private static final LocalDateTime END_AT = LocalDateTime.parse("2026-11-20T21:00:00");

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
    public void 승인_성공() throws Exception {
        //given
        Product product = saveProduct(100);
        ProductDrop drop = saveDrop(product, 10, START_AT, END_AT);
        MockHttpSession session = loginAdmin();

        //when
        approve(session, drop.getId())
                //then
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dropId").value(drop.getId().intValue()))
                .andExpect(jsonPath("$.approvedAt").value("2026-11-19T11:00:00"));

        ProductDrop approvedDrop = productDropRepository.findById(drop.getId()).orElseThrow();
        assertThat(approvedDrop.getStatus()).isEqualTo(DropStatus.APPROVED);
        assertThat(approvedDrop.getApprovedAt()).isEqualTo(NOW);
        assertThat(stockOf(product)).isEqualTo(90);
    }

    @Test
    public void 없는_드롭() throws Exception {
        //given
        MockHttpSession session = loginAdmin();

        //when
        approve(session, 999L)
                //then
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DROP_NOT_FOUND"));
    }

    @Test
    public void 관리자가_아님() throws Exception {
        //given
        Product product = saveProduct(100);
        ProductDrop drop = saveDrop(product, 10, START_AT, END_AT);
        saveUser("userA");
        MockHttpSession session = login("userA");

        //when
        approve(session, drop.getId())
                //then
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ADMIN_REQUIRED"));

        assertUnchanged(drop, product, DropStatus.PENDING, 100);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = DropStatus.class, names = {"APPROVED", "REJECTED", "CANCELLED"})
    public void 대기_상태가_아님(DropStatus currentStatus) throws Exception {
        //given
        Product product = saveProduct(100);
        ProductDrop drop = saveDrop(product, 10, START_AT, END_AT);
        jdbcTemplate.update("UPDATE product_drop SET status = ? WHERE id = ?", currentStatus.name(), drop.getId());
        MockHttpSession session = loginAdmin();

        //when
        approve(session, drop.getId())
                //then
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DROP_ALREADY_PROCESSED"));

        assertUnchanged(drop, product, currentStatus, 100);
    }

    @Test
    public void 시작_시각이_이미_지남() throws Exception {
        //given: 지금 11:00, 시작 10:00 · 종료 12:00
        Product product = saveProduct(100);
        ProductDrop drop = saveDrop(product, 10, NOW.minusHours(1), NOW.plusHours(1));
        MockHttpSession session = loginAdmin();

        //when
        approve(session, drop.getId())
                //then
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DROP_ALREADY_STARTED"));

        assertUnchanged(drop, product, DropStatus.PENDING, 100);
    }

    @Test
    public void 시작_시각이_지금과_같음() throws Exception {
        //given: 지금 11:00, 시작 11:00 · 종료 12:00
        Product product = saveProduct(100);
        ProductDrop drop = saveDrop(product, 10, NOW, NOW.plusHours(1));
        MockHttpSession session = loginAdmin();

        //when
        approve(session, drop.getId())
                //then
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DROP_ALREADY_STARTED"));

        assertUnchanged(drop, product, DropStatus.PENDING, 100);
    }

    @Test
    public void 창고_재고가_한정수량과_같으면_성공() throws Exception {
        //given: 한정수량 10 = 창고 재고 10
        Product product = saveProduct(10);
        ProductDrop drop = saveDrop(product, 10, START_AT, END_AT);
        MockHttpSession session = loginAdmin();

        //when
        approve(session, drop.getId())
                //then
                .andExpect(status().isOk());

        ProductDrop approvedDrop = productDropRepository.findById(drop.getId()).orElseThrow();
        assertThat(approvedDrop.getStatus()).isEqualTo(DropStatus.APPROVED);
        assertThat(stockOf(product)).isZero();
    }

    @Test
    public void 창고_재고가_한정수량보다_적음() throws Exception {
        //given: 신청 뒤 판매자가 재고를 줄여 한정수량 10 > 창고 재고 9
        Product product = saveProduct(100);
        ProductDrop drop = saveDrop(product, 10, START_AT, END_AT);
        jdbcTemplate.update("UPDATE product SET stock = ? WHERE id = ?", 9, product.getId());
        MockHttpSession session = loginAdmin();

        //when
        approve(session, drop.getId())
                //then
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STOCK_INSUFFICIENT"));

        assertUnchanged(drop, product, DropStatus.PENDING, 9);
    }

    private void assertUnchanged(ProductDrop drop, Product product, DropStatus expectedStatus, int expectedStock) {
        ProductDrop foundDrop = productDropRepository.findById(drop.getId()).orElseThrow();
        assertThat(foundDrop.getStatus()).isEqualTo(expectedStatus);
        assertThat(foundDrop.getApprovedAt()).isNull();
        assertThat(stockOf(product)).isEqualTo(expectedStock);
    }

    private int stockOf(Product product) {
        return productRepository.findById(product.getId()).orElseThrow().getStock();
    }

    private ResultActions approve(MockHttpSession session, Long dropId) throws Exception {
        return mockMvc.perform(post("/admin/drops/{dropId}/approval", dropId)
                        .header("Origin", "http://localhost:3000")
                        .session(session))
                .andDo(print());
    }

    private ProductDrop saveDrop(Product product, int limitedQuantity, LocalDateTime startAt, LocalDateTime endAt) {
        return productDropRepository.save(new ProductDrop(product, limitedQuantity, 2, startAt, endAt));
    }

    private Product saveProduct(int stock) {
        Store store = storeRepository.save(new Store(saveUser("sellerA").getId(), "storeA"));
        Product product = new Product(store, "testProduct", "testDescription", 1000, ProductCategory.FOOD);
        product.adjustStock(stock);
        return productRepository.save(product);
    }

    private AppUser saveUser(String username) {
        return appUserRepository.save(new AppUser(username, passwordEncoder.encode(username)));
    }

    private MockHttpSession loginAdmin() throws Exception {
        AppUser admin = new AppUser("adminA", passwordEncoder.encode("adminA"));
        admin.promoteToAdmin();
        appUserRepository.save(admin);
        return login("adminA");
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

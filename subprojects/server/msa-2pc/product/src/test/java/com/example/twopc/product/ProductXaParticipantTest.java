package com.example.twopc.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.common.test.container.EnableMySQLContainer;
import com.example.common.xa.XaBranchId;
import com.example.common.xa.participant.XaBranchExecutor;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * product 참여자가 코디네이터의 Xid 로 실제 MySQL XA 브랜치를 prepare / commit / rollback 하는지 검증한다.
 */
@SpringBootTest(properties = "spring.jpa.show-sql=false")
@AutoConfigureMockMvc
@EnableMySQLContainer
class ProductXaParticipantTest {

    private static final int TEST_FORMAT_ID = 0x7e57;
    private static final long INITIAL_STOCK = 100L;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    XaBranchExecutor xaBranchExecutor;

    @BeforeEach
    void resetStock() {
        jdbcTemplate.update("UPDATE products SET quantity = ?", INITIAL_STOCK);
    }

    /**
     * 실패한 테스트가 PREPARE 브랜치(행 락)를 남기면 다음 테스트가 막히므로 정리한다.
     */
    @AfterEach
    void rollbackLeftoverBranches() {
        xaBranchExecutor.recover().stream()
            .filter(branch -> branch.formatId() == TEST_FORMAT_ID)
            .forEach(xaBranchExecutor::rollback);
    }

    private static XaBranchId newBranchId() {
        String globalId = HexFormat.of().formatHex(UUID.randomUUID().toString().getBytes());
        return new XaBranchId(TEST_FORMAT_ID, globalId, "01");
    }

    private ResultActions postJson(String uri, Object body) throws Exception {
        return mockMvc.perform(post(uri)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(body)));
    }

    private ResultActions prepareBuy(XaBranchId branchId, Map<?, ?>... items) throws Exception {
        return postJson("/product/buy/prepare", Map.of("xid", branchId, "items", items));
    }

    private long stockOf(long productId) {
        return jdbcTemplate.queryForObject("SELECT quantity FROM products WHERE id = ?", Long.class, productId);
    }

    private boolean isPending(XaBranchId branchId) {
        return xaBranchExecutor.recover().contains(branchId);
    }

    @Test
    void prepare_후에는_변경이_보이지_않고_commit_하면_반영된다() throws Exception {
        XaBranchId branchId = newBranchId();

        prepareBuy(branchId, Map.of("productId", 1, "quantity", 1), Map.of("productId", 2, "quantity", 2))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalPrice").value(500));

        assertThat(stockOf(1)).isEqualTo(INITIAL_STOCK);
        assertThat(isPending(branchId)).isTrue();

        postJson("/xa/commit", branchId).andExpect(status().isOk());

        assertThat(stockOf(1)).isEqualTo(INITIAL_STOCK - 1);
        assertThat(stockOf(2)).isEqualTo(INITIAL_STOCK - 2);
        assertThat(isPending(branchId)).isFalse();
    }

    @Test
    void prepare_후_rollback_하면_재고가_그대로다() throws Exception {
        XaBranchId branchId = newBranchId();
        prepareBuy(branchId, Map.of("productId", 1, "quantity", 10)).andExpect(status().isOk());

        postJson("/xa/rollback", branchId).andExpect(status().isOk());

        assertThat(stockOf(1)).isEqualTo(INITIAL_STOCK);
        assertThat(isPending(branchId)).isFalse();
    }

    @Test
    void 재고가_부족하면_409_를_반환하고_브랜치를_남기지_않는다() throws Exception {
        XaBranchId branchId = newBranchId();

        prepareBuy(branchId,
            Map.of("productId", 1, "quantity", 10),
            Map.of("productId", 2, "quantity", INITIAL_STOCK + 1))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("PRODUCT_REJECTED"));

        assertThat(stockOf(1)).isEqualTo(INITIAL_STOCK);
        assertThat(isPending(branchId)).isFalse();
    }

    @Test
    void 존재하지_않는_브랜치를_commit_하면_404_를_반환한다() throws Exception {
        postJson("/xa/commit", newBranchId())
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("XA_UNKNOWN_BRANCH"));
    }

    @Test
    void xid_없이_prepare_를_요청하면_400_을_반환한다() throws Exception {
        postJson("/product/buy/prepare", Map.of("items", new Map[] {Map.of("productId", 1, "quantity", 1)}))
            .andExpect(status().isBadRequest());
    }

    @Test
    void 상품을_조회한다() throws Exception {
        mockMvc.perform(get("/product/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.quantity").value(INITIAL_STOCK));
    }
}

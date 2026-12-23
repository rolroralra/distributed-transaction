package com.example.twopc.point;

import static org.assertj.core.api.Assertions.assertThat;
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
 * point 참여자가 코디네이터의 Xid 로 실제 MySQL XA 브랜치를 prepare / commit / rollback 하는지 검증한다.
 */
@SpringBootTest(properties = "spring.jpa.show-sql=false")
@AutoConfigureMockMvc
@EnableMySQLContainer
class PointXaParticipantTest {

    private static final int TEST_FORMAT_ID = 0x7e57;
    private static final long INITIAL_POINT = 10_000L;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    XaBranchExecutor xaBranchExecutor;

    @BeforeEach
    void resetPoint() {
        jdbcTemplate.update("UPDATE points SET amount = ? WHERE user_id = 1", INITIAL_POINT);
    }

    @AfterEach
    void rollbackLeftoverBranches() {
        xaBranchExecutor.recover().stream()
            .filter(branch -> branch.formatId() == TEST_FORMAT_ID)
            .forEach(xaBranchExecutor::rollback);
    }

    private static XaBranchId newBranchId() {
        String globalId = HexFormat.of().formatHex(UUID.randomUUID().toString().getBytes());
        return new XaBranchId(TEST_FORMAT_ID, globalId, "02");
    }

    private ResultActions postJson(String uri, Object body) throws Exception {
        return mockMvc.perform(post(uri)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(body)));
    }

    private ResultActions prepareUse(XaBranchId branchId, long userId, long amount) throws Exception {
        return postJson("/point/use/prepare", Map.of("xid", branchId, "userId", userId, "amount", amount));
    }

    private long amount() {
        return jdbcTemplate.queryForObject("SELECT amount FROM points WHERE user_id = 1", Long.class);
    }

    private boolean isPending(XaBranchId branchId) {
        return xaBranchExecutor.recover().contains(branchId);
    }

    @Test
    void prepare_후에는_변경이_보이지_않고_commit_하면_반영된다() throws Exception {
        XaBranchId branchId = newBranchId();

        prepareUse(branchId, 1, 3_000).andExpect(status().isOk());

        assertThat(amount()).isEqualTo(INITIAL_POINT);
        assertThat(isPending(branchId)).isTrue();

        postJson("/xa/commit", branchId).andExpect(status().isOk());

        assertThat(amount()).isEqualTo(INITIAL_POINT - 3_000);
        assertThat(isPending(branchId)).isFalse();
    }

    @Test
    void prepare_후_rollback_하면_포인트가_그대로다() throws Exception {
        XaBranchId branchId = newBranchId();
        prepareUse(branchId, 1, 3_000).andExpect(status().isOk());

        postJson("/xa/rollback", branchId).andExpect(status().isOk());

        assertThat(amount()).isEqualTo(INITIAL_POINT);
        assertThat(isPending(branchId)).isFalse();
    }

    @Test
    void 잔액이_부족하면_409_를_반환하고_브랜치를_남기지_않는다() throws Exception {
        XaBranchId branchId = newBranchId();

        prepareUse(branchId, 1, INITIAL_POINT + 1)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("POINT_REJECTED"));

        assertThat(amount()).isEqualTo(INITIAL_POINT);
        assertThat(isPending(branchId)).isFalse();
    }

    @Test
    void 사용자가_없으면_404_를_반환한다() throws Exception {
        prepareUse(newBranchId(), 999, 1)
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}

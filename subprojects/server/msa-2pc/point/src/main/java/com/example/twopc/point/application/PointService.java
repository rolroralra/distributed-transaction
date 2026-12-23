package com.example.twopc.point.application;

import com.example.common.exception.NotFoundException;
import com.example.common.xa.XaBranchId;
import com.example.common.xa.participant.XaBranchExecutor;
import com.example.twopc.point.application.dto.PointResult;
import com.example.twopc.point.application.dto.UsePointCommand;
import com.example.twopc.point.domain.Point;
import com.example.twopc.point.infrastructure.PointRepository;
import com.example.twopc.point.infrastructure.PointXaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PointService {

    private final PointRepository pointRepository;
    private final XaBranchExecutor xaBranchExecutor;

    /**
     * 2PC 1단계. 코디네이터의 Xid 로 XA 브랜치를 열어 포인트를 차감하고 PREPARE 한다.
     */
    public void prepareUse(XaBranchId branchId, UsePointCommand command) {
        xaBranchExecutor.executeAndPrepare(branchId, jdbcTemplate -> {
            PointXaRepository.use(jdbcTemplate, command.userId(), command.amount());
            return null;
        });
    }

    @Transactional(readOnly = true)
    public PointResult getPoint(Long userId) {
        return pointRepository.findByUserId(userId)
            .map(PointResult::from)
            .orElseThrow(() -> new NotFoundException(Point.class));
    }
}

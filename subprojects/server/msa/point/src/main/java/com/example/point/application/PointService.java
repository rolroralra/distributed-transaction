package com.example.point.application;

import com.example.common.exception.NotFoundException;
import com.example.common.retry.OptimisticLockRetry;
import com.example.point.application.dto.PointResult;
import com.example.point.application.dto.UsePointCommand;
import com.example.point.domain.Point;
import com.example.point.infrastructure.PointRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PointService {

    private final PointRepository pointRepository;

    public PointService(PointRepository pointRepository) {
        this.pointRepository = pointRepository;
    }

    /**
     * 동시 사용으로 낙관적 락(@Version) 충돌이 발생하면 트랜잭션 바깥에서 재시도한다.
     * @see OptimisticLockRetry
     */
    @OptimisticLockRetry
    @Transactional
    public void use(UsePointCommand command) {
        Point point = findByUserId(command.userId());

        point.use(command.amount());
        pointRepository.save(point);
    }

    @Transactional(readOnly = true)
    public PointResult getPoint(Long userId) {
        return PointResult.from(findByUserId(userId));
    }

    private Point findByUserId(Long userId) {
        return pointRepository.findByUserId(userId)
            .orElseThrow(() -> new NotFoundException(Point.class));
    }
}

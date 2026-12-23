package com.example.monolithic.point.application;

import com.example.common.exception.NotFoundException;
import com.example.monolithic.point.domain.Point;
import com.example.monolithic.point.infrastructure.PointRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PointService {

    private final PointRepository pointRepository;

    public PointService(PointRepository pointRepository) {
        this.pointRepository = pointRepository;
    }

    @Transactional
    public void use(Long userId, Long amount) {
        // 사용자 포인트 조회 및 존재 여부 확인
        Point point = pointRepository.findByUserId(userId)
            .orElseThrow(() -> new NotFoundException(Point.class));

        // 포인트 사용 처리
        point.use(amount);
        pointRepository.save(point);
    }
}

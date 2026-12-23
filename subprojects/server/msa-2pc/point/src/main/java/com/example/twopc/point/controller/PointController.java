package com.example.twopc.point.controller;

import com.example.twopc.point.application.PointService;
import com.example.twopc.point.controller.dto.PointResponse;
import com.example.twopc.point.controller.dto.PrepareUsePointRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PointController {

    private final PointService pointService;

    /**
     * 2PC 1단계: 포인트 차감 + XA PREPARE. 확정은 코디네이터가 {@code POST /xa/commit} 으로 한다.
     */
    @PostMapping("/point/use/prepare")
    public void prepareUse(@Valid @RequestBody PrepareUsePointRequest request) {
        pointService.prepareUse(request.xid(), request.toCommand());
    }

    @GetMapping("/point/{userId}")
    public PointResponse getPoint(@PathVariable Long userId) {
        return PointResponse.from(pointService.getPoint(userId));
    }
}

package com.example.point.controller;

import com.example.point.application.PointService;
import com.example.point.controller.dto.PointResponse;
import com.example.point.controller.dto.UsePointRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PointController {

    private final PointService pointService;

    public PointController(PointService pointService) {
        this.pointService = pointService;
    }

    @PostMapping("/point/use")
    public void use(@Valid @RequestBody UsePointRequest request) {
        pointService.use(request.toCommand());
    }

    @GetMapping("/point/{userId}")
    public PointResponse getPoint(@PathVariable Long userId) {
        return PointResponse.from(pointService.getPoint(userId));
    }
}

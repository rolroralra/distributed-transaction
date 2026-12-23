package com.example.common.xa.participant;

import com.example.common.xa.XaBranchId;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 코디네이터가 2단계(commit / rollback)와 장애 복구(recover)에 사용하는 API.
 * 1단계(작업 + prepare)는 각 서비스의 업무 API 가 {@link XaBranchExecutor} 로 수행한다.
 */
@RestController
@RequestMapping("/xa")
public class XaParticipantController {

    private final XaBranchExecutor xaBranchExecutor;

    public XaParticipantController(XaBranchExecutor xaBranchExecutor) {
        this.xaBranchExecutor = xaBranchExecutor;
    }

    @PostMapping("/commit")
    public void commit(@RequestBody XaBranchId branchId) {
        xaBranchExecutor.commit(branchId);
    }

    @PostMapping("/rollback")
    public void rollback(@RequestBody XaBranchId branchId) {
        xaBranchExecutor.rollback(branchId);
    }

    @GetMapping("/recover")
    public List<XaBranchId> recover() {
        return xaBranchExecutor.recover();
    }
}

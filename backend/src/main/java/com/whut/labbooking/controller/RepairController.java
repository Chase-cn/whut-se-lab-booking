package com.whut.labbooking.controller;

import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.common.Result;
import com.whut.labbooking.entity.RepairTicket;
import com.whut.labbooking.security.UserContext;
import com.whut.labbooking.service.impl.RepairService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/repairs")
@RequiredArgsConstructor
public class RepairController {

    private final RepairService repairService;

    @Data
    public static class ReportRequest {
        private Long deviceId;
        private String description;
        private String severity;
    }

    @PostMapping
    public Result<RepairTicket> report(@RequestBody ReportRequest req) {
        return Result.ok(repairService.report(req.getDeviceId(), req.getDescription(),
                req.getSeverity(), UserContext.get()));
    }

    @GetMapping("/mine")
    public Result<PageResult<RepairTicket>> mine(@RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "10") int size) {
        return Result.ok(repairService.pageMine(UserContext.get().getId(), page, size));
    }
}

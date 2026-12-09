package com.whut.labbooking.controller;

import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.common.Result;
import com.whut.labbooking.entity.Appeal;
import com.whut.labbooking.security.UserContext;
import com.whut.labbooking.service.impl.AppealService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/appeals")
@RequiredArgsConstructor
public class AppealController {

    private final AppealService appealService;

    @Data
    public static class AppealRequest {
        private String reason;
    }

    @PostMapping("/reservations/{reservationId}")
    public Result<Appeal> submit(@PathVariable Long reservationId, @RequestBody AppealRequest req) {
        return Result.ok(appealService.submit(reservationId, req.getReason(), UserContext.get()));
    }

    @GetMapping("/mine")
    public Result<PageResult<Appeal>> mine(@RequestParam(defaultValue = "1") int page,
                                           @RequestParam(defaultValue = "10") int size) {
        return Result.ok(appealService.pageMine(UserContext.get().getId(), page, size));
    }

    @GetMapping("/{id}")
    public Result<Appeal> detail(@PathVariable Long id) {
        return Result.ok(appealService.detail(id, UserContext.get()));
    }
}

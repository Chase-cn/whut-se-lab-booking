package com.whut.labbooking.controller;

import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.common.Result;
import com.whut.labbooking.entity.Waitlist;
import com.whut.labbooking.security.UserContext;
import com.whut.labbooking.service.impl.WaitlistService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/waitlists")
@RequiredArgsConstructor
public class WaitlistController {

    private final WaitlistService waitlistService;

    @Data
    public static class JoinRequest {
        private Long deviceId;
        private LocalDate bookDate;
        private List<Integer> blocks;
        private String purpose;
        private Integer attendees = 1;
    }

    @PostMapping
    public Result<Waitlist> join(@RequestBody JoinRequest req) {
        return Result.ok(waitlistService.join(UserContext.get().getId(), req.getDeviceId(),
                req.getBookDate(), req.getBlocks(), req.getPurpose(),
                req.getAttendees() == null ? 1 : req.getAttendees()));
    }

    @GetMapping("/mine")
    public Result<PageResult<Waitlist>> mine(@RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "10") int size) {
        return Result.ok(waitlistService.pageMine(UserContext.get().getId(), page, size));
    }

    @DeleteMapping("/{id}")
    public Result<Void> leave(@PathVariable Long id) {
        waitlistService.leave(id, UserContext.get());
        return Result.ok();
    }
}

package com.whut.labbooking.controller;

import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.common.Result;
import com.whut.labbooking.entity.Notification;
import com.whut.labbooking.security.UserContext;
import com.whut.labbooking.service.impl.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public Result<PageResult<Notification>> page(@RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "10") int size) {
        return Result.ok(notificationService.page(UserContext.get().getId(), page, size));
    }

    @GetMapping("/unread-count")
    public Result<Map<String, Object>> unread() {
        return Result.ok(Map.of("count", notificationService.unreadCount(UserContext.get().getId())));
    }

    @PostMapping("/{id}/read")
    public Result<Void> read(@PathVariable Long id) {
        notificationService.markRead(UserContext.get().getId(), id);
        return Result.ok();
    }

    @PostMapping("/read-all")
    public Result<Void> readAll() {
        notificationService.markAllRead(UserContext.get().getId());
        return Result.ok();
    }
}

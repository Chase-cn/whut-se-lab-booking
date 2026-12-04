package com.whut.labbooking.controller;

import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.common.Result;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.security.UserContext;
import com.whut.labbooking.service.impl.DeviceService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/devices")
@RequiredArgsConstructor
public class DeviceController {

    private final DeviceService deviceService;

    @GetMapping
    public Result<PageResult<Device>> page(@RequestParam(defaultValue = "1") int page,
                                           @RequestParam(defaultValue = "12") int size,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String category) {
        return Result.ok(deviceService.page(keyword, category, page, size));
    }

    @GetMapping("/categories")
    public Result<List<String>> categories() {
        return Result.ok(deviceService.categories());
    }

    @GetMapping("/{id}")
    public Result<Device> detail(@PathVariable Long id) {
        return Result.ok(deviceService.detail(id));
    }

    @GetMapping("/{id}/slots")
    public Result<Map<String, Object>> slots(@PathVariable Long id,
                                             @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        Long userId = UserContext.getOrNull() == null ? null : UserContext.get().getId();
        return Result.ok(deviceService.slotMap(id, date, userId));
    }
}

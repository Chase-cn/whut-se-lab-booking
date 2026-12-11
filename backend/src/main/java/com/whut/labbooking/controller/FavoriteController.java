package com.whut.labbooking.controller;

import com.whut.labbooking.common.Result;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.security.UserContext;
import com.whut.labbooking.service.impl.FavoriteService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/favorites")
@RequiredArgsConstructor
public class FavoriteController {

    private final FavoriteService favoriteService;

    @GetMapping
    public Result<List<Device>> list() {
        return Result.ok(favoriteService.devicesOf(UserContext.get().getId()));
    }

    @GetMapping("/ids")
    public Result<List<Long>> ids() {
        return Result.ok(favoriteService.idsOf(UserContext.get().getId()));
    }

    @PostMapping("/{deviceId}")
    public Result<Void> add(@PathVariable Long deviceId) {
        favoriteService.add(UserContext.get().getId(), deviceId);
        return Result.ok(null);
    }

    @DeleteMapping("/{deviceId}")
    public Result<Void> remove(@PathVariable Long deviceId) {
        favoriteService.remove(UserContext.get().getId(), deviceId);
        return Result.ok(null);
    }
}

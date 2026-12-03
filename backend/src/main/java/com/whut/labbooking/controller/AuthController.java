package com.whut.labbooking.controller;

import com.whut.labbooking.common.BizException;
import com.whut.labbooking.common.Result;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.security.UserContext;
import com.whut.labbooking.service.impl.AuthService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Data
    public static class LoginRequest {
        private String username;
        private String password;
    }

    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody LoginRequest req) {
        return Result.ok(authService.login(req.getUsername(), req.getPassword()));
    }

    @GetMapping("/me")
    public Result<Map<String, Object>> me() {
        User user = UserContext.get();
        if (user == null) {
            throw BizException.unauthorized("未登录");
        }
        return Result.ok(authService.profile(user));
    }
}

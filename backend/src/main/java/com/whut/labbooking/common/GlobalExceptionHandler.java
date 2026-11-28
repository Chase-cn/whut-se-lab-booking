package com.whut.labbooking.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public org.springframework.http.ResponseEntity<Result<Void>> handleBiz(BizException e) {
        int code = e.getCode();
        org.springframework.http.HttpStatus status = switch (code) {
            case 400 -> org.springframework.http.HttpStatus.BAD_REQUEST;
            case 401 -> org.springframework.http.HttpStatus.UNAUTHORIZED;
            case 403 -> org.springframework.http.HttpStatus.FORBIDDEN;
            case 404 -> org.springframework.http.HttpStatus.NOT_FOUND;
            case 409 -> org.springframework.http.HttpStatus.CONFLICT;
            default -> org.springframework.http.HttpStatus.OK;
        };
        return org.springframework.http.ResponseEntity.status(status).body(Result.fail(code, e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleInvalid(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("；"));
        return Result.fail(400, msg.isBlank() ? "参数校验失败" : msg);
    }

    /** 唯一索引冲突：多用于“同一时段被并发抢占”，直接转 409 让前端提示重选。 */
    @ExceptionHandler(DuplicateKeyException.class)
    public Result<Void> handleDuplicate(DuplicateKeyException e) {
        log.warn("duplicate key: {}", e.getMessage());
        return Result.fail(409, "该时段刚刚被他人占用，请重新选择");
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Result<Void> handleNoResource(org.springframework.web.servlet.resource.NoResourceFoundException e) {
        return Result.fail(404, "接口不存在：" + e.getResourcePath());
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<Void> handleOther(Exception e) {
        log.error("unhandled error", e);
        return Result.fail(500, "服务器内部错误：" + e.getMessage());
    }
}

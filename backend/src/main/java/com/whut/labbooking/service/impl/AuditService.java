package com.whut.labbooking.service.impl;

import com.whut.labbooking.entity.AuditLog;
import com.whut.labbooking.mapper.AuditLogMapper;
import com.whut.labbooking.security.UserContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 审计：所有状态迁移与管理员操作均落一条日志，便于举证与追溯。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogMapper auditLogMapper;

    public void record(String action, String targetType, Object targetId, String detail) {
        try {
            AuditLog row = new AuditLog();
            var user = UserContext.getOrNull();
            row.setActorId(user == null ? null : user.getId());
            row.setActorName(user == null ? "system" : user.getRealName());
            row.setAction(action);
            row.setTargetType(targetType);
            row.setTargetId(targetId == null ? null : String.valueOf(targetId));
            row.setDetail(detail == null ? "" : detail);
            row.setCreatedAt(LocalDateTime.now());
            auditLogMapper.insert(row);
        } catch (Exception e) {
            // 审计失败不能影响主业务
            log.error("audit record failed: action={}, target={}#{}", action, targetType, targetId, e);
        }
    }
}

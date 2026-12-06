package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.whut.labbooking.entity.Policy;
import com.whut.labbooking.mapper.PolicyMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 策略中心：阈值/开关集中读这里，规则变更不需要改代码。
 * 采用「读时加载 + 60s 内复用」的近似缓存，保证配置改完基本立刻生效。
 */
@Service
@RequiredArgsConstructor
public class PolicyService {

    private final PolicyMapper policyMapper;
    private volatile Map<String, String> cache = Map.of();
    private volatile long loadedAt = 0;

    public String str(String key, String def) {
        String v = snapshot().get(key);
        return v == null || v.isBlank() ? def : v;
    }

    public int intValue(String key, int def) {
        try {
            return Integer.parseInt(str(key, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public boolean bool(String key, boolean def) {
        return Boolean.parseBoolean(str(key, String.valueOf(def)));
    }

    public Map<String, Object> all() {
        return new LinkedHashMap<>(snapshot());
    }

    public void update(String key, String value) {
        Policy p = policyMapper.selectOne(Wrappers.<Policy>lambdaQuery().eq(Policy::getPolicyKey, key));
        if (p == null) {
            p = new Policy();
            p.setPolicyKey(key);
            p.setPolicyValue(value);
            p.setDescription(key);
            p.setUpdatedAt(LocalDateTime.now());
            policyMapper.insert(p);
        } else {
            p.setPolicyValue(value);
            p.setUpdatedAt(LocalDateTime.now());
            policyMapper.updateById(p);
        }
        loadedAt = 0;
    }

    private Map<String, String> snapshot() {
        if (System.currentTimeMillis() - loadedAt > 60_000) {
            List<Policy> list = policyMapper.selectList(Wrappers.emptyWrapper());
            Map<String, String> map = new LinkedHashMap<>();
            list.forEach(p -> map.put(p.getPolicyKey(), p.getPolicyValue()));
            cache = map;
            loadedAt = System.currentTimeMillis();
        }
        return cache;
    }
}

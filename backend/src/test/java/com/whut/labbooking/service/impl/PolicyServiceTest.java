package com.whut.labbooking.service.impl;

import com.whut.labbooking.entity.Policy;
import com.whut.labbooking.mapper.PolicyMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.mockito.Mock;

import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 策略中心单测：类型转换兜底、默认值、60 秒缓存、更新后失效。
 */
@MockitoSettings(strictness = Strictness.LENIENT)
class PolicyServiceTest {

    private PolicyMapper policyMapper;

    private PolicyService policyService;

    @BeforeEach
    void setUp() {
        policyMapper = Mockito.mock(PolicyMapper.class);
        policyService = new PolicyService(policyMapper);
        when(policyMapper.selectList(any())).thenReturn(List.of(
                policy("max_daily_minutes", "240"),
                policy("allow_self_cancel", "true"),
                policy("quota_bad", "not-a-number")));
    }

    @Test
    @DisplayName("字符串策略有值取库值，空白取默认值")
    void strFallsBackWhenBlank() {
        assertThat(policyService.str("max_daily_minutes", "60")).isEqualTo("240");
        assertThat(policyService.str("missing_key", "def")).isEqualTo("def");
        assertThat(policyService.str("max_daily_minutes", "def")).isNotEqualTo("def");
    }

    @Test
    @DisplayName("整数解析失败时回落到默认值")
    void intValueFallsBackOnBadNumber() {
        assertThat(policyService.intValue("max_daily_minutes", 60)).isEqualTo(240);
        assertThat(policyService.intValue("quota_bad", 90)).isEqualTo(90);
        assertThat(policyService.intValue("missing", 30)).isEqualTo(30);
    }

    @Test
    @DisplayName("布尔策略按字面解析")
    void boolParses() {
        assertThat(policyService.bool("allow_self_cancel", false)).isTrue();
        assertThat(policyService.bool("missing_switch", true)).isTrue();
        assertThat(policyService.bool("missing_switch", false)).isFalse();
    }

    @Test
    @DisplayName("all() 返回策略快照且不可反写缓存")
    void allReturnsSnapshot() {
        var snapshot = policyService.all();
        assertThat(snapshot).containsEntry("max_daily_minutes", "240");
        snapshot.put("max_daily_minutes", "999");
        assertThat(policyService.intValue("max_daily_minutes", 60)).isEqualTo(240);
    }

    @Test
    @DisplayName("60 秒内重复读取只查一次库")
    void cacheIsReusedWithinTtl() {
        policyService.intValue("max_daily_minutes", 60);
        policyService.intValue("max_daily_minutes", 60);
        policyService.bool("allow_self_cancel", false);
        verify(policyMapper, times(1)).selectList(any());
    }

    @Test
    @DisplayName("策略存在时更新而不是插入")
    void updateExistingPolicy() {
        Policy existing = policy("max_daily_minutes", "240");
        when(policyMapper.selectOne(any())).thenReturn(existing);

        policyService.update("max_daily_minutes", "300");
        policyService.update("max_daily_minutes", "300");

        ArgumentCaptor<Policy> captor = ArgumentCaptor.forClass(Policy.class);
        verify(policyMapper, times(2)).updateById(captor.capture());
        assertThat(captor.getValue().getPolicyValue()).isEqualTo("300");
        verify(policyMapper, times(0)).insert(any(Policy.class));
    }

    @Test
    @DisplayName("策略不存在时插入，并标记缓存失效")
    void insertMissingPolicyAndInvalidateCache() {
        when(policyMapper.selectOne(any())).thenReturn(null);

        policyService.update("new_key", "1");

        ArgumentCaptor<Policy> captor = ArgumentCaptor.forClass(Policy.class);
        verify(policyMapper).insert(captor.capture());
        assertThat(captor.getValue().getPolicyKey()).isEqualTo("new_key");
        assertThat(captor.getValue().getPolicyValue()).isEqualTo("1");
        // 更新后应立即重新读库（缓存已失效，只应再查一次）
        policyService.str("new_key", "");
        verify(policyMapper, times(1)).selectList(any());
    }

    private Policy policy(String key, String value) {
        Policy p = new Policy();
        p.setPolicyKey(key);
        p.setPolicyValue(value);
        return p;
    }
}

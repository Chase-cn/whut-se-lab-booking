package com.whut.labbooking.service.impl;

import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.entity.Favorite;
import com.whut.labbooking.mapper.DeviceMapper;
import com.whut.labbooking.mapper.FavoriteMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DuplicateKeyException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 收藏单测：列表顺序、空收藏短路、重复收藏幂等、取消收藏。
 */
@MockitoSettings(strictness = Strictness.LENIENT)
class FavoriteServiceTest {

    private FavoriteMapper favoriteMapper;
    private DeviceMapper deviceMapper;
    private FavoriteService favoriteService;

    @BeforeEach
    void setUp() {
        favoriteMapper = org.mockito.Mockito.mock(FavoriteMapper.class);
        deviceMapper = org.mockito.Mockito.mock(DeviceMapper.class);
        favoriteService = new FavoriteService(favoriteMapper, deviceMapper);
    }

    @Test
    @DisplayName("收藏 id 列表按收藏时间倒序取出")
    void idsOfMapsDeviceIds() {
        when(favoriteMapper.selectList(any())).thenReturn(List.of(favorite(9L), favorite(3L)));

        assertThat(favoriteService.idsOf(1L)).containsExactly(9L, 3L);
    }

    @Test
    @DisplayName("没有收藏时不查设备表")
    void devicesOfEmptyShortcut() {
        when(favoriteMapper.selectList(any())).thenReturn(List.of());

        assertThat(favoriteService.devicesOf(1L)).isEmpty();
        verify(deviceMapper, never()).selectBatchIds(any());
    }

    @Test
    @DisplayName("有收藏时按 id 批量取设备")
    void devicesOfReturnsDevices() {
        when(favoriteMapper.selectList(any())).thenReturn(List.of(favorite(9L)));
        when(deviceMapper.selectBatchIds(any())).thenReturn(List.of(new Device()));

        assertThat(favoriteService.devicesOf(1L)).hasSize(1);
        verify(deviceMapper).selectBatchIds(any());
    }

    @Test
    @DisplayName("收藏不存在的设备返回 404")
    void addRejectsMissingDevice() {
        when(deviceMapper.selectById(anyLong())).thenReturn(null);

        assertThatThrownBy(() -> favoriteService.add(1L, 99L))
                .isInstanceOf(BizException.class)
                .hasMessage("设备不存在");
        verify(favoriteMapper, never()).insert(any(Favorite.class));
    }

    @Test
    @DisplayName("重复收藏由唯一键兜底，不抛异常")
    void addIsIdempotentOnDuplicateKey() {
        when(deviceMapper.selectById(anyLong())).thenReturn(new Device());
        doThrow(new DuplicateKeyException("uk_fav")).when(favoriteMapper).insert(any(Favorite.class));

        favoriteService.add(1L, 9L);

        ArgumentCaptor<Favorite> captor = ArgumentCaptor.forClass(Favorite.class);
        verify(favoriteMapper).insert(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(1L);
        assertThat(captor.getValue().getDeviceId()).isEqualTo(9L);
    }

    @Test
    @DisplayName("取消收藏按用户 + 设备删除")
    void removeDeletesByUserAndDevice() {
        favoriteService.remove(1L, 9L);
        verify(favoriteMapper).delete(any());
    }

    private Favorite favorite(Long deviceId) {
        Favorite f = new Favorite();
        f.setUserId(1L);
        f.setDeviceId(deviceId);
        return f;
    }
}

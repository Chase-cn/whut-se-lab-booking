package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.entity.Favorite;
import com.whut.labbooking.mapper.DeviceMapper;
import com.whut.labbooking.mapper.FavoriteMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 收藏服务：一个人对同一设备只保留一条记录，重复收藏按幂等处理。
 */
@Service
@RequiredArgsConstructor
public class FavoriteService {

    private final FavoriteMapper favoriteMapper;
    private final DeviceMapper deviceMapper;

    public List<Long> idsOf(Long userId) {
        return favoriteMapper.selectList(Wrappers.<Favorite>lambdaQuery()
                        .eq(Favorite::getUserId, userId)
                        .orderByDesc(Favorite::getId))
                .stream().map(Favorite::getDeviceId).toList();
    }

    public List<Device> devicesOf(Long userId) {
        List<Long> ids = idsOf(userId);
        if (ids.isEmpty()) {
            return List.of();
        }
        return deviceMapper.selectBatchIds(ids);
    }

    @Transactional
    public void add(Long userId, Long deviceId) {
        if (deviceMapper.selectById(deviceId) == null) {
            throw BizException.notFound("设备不存在");
        }
        Favorite f = new Favorite();
        f.setUserId(userId);
        f.setDeviceId(deviceId);
        f.setCreatedAt(LocalDateTime.now());
        try {
            favoriteMapper.insert(f);
        } catch (DuplicateKeyException ignore) {
            // 已收藏，幂等返回
        }
    }

    @Transactional
    public void remove(Long userId, Long deviceId) {
        favoriteMapper.delete(Wrappers.<Favorite>lambdaQuery()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getDeviceId, deviceId));
    }
}

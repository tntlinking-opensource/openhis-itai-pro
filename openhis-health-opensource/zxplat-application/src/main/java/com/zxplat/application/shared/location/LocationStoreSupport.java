/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.location;

import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.share.enums.LocationForm;
import com.zxplat.domain.share.enums.LocationStatus;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 库房货位能力探测与写前校验（DD-库存货位）。
 *
 * <p>无启用货位 → 货位须为空；有启用货位 → 货位可空（库存可挂库房/药房级）或填该库下启用态货位。</p>
 */
@Component
@RequiredArgsConstructor
public class LocationStoreSupport {

    /** 位置读侧：货位子列表与库房主数据。 */
    private final LocationQueryService locationQueryService;

    /**
     * 判断库房下是否存在启用态货位。
     *
     * @param locationId 药库/药房/科室药房主键
     * @return 存在启用货位则为 true
     */
    public boolean hasActiveStore(Long locationId) {
        return locationQueryService.hasActiveStoreUnder(locationId);
    }

    /**
     * 列出库房下启用货位，供下拉 OptionDto（value=主键字符串）。
     *
     * @param locationId 库房主键
     * @return 选项列表；无货位时为空表
     */
    public List<OptionDto> listActiveStoreOptions(Long locationId) {
        List<Location> stores = locationQueryService.listActiveStoresByParentLocationId(locationId);
        List<OptionDto> options = new ArrayList<>();
        if (stores == null || stores.isEmpty()) {
            return options;
        }
        for (Location store : stores) {
            if (store == null || store.getId() == null) {
                continue;
            }
            String label = store.getName();
            if (label == null || label.isBlank()) {
                label = String.valueOf(store.getId());
            }
            options.add(new OptionDto(store.getId(), String.valueOf(store.getId()), label));
        }
        return options;
    }

    /**
     * 写库存/单据前：按库房是否启用货位校验货位外键。
     *
     * <ul>
     *   <li>无启用货位：{@code locationStoreId} 必须为空</li>
     *   <li>有启用货位：{@code locationStoreId} 可空（挂库房级）或非空且为该库房下启用态货位</li>
     * </ul>
     *
     * @param locationId      库房主键
     * @param locationStoreId 货位主键，可空
     * @param sideLabel       端点文案（如「源库房」「目的库房」），用于异常提示
     */
    public void assertStoreForWrite(Long locationId, Long locationStoreId, String sideLabel) {
        String label = sideLabel;
        if (label == null || label.isBlank()) {
            label = "库房";
        }
        if (locationId == null) {
            throw new ValidationException(label + "不能为空");
        }
        boolean enabled = this.hasActiveStore(locationId);
        // 未启用货位：禁止传入货位，保持与无货位库房现状一致
        if (!enabled) {
            if (locationStoreId != null) {
                throw new ValidationException(label + "未维护货位，不能指定货位");
            }
            return;
        }
        // 已启用货位：允许不选（库存挂库房/药房级）；若选了则须归属本库启用态 STORE
        if (locationStoreId == null) {
            return;
        }
        Location store = locationQueryService.findOptionalById(locationStoreId).orElse(null);
        if (store == null) {
            throw new ValidationException(label + "货位不存在");
        }
        if (!LocationForm.STORE.getCode().equals(store.getFormEnum())) {
            throw new ValidationException(label + "货位形态无效");
        }
        if (!locationId.equals(store.getParentId())) {
            throw new ValidationException(label + "货位不属于当前库房");
        }
        if (!LocationStatus.ACTIVE.getCode().equals(store.getStatusEnum())) {
            throw new ValidationException(label + "货位未启用");
        }
    }
}

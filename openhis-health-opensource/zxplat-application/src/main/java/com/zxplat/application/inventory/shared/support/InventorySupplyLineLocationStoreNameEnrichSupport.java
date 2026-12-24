/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.shared.support;

import com.zxplat.domain.administration.location.service.LocationQueryService;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/**
 * 供应单据货位名称 enrich（详情行 + 库存选品分页行；对齐 {@code DocumentDetailEnricher} 货位名口径）。
 *
 * <p>详情只回 ID 时前端依赖下拉 options；options 异步未回或失败会导致已落库货位「看不见」。
 * 选品分页须带回 {@code locationStoreId}/{@code locationStoreName}，一行对应一库存货位事实。</p>
 */
@Component
public class InventorySupplyLineLocationStoreNameEnrichSupport {

    private final LocationQueryService locationQueryService;

    /**
     * @param locationQueryService 位置读侧（货位名）
     */
    public InventorySupplyLineLocationStoreNameEnrichSupport(LocationQueryService locationQueryService) {
        this.locationQueryService = locationQueryService;
    }

    /**
     * 库存选品分页行：统一写出 {@code locationStoreId}/{@code locationStoreName}。
     *
     * @param rows                     当前页选品 DTO
     * @param storeIdGetter            解析本行货位主键（源/目的/已填 locationStoreId 择优）
     * @param locationStoreIdSetter    写 {@code locationStoreId}
     * @param locationStoreNameSetter  写 {@code locationStoreName}；空 id 写空串
     * @param <T>                      行 DTO 类型
     */
    public <T> void enrichPickRows(
        List<T> rows,
        Function<T, Long> storeIdGetter,
        BiConsumer<T, Long> locationStoreIdSetter,
        BiConsumer<T, String> locationStoreNameSetter) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        if (storeIdGetter == null || locationStoreIdSetter == null || locationStoreNameSetter == null) {
            return;
        }
        Set<Long> ids = new HashSet<>();
        for (T row : rows) {
            if (row == null) {
                continue;
            }
            Long storeId = storeIdGetter.apply(row);
            if (storeId != null) {
                ids.add(storeId);
            }
        }
        Map<Long, String> nameById;
        if (ids.isEmpty()) {
            nameById = Map.of();
        } else {
            nameById = this.locationQueryService.mapNamesByIds(ids);
        }
        for (T row : rows) {
            if (row == null) {
                continue;
            }
            Long storeId = storeIdGetter.apply(row);
            locationStoreIdSetter.accept(row, storeId);
            // 未填货位：名称空着，禁止写死「库房级」
            if (storeId == null) {
                locationStoreNameSetter.accept(row, "");
                continue;
            }
            String name = nameById.get(storeId);
            if (name == null) {
                name = "";
            }
            locationStoreNameSetter.accept(row, name);
        }
    }

    /**
     * 构造选品行货位 id 解析器：源 &gt; 目的 &gt; 已填 {@code locationStoreId}。
     *
     * @param sourceIdGetter         源货位 getter；无源侧字段时传 {@code null}
     * @param purposeIdGetter        目的货位 getter；无目的侧字段时传 {@code null}
     * @param locationStoreIdGetter  行上 {@code locationStoreId} getter
     * @param <T>                    行类型
     * @return 供 {@link #enrichPickRows} 使用的 storeIdGetter
     */
    public static <T> Function<T, Long> pickRowStoreIdGetter(
        Function<T, Long> sourceIdGetter,
        Function<T, Long> purposeIdGetter,
        Function<T, Long> locationStoreIdGetter) {
        return row -> {
            if (sourceIdGetter != null) {
                Long sourceId = sourceIdGetter.apply(row);
                if (sourceId != null) {
                    return sourceId;
                }
            }
            if (purposeIdGetter != null) {
                Long purposeId = purposeIdGetter.apply(row);
                if (purposeId != null) {
                    return purposeId;
                }
            }
            if (locationStoreIdGetter == null) {
                return null;
            }
            return locationStoreIdGetter.apply(row);
        };
    }

    /**
     * 双侧货位名 enrich。
     *
     * @param lines              详情行
     * @param sourceIdGetter     行源货位 id
     * @param purposeIdGetter    行目的货位 id
     * @param sourceNameSetter   写源货位名
     * @param purposeNameSetter  写目的货位名
     * @param <T>                行类型
     */
    public <T> void enrichDualSideNames(
        List<T> lines,
        Function<T, Long> sourceIdGetter,
        Function<T, Long> purposeIdGetter,
        BiConsumer<T, String> sourceNameSetter,
        BiConsumer<T, String> purposeNameSetter) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        Set<Long> ids = new HashSet<>();
        for (T line : lines) {
            if (line == null) {
                continue;
            }
            Long sourceId = sourceIdGetter.apply(line);
            if (sourceId != null) {
                ids.add(sourceId);
            }
            Long purposeId = purposeIdGetter.apply(line);
            if (purposeId != null) {
                ids.add(purposeId);
            }
        }
        Map<Long, String> nameById;
        if (ids.isEmpty()) {
            nameById = Map.of();
        } else {
            nameById = this.locationQueryService.mapNamesByIds(ids);
        }
        for (T line : lines) {
            if (line == null) {
                continue;
            }
            Long sourceId = sourceIdGetter.apply(line);
            // 源侧：有货位写名；未填空着
            if (sourceId != null) {
                String sourceName = nameById.get(sourceId);
                if (sourceName == null) {
                    sourceName = "";
                }
                sourceNameSetter.accept(line, sourceName);
            } else {
                sourceNameSetter.accept(line, "");
            }
            Long purposeId = purposeIdGetter.apply(line);
            // 目的侧同口径：有货位写名；未填空着
            if (purposeId != null) {
                String purposeName = nameById.get(purposeId);
                if (purposeName == null) {
                    purposeName = "";
                }
                purposeNameSetter.accept(line, purposeName);
            } else {
                purposeNameSetter.accept(line, "");
            }
        }
    }

    /**
     * 仅目的侧货位名 enrich（进货/订货/请购等）。
     *
     * @param lines             详情行
     * @param purposeIdGetter   行目的货位 id
     * @param purposeNameSetter 写目的货位名
     * @param <T>               行类型
     */
    public <T> void enrichPurposeSideNames(
        List<T> lines,
        Function<T, Long> purposeIdGetter,
        BiConsumer<T, String> purposeNameSetter) {
        this.enrichDualSideNames(
            lines,
            line -> null,
            purposeIdGetter,
            (line, name) -> {
            },
            purposeNameSetter);
    }

    /**
     * 仅源侧货位名 enrich（退供应商/领用等）。
     *
     * @param lines            详情行
     * @param sourceIdGetter   行源货位 id
     * @param sourceNameSetter 写源货位名
     * @param <T>              行类型
     */
    public <T> void enrichSourceSideNames(
        List<T> lines,
        Function<T, Long> sourceIdGetter,
        BiConsumer<T, String> sourceNameSetter) {
        this.enrichDualSideNames(
            lines,
            sourceIdGetter,
            line -> null,
            sourceNameSetter,
            (line, name) -> {
            });
    }
}

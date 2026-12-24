/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.shared.support;

import com.zxplat.application.shared.location.LocationStoreSupport;
import com.zxplat.framework.core.application.exception.BusinessException;

import java.util.List;
import java.util.function.Function;

import org.springframework.stereotype.Component;

/**
 * 供应单据明细行货位写门禁（行级 source/purpose，对齐药库出库金标准）。
 */
@Component
public class InventorySupplyLineLocationStoreAssertSupport {

    private final LocationStoreSupport locationStoreSupport;

    /**
     * @param locationStoreSupport 货位写门禁
     */
    public InventorySupplyLineLocationStoreAssertSupport(LocationStoreSupport locationStoreSupport) {
        this.locationStoreSupport = locationStoreSupport;
    }

    /**
     * 源+目的双侧行货位写门禁。
     *
     * @param sourceLocationId  单头源库房
     * @param purposeLocationId 单头目的库房
     * @param sourceStoreId     行源货位
     * @param purposeStoreId    行目的货位
     */
    public void assertDualSideLineStoresForWrite(
        Long sourceLocationId,
        Long purposeLocationId,
        Long sourceStoreId,
        Long purposeStoreId) {
        this.locationStoreSupport.assertStoreForWrite(sourceLocationId, sourceStoreId, "源库房");
        this.locationStoreSupport.assertStoreForWrite(purposeLocationId, purposeStoreId, "目的库房");
    }

    /**
     * 仅目的侧行货位写门禁（进货/订货等）。
     *
     * @param purposeLocationId 目的库房
     * @param purposeStoreId    行目的货位
     */
    public void assertPurposeSideLineStoreForWrite(Long purposeLocationId, Long purposeStoreId) {
        this.locationStoreSupport.assertStoreForWrite(purposeLocationId, purposeStoreId, "目的库房");
    }

    /**
     * 仅源侧行货位写门禁（退货出等）。
     *
     * @param sourceLocationId 源库房
     * @param sourceStoreId    行源货位
     */
    public void assertSourceSideLineStoreForWrite(Long sourceLocationId, Long sourceStoreId) {
        this.locationStoreSupport.assertStoreForWrite(sourceLocationId, sourceStoreId, "源库房");
    }

    /**
     * 双侧单据：逐行源/目的货位写门禁。
     *
     * @param sourceLocationId  单头源库房
     * @param purposeLocationId 单头目的库房
     * @param lines             明细行
     * @param sourceStoreGetter 取行源货位
     * @param purposeStoreGetter 取行目的货位
     * @param <T>               行 DTO 类型
     */
    public <T> void assertDualSideLinesStoresForWrite(
        Long sourceLocationId,
        Long purposeLocationId,
        List<T> lines,
        Function<T, Long> sourceStoreGetter,
        Function<T, Long> purposeStoreGetter) {
        if (lines == null || sourceStoreGetter == null || purposeStoreGetter == null) {
            return;
        }
        for (T line : lines) {
            if (line == null) {
                continue;
            }
            this.assertDualSideLineStoresForWrite(
                sourceLocationId,
                purposeLocationId,
                sourceStoreGetter.apply(line),
                purposeStoreGetter.apply(line));
        }
    }

    /**
     * 目的侧单据：逐行目的货位写门禁。
     *
     * @param purposeLocationId  目的库房
     * @param lines              明细行
     * @param purposeStoreGetter 取行目的货位
     * @param <T>                行 DTO 类型
     */
    public <T> void assertPurposeSideLinesStoresForWrite(
        Long purposeLocationId,
        List<T> lines,
        Function<T, Long> purposeStoreGetter) {
        if (lines == null || purposeStoreGetter == null) {
            return;
        }
        for (T line : lines) {
            if (line == null) {
                continue;
            }
            this.assertPurposeSideLineStoreForWrite(purposeLocationId, purposeStoreGetter.apply(line));
        }
    }

    /**
     * 目的侧：仅当行已带目的货位主键时校验（不回落单头货位）。
     *
     * @param purposeLocationId  目的库房
     * @param lines              明细行
     * @param purposeStoreGetter 行目的货位
     * @param <T>                行 DTO 类型
     */
    public <T> void assertPurposeSideLinesStoresForWriteWhenPresent(
        Long purposeLocationId,
        List<T> lines,
        Function<T, Long> purposeStoreGetter) {
        if (lines == null || purposeStoreGetter == null) {
            return;
        }
        for (T line : lines) {
            if (line == null) {
                continue;
            }
            Long purposeStoreId = purposeStoreGetter.apply(line);
            // 行未填目的货位：跳过（允许挂库房级）
            if (purposeStoreId == null) {
                continue;
            }
            this.assertPurposeSideLineStoreForWrite(purposeLocationId, purposeStoreId);
        }
    }

    /**
     * 目的侧写门禁（盘点/损益/领用/退领等）：purpose 空则用 source 作为落库有效货位再校验。
     *
     * <p>Mapper 落库前会把空 purpose 镜像为 source；门禁须对**有效货位**校验，
     * 否则仅传 source 的行会绕过 {@link #assertPurposeSideLinesStoresForWriteWhenPresent}。</p>
     *
     * @param purposeLocationId  目的（或现所在）库房
     * @param lines              明细行
     * @param purposeStoreGetter 行目的货位
     * @param sourceStoreGetter  行源货位（purpose 空时回落）
     * @param <T>                行 DTO 类型
     */
    public <T> void assertPurposeSideLinesStoresForWriteWhenPresentOrMirroredFromSource(
        Long purposeLocationId,
        List<T> lines,
        Function<T, Long> purposeStoreGetter,
        Function<T, Long> sourceStoreGetter) {
        if (lines == null || purposeStoreGetter == null) {
            return;
        }
        for (T line : lines) {
            if (line == null) {
                continue;
            }
            Long purposeStoreId = purposeStoreGetter.apply(line);
            // purpose 空：与 Mapper 镜像口径一致，用 source 作为有效货位
            if (purposeStoreId == null && sourceStoreGetter != null) {
                purposeStoreId = sourceStoreGetter.apply(line);
            }
            // 两侧皆空：允许挂库房级，不校验
            if (purposeStoreId == null) {
                continue;
            }
            this.assertPurposeSideLineStoreForWrite(purposeLocationId, purposeStoreId);
        }
    }

    /**
     * 源侧：仅当行已带源货位主键时校验（不回落单头货位）。
     *
     * @param sourceLocationId  源库房
     * @param lines             明细行
     * @param sourceStoreGetter 行源货位
     * @param <T>               行 DTO 类型
     */
    public <T> void assertSourceSideLinesStoresForWriteWhenPresent(
        Long sourceLocationId,
        List<T> lines,
        Function<T, Long> sourceStoreGetter) {
        if (lines == null || sourceStoreGetter == null) {
            return;
        }
        for (T line : lines) {
            if (line == null) {
                continue;
            }
            Long sourceStoreId = sourceStoreGetter.apply(line);
            if (sourceStoreId == null) {
                continue;
            }
            this.assertSourceSideLineStoreForWrite(sourceLocationId, sourceStoreId);
        }
    }

    /**
     * 双侧：仅校验行上已填写的源/目的货位（不回落单头）。
     *
     * @param sourceLocationId   源库房
     * @param purposeLocationId  目的库房
     * @param lines              明细行
     * @param sourceStoreGetter  行源货位
     * @param purposeStoreGetter 行目的货位
     * @param <T>                行 DTO 类型
     */
    public <T> void assertDualSideLinesStoresForWriteWhenPresent(
        Long sourceLocationId,
        Long purposeLocationId,
        List<T> lines,
        Function<T, Long> sourceStoreGetter,
        Function<T, Long> purposeStoreGetter) {
        if (lines == null) {
            return;
        }
        this.assertSourceSideLinesStoresForWriteWhenPresent(sourceLocationId, lines, sourceStoreGetter);
        this.assertPurposeSideLinesStoresForWriteWhenPresent(purposeLocationId, lines, purposeStoreGetter);
    }

    /**
     * 同库调出/出库：逐行禁止源货位与目的货位完全相同（含皆空）。
     *
     * @param sourceLocationId  源库房
     * @param purposeLocationId 目的库房
     * @param lines             明细行
     * @param sourceStoreGetter 行源货位
     * @param purposeStoreGetter 行目的货位
     * @param errorCode         业务错误码
     * @param message           提示文案
     * @param <T>               行类型
     */
    public <T> void assertDualSideLinesNotSameStoreWhenSameLocation(
        Long sourceLocationId,
        Long purposeLocationId,
        List<T> lines,
        Function<T, Long> sourceStoreGetter,
        Function<T, Long> purposeStoreGetter,
        String errorCode,
        String message) {
        if (sourceLocationId == null || purposeLocationId == null) {
            return;
        }
        if (!sourceLocationId.equals(purposeLocationId)) {
            return;
        }
        if (lines == null || sourceStoreGetter == null || purposeStoreGetter == null) {
            return;
        }
        for (T line : lines) {
            if (line == null) {
                continue;
            }
            Long sourceLocationStoreId = sourceStoreGetter.apply(line);
            Long purposeLocationStoreId = purposeStoreGetter.apply(line);
            boolean sameStore;
            if (sourceLocationStoreId == null && purposeLocationStoreId == null) {
                sameStore = true;
            } else if (sourceLocationStoreId == null || purposeLocationStoreId == null) {
                sameStore = false;
            } else {
                sameStore = sourceLocationStoreId.equals(purposeLocationStoreId);
            }
            if (sameStore) {
                throw new BusinessException(errorCode, message);
            }
        }
    }
}
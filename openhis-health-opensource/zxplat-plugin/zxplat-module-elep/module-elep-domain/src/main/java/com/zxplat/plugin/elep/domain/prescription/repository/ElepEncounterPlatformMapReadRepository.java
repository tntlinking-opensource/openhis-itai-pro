/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.repository;

import com.zxplat.plugin.elep.domain.prescription.queries.model.ElepPlatformMapQueryModel;

import java.util.Optional;

/**
 * 只读挂号医保登记映射（CHS 表 {@code yb_encounter_platform_map}）。
 *
 * <p>电子处方禁止向该表 INSERT/UPDATE；读侧优先普通门诊 {@code med_type=11}，
 * 无则回落同就诊任意有效挂号行（接诊点慢特 2201 常为 140104 等）。</p>
 */
public interface ElepEncounterPlatformMapReadRepository {

    /**
     * 按就诊取医保挂号 map：优先 {@code med_type=11}，否则最近一条有效行。
     *
     * @param encounterId 就诊主键
     * @param tenantId    租户
     * @return 映射；自费/未医保挂号为空
     */
    Optional<ElepPlatformMapQueryModel> findGeneralOutpatientMap(Long encounterId, Long tenantId);
}

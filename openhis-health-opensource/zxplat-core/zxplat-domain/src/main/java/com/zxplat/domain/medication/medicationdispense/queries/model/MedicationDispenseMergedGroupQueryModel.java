/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.medication.medicationdispense.queries.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import lombok.Getter;
import lombok.Setter;

/**
 * 发药报表患者侧「按就诊+品规[+单位]」合并分组读模型。
 *
 * <p>由 Criteria {@code GROUP BY encounter_id, medication_id, unit_code} 产出；
 * 净数量由应用层对本页键集合回载明细后再汇总（禁止 SQL {@code SUM(CASE)}）。
 * 事实轴为库存发放（已发/已退），与账单结算态无关。</p>
 */
@Getter
@Setter
public class MedicationDispenseMergedGroupQueryModel {

    /** 就诊主键（合并键组成部分；非空）。 */
    private Long encounterId;

    /** 药品定义主键（合并键组成部分；非空）。 */
    private Long medicationId;

    /** 患者主键（组内取样；同就诊通常一致）。 */
    private Long patientId;

    /** 药房库位主键（组内取样；组内多库位时仅为代表值）。 */
    private Long locationId;

    /**
     * 单位码（合并键组成部分；可空——空与有值分键，避免异单位数量相加）。
     */
    private String unitCode;

    /** 净数量占位（应用层回刷；领域侧固定 0）。 */
    private BigDecimal netQuantity;

    /** 组内命中明细行数。 */
    private long lineCount;

    /** 组内最大发放业务时间（分页排序键）。 */
    private LocalDateTime maxDispenseTime;

    /**
     * 组内任一条发放主键（如 {@code MAX(id)}），仅作可选 enrich 锚点；合并行展示须清空。
     */
    private Long sampleDispenseId;
}

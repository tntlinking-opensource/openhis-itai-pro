/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.dispense.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 候选库房×批号可用库存明细行。
 */
@Data
@Accessors(chain = true)
@Schema(description = "候选库房×批号可用库存明细")
public class MedicationDispenseInventoryDetailDto {

    /** 候选发放库房 ID。 */
    @Schema(description = "候选发放库房主键", requiredMode = Schema.RequiredMode.REQUIRED)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long pharmacyOrganizationId;

    /** 库房名称。 */
    @Schema(description = "库房展示名称")
    private String pharmacyDisplayName;

    /**
     * 货位主键（可空=库房级存量）。
     *
     * <p>住院发药仅展示、不可手调（DD-库存货位 §6.2）；与门诊候选明细同构。</p>
     */
    @Schema(description = "货位主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long locationStoreId;

    /**
     * 货位展示名；{@link #locationStoreId} 为空时为「库房级」。
     *
     * <p>供发药单「药品剩余库存」按货位分行展示扣减来源。</p>
     */
    @Schema(description = "货位展示名（空 id 为库房级）")
    private String locationStoreName;

    /** 批号。 */
    @Schema(description = "批号")
    private String lotNumber;

    /** 可用数量。 */
    @Schema(description = "可用数量", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal availableQuantity;

    /** 计量单位码。 */
    @Schema(description = "计量单位码", requiredMode = Schema.RequiredMode.REQUIRED)
    private String unitCode;

    /** 单位展示。 */
    @Schema(description = "单位展示文案")
    private String unitText;
}

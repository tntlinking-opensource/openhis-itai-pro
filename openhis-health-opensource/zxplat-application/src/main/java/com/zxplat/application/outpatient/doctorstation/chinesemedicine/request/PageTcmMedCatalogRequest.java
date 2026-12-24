/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.chinesemedicine.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.outpatient.doctorstation.advice.dto.PrepickedProductKeyDto;
import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * IF-DOR-35：分页检索中药饮片目录请求。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@Schema(description = "分页检索中药饮片目录请求")
public class PageTcmMedCatalogRequest extends AbstractHealthPageRequest {

    /** 就诊标识。 */
    @NotNull(message = "就诊标识不能为空")
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long encounterId;

    /** 患者标识。 */
    @NotNull(message = "患者标识不能为空")
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "患者标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long patientId;

    /** 机构单元标识：库存预取与「只看库存>0」库位收窄；缺省回落就诊快照机构。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "机构单元标识")
    private Long organizationUnitId;

    /** 指定药房库位；与 positiveQuantityOnly 联用时收窄 EXISTS。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "药房库位标识")
    private Long pharmacyLocationId;

    /** 仅看库存>0；后端分页过滤，禁止前端只筛当前页。 */
    @Schema(description = "仅看库存大于0")
    private Boolean positiveQuantityOnly;

    /** 预置产品键。 */
    @Schema(description = "预置产品键")
    private List<PrepickedProductKeyDto> prepickedProductKeys;
}

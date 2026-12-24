/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.nurseworkload.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 护士工作量「工作科室/护士站」汇总卡片（AS-RPT-002 IF-RPT-NWL-07；**BR-RPT-NWL-024～026**）。
 *
 * <p>未选工作科室时由卡片墙同趟装配；点击钻取该站护士。金额=有数据护士卡片按<strong>主站</strong>互斥加总
 *（登录科室优先，否则取岗位 NS 中最小 id；一人多岗<strong>禁止</strong>整卡计入多站，保证站卡加总勾回页脚；
 * 岗池剔平台 admin；处置次数与售价皆零不入列）。</p>
 */
@Getter
@Setter
@Accessors(chain = true)
@Schema(description = "护士工作量护士站汇总卡片")
public class NurseWorkloadStationCardDto {

    /** 护士站机构主键（分类 NS；巡回护士按登录科室归入；不含 TECH）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "工作科室 id")
    private Long organizationId;

    /** 工作科室展示名。 */
    @Schema(description = "工作科室名称")
    private String organizationName;

    /** 本站有工作量数据的护士人数。 */
    @Schema(description = "有数据护士人数")
    private Integer nurseCount;

    /** 诊疗执行次数合计。 */
    @Schema(description = "诊疗执行次数")
    private Long executionTotalCount;

    /** 耗材数量合计。 */
    @Schema(description = "耗材数量合计")
    private BigDecimal consumableTotalQuantity;

    /** 售价合计（诊疗售价 + 耗材售价 + 药品售价）。 */
    @Schema(description = "售价合计")
    private BigDecimal saleAmountTotal;

    /**
     * 药品售价合计（已含于 {@link #saleAmountTotal}；独立展示块）。
     */
    @Schema(description = "药品售价合计（已含于总售价）")
    private BigDecimal medicationSaleTotal;

    /** 进价合计（仅耗材；全无进价时 null）。 */
    @Schema(description = "进价合计")
    private BigDecimal purchaseAmountTotal;
}

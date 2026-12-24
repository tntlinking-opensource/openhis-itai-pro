/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.pharmacy.prescriptionreview.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import com.zxplat.framework.core.application.dto.ExcelExportColumnDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 导出点评记录请求（IF-PRV-03）。
 *
 * <p>筛选与列表同源；{@code pageNo}/{@code pageSize} 指定导出当前页窗口（一页 N 条即导出 N 条）。
 * 关键字继承父类 {@code keyword}：处方号或点评业务号模糊（OR）。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@Schema(description = "导出点评记录请求", requiredProperties = {"pageNo", "pageSize", "exportColumns"})
public class ExportReviewsRequest extends AbstractHealthPageRequest {

    private static final long serialVersionUID = 1L;

    /** 点评状态：PENDING/REVIEWED；空=不限。 */
    @Schema(description = "点评状态 code")
    private String statusEnum;

    /** 点评日起（yyyy-MM-dd）；空=不限。 */
    @Schema(description = "点评日起（yyyy-MM-dd）")
    private String reviewedDateFrom;

    /** 点评日止（yyyy-MM-dd）；空=不限。 */
    @Schema(description = "点评日止（yyyy-MM-dd）")
    private String reviewedDateTo;

    /** 是否合理；空=不限。 */
    @Schema(description = "是否合理")
    private Boolean reasonableFlag;

    /** 点评人主键；空=不限。 */
    @Schema(description = "点评人主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long reviewerId;

    /** 开方日起（yyyy-MM-dd）；与止成对；空=不限。 */
    @Schema(description = "开方日起（yyyy-MM-dd）")
    private String openedDateFrom;

    /** 开方日止（yyyy-MM-dd）；与起成对；空=不限。 */
    @Schema(description = "开方日止（yyyy-MM-dd）")
    private String openedDateTo;

    /**
     * 重点药类型筛选（与列表 {@link PageReviewsRequest#getKeyDrugType()} 同口径）；空=不限。
     */
    @Schema(description = "重点药类型 KeyDrugType code：BASIC/NATIONAL_MONITOR/CENTRAL_PURCHASE/ANTIBIOTIC/ONE_RETREAT_TWO_ANTI；空=不限")
    private String keyDrugType;

    /**
     * 被点评处方类别筛选（与列表 {@link PageReviewsRequest#getRxTypeCode()} 同口径）；空=不限。
     */
    @Schema(description = "处方类别 rx_type_code（被点评处方类型）；空=不限")
    private String rxTypeCode;

    /**
     * 是否随机抽取（与列表 {@link PageReviewsRequest#getRandomSampleFlag()} 同口径）；空/false=不抽。
     */
    @Schema(description = "是否随机抽取；true=在命中集上抽固定张数")
    private Boolean randomSampleFlag;

    /**
     * 随机抽取种子（与列表 {@link PageReviewsRequest#getRandomSampleSeed()} 同口径）；
     * 导出当前页时须与列表同批样本一致。
     */
    @Schema(description = "随机抽取种子；与 randomSampleFlag 成对")
    private Long randomSampleSeed;

    /**
     * 导出列清单（field 须落在 ExportRowDto {@code @Excel} 白名单；title 用工作表表头）。
     */
    @Schema(description = "导出列清单", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<ExcelExportColumnDto> exportColumns;
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.costdetail.response;

import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationCostDetailLineDto;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationCostDetailTotalsDto;
import com.zxplat.application.inpatient.nursestation.costdetail.dto.NurseStationCostSummaryLineDto;
import com.zxplat.framework.core.application.dto.OptionDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * IF-IP-CDT-02：查询住院费用明细/汇总响应。
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院护士站费用明细查询响应")
public class QueryNurseStationInpatientCostDetailResponse {

    @Schema(description = "展示模式")
    /** 展示模式。 */
    private String presentationMode;

    @Schema(description = "明细行列表")
    /** 明细行列表。 */
    private List<NurseStationCostDetailLineDto> detailLines;

    /** 汇总行列表。 */
    @Schema(description = "汇总行列表")
    private List<NurseStationCostSummaryLineDto> summaryLines;

    /**
     * 合计块（与明细/汇总行同口径：含手术/麻醉统计过滤后的净额）。
     */
    @Schema(description = "合计块（与行同口径）")
    private NurseStationCostDetailTotalsDto totals;

    /**
     * 住院就诊合计块（未做手术/麻醉统计域过滤；与 totals 同日期/状态口径）。
     *
     * <p>仅当请求 {@code surgeryStatisticsOnly} 或 {@code anesthesiaStatisticsOnly} 为 true 时返回，
     * 供手术/麻醉工作站费用清单并列展示患者总费用，并与完整预结算对照；护士站普通查询为 null。</p>
     */
    @Schema(description = "住院就诊合计（仅手麻统计场景）")
    private NurseStationCostDetailTotalsDto encounterTotals;

    /**
     * 类型筛选项：来自本窗嘱托排除后、关键字/类型/病案结算项过滤前的展示产品实际分类；
     * 保证下拉有值，不依赖全量术语是否下发。
     */
    @Schema(description = "类型（产品实际分类）筛选项")
    private List<OptionDto> categoryOptions;

    /**
     * 病案结算项筛选项：同源窗产品目录 {@code mrSettlementTypeCode} 去重。
     */
    @Schema(description = "病案结算项筛选项")
    private List<OptionDto> mrSettlementTypeOptions;
}

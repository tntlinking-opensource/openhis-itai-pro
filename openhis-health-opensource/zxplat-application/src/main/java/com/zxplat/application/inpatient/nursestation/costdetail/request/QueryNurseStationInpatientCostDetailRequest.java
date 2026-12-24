/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.costdetail.request;

import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDate;
import java.util.List;

/**
 * IF-IP-CDT-02：查询住院费用明细/汇总请求。
 */
@Data
@Accessors(chain = true)
@Schema(description = "住院护士站费用明细查询请求", requiredProperties = {
    "encounterId", "patientId", "dateFrom", "dateTo", "presentationMode", "statusEnum"
})
public class QueryNurseStationInpatientCostDetailRequest {

    /** 当前选中就诊（BR-IP-CDT-014 单就诊）。 */
    @NotNull(message = "就诊标识不能为空")
    @JsonSerialize(using = ToStringSerializer.class)
    /** 就诊标识。 */
    @Schema(description = "就诊标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long encounterId;

    /** 左侧卡片患者 id，与就诊读模型交叉校验（BR-IP-CDT-001）。 */
    @NotNull(message = "患者标识不能为空")
    @JsonSerialize(using = ToStringSerializer.class)
    /** 患者标识。 */
    @Schema(description = "患者标识", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long patientId;

    /** 业务日期下界（闭区间，BR-IP-CDT-002/005）。 */
    @NotNull(message = "查询开始日期不能为空")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_DISPLAY_PATTERN)
    /** 业务日期下界。 */
    @Schema(description = "业务日期下界", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDate dateFrom;

    /** 业务日期上界（闭区间；须 dateFrom ≤ dateTo）。 */
    @NotNull(message = "查询结束日期不能为空")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_DISPLAY_PATTERN)
    /** 业务日期上界。 */
    @Schema(description = "业务日期上界", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDate dateTo;

    /** 展示模式：DETAIL 明细 / SUMMARY 汇总。 */
    @NotNull(message = "展示模式不能为空")
    /** 展示模式：DETAIL 或 SUMMARY。 */
    @Schema(description = "展示模式：DETAIL 或 SUMMARY", requiredMode = Schema.RequiredMode.REQUIRED)
    private String presentationMode;

    /** 费用状态筛选：PENDING_SETTLEMENT 待结算 / SETTLED 已结算（默认待结算）。 */
    @NotNull(message = "费用状态筛选不能为空")
    /** 费用状态筛选 code。 */
    @Schema(description = "费用状态筛选：PENDING_SETTLEMENT 或 SETTLED", requiredMode = Schema.RequiredMode.REQUIRED)
    private String statusEnum;

    /**
     * 项目关键字（可选）：对展示用产品名称、院内编码（productBusNo）做包含匹配（忽略大小写）；
     * 命中任一即可；空白表示不过滤（BR-IP-CDT-019）。
     */
    @Schema(description = "项目关键字：名称或院内编码模糊（可选）")
    private String keyword;

    /**
     * 产品实际分类 code 多选（可选）：对应费用明细单分组「类型」（西药/治疗/检验等）；
     * 空或 null 表示不按类型收窄（BR-IP-CDT-025）。
     */
    @Schema(description = "产品实际分类 code 多选（可选；空不过滤）")
    private List<String> categoryCodes;

    /**
     * 病案结算类型 code 多选（可选）：目录 {@code mr_settlement_type_code}；
     * 空或 null 表示不按病案结算项收窄（BR-IP-CDT-026）。
     */
    @Schema(description = "病案结算类型 code 多选（可选；空不过滤）")
    private List<String> mrSettlementTypeCodes;

    /**
     * 费用清单打印：成对剔除冲销留痕（原正向行 + refund_id 冲销行均不进入结果；
     * 冲销行可在查询日期窗外，仍剔除窗内已被冲销的原行）。页面 Tab 不传，保持留痕可见。
     */
    @Schema(description = "是否成对剔除冲销留痕（费用清单打印用；默认 false）")
    private Boolean excludeOffsetPairs;

    /**
     * 住院业务打印：为 true 时费用清单/明细单对**有诊疗子账单**的父行只出子账单、隐藏父账单
     * （检验/检查/治疗等同；父子不同时出，避免金额双计）。
     * 落账物理子账单原样出；SUMMARY：仅检查按槽位拆行，检验/治疗等同品归并「(×N)」（BR-IP-CDT-006）。
     * 页面 Tab 不传（默认 false）。国基住院打印入口传 true；其它院点勿传。
     */
    @Schema(description = "打印是否只出诊疗子账单、隐藏父账单（默认 false；国基住院打印 true）")
    private Boolean printExpandPackageChildren;

    /**
     * 麻醉统计：为 true 时仅保留麻醉申请已执行费用，以及手麻计费中
     * based_on 父亲项目属于麻醉申请的划价费用；明细/汇总/合计同一口径。
     * 页面未勾选或不传时不过滤。
     */
    @Schema(description = "麻醉统计：true=仅麻醉申请执行费用+挂麻醉申请父项的手麻计费；默认不过滤")
    private Boolean anesthesiaStatisticsOnly;

    /**
     * 手术统计：为 true 时仅保留手术申请相关费用，以及手麻计费中
     * based_on 父亲项目属于手术申请的划价费用；明细/汇总/合计同一口径。
     * 与麻醉统计互斥由前端保证；页面未勾选或不传时不过滤。
     */
    @Schema(description = "手术统计：true=仅手术相关费用+挂手术父项的手麻计费；默认不过滤")
    private Boolean surgeryStatisticsOnly;
}

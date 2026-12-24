/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.pharmacy.prescriptionreview.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * 分页查询点评记录请求（IF-PRV-02）。
 *
 * <p>分页与关键字继承父类：{@code keyword} 表示处方号或点评业务号模糊（OR）。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@Schema(description = "分页查询点评记录请求", requiredProperties = {"pageNo", "pageSize"})
public class PageReviewsRequest extends AbstractHealthPageRequest {

    private static final long serialVersionUID = 1L;

    /** 点评状态：PENDING/REVIEWED；空=不限（有效行全集）。 */
    @Schema(description = "点评状态 code")
    private String statusEnum;

    /** 点评日起（yyyy-MM-dd，闭区间日初）；空=不限。 */
    @Schema(description = "点评日起（yyyy-MM-dd）")
    private String reviewedDateFrom;

    /** 点评日止（yyyy-MM-dd，闭区间日末）；空=不限。 */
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
     * 重点药类型筛选（BASIC/NATIONAL_MONITOR/CENTRAL_PURCHASE/ANTIBIOTIC/ONE_RETREAT_TWO_ANTI）；空=不限。
     */
    @Schema(description = "重点药类型 KeyDrugType code：BASIC/NATIONAL_MONITOR/CENTRAL_PURCHASE/ANTIBIOTIC/ONE_RETREAT_TWO_ANTI；空=不限")
    private String keyDrugType;

    /**
     * 被点评处方类别筛选（术语 355 {@code rx_type_code}）；空=不限。
     *
     * <p>按方头 {@code rx_type_code} 预解析方号 IN，与重点药/开方日窗方号 IN 求交 AND。
     * 急诊/儿科码本院不用：传入则结果为空页。</p>
     */
    @Schema(description = "处方类别 rx_type_code（被点评处方类型）；空=不限")
    private String rxTypeCode;

    /**
     * 是否在当前筛选命中集上随机抽取固定张数（默认 100）；空/false=不抽。
     *
     * <p>为 true 时应用层先列匹配处方号再按 {@link #randomSampleSeed} 洗牌截取，
     * 写入方号 IN；翻页须传同一 seed 才能稳住同批样本。</p>
     */
    @Schema(description = "是否随机抽取；true=在命中集上抽固定张数")
    private Boolean randomSampleFlag;

    /**
     * 随机抽取种子；仅 {@link #randomSampleFlag}=true 时生效。
     *
     * <p>同筛选 + 同种子 → 同批样本（翻页/导出一致）；每次点搜索应换新种子以重新抽签。</p>
     */
    @Schema(description = "随机抽取种子；与 randomSampleFlag 成对；翻页保持不变")
    private Long randomSampleSeed;
}

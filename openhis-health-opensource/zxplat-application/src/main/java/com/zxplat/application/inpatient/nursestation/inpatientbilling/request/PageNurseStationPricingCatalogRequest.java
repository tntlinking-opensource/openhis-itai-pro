/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.inpatientbilling.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.PrepickedProductKeyDto;
import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * IF-IP-PRC-01：划价选品目录分页请求。
 *
 * <p>组套 IF-08 预览仅给结构；套用期以 {@link #prepickedProductKeys} 收窄本 IF，
 * 读侧返回 {@code unitPrice} 与耗材 {@code defaultDispenseLocationId}，写 IF-02/04 回传 {@code performLocation}。
 * 分页关键字走 {@link AbstractHealthPageRequest}。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@Schema(description = "护士站划价选品目录分页请求")
public class PageNurseStationPricingCatalogRequest extends AbstractHealthPageRequest {

    /**
     * 就诊主键（划价弹窗已选患者时传入）。
     * <p>护士站耗材库存按该就诊住院科室取药模板解析库位；
     * 麻醉/手术站（{@link #pricingChargeSourceEnum} 为手麻分码）改按登录科室取药模板，
     * 本字段仍用于患者上下文，但<strong>不再</strong>作取药模板键。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "就诊主键（护士划价按住院科室取药模板；手麻划价不据本字段取房）")
    private Long encounterId;

    /**
     * 患者主键（与 encounterId 配套；可选，仅用于前端上下文透传）。
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "患者主键（可选）")
    private Long patientId;

    @Schema(description = "产品物理表集合；空则默认诊疗+耗材")
    /** 产品物理表集合；空则默认诊疗+耗材。 */
    private List<String> productTableNames;

    /**
     * 机构/科室单元：护士站耗材选品优先取就诊 {@code organizationId}（入院科室），
     * 本字段作无就诊时的回落（须为住院科室）。
     * <p>手麻划价（{@code anesthesia-pricing}/{@code surgery-pricing}）服务端以<strong>登录科室</strong>
     * 为取药模板键，忽略就诊住院科室；前端宜同步传登录科室便于联调对照。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 机构单元（护士=住院科室回落；手麻站传登录麻醉室/手术室作对照）。 */
    @Schema(description = "机构单元（护士取药模板回落；手麻划价以登录科室为准）")
    private Long organizationUnitId;

    /**
     * Charge 分轨：空=护士站默认（就诊住院科室取药模板）；
     * {@code anesthesia-pricing}/{@code surgery-pricing} 时耗材取药模板键改用登录科室
     *（**BR-IP-PRC-017** 手麻例外；三轨互不影响）。
     */
    @Schema(description = "Charge 分轨：空=nurse-pricing；手麻传 anesthesia/surgery-pricing（取药模板改登录科室）")
    private String pricingChargeSourceEnum;

    /** 耗材库房筛选（仅耗材行生效，不做库存 Gate）。 */
    @JsonSerialize(using = ToStringSerializer.class)
    /** 耗材库房筛选。 */
    @Schema(description = "耗材库房筛选")
    private Long pharmacyLocationId;

    /** 关键字排序模式。 */
    @Schema(description = "关键字排序模式")
    private String sortMode;

    /**
     * 预选产品键（组套/历史套用 ids 收窄目录）。
     * 耗材带本字段时服务端按品 FIFO 一种一行返回（**BR-IP-PRC-038**），
     * 与手工检索的「一品多批号行」口径不同。
     */
    @Schema(description = "预选产品键列表（组套套用；耗材 FIFO 一种一行）")
    private List<PrepickedProductKeyDto> prepickedProductKeys;

    /** 诊疗目录类别编码过滤。 */
    @Schema(description = "诊疗目录类别编码过滤")
    private String categoryCode;

    /**
     * true：耗材目录仅返回账面数量 &gt; 0 的库存批号行（护士站「只看库存大于0」）。
     * false 或空：耗材目录含数量 0（历史口径：有库存记录即展示；自动计费/未带开关的调用保持此行为）。
     * 诊疗目录忽略本字段。不得与库存 Query 的 includeZeroQuantity 同时为 true（后者优先，会把 0 再纳入）。
     */
    @Schema(description = "true 时耗材目录仅账面量>0；诊疗忽略；空则含 0")
    private Boolean positiveQuantityOnly;
}

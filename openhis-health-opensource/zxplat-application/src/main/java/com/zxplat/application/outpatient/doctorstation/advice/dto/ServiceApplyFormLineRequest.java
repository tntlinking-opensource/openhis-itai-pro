/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.advice.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.util.List;

/**
 * IF-DOR-21 / IF-IP-DOR-23：申请单主表一行（对应一条 {@code ServiceRequest} 草稿）。
 */
@Data
@Accessors(chain = true)
@Schema(description = "申请单主表一行")
public class ServiceApplyFormLineRequest {

    /** 诊疗活动定义主键。 */
    @NotNull(message = "诊疗定义主键不能为空")
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "诊疗活动定义主键", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long activityDefinitionId;

    /** 数量。 */
    @NotNull(message = "数量不能为空")
    @Schema(description = "数量", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal quantity;

    /** 单位 code。 */
    @NotNull(message = "单位不能为空")
    @Schema(description = "单位 code", requiredMode = Schema.RequiredMode.REQUIRED)
    private String unitCode;

    /**
     * 本行执行次数（写入 {@code ServiceRequest.execution_count}）。
     * <p>优先于整单 {@code SaveDoctorStationServiceApplyFormRequest#executionCount}；空或非法时回落整单值，再回落 1。</p>
     */
    @Schema(description = "本行执行次数；优先于整单 executionCount")
    private Integer executionCount;

    /**
     * 住院申请单行治疗类型 code（{@code LONG_TERM}/{@code TEMPORARY}）。
     * <p>空则住院编排回落临时；门诊保存忽略本字段，仍固定临时。禁止 {@code DISCHARGE_MEDICATION}。</p>
     */
    @Schema(description = "住院申请单行治疗类型：LONG_TERM / TEMPORARY；空=临时")
    private String therapyTypeCode;

    /**
     * 住院申请单行频次 code（长期必填，落库 {@code wkf_service_request.rate_code}）。
     * <p>临时行忽略；门诊保存忽略本字段。</p>
     */
    @Schema(description = "住院申请单行频次 code（长期必填）")
    private String rateCode;

    /** 纯备注，落库 wkf_service_request.remark。 */
    @Schema(description = "纯备注，落库 wkf_service_request.remark")
    private String remark;

    /**
     * 医嘱优先级 code（DM-WKF-004；按项目加急为 {@code EM}；空表示非急）。
     */
    @Schema(description = "医嘱优先级 code（加急=EM）")
    private String priorityEnum;

    /**
     * 费用性质（合同）主键；落库 {@code wkf_service_request.contract_id}。
     * <p>空则应用层按就诊费用性质下拉首项（医保优先）回填，保证医嘱列表「费用性质」可展示。</p>
     */
    @JsonSerialize(using = ToStringSerializer.class)
    @Schema(description = "费用性质合同主键；空则按就诊默认费别回填")
    private Long contractId;

    /** 部位/样本明细。 */
    @Valid
    @Schema(description = "部位/样本明细")
    private List<ServiceApplyFormDetailItemRequest> detailItems;
}

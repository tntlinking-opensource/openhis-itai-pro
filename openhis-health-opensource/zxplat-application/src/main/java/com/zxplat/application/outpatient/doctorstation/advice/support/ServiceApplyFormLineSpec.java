/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.doctorstation.advice.support;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;

/**
 * 申请单保存入参：主表一行（对应将创建的一条 {@code ServiceRequest} 草稿）。
 */
@Getter
@Setter
public class ServiceApplyFormLineSpec {

    /** 诊疗活动定义主键 {@code wkf_activity_definition.id}。 */
    private Long activityDefinitionId;

    /** 开立数量；须大于 0。 */
    private BigDecimal quantity;

    /** 计价单位 code（术语 {@code UNIT_CODE} 或产品槽位回落）。 */
    private String unitCode;

    /**
     * 本行执行次数；可空。
     * <p>编排写入 {@code ServiceRequest.execution_count} 时优先本字段，空则回落整单执行次数。
     * 住院长期行不写执行次数（按频次执行）。</p>
     */
    private Integer executionCount;

    /**
     * 住院申请单行治疗类型 code（{@code LONG_TERM}/{@code TEMPORARY}）。
     * <p>空则住院编排回落临时；门诊保存忽略，仍固定临时。</p>
     */
    private String therapyTypeCode;

    /**
     * 住院申请单行频次 code（长期必填）。
     * <p>临时行忽略；门诊保存忽略。</p>
     */
    private String rateCode;

    /** 纯备注，落库 {@code wkf_service_request.remark}。 */
    private String remark;

    /** 医嘱优先级 code（加急 {@code EM}；空表示非急）。 */
    private String priorityEnum;

    /**
     * 费用性质（合同）主键；写入 {@code CreateServiceRequestDraftCommand.contractId}。
     * <p>可空：应用层宜在进编排前按就诊默认费别补齐。</p>
     */
    private Long contractId;

    /** 部位/样本明细；检查/检验类别下由编排层校验至少一条。 */
    private List<ServiceApplyFormDetailItemSpec> detailItems;
}

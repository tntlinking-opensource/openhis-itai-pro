/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.encounter.queries.model;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 就诊详情读模型：头信息含类别、状态、机构与时间轴。
 */
@Getter
@Setter
public class EncounterDetailQueryModel {
    /** 就诊主键。 */
    private Long id;

    /** 就诊业务号（住院号等）。 */
    private String busNo;
    /** 患者主键。 */
    private Long patientId;
    /** 就诊类别枚举编码。 */
    private String classEnum;
    /** 就诊状态枚举编码。 */
    private String statusEnum;
    /** 机构主键。 */
    private Long organizationId;

    /**
     * 号源类型主键（门诊挂号 {@code service_type_id}；住院等可空）。
     *
     * <p>供改科室/医生等写侧 Gate 校验医师可接诊范围，不替代 ClinicRegister 列表展示字段。</p>
     */
    private Long serviceTypeId;

    /** 就诊开始时间。 */
    private LocalDateTime startTime;
    /** 就诊结束时间。 */
    private LocalDateTime endTime;
    /** 接诊时间。 */
    private LocalDateTime receptionTime;

    /** 入院来源编码。 */
    private String admitSourceCode;

    /** 病情优先级编码。 */
    private String priorityEnum;

    /**
     * 入院办理意向（{@code ChargeIntent} code：{@code INSURANCE}/{@code SELF_PAY}）。
     *
     * <p>医生提示款台；可空表示未指定。</p>
     */
    private String chargeIntent;

    /** 源门诊就诊主键（住院线 {@code adm_encounter.amb_encounter_id}；无申请直登时为 null）。 */
    private Long ambEncounterId;
}

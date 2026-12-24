/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.nursingrecord.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 护理记录整单 JSON 载荷（落库 {@code dia_vital_sign_detail.item_json}）。
 *
 * <p>字段名与对外 {@link NursingRecordRowDto} 观测列对齐，供序列化/反序列化；
 * <strong>禁止</strong>作为 API Response 字段整段透出。</p>
 */
@Getter
@Setter
public class NursingRecordItemPayload {

    /** 体温。 */
    private String temperature;

    /** 脉搏。 */
    private String pulse;

    /** 呼吸。 */
    private String respiratory;

    /** 心率。 */
    private String heartRate;

    /** 血氧饱和度。 */
    private String oxygenSaturation;

    /** 意识。 */
    private String consciousness;

    /** 瞳孔左。 */
    private String pupilLeft;

    /** 瞳孔右。 */
    private String pupilRight;

    /** 吸氧方式。 */
    private String oxygenMode;

    /** 吸氧浓度。 */
    private String oxygenRate;

    /** 吸氧流量。 */
    private String oxygenFlow;

    /** 入量名称。 */
    private String intakeName;

    /** 入量量。 */
    private String intakeAmount;

    /** 入量途径。 */
    private String intakeRoute;

    /** 出量名称。 */
    private String outputName;

    /** 出量量。 */
    private String outputAmount;

    /** 出量颜色性状。 */
    private String outputColorCharacter;

    /** 皮肤情况。 */
    private String skinStatus;

    /** 管路护理。 */
    private String tubeCare;

    /** 血压展示串（如 {@code 120/80}）。 */
    private String bloodPressure;

    /** 病情观察/措施。 */
    private String conditionMeasure;
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.cqs.bridge.dto;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/**
 * 调用 CQS IF-HOOK-01 的请求体（与契约字段对齐）。
 */
@Getter
@Setter
public class CqsHookInvokeRequestBody {

    /** CQS 院点主键。 */
    private Long siteId;

    /** 幂等键。 */
    private String idempotencyKey;

    /** 外部就诊号。 */
    private String externalEncounterId;

    /** 就诊类别 Outpatient/Inpatient。 */
    private String encounterClass;

    /** 接诊/入院时间 ISO 本地串。 */
    private String admitAt;

    /** 拟离院时间（可空）。 */
    private String dischargeAt;

    /** 科室编码（可空）。 */
    private String deptCode;

    /** 工号（可空）。 */
    private String staffCode;

    /** 患者块。 */
    private CqsHookPatientBody patient;

    /** 诊断列表（可空）。 */
    private List<CqsHookDiagnosisBody> diagnoses = new ArrayList<>();

    /** 费用列表（可空）。 */
    private List<CqsHookChargeBody> charges = new ArrayList<>();
}

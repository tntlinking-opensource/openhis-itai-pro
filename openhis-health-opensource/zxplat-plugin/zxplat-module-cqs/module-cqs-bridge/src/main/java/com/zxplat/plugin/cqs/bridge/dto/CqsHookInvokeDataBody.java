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
 * CQS IF-HOOK-01 成功 data 体（解析用）。
 */
@Getter
@Setter
public class CqsHookInvokeDataBody {

    /** 幂等键。 */
    private String idempotencyKey;

    /** 放行建议。 */
    private String gateAdvice;

    /** 合规条数。 */
    private Integer complianceCount;

    /** 入组条数。 */
    private Integer underGroupCount;

    /** 阻断条数。 */
    private Integer blockCount;

    /** 入组免责。 */
    private String underGroupDisclaimer;

    /** 报告主键。 */
    private Long reportId;

    /** 是否降级。 */
    private Boolean degraded;

    /** 合规行。 */
    private List<CqsHookLineBody> complianceLines = new ArrayList<>();

    /** 入组行。 */
    private List<CqsHookLineBody> underGroupLines = new ArrayList<>();
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.encounter.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 保存门诊日志就诊扩展命令（DM-ADM-002 §6.1.27）。
 *
 * <p>叠写发病日期文本、治疗方法、健康指导；若携带初复诊码则覆盖写入（医生显式选择优先）。</p>
 */
@Getter
@Setter
public class SaveOutpatientLogCommand {

    /** 门诊就诊主键。 */
    private Long encounterId;

    /** 发病日期文本（日期串或手写）；null 表示不改该项。 */
    private String onsetText;

    /** 治疗方法；null 表示不改该项。 */
    private String treatmentMethod;

    /** 健康指导；null 表示不改该项。 */
    private String healthGuidance;

    /**
     * 初复诊码（{@code 1}/{@code 0}）；null 表示不改初复诊。
     */
    private String firstEnum;

    /** 操作人主键。 */
    private Long operatorId;
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.encounter.command;

import lombok.Getter;
import lombok.Setter;

/**
 * 门诊日志：空初复诊一次性写入命令（DM-ADM-002 §6.1.26）。
 *
 * <p>仅当库中 {@code first_enum} 为空时落库；已有值幂等跳过（BR-ENC-022）。</p>
 */
@Getter
@Setter
public class EnsureOutpatientFirstEnumCommand {

    /** 门诊就诊主键。 */
    private Long encounterId;

    /**
     * 初复诊码（术语 {@code fstdiag}：{@code 1}=初诊，{@code 0}=复诊）。
     */
    private String firstEnum;

    /** 操作人主键。 */
    private Long operatorId;
}

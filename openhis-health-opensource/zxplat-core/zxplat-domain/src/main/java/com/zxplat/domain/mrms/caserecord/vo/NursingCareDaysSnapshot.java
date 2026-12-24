/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.mrms.caserecord.vo;

import lombok.Getter;
import lombok.Setter;

/**
 * 护理天数汇总快照（自动取值中间结构）。
 *
 * <p>由护理级别医嘱（category=26）按级别累计日历天，对齐首页
 * {@code spga/lv1/scd/lv3_nurscare_days}。
 * {@link com.zxplat.domain.mrms.caserecord.support.CaseRecordAutoFillSupport#sumNursingCareDays}
 * 四档一律非 null 整数：有医嘱带汇总，无医嘱/无该级别为 {@code 0}（满足 BR-MRMS-HP-INP-001 护理四天）。</p>
 */
@Getter
@Setter
public class NursingCareDaysSnapshot {

    /** 特级护理天数；自动取值默认 {@code 0}，禁止以 null 表示「未统计」。 */
    private Integer spgaNurscareDays;

    /** 一级护理天数；自动取值默认 {@code 0}，禁止以 null 表示「未统计」。 */
    private Integer lv1NurscareDays;

    /** 二级护理天数；自动取值默认 {@code 0}，禁止以 null 表示「未统计」。 */
    private Integer scdNurscareDays;

    /** 三级护理天数；自动取值默认 {@code 0}，禁止以 null 表示「未统计」。 */
    private Integer lv3NurscareDays;
}

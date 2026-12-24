/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 手麻工作站患者队列在院范围筛选码（IF-IP-SUR-WS-01 / IF-IP-ANES-WS-01 {@code stayScope}）。
 *
 * <p>码值与预交金 {@link InpatientPrepayStayScope} 同形（便于前端分段控件复用），
 * <b>状态集合不同</b>：对齐护士站「在科」——默认不含待入科 {@code REGISTERED}；
 * 「离院」仅 {@code DISCHARGED}，且不要求预交金流水 EXISTS。</p>
 */
public interface SurgeryAnesthWorkstationStayScope {

    /**
     * 在科（默认）：{@code IN_PROGRESS}/{@code ON_HOLD}/{@code PENDING}/{@code COMPLETED}。
     *
     * <p>不含 {@code REGISTERED}（待入科，手麻不需要）；不含 {@code DISCHARGED}（已清床离院）。</p>
     */
    String IN_HOSPITAL = "IN_HOSPITAL";

    /**
     * 已离院查阅：仅 {@code DISCHARGED}（清床离院）。
     *
     * <p>不要求 EXISTS 预交金流水；可与手术门槛（有手术/已校）AND。</p>
     */
    String NOT_IN_HOSPITAL = "NOT_IN_HOSPITAL";

    /**
     * 全部：在科四态 ∪ {@code DISCHARGED}。
     */
    String ALL = "ALL";
}

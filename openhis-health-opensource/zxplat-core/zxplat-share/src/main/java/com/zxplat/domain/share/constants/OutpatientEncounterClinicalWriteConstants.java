/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.constants;

/**
 * 门诊就诊「收费开立」有效期（接诊自然日起算）共享常量。
 *
 * <p>产品口径（小限制）：未接诊可接诊；已接诊自 {@code reception_time} 自然日起满 2 个自然日
 * （{@code ChronoUnit.DAYS.between >= 2}）禁止<strong>产生正向收费项</strong>的开立/签发
 * （医嘱暂存 CREATE/UPDATE、签发、申请单、中药方暂存/签发、补代煎费等）。
 * <strong>不拦</strong>：病历/诊断/病证/日志、签退/删草稿/并组、取消代煎、完诊/暂离/取消接诊、
 * <strong>退费</strong>（退费账单不算本限制）。前端勿把过期挂在通用接诊守卫上。</p>
 */
public interface OutpatientEncounterClinicalWriteConstants {

    /**
     * 自接诊自然日起允许收费开立的自然日跨度（含接诊当日）；满此天数即过期。
     *
     * <p>例：周一接诊 → 周一、周二可开立收费项；周三起 {@code daysSince >= 2} 拒绝。</p>
     */
    int CLINICAL_WRITE_VALID_CALENDAR_DAYS = 2;

    /** 接诊有效期已过，拒绝收费开立/签发（AS-OP-DOR · BR-DOR-012）。 */
    String EX_CLINICAL_WRITE_EXPIRED = "DOR-BIZ-430";

    /**
     * 接诊有效期过期时的用户提示（与前端同文案）。
     */
    String MSG_CLINICAL_WRITE_EXPIRED =
        "该就诊已超过接诊有效期（2天），不可再开立或签发（产生收费）；如需继续请重新挂号";
}

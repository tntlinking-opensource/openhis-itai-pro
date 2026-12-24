/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.validator;

import com.zxplat.domain.administration.encounter.queries.model.OutpatientEncounterContextQueryModel;
import com.zxplat.domain.share.constants.OutpatientEncounterClinicalWriteConstants;
import com.zxplat.framework.core.application.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 门诊就诊「收费开立」有效期门控（B.6.1 {@code common.validator}）。
 *
 * <p>锚点 {@code reception_time}：未接诊放行（仍可接诊）；已接诊按自然日满
 * {@link OutpatientEncounterClinicalWriteConstants#CLINICAL_WRITE_VALID_CALENDAR_DAYS} 天拒绝
 * <strong>会产生收费项</strong>的开立/签发（医嘱、申请单、中药方及代煎费等）。
 * 病历/诊断/病证/日志、完诊/暂离/取消接诊/退费不经本 Gate。</p>
 */
@Component
public class OutpatientEncounterClinicalWriteGate {

    /**
     * 按门诊就诊快照断言允许收费开立/签发；快照为空时由调用方先保证已加载。
     *
     * @param snapshot 门诊就诊读模型；可空（空则跳过，由上游抛就诊不存在）
     * @throws BusinessException 已接诊且自然日跨度已满有效期
     */
    public void assertClinicalWriteAllowed(OutpatientEncounterContextQueryModel snapshot) {
        // Gate：上游未带快照时不在此抛「就诊不存在」，避免重复语义；由 EncounterContextReader 负责
        if (snapshot == null) {
            return;
        }
        this.assertClinicalWriteAllowedByReceptionTime(snapshot.getReceptionTime());
    }

    /**
     * 按接诊时刻断言允许收费开立/签发。
     *
     * @param receptionTime 接诊时刻；空表示尚未接诊，本门控放行
     * @throws BusinessException 已接诊且自接诊自然日起满有效日数
     */
    public void assertClinicalWriteAllowedByReceptionTime(LocalDateTime receptionTime) {
        // Gate：已接诊且自然日跨度满 2 天 → DOR-BIZ-430，禁止产生正向收费的开立/签发
        if (this.isClinicalWriteExpired(receptionTime)) {
            throw new BusinessException(
                OutpatientEncounterClinicalWriteConstants.EX_CLINICAL_WRITE_EXPIRED,
                OutpatientEncounterClinicalWriteConstants.MSG_CLINICAL_WRITE_EXPIRED);
        }
    }

    /**
     * 只读判定：已接诊且自然日跨度已满有效期（供列表/组装侧可选标记，不抛异常）。
     *
     * @param receptionTime 接诊时刻；空视为未过期
     * @return true 表示禁止收费开立/签发（退费/病历等不在此列）
     */
    public boolean isClinicalWriteExpired(LocalDateTime receptionTime) {
        // 未接诊：不按有效期过期（仍可走 IF-DOR-02 接诊）
        if (receptionTime == null) {
            return false;
        }
        LocalDate receptionDay = receptionTime.toLocalDate();
        LocalDate today = LocalDate.now();
        long daysSinceReception = ChronoUnit.DAYS.between(receptionDay, today);
        // 接诊日与次日可收费开立；自第 3 个自然日起过期（写死 2 天）
        return daysSinceReception >= OutpatientEncounterClinicalWriteConstants.CLINICAL_WRITE_VALID_CALENDAR_DAYS;
    }
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.pharmacy.returnmedicine.assembler;

import static com.zxplat.framework.core.application.util.StringUtils.trimToEmpty;

import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.InpatientPharmacyReturnQueueTab;
import com.zxplat.domain.share.enums.DispenseStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 住院退药患者队列行装配：住院就诊上下文 + 退药聚合态 → 按 Tab 过滤后的上下文列表（BR-IPR-001）。
 */
@Component
public class InpatientReturnMedicinePatientQueueAssembler {

    /**
     * 按队列页签过滤住院就诊上下文，供 Mapper 逐行映射为队列 DTO。
     *
     * @param contexts              住院就诊上下文（顺序与 encounterIds 一致）
     * @param refundCodeByEncounter 就诊 → 聚合退药状态 code
     * @param queueTab              PENDING / COMPLETED；空则不过滤
     * @return 过滤后的上下文列表
     */
    public List<InpatientEncounterContextQueryModel> buildRows(
        List<InpatientEncounterContextQueryModel> contexts,
        Map<Long, String> refundCodeByEncounter,
        String queueTab) {
        List<InpatientEncounterContextQueryModel> rows = new ArrayList<>();
        if (contexts == null || contexts.isEmpty()) {
            return rows;
        }
        String normalizedTab = trimToEmpty(queueTab);
        if (normalizedTab.isEmpty()) {
            normalizedTab = InpatientPharmacyReturnQueueTab.PENDING;
        }
        for (InpatientEncounterContextQueryModel ctx : contexts) {
            if (ctx == null || ctx.getEncounterId() == null) {
                continue;
            }
            String agg = refundCodeByEncounter.get(ctx.getEncounterId());
            if (agg == null) {
                agg = GeneralSharedConstants.EMPTY_STRING;
            }
            // 待退 Tab：仅保留就诊下仍存在 PENDING_REFUND 聚合态的患者
            if (InpatientPharmacyReturnQueueTab.PENDING.equalsIgnoreCase(normalizedTab)) {
                if (!DispenseStatus.PENDING_REFUND.getCode().equals(agg)) {
                    continue;
                }
            }
            // 已退 Tab：有已退或已驳回就留下，同就诊还有待退也不挡
            if (InpatientPharmacyReturnQueueTab.COMPLETED.equalsIgnoreCase(normalizedTab)) {
                boolean refunded = DispenseStatus.REFUNDED.getCode().equals(agg);
                boolean declinedRefund = DispenseStatus.DECLINED.getCode().equals(agg);
                if (!refunded && !declinedRefund) {
                    continue;
                }
            }
            rows.add(ctx);
        }
        return rows;
    }
}

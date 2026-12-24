/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.outpatient.service;

import com.zxplat.plugin.chs.domain.outpatient.entity.YbClinicPreSettle;
import com.zxplat.plugin.chs.domain.settlement.model.PlatformSetlinfoFields;
import com.zxplat.plugin.chs.domain.settlement.entity.YbSettlementRecord;
import com.zxplat.plugin.chs.domain.settlement.service.YbSettlementFundDetailDomainService;
import com.zxplat.plugin.chs.domain.settlement.service.YbSettlementRecordDomainService;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 2207 平台成功后的本地耐久化：独立事务落回执/基金/费用态/预结算态。
 *
 * <p>避免外层收银事务回滚后出现「平台已扣、本地无回执、自动冲正找不到单」的单边。</p>
 */
@Service
@RequiredArgsConstructor
public class YbOutpatient2207ConfirmPersistService {

    private final YbClinicPreSettleDomainService clinicPreSettleDomainService;
    private final YbClinicFeeUploadDomainService clinicFeeUploadDomainService;
    private final YbSettlementRecordDomainService settlementRecordDomainService;
    private final YbSettlementFundDetailDomainService fundDetailDomainService;

    /**
     * 在新事务中持久化 2207 成功副作用。
     *
     * @param preSettleId    预结算快照 ID（本事务内重载）
     * @param setlinfo       2207 setlinfo
     * @param setldetailJson setldetail JSON
     * @param paymentDraftId 支付草稿 ID
     * @param msgid2207      2207 msgid
     * @param chrgBchno      收费批次号
     * @param tenantId       租户 ID
     * @return 已提交的结算回执
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public YbSettlementRecord persistConfirmedInNewTx(
            Long preSettleId,
            PlatformSetlinfoFields setlinfo,
            String setldetailJson,
            Long paymentDraftId,
            String msgid2207,
            String chrgBchno,
            Long tenantId) {
        if (preSettleId == null) {
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "2207 落库缺少 preSettleId");
        }
        YbClinicPreSettle pre = clinicPreSettleDomainService.findById(preSettleId);
        if (pre == null || Boolean.TRUE.equals(pre.getIsDeleted())) {
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "2207 落库时预结算快照不存在");
        }
        if (tenantId != null && pre.getTenantId() != null && !tenantId.equals(pre.getTenantId())) {
            throw new BusinessException(ChsErrorCodes.PLATFORM_FAILED, "2207 落库租户不匹配");
        }
        YbSettlementRecord record = settlementRecordDomainService.saveOutpatientConfirmed(
            pre, setlinfo, setldetailJson, paymentDraftId, msgid2207);
        fundDetailDomainService.persistFromSetldetail(record.getId(), setldetailJson, record.getTenantId());
        if (chrgBchno != null && !chrgBchno.isBlank()) {
            clinicFeeUploadDomainService.markSettledByChrgBchno(chrgBchno.trim(), pre.getTenantId());
        }
        clinicPreSettleDomainService.markSettledAndSave(pre);
        return record;
    }
}

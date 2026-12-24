/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.insurancefeedetail.support;

import com.zxplat.application.report.insurancefeedetail.dto.InsuranceFeeDetailFooterDto;
import com.zxplat.domain.administration.account.entity.Account;
import com.zxplat.domain.administration.account.service.AccountQueryService;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.financial.paymentreconciliation.entity.PaymentReconciliation;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.ExtensionOut.InsuranceSettlementFeeDetailLineExtensionOut;
import com.zxplat.domain.share.enums.AccountTypeCode;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.utils.IdInQueryChunkSupport;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 医保费用明细：院内全程自费行并入「医疗费总额 / 现金支付」。
 *
 * <p>业务口径：挂 {@link AccountTypeCode#PERSONAL_CASH_ACCOUNT} 的收费项不进医保 2301，
 * 但报表总额须含就诊产生的全部费用；自费全额并入现金列，个人账户（医保个账）与基金列不变。</p>
 *
 * <p>性能：按支付单主键分批读支付 → 并集收费项主键分批读 → 账户类型一次 map；禁止按行 N+1。</p>
 */
@Component
@RequiredArgsConstructor
public class InsuranceFeeDetailSelfPayAmountSupport {

    /** 支付单读侧：取 {@code charge_item_ids} 快照。 */
    private final PaymentReconciliationQueryService paymentReconciliationQueryService;

    /** 收费项读侧：按主键批量装载。 */
    private final ChargeItemQueryService chargeItemQueryService;

    /** 账户读侧：判定是否个人现金户。 */
    private final AccountQueryService accountQueryService;

    /**
     * 将当前页 SPI 行的院内全程自费并入医疗费总额与现金支付（就地改金额）。
     *
     * @param lines SPI 明细行；可空
     */
    public void applySelfPayToLines(List<InsuranceSettlementFeeDetailLineExtensionOut> lines) {
        // Gate：无行无需读支付
        if (lines == null || lines.isEmpty()) {
            return;
        }
        LinkedHashSet<Long> paymentIds = new LinkedHashSet<>();
        for (InsuranceSettlementFeeDetailLineExtensionOut line : lines) {
            // 缺支付链无法归因自费行，跳过该行
            if (line != null && line.getPaymentId() != null) {
                paymentIds.add(line.getPaymentId());
            }
        }
        Map<Long, BigDecimal> selfPayByPaymentId = this.mapSelfPayAmountByPaymentIds(paymentIds);
        // Gate：本页支付均无个人现金户已结 ROOT → 保持平台回执原值
        if (selfPayByPaymentId.isEmpty()) {
            return;
        }
        for (InsuranceSettlementFeeDetailLineExtensionOut line : lines) {
            // 空行或无支付链：不改金额
            if (line == null || line.getPaymentId() == null) {
                continue;
            }
            BigDecimal selfPay = selfPayByPaymentId.get(line.getPaymentId());
            // 该支付无自费增量：保持平台回执
            if (selfPay == null || selfPay.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            line.setMedfeeSumamt(this.addSettle(line.getMedfeeSumamt(), selfPay));
            line.setPsnCashPay(this.addSettle(line.getPsnCashPay(), selfPay));
        }
    }

    /**
     * 将同筛选全窗院内全程自费合计并入页脚医疗费总额与现金支付。
     *
     * @param footer     页脚（已含平台回执 SUM）；可空则忽略
     * @param paymentIds 同筛选支付单主键；可空
     */
    public void applySelfPayToFooter(InsuranceFeeDetailFooterDto footer, Collection<Long> paymentIds) {
        // Gate：无页脚或无支付链 → 不改合计
        if (footer == null) {
            return;
        }
        BigDecimal selfPayTotal = this.sumSelfPayAmountByPaymentIds(paymentIds);
        // 全窗无自费增量：页脚保持平台 SUM
        if (selfPayTotal.compareTo(BigDecimal.ZERO) == 0) {
            return;
        }
        footer.setMedfeeSumamtTotal(this.addSettle(footer.getMedfeeSumamtTotal(), selfPayTotal));
        footer.setPsnCashPayTotal(this.addSettle(footer.getPsnCashPayTotal(), selfPayTotal));
    }

    /**
     * 按支付单批量汇总：快照内挂个人现金户、已结算、ROOT（{@code parent_id} 空）收费项 {@code total_price}。
     *
     * @param paymentIds 支付单主键；可空
     * @return 支付单 → 自费合计；无自费的支付不出现在 Map
     */
    public Map<Long, BigDecimal> mapSelfPayAmountByPaymentIds(Collection<Long> paymentIds) {
        List<Long> distinctPaymentIds = IdInQueryChunkSupport.distinctNonNullIds(paymentIds);
        // Gate：无支付主键
        if (distinctPaymentIds.isEmpty()) {
            return Map.of();
        }
        List<PaymentReconciliation> payments = IdInQueryChunkSupport.loadByIdInChunks(
            distinctPaymentIds,
            chunk -> this.paymentReconciliationQueryService.listPaymentEntitiesByIds(chunk));
        // 支付均未命中（已删等）
        if (payments.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<Long>> chargeIdsByPaymentId = new LinkedHashMap<>();
        LinkedHashSet<Long> allChargeIds = new LinkedHashSet<>();
        for (PaymentReconciliation payment : payments) {
            // 跳过空实体
            if (payment == null || payment.getId() == null) {
                continue;
            }
            List<Long> chargeIds = this.parseChargeItemIds(payment.getChargeItemIds());
            // 支付未绑定收费项：无自费可计
            if (chargeIds.isEmpty()) {
                continue;
            }
            chargeIdsByPaymentId.put(payment.getId(), chargeIds);
            allChargeIds.addAll(chargeIds);
        }
        // 全窗支付均无收费项快照
        if (allChargeIds.isEmpty()) {
            return Map.of();
        }
        ChargeItemQueryCommand loadCmd = new ChargeItemQueryCommand();
        loadCmd.setIds(allChargeIds);
        List<ChargeItem> chargeItems = this.chargeItemQueryService.loadChargeItemsByIds(loadCmd);
        // 快照收费项均已软删或不存在
        if (chargeItems == null || chargeItems.isEmpty()) {
            return Map.of();
        }
        Map<Long, ChargeItem> chargeById = new HashMap<>();
        LinkedHashSet<Long> accountIds = new LinkedHashSet<>();
        String settledCode = ChargeItemStatus.SETTLED.getCode();
        for (ChargeItem item : chargeItems) {
            // 仅 SETTLED ROOT 参与院内合计，避免父子双计与未结行
            if (item == null || item.getId() == null) {
                continue;
            }
            if (item.getParentId() != null) {
                continue;
            }
            if (!settledCode.equals(item.getStatusEnum())) {
                continue;
            }
            if (Boolean.TRUE.equals(item.getIsDeleted())) {
                continue;
            }
            chargeById.put(item.getId(), item);
            // 无账户无法判定费用性质桶
            if (item.getAccountId() != null) {
                accountIds.add(item.getAccountId());
            }
        }
        // 无合格收费项
        if (chargeById.isEmpty()) {
            return Map.of();
        }
        Map<Long, Account> accountById = this.accountQueryService.mapAccountsByIds(accountIds);
        String personalCashCode = AccountTypeCode.PERSONAL_CASH_ACCOUNT.getCode();
        Set<Long> personalCashAccountIds = new HashSet<>();
        for (Map.Entry<Long, Account> entry : accountById.entrySet()) {
            Account account = entry.getValue();
            // 仅个人现金户计入全程自费
            if (account != null && personalCashCode.equals(account.getTypeCode())) {
                personalCashAccountIds.add(entry.getKey());
            }
        }
        // 本批无个人现金户 → 自费增量为 0
        if (personalCashAccountIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        for (Map.Entry<Long, List<Long>> entry : chargeIdsByPaymentId.entrySet()) {
            BigDecimal sum = BigDecimal.ZERO;
            boolean hit = false;
            for (Long chargeId : entry.getValue()) {
                ChargeItem item = chargeById.get(chargeId);
                // 非本支付合格行
                if (item == null) {
                    continue;
                }
                // 非个人现金户：属医保户上传口径，已在回执内
                if (item.getAccountId() == null || !personalCashAccountIds.contains(item.getAccountId())) {
                    continue;
                }
                BigDecimal price = item.getTotalPrice();
                // 缺行额按 0，避免 NPE
                if (price == null) {
                    price = BigDecimal.ZERO;
                }
                sum = sum.add(price);
                hit = true;
            }
            // 该支付确有自费行才入 Map（含净额为 0 的冲抵场景仍标记命中时写入）
            if (hit) {
                result.put(entry.getKey(), MonetaryAmountSupport.scaleSettle(sum));
            }
        }
        return result;
    }

    /**
     * 多支付单自费合计（页脚用）；内部复用 {@link #mapSelfPayAmountByPaymentIds}。
     *
     * @param paymentIds 支付单主键；可空
     * @return 合计；无则 0
     */
    public BigDecimal sumSelfPayAmountByPaymentIds(Collection<Long> paymentIds) {
        Map<Long, BigDecimal> byPayment = this.mapSelfPayAmountByPaymentIds(paymentIds);
        BigDecimal total = BigDecimal.ZERO;
        for (BigDecimal amount : byPayment.values()) {
            // 跳过空增量
            if (amount != null) {
                total = total.add(amount);
            }
        }
        return MonetaryAmountSupport.scaleSettle(total);
    }

    /**
     * 结算刻度两数相加；左空按 0。
     *
     * @param left  原值
     * @param right 增量
     * @return 结算 2 位
     */
    private BigDecimal addSettle(BigDecimal left, BigDecimal right) {
        BigDecimal base = left;
        // 平台回执金额空按 0
        if (base == null) {
            base = BigDecimal.ZERO;
        }
        BigDecimal add = right;
        // 增量空按 0
        if (add == null) {
            add = BigDecimal.ZERO;
        }
        return MonetaryAmountSupport.scaleSettle(base.add(add));
    }

    /**
     * 解析支付单 {@code charge_item_ids} 逗号串。
     *
     * @param raw 原始串；可空
     * @return 主键列表；非法片段跳过
     */
    private List<Long> parseChargeItemIds(String raw) {
        List<Long> ids = new ArrayList<>();
        String text = StringUtils.trimToNull(raw);
        // 空串无绑定
        if (text == null) {
            return ids;
        }
        String[] parts = text.split(",");
        for (String part : parts) {
            String token = StringUtils.trimToNull(part);
            // 空片段跳过
            if (token == null) {
                continue;
            }
            try {
                ids.add(Long.valueOf(token));
            } catch (NumberFormatException ignored) {
                // 历史脏串跳过，避免整单失败
            }
        }
        return ids;
    }
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.financial.settle.support;

import com.zxplat.domain.administration.account.entity.Account;
import com.zxplat.domain.administration.account.service.AccountQueryService;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.share.enums.AccountTypeCode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 住院结算「医保 / 自费」收费项切割（只读，不写库）。
 *
 * <p>业务口径：医生开立所选费用性质决定挂账账户（目录医保等级=自费时固定自费合同、个人现金户）；
 * 挂在非医保账户（个人现金户）的收费项<strong>全程自费</strong>，不得进入医保 2301 费用上传、2303 预结算、2302 撤销，
 * 结算时其应收全额并入患者自付。仅挂医保账户（{@link AccountTypeCode#MEDICAL_INSURANCE}）的收费项参与医保。</p>
 *
 * <p>收费项 {@code account_id} 为空时回落就诊默认挂账户判定类型。</p>
 */
@Component
@RequiredArgsConstructor
public class InpatientInsuranceChargeSplitSupport {

    /** 账户读侧：批量读取收费项挂账账户类型。 */
    private final AccountQueryService accountQueryService;

    /**
     * 医保 / 自费切割结果。
     *
     * @param insuranceItems 挂医保账户、可上传医保的收费项（保持入参顺序）
     * @param selfPayItems   挂非医保账户、全程自费的收费项（保持入参顺序）
     */
    public record InsuranceChargeSplit(List<ChargeItem> insuranceItems, List<ChargeItem> selfPayItems) {

        /**
         * 医保侧收费项主键列表，供医保扩展入参使用。
         *
         * @return 非空主键列表（无医保项时为空列表）
         */
        public List<Long> insuranceItemIds() {
            List<Long> ids = new ArrayList<>();
            // 仅收集有主键的医保侧收费项
            for (ChargeItem item : this.insuranceItems) {
                // 缺主键的行无法传给医保扩展，忽略
                if (item != null && item.getId() != null) {
                    ids.add(item.getId());
                }
            }
            return ids;
        }

        /**
         * 自费侧收费项应收合计（行 {@code total_price} 原价，不含折扣试算）。
         *
         * @return 自费侧合计；无自费项时 0
         */
        public BigDecimal selfPayTotal() {
            BigDecimal total = BigDecimal.ZERO;
            // 逐行累加自费侧行额，空行额按 0 处理
            for (ChargeItem item : this.selfPayItems) {
                // 缺行额的行不计入自费合计，避免 NPE
                if (item != null && item.getTotalPrice() != null) {
                    total = total.add(item.getTotalPrice());
                }
            }
            return total;
        }
    }

    /**
     * 按收费项挂账账户类型切割医保侧与自费侧。
     *
     * @param encounterId 就诊主键；用于回落默认挂账户
     * @param chargeItems 本次结算/上传涉及的收费项；可空
     * @return 切割结果；入参空时两侧均为空列表
     */
    public InsuranceChargeSplit split(Long encounterId, List<ChargeItem> chargeItems) {
        List<ChargeItem> insuranceItems = new ArrayList<>();
        List<ChargeItem> selfPayItems = new ArrayList<>();
        // Gate：无收费项无需读账户
        if (chargeItems == null || chargeItems.isEmpty()) {
            return new InsuranceChargeSplit(insuranceItems, selfPayItems);
        }
        Long defaultChargeAccountId = null;
        Account defaultChargeAccount = accountQueryService.getDefaultChargeAccount(encounterId);
        // 就诊有默认挂账户时，供 account_id 为空的历史行回落
        if (defaultChargeAccount != null) {
            defaultChargeAccountId = defaultChargeAccount.getId();
        }
        Set<Long> accountIds = new LinkedHashSet<>();
        // Pre：收集本批涉及的账户主键，一次批量读取避免 N+1
        for (ChargeItem item : chargeItems) {
            // 历史行无账户时由默认挂账户回落，此处不收集
            if (item != null && item.getAccountId() != null) {
                accountIds.add(item.getAccountId());
            }
        }
        // 回落户也需要读类型
        if (defaultChargeAccountId != null) {
            accountIds.add(defaultChargeAccountId);
        }
        Map<Long, Account> accountById = accountQueryService.mapAccountsByIds(accountIds);
        // Cmd：按账户类型分流——医保户进医保侧，其余全程自费
        for (ChargeItem item : chargeItems) {
            // 空行忽略，避免 NPE
            if (item == null) {
                continue;
            }
            Long accountId = item.getAccountId();
            // 历史行未带账户：回落就诊默认挂账户
            if (accountId == null) {
                accountId = defaultChargeAccountId;
            }
            Account account = null;
            // 无任何可用账户主键时无法判定类型，按自费处理
            if (accountId != null) {
                account = accountById.get(accountId);
            }
            boolean insuranceAccount = account != null
                && AccountTypeCode.MEDICAL_INSURANCE.getCode().equals(account.getTypeCode());
            // 医保户收费项：参与医保上传与预结算
            if (insuranceAccount) {
                insuranceItems.add(item);
            }
            // 个人现金户或无法判定账户：按自费处理，不上传医保
            if (!insuranceAccount) {
                selfPayItems.add(item);
            }
        }
        return new InsuranceChargeSplit(insuranceItems, selfPayItems);
    }
}

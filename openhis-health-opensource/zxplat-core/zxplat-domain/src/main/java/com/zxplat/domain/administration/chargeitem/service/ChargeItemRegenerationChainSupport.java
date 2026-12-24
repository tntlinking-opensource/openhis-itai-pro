/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.chargeitem.service;

import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.repository.ChargeItemRepository;
import com.zxplat.domain.administration.chargeitem.support.ChargeItemOffsetChainSupport;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 收费明细半退/住院反结再生链解析（BR-REF-020 / BR-IP-RVS-011）。
 *
 * <p>多轮「结算 → 反结 → 再结算」会形成 {@code SETTLED → … → PENDING_SETTLEMENT → SETTLED} 多层链；
 * Gate 与读侧须沿 {@code refund_id} 向上追溯：链末端再生叶（含<strong>再结后仍带血缘的 SETTLED 正向叶</strong>）
 * 替代的全部祖先 SETTLED（及挂在这些祖先上的冲销负向历史行）均视为终态，费用清单不得再累加，避免翻倍。</p>
 */
@Component
@RequiredArgsConstructor
public class ChargeItemRegenerationChainSupport {

    private final ChargeItemRepository repository;

    /**
     * 自就诊全部费用行解析：凡被有效再生叶替代的 SETTLED 祖先主键集合。
     *
     * @param encounterId 就诊主键
     * @return 应忽略的 SETTLED 祖先主键；无链时空集合
     */
    public Set<Long> collectSupersededSettledAncestorIds(Long encounterId) {
        if (encounterId == null) {
            return Collections.emptySet();
        }
        List<ChargeItem> encounterRows = repository.findAllByEncounterId(encounterId);
        return this.collectSupersededSettledAncestorIdsFromRows(encounterRows);
    }

    /**
     * 自已装载就诊费用行解析：凡被有效再生叶替代的 SETTLED 祖先主键集合。
     *
     * <p>含：血缘链上的祖先；以及 {@code refund_id} 指向这些祖先的冲销负向历史行
     * （负向再生后冲销语义挂新正叶，旧负行不在血缘链上，须额外收口，否则已结算筛选仍露负行）。</p>
     *
     * @param encounterRows 单就诊费用行（可含跨状态）
     * @return 应忽略的 SETTLED 祖先主键；无链时空集合
     */
    public Set<Long> collectSupersededSettledAncestorIdsFromRows(List<ChargeItem> encounterRows) {
        if (encounterRows == null || encounterRows.isEmpty()) {
            return Collections.emptySet();
        }
        Map<Long, ChargeItem> byId = new HashMap<>();
        for (ChargeItem row : encounterRows) {
            if (row != null && row.getId() != null) {
                byId.put(row.getId(), row);
            }
        }
        LinkedHashSet<Long> supersededAncestorIds = new LinkedHashSet<>();
        for (ChargeItem row : encounterRows) {
            // 仅再生正向叶发起上溯；冲销负行不发起（避免把同代正叶误标替代）
            if (row == null || !this.isSupersedingRegenerationLeaf(row)) {
                continue;
            }
            Long ancestorId = row.getRefundId();
            while (ancestorId != null) {
                supersededAncestorIds.add(ancestorId);
                ChargeItem ancestor = byId.get(ancestorId);
                if (ancestor == null) {
                    break;
                }
                ancestorId = ancestor.getRefundId();
            }
        }
        // Pre：祖先被替代后，挂在祖先上的冲销负向历史行一并视为终态
        this.addOffsetLinesPointingToSuperseded(encounterRows, supersededAncestorIds);
        return supersededAncestorIds;
    }

    /**
     * 解析 SETTLED 祖先 → 链末端有效再生叶主键（多跳；含再结后的 SETTLED 正向血缘叶）。
     *
     * @param encounterId 就诊主键
     * @return 祖先主键 → 有效再生叶主键
     */
    public Map<Long, Long> mapSettledAncestorToActiveRegenerationLeafId(Long encounterId) {
        if (encounterId == null) {
            return Collections.emptyMap();
        }
        List<ChargeItem> encounterRows = repository.findAllByEncounterId(encounterId);
        Map<Long, ChargeItem> byId = new HashMap<>();
        for (ChargeItem row : encounterRows) {
            if (row != null && row.getId() != null) {
                byId.put(row.getId(), row);
            }
        }
        Map<Long, Long> ancestorToLeaf = new LinkedHashMap<>();
        for (ChargeItem row : encounterRows) {
            if (row == null || row.getId() == null || !this.isSupersedingRegenerationLeaf(row)) {
                continue;
            }
            Long leafId = row.getId();
            Long ancestorId = row.getRefundId();
            while (ancestorId != null) {
                ancestorToLeaf.put(ancestorId, leafId);
                ChargeItem ancestor = byId.get(ancestorId);
                if (ancestor == null) {
                    break;
                }
                ancestorId = ancestor.getRefundId();
            }
        }
        return ancestorToLeaf;
    }

    /**
     * 收费状态是否为待收费/待结算再生叶态（门诊半退 {@code PLANNED}、住院反结 {@code PENDING_SETTLEMENT}）。
     *
     * <p>再结后的 {@code SETTLED} 血缘叶见 {@link #isSupersedingRegenerationLeaf(ChargeItem)}。</p>
     *
     * @param statusEnum 收费状态 code
     * @return 待收费/待结算再生叶态时 true
     */
    public boolean isActiveSupersedingRegenerationStatus(String statusEnum) {
        if (ChargeItemStatus.PLANNED.getCode().equals(statusEnum)) {
            return true;
        }
        if (ChargeItemStatus.PENDING_SETTLEMENT.getCode().equals(statusEnum)) {
            return true;
        }
        return false;
    }

    /**
     * 是否为可替代祖先的再生叶行。
     *
     * <ul>
     *   <li>{@code PLANNED}/{@code PENDING_SETTLEMENT} 且 {@code refund_id} 非空（半退/反结未再结）；</li>
     *   <li>{@code SETTLED} 正向且 {@code refund_id} 非空（反结再生后再结算的血缘叶）。</li>
     * </ul>
     * 冲销负向行即使带 {@code refund_id} 也不作再生叶（冲销语义，非血缘替代）。
     *
     * @param row 收费明细
     * @return 可再生替代祖先时 true
     */
    public boolean isSupersedingRegenerationLeaf(ChargeItem row) {
        // Gate：无行、无血缘链则不是再生叶
        if (row == null || row.getRefundId() == null) {
            return false;
        }
        // Gate：冲销负向是冲销语义，不发起祖先替代
        if (ChargeItemOffsetChainSupport.isOffsetChargeLine(row)) {
            return false;
        }
        String statusEnum = row.getStatusEnum();
        // 未再结：待收费/待结算再生叶
        if (this.isActiveSupersedingRegenerationStatus(statusEnum)) {
            return true;
        }
        // 再结后：SETTLED 正向血缘叶仍须替代更早 SETTLED 祖先（费用清单防翻倍）
        if (ChargeItemStatus.SETTLED.getCode().equals(statusEnum)) {
            return true;
        }
        return false;
    }

    /**
     * 将 {@code refund_id} 指向已被替代祖先的冲销负向行一并纳入替代集合。
     *
     * @param encounterRows          本就诊费用行
     * @param supersededAncestorIds  已收集的替代主键（就地扩展）
     */
    private void addOffsetLinesPointingToSuperseded(
            List<ChargeItem> encounterRows,
            Set<Long> supersededAncestorIds) {
        // Gate：无祖先被替代则无需扫负行
        if (encounterRows == null || supersededAncestorIds == null || supersededAncestorIds.isEmpty()) {
            return;
        }
        // Pre：多轮扩展——负行挂负行历史时逐轮收口
        boolean grew = true;
        while (grew) {
            grew = false;
            List<Long> newlySuperseded = new ArrayList<>();
            for (ChargeItem row : encounterRows) {
                if (row == null || row.getId() == null || row.getRefundId() == null) {
                    continue;
                }
                // 已在集合中则跳过
                if (supersededAncestorIds.contains(row.getId())) {
                    continue;
                }
                // 仅收口冲销负向历史行
                if (!ChargeItemOffsetChainSupport.isOffsetChargeLine(row)) {
                    continue;
                }
                // 其冲销目标已被替代 → 本负行亦为终态历史
                if (supersededAncestorIds.contains(row.getRefundId())) {
                    newlySuperseded.add(row.getId());
                }
            }
            for (Long id : newlySuperseded) {
                if (supersededAncestorIds.add(id)) {
                    grew = true;
                }
            }
        }
    }
}

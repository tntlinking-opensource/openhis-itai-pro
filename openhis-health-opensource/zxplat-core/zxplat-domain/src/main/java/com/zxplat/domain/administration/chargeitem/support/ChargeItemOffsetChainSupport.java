/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.chargeitem.support;

import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 收费明细冲销链解析（反结链感知）。
 *
 * <p>住院多轮「结算→反结→再结」后，负向行的 {@code refund_id} 可能短暂或历史地挂在中间负向留痕上。
 * 出院校对轧差、医保 {@code init_feedetl_sn} 等读侧须跳过中间负行，落到被冲<strong>正向</strong>源，
 * 并优先映到有效正向再生叶（BR-IP-RVS-011 / BR-IP-AUD-017）。</p>
 */
public final class ChargeItemOffsetChainSupport {

    private ChargeItemOffsetChainSupport() {
    }

    /**
     * 是否冲销/负向留痕行（数量或金额为负）。
     *
     * <p>反结再生正向行亦带 {@code refund_id} 但金额为正，不算冲销留痕。</p>
     *
     * @param chargeItem 收费明细
     * @return 负向冲销行时 true
     */
    public static boolean isOffsetChargeLine(ChargeItem chargeItem) {
        // Gate：空行非冲销
        if (chargeItem == null) {
            return false;
        }
        BigDecimal quantityValue = chargeItem.getQuantityValue();
        // 数量为负 → 冲销留痕
        if (quantityValue != null && quantityValue.signum() < 0) {
            return true;
        }
        BigDecimal totalPrice = chargeItem.getTotalPrice();
        // 金额为负 → 冲销留痕（与数量判定正交，防缺数量行）
        if (totalPrice != null && totalPrice.signum() < 0) {
            return true;
        }
        return false;
    }

    /**
     * 将负向冲销行解析为轧差/退单应挂靠的正向行主键。
     *
     * <p>路径：{@code refund_id} →（跳过中间负向冲销留痕）→ 被冲销正向源 →
     * 若有正向再生叶则挂叶，否则挂源本身。</p>
     *
     * @param offsetLine                     负向冲销行
     * @param byId                           主键索引（须尽量含反结祖先）
     * @param positiveSourceToPositiveLeafId 正向源 → 正向再生叶；可 null
     * @return 轧差目标主键；无法解析时 null
     */
    public static Long resolveOffsetNettingTargetId(
            ChargeItem offsetLine,
            Map<Long, ChargeItem> byId,
            Map<Long, Long> positiveSourceToPositiveLeafId) {
        // Gate：空负向行无法解析
        if (offsetLine == null) {
            return null;
        }
        Long currentId = offsetLine.getRefundId();
        // Gate：无链回源则无法轧差
        if (currentId == null) {
            return null;
        }
        Set<Long> visited = new HashSet<>();
        while (currentId != null) {
            // 环路则放弃，避免死循环误挂
            if (!visited.add(currentId)) {
                return null;
            }
            ChargeItem current = null;
            if (byId != null) {
                current = byId.get(currentId);
            }
            // 链断：仍尝试把该 id 映到正向再生叶，否则原样挂靠
            if (current == null) {
                if (positiveSourceToPositiveLeafId != null) {
                    Long leafWhenBroken = positiveSourceToPositiveLeafId.get(currentId);
                    if (leafWhenBroken != null) {
                        return leafWhenBroken;
                    }
                }
                return currentId;
            }
            // 中间仍是负向冲销留痕：继续向上找被冲销的正向源
            if (isOffsetChargeLine(current)) {
                currentId = current.getRefundId();
                continue;
            }
            // 已到正向源：优先挂有效正向再生叶（反结后扫描集只剩叶）
            if (positiveSourceToPositiveLeafId != null) {
                Long positiveLeafId = positiveSourceToPositiveLeafId.get(current.getId());
                if (positiveLeafId != null) {
                    return positiveLeafId;
                }
            }
            return current.getId();
        }
        return null;
    }

    /**
     * 沿 {@code refund_id} 跳过中间负向留痕，解析被冲销的正向源实体（不含再生叶映射）。
     *
     * <p>供医保 {@code init_feedetl_sn}：先落到正向源再取 {@code bus_no}；叶映射由调用方按需叠加。</p>
     *
     * @param offsetLine 负向冲销行
     * @param byId       主键索引（须含链上祖先）
     * @return 正向源实体；无法解析时 null
     */
    public static ChargeItem resolvePositiveOffsetSource(
            ChargeItem offsetLine,
            Map<Long, ChargeItem> byId) {
        Long targetId = resolveOffsetNettingTargetId(offsetLine, byId, null);
        // Gate：无目标主键
        if (targetId == null || byId == null) {
            return null;
        }
        return byId.get(targetId);
    }

    /**
     * 收集负向冲销行整条 {@code refund_id} 链上的主键（含直接源与中间负行），供一次装载。
     *
     * @param offsetLine 负向冲销行
     * @param byId       已装载索引；可边 walk 边缺（缺则只收已知 id）
     * @param collector  输出集合（调用方提供，保序可用 LinkedHashSet）
     */
    public static void collectOffsetChainIds(
            ChargeItem offsetLine,
            Map<Long, ChargeItem> byId,
            Set<Long> collector) {
        // Gate：无行或无收集器则无法收集
        if (offsetLine == null || collector == null) {
            return;
        }
        Long currentId = offsetLine.getRefundId();
        Set<Long> visited = new HashSet<>();
        while (currentId != null) {
            // 环路停止
            if (!visited.add(currentId)) {
                return;
            }
            collector.add(currentId);
            // 索引中无实体则无法继续上溯
            if (byId == null) {
                return;
            }
            ChargeItem current = byId.get(currentId);
            if (current == null) {
                return;
            }
            // 已到正向源：链收集结束
            if (!isOffsetChargeLine(current)) {
                return;
            }
            currentId = current.getRefundId();
        }
    }

    /**
     * 金额是否为负（医保退单行判定，与数量判定互补）。
     *
     * @param chargeItem 收费明细
     * @return 金额为负时 true
     */
    public static boolean isNegativeAmountLine(ChargeItem chargeItem) {
        // Gate：空行非负金额
        if (chargeItem == null) {
            return false;
        }
        return MonetaryAmountSupport.nullToZero(chargeItem.getTotalPrice()).signum() < 0;
    }
}

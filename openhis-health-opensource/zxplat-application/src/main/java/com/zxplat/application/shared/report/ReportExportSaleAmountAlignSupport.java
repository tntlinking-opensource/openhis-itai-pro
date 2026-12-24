/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.report;

import com.zxplat.domain.share.constants.ChargeItemAmountScaleConstants;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * 报表明细导出金额列对齐：写出前把行额调到与权威合计一致，避免 Excel 对明细列 SUM
 * 与末行「合计」打架。
 *
 * <p>售价长尾：逐行 HALF_UP 2 位后再 SUM ≠ {@link MonetaryAmountSupport#sumThenSettle} 时对齐。
 * 费用明细支付头抹零<strong>禁止</strong>用本类拨进普通项目行——须按就诊拆「优惠抹零」独立导出行。</p>
 *
 * <p>列仍写展示 2 位；<strong>禁止</strong>为对账改导出 6 位长尾。
 * 无长尾且无页脚差额时整段跳过（大导出常见路径）。</p>
 */
public final class ReportExportSaleAmountAlignSupport {

    private ReportExportSaleAmountAlignSupport() {
    }

    /**
     * 就地对齐明细导出行的售价总价列（仅处理长尾）。
     *
     * <p>{@code null} 售价（如领用行）保持空，不参与尾差分配。</p>
     *
     * @param rows   明细导出行；可空
     * @param getter 读售价总价
     * @param setter 写售价总价
     * @param <T>    导出行类型
     */
    public static <T> void alignDetailSaleAmounts(
        List<T> rows,
        Function<T, BigDecimal> getter,
        BiConsumer<T, BigDecimal> setter) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        if (getter == null || setter == null) {
            return;
        }
        // 快探：任一行售价去尾零后仍超过结算位才做对齐；干净数据一次扫描即返回
        boolean hasLongTail = false;
        for (T row : rows) {
            if (row == null) {
                continue;
            }
            BigDecimal saleAmount = getter.apply(row);
            if (saleAmount == null) {
                continue;
            }
            if (saleAmount.stripTrailingZeros().scale()
                > ChargeItemAmountScaleConstants.CHARGE_MONETARY_SETTLE_SCALE) {
                hasLongTail = true;
                break;
            }
        }
        // 无长尾：与 sumThenSettle 已一致，禁止建中间列表/写回
        if (!hasLongTail) {
            return;
        }
        List<BigDecimal> amounts = new ArrayList<>(rows.size());
        for (T row : rows) {
            // 空行占位，与导出行下标对齐
            if (row == null) {
                amounts.add(null);
            } else {
                amounts.add(getter.apply(row));
            }
        }
        // Cmd：按 sumThenSettle 权威合计回填两位行额
        MonetaryAmountSupport.alignSettledLinesToSumThenSettle(amounts);
        for (int i = 0; i < rows.size(); i++) {
            T row = rows.get(i);
            // 无行对象则跳过写回
            if (row == null) {
                continue;
            }
            BigDecimal next = amounts.get(i);
            BigDecimal prev = getter.apply(row);
            // 值未变不 set
            if (prev == null) {
                if (next == null) {
                    continue;
                }
            } else if (next != null && prev.compareTo(next) == 0) {
                continue;
            }
            setter.accept(row, next);
        }
    }

    /**
     * 将明细某一金额列拨到与目标合计一致：Σ 行（null 当 0）与 target 的差额挂到末条可拨行。
     *
     * <p>主要用于售价分位；费用明细优惠/实收勿用本方法怼进普通项目——须拆「优惠抹零」行。
     * target 为 null 时不拨。</p>
     *
     * @param rows   仅明细行（不含「合计」末行）；可空
     * @param getter 读列
     * @param setter 写列
     * @param target 权威合计（结算刻度）；null 跳过
     * @param <T>    导出行类型
     */
    public static <T> void dialColumnSumToTarget(
        List<T> rows,
        Function<T, BigDecimal> getter,
        BiConsumer<T, BigDecimal> setter,
        BigDecimal target) {
        dialColumnSumToTarget(rows, getter, setter, target, null);
    }

    /**
     * 同 {@link #dialColumnSumToTarget(List, Function, BiConsumer, BigDecimal)}，可限定拨挂行。
     *
     * @param rows            仅明细行；可空
     * @param getter          读列
     * @param setter          写列
     * @param target          权威合计；null 跳过
     * @param dialRowEligible 可拨挂行；null 表示任意非空行均可
     * @param <T>             导出行类型
     */
    public static <T> void dialColumnSumToTarget(
        List<T> rows,
        Function<T, BigDecimal> getter,
        BiConsumer<T, BigDecimal> setter,
        BigDecimal target,
        Predicate<T> dialRowEligible) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        if (getter == null || setter == null) {
            return;
        }
        // 无权威合计：不臆造拨行
        if (target == null) {
            return;
        }
        BigDecimal settledTarget = MonetaryAmountSupport.scaleSettle(target);
        BigDecimal lineSum = BigDecimal.ZERO;
        int dialIndex = -1;
        for (int i = 0; i < rows.size(); i++) {
            T row = rows.get(i);
            // 空行不参与加总与拨挂
            if (row == null) {
                continue;
            }
            BigDecimal value = getter.apply(row);
            lineSum = lineSum.add(MonetaryAmountSupport.nullToZero(value));
            // 跳过不可拨挂行（如「优惠抹零」），避免售价分位写进抹零行
            if (dialRowEligible != null && !dialRowEligible.test(row)) {
                continue;
            }
            // 末条可拨行作为拨挂点
            dialIndex = i;
        }
        // 无任何可写行：无法拨
        if (dialIndex < 0) {
            return;
        }
        BigDecimal settledLineSum = MonetaryAmountSupport.scaleSettle(lineSum);
        BigDecimal residual = settledTarget.subtract(settledLineSum);
        // 已对齐：禁止无意义写回
        if (residual.compareTo(BigDecimal.ZERO) == 0) {
            return;
        }
        T dialRow = rows.get(dialIndex);
        BigDecimal prev = getter.apply(dialRow);
        BigDecimal next = MonetaryAmountSupport.scaleSettle(
            MonetaryAmountSupport.nullToZero(prev).add(residual));
        setter.accept(dialRow, next);
    }
}

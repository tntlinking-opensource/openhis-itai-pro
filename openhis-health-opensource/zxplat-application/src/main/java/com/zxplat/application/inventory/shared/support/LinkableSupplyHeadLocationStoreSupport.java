/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inventory.shared.support;

import com.zxplat.domain.workflow.supplyrequest.queries.model.SupplyRequestModel;

import java.util.function.Consumer;

/**
 * 关联/带单 {@code getLinkable*Detail} 预填响应：供应请求头货位拷贝。
 *
 * <p>与对应 {@code locationId} 拷贝规则对齐；货位未启用时 store id 为 null，仍写入响应
 * （须用 {@link Consumer}{@code <Long>}，禁止 {@code LongConsumer} 以免 null 拆箱 NPE）。</p>
 */
public final class LinkableSupplyHeadLocationStoreSupport {

    private LinkableSupplyHeadLocationStoreSupport() {
    }

    /**
     * 同向拷贝：出库←请领、订货←科室申请等，源/目的货位与源单头一致。
     *
     * @param head            来源供应请求头行，null 则直接返回
     * @param setSourceStore  写入预填响应源货位（可接受 null），null 则跳过该端
     * @param setPurposeStore 写入预填响应目的货位（可接受 null），null 则跳过该端
     */
    public static void applyStraight(
        SupplyRequestModel head,
        Consumer<Long> setSourceStore,
        Consumer<Long> setPurposeStore) {
        if (head == null) {
            return;
        }
        // 未启用货位时 store 为 null，仍 set 以清空预填残留
        if (setSourceStore != null) {
            setSourceStore.accept(head.getSourceLocationStoreId());
        }
        if (setPurposeStore != null) {
            setPurposeStore.accept(head.getPurposeLocationStoreId());
        }
    }

    /**
     * 退库交叉：预填源货位←入库头目的货位，预填目的货位←入库头源货位（与 location 交叉一致）。
     *
     * @param head            来源入库供应请求头行，null 则直接返回
     * @param setSourceStore  写入预填响应源货位（可接受 null），null 则跳过该端
     * @param setPurposeStore 写入预填响应目的货位（可接受 null），null 则跳过该端
     */
    public static void applyCrossedFromStockIn(
        SupplyRequestModel head,
        Consumer<Long> setSourceStore,
        Consumer<Long> setPurposeStore) {
        if (head == null) {
            return;
        }
        // 交叉语义与 source/purpose locationId 对调一致；store 可空
        if (setSourceStore != null) {
            setSourceStore.accept(head.getPurposeLocationStoreId());
        }
        if (setPurposeStore != null) {
            setPurposeStore.accept(head.getSourceLocationStoreId());
        }
    }
}
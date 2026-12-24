/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.infrastructure.integration.msfx;

import com.zxplat.domain.infrastructure.integration.noop.IntegrationAfterCommitSupport;

import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 码上放心追溯上报扩展点（与医保进销存并行，互不替代）。
 *
 * <p>Health 在进货同意 / 退供应商同意 / 发药完成 / 退药确认后调用；未装配 msfx 时为 no-op。
 * 失败不回滚 HIS。触发节奏对齐进销存：业务办结即出站，拉单草稿阶段不传。</p>
 */
public interface MsfxTraceUploadExtension {

    /**
     * 当前运行时是否启用码上放心上报。
     *
     * @return {@code true} 时 {@link #runUploadIfEnabled} 才会执行
     */
    default boolean isEnabled() {
        return false;
    }

    /**
     * 药库进货同意后上传 102。
     *
     * @param inboundBusNo 进货单号
     */
    default void uploadAfterInboundAgree(String inboundBusNo) {
    }

    /**
     * 药库退供应商同意后上传 202。
     *
     * @param returnBusNo 退货单号
     */
    default void uploadAfterPurchaseReturn(String returnBusNo) {
    }

    /**
     * 门诊发药完成后上传 321。
     *
     * @param dispenseBusNos 发放单号（去重）
     */
    default void uploadAfterOutpatientDispense(List<String> dispenseBusNos) {
    }

    /**
     * 住院发药（患者模式或汇总核发）完成后上传 321。
     *
     * @param dispenseBusNos 发放单号或汇总单号（与追溯流水 {@code bus_no} 一致）
     */
    default void uploadAfterInpatientDispense(List<String> dispenseBusNos) {
    }

    /**
     * 门诊退药确认后上传 116。
     *
     * @param returnBusNos 退药发放单号
     */
    default void uploadAfterOutpatientReturn(List<String> returnBusNos) {
    }

    /**
     * 住院退药确认后上传 116。
     *
     * @param returnBusNos 退药发放单号
     */
    default void uploadAfterInpatientReturn(List<String> returnBusNos) {
    }

    /**
     * 扩展已启用时在事务提交后执行上传；异常仅 warn，不向上抛出。
     *
     * @param uploadAction 出站动作
     */
    default void runUploadIfEnabled(Runnable uploadAction) {
        // 扩展未启用或未传入动作：直接返回
        if (!isEnabled() || uploadAction == null) {
            return;
        }
        try {
            IntegrationAfterCommitSupport.runAfterCommit(() -> {
                try {
                    uploadAction.run();
                } catch (Exception ex) {
                    // HIS 已提交：上报异常不得冒泡到请求线程
                    Logger.getLogger(MsfxTraceUploadExtension.class.getName())
                        .log(Level.WARNING, "码上放心上传失败（本地业务已成功）", ex);
                }
            });
        } catch (Exception ex) {
            // 注册 afterCommit 失败同样不得回灌 HIS（含汇总核发把 RuntimeException 改写成核发失败）
            Logger.getLogger(MsfxTraceUploadExtension.class.getName())
                .log(Level.WARNING, "码上放心上传调度失败（本地业务已成功）", ex);
        }
    }
}

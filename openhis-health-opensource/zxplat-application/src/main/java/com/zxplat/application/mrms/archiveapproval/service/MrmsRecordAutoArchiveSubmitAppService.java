/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.archiveapproval.service;

import com.zxplat.application.mrms.archiveapproval.support.RecordAutoArchiveSubmitOrchestrator;
import com.zxplat.framework.core.infrastructure.job.SchedulableJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 病例/病案自动提交归档应用服务（系统调度，无 UI）。
 *
 * <p>处理器 key {@code mrmsRecordAutoArchiveSubmit/autoSubmitDueArchives}；
 * cron 与启停由 zxplat-job 管理界面配置，建议每小时 {@code 0 0 * * * ?}。
 * 须先开启系统设置「门诊/住院病例是否自动提交归档」；小时数固定：门诊接诊后 24h、住院结算后 72h。</p>
 *
 * <p>接入：{@code AppServiceControllerRegistrar}；任务配置绑定 {@code tenantId}，方法内不扫多租户。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MrmsRecordAutoArchiveSubmitAppService {

    /** 自动提交编排。 */
    private final RecordAutoArchiveSubmitOrchestrator recordAutoArchiveSubmitOrchestrator;

    /**
     * 扫描并自动提交到期的门诊/住院病例（病案）归档审批。
     *
     * <p>Gate：编排内先读设置开关（默认关）；Pre：按接诊/结算时间收窄候选；
     * Cmd：与手工提交同源 {@code submitArchive}；Asm：无出参，日志汇总。</p>
     */
    @SchedulableJob(value = "病例病案自动提交归档", openAppServiceTransaction = false)
    public void autoSubmitDueArchives() {
        // Gate：租户由 Job 注入；开关默认关，编排内先读设置再扫
        // Pre：按接诊/结算时间与回看窗口收窄候选就诊
        // Cmd：逐份调用与手工同源的 submitArchive（单份失败不阻断整轮）
        // Asm：无 HTTP 出参，结果写日志
        recordAutoArchiveSubmitOrchestrator.submitDueArchives();
    }
}

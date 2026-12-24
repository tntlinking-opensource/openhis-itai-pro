/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.archiveapproval.support;

import com.zxplat.application.shared.mrms.InpatientCaseAutoSubmitArchiveSettingResolver;
import com.zxplat.application.shared.mrms.OutpatientCaseAutoSubmitArchiveSettingResolver;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.infrastructure.integration.emr.EmrDocumentArchiveWorkflowExtension;
import com.zxplat.domain.infrastructure.integration.emr.ExtensionIn.EmrDocumentArchiveWriteExtensionIn;
import com.zxplat.domain.infrastructure.integration.emr.ExtensionOut.EmrDocumentArchiveWriteExtensionOut;
import com.zxplat.domain.mrms.caserecord.command.SubmitCaseRecordCommand;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecord;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordDomainService;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordQueryService;
import com.zxplat.domain.share.constants.MrmsConstants;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 门诊/住院病例（病案）自动提交归档编排。
 *
 * <p>由 {@link com.zxplat.application.mrms.archiveapproval.service.MrmsRecordAutoArchiveSubmitAppService}
 * 定时入口调用。须先读系统设置开关；开启后分别按「接诊 +24h」「结算 +72h」将草稿提交为待归档审批，
 * 与手工 {@code submitDocumentArchive}/{@code submitArchive} 走同一权威写入口。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RecordAutoArchiveSubmitOrchestrator {

    /** 门诊自动提交开关。 */
    private final OutpatientCaseAutoSubmitArchiveSettingResolver outpatientSwitchResolver;

    /** 住院自动提交开关。 */
    private final InpatientCaseAutoSubmitArchiveSettingResolver inpatientSwitchResolver;

    /** 门诊接诊时间候选。 */
    private final EncounterQueryService encounterQueryService;

    /** 住院结算账单日候选。 */
    private final PaymentReconciliationQueryService paymentReconciliationQueryService;

    /** 文书归档 SPI。 */
    private final EmrDocumentArchiveWorkflowExtension documentArchiveWorkflowExtension;

    /** 病案主档读侧。 */
    private final CaseRecordQueryService caseRecordQueryService;

    /** 病案主档写侧（首页提交归档）。 */
    private final CaseRecordDomainService caseRecordDomainService;

    /**
     * 按当前租户执行一轮自动提交（门诊 + 住院各自先查开关）。
     */
    public void submitDueArchives() {
        LocalDateTime now = LocalDateTime.now();
        submitOutpatientIfEnabled(now);
        submitInpatientIfEnabled(now);
    }

    /**
     * 门诊：开关开启时，接诊满 24 小时的 AMB 就诊下草稿文书 → PENDING_ARCHIVE。
     *
     * @param now 扫描基准时间
     */
    private void submitOutpatientIfEnabled(LocalDateTime now) {
        // Gate：开关默认关；关则整段跳过
        if (!outpatientSwitchResolver.isEnabled()) {
            log.debug("门诊病例自动提交归档跳过：开关关闭");
            return;
        }
        // EMR 未装配时无法提交文书
        if (!documentArchiveWorkflowExtension.isEnabled()) {
            log.warn("门诊病例自动提交归档跳过：电子病历未启用");
            return;
        }
        LocalDateTime cutoff = now.minusHours(MrmsConstants.OUTPATIENT_CASE_AUTO_SUBMIT_ARCHIVE_HOURS);
        LocalDateTime lookbackFrom = cutoff.minusDays(MrmsConstants.CASE_AUTO_SUBMIT_LOOKBACK_DAYS);
        List<Long> encounterIds = encounterQueryService.listAmbEncounterIdsByReceptionTimeBetween(
                lookbackFrom, cutoff);
        if (encounterIds.isEmpty()) {
            log.debug("门诊病例自动提交归档：无接诊到期候选");
            return;
        }
        List<Long> draftIds = documentArchiveWorkflowExtension.listDraftDocumentIdsByEncounterIds(encounterIds);
        int success = submitDocumentsQuietly(draftIds);
        log.info(
                "门诊病例自动提交归档完成 encounterCandidates={} draftDocs={} submittedOk={}",
                encounterIds.size(),
                draftIds.size(),
                success);
    }

    /**
     * 住院：开关开启时，结算满 72 小时的就诊下草稿文书 + 草稿病案主档 → PENDING_ARCHIVE。
     *
     * @param now 扫描基准时间
     */
    private void submitInpatientIfEnabled(LocalDateTime now) {
        // Gate：开关默认关；关则整段跳过
        if (!inpatientSwitchResolver.isEnabled()) {
            log.debug("住院病例自动提交归档跳过：开关关闭");
            return;
        }
        LocalDateTime cutoff = now.minusHours(MrmsConstants.INPATIENT_CASE_AUTO_SUBMIT_ARCHIVE_HOURS);
        LocalDateTime lookbackFrom = cutoff.minusDays(MrmsConstants.CASE_AUTO_SUBMIT_LOOKBACK_DAYS);
        List<Long> encounterIds =
                paymentReconciliationQueryService.listEncounterIdsWithSuccessfulInpatientSettleBillDateBetween(
                        lookbackFrom, cutoff);
        if (encounterIds.isEmpty()) {
            log.debug("住院病例自动提交归档：无结算到期候选");
            return;
        }
        int docOk = 0;
        // 文书：EMR 可用才提交
        if (documentArchiveWorkflowExtension.isEnabled()) {
            List<Long> draftIds = documentArchiveWorkflowExtension.listDraftDocumentIdsByEncounterIds(encounterIds);
            docOk = submitDocumentsQuietly(draftIds);
        } else {
            log.warn("住院文书自动提交归档跳过：电子病历未启用（病案首页仍可提交）");
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        int caseOk = 0;
        // 无租户上下文则无法按租户筛病案主档
        if (tenantId == null) {
            log.warn("住院病案自动提交归档跳过：租户上下文缺失");
        } else {
            List<CaseRecord> drafts = caseRecordQueryService.listDraftByEncounterIds(tenantId, encounterIds);
            caseOk = submitCaseRecordsQuietly(drafts);
        }
        log.info(
                "住院病例自动提交归档完成 encounterCandidates={} docsSubmittedOk={} caseRecordsSubmittedOk={}",
                encounterIds.size(),
                docOk,
                caseOk);
    }

    /**
     * 逐份提交文书归档；单份失败只记日志，不中断整轮扫描。
     *
     * @param documentIds 草稿文书主键
     * @return 成功份数
     */
    private int submitDocumentsQuietly(List<Long> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) {
            return 0;
        }
        int ok = 0;
        for (Long documentId : documentIds) {
            // 空主键跳过
            if (documentId == null) {
                continue;
            }
            try {
                EmrDocumentArchiveWriteExtensionIn in = new EmrDocumentArchiveWriteExtensionIn();
                in.setDocumentId(documentId);
                in.setOperatorId(MrmsConstants.SYSTEM_OPERATOR_ID);
                EmrDocumentArchiveWriteExtensionOut out = documentArchiveWorkflowExtension.submitArchive(in);
                // 写失败不抛时按 success 判定
                if (out != null && out.isSuccess()) {
                    ok++;
                } else {
                    String message = null;
                    if (out != null) {
                        message = out.getMessage();
                    }
                    log.warn("自动提交文书归档未成功 documentId={} message={}", documentId, message);
                }
            } catch (RuntimeException ex) {
                log.warn("自动提交文书归档异常 documentId={} err={}", documentId, ex.getMessage());
            }
        }
        return ok;
    }

    /**
     * 逐份提交病案首页归档；单份失败只记日志。
     *
     * @param drafts 草稿主档
     * @return 成功份数
     */
    private int submitCaseRecordsQuietly(List<CaseRecord> drafts) {
        if (drafts == null || drafts.isEmpty()) {
            return 0;
        }
        int ok = 0;
        for (CaseRecord record : drafts) {
            // 空主档或无主键跳过
            if (record == null || record.getId() == null) {
                continue;
            }
            try {
                SubmitCaseRecordCommand command = new SubmitCaseRecordCommand();
                command.setCaseRecordId(record.getId());
                command.setOperatorId(MrmsConstants.SYSTEM_OPERATOR_ID);
                caseRecordDomainService.submitArchive(command);
                ok++;
            } catch (RuntimeException ex) {
                log.warn("自动提交病案首页归档异常 caseRecordId={} err={}", record.getId(), ex.getMessage());
            }
        }
        return ok;
    }
}

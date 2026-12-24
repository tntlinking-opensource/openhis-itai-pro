/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.access;

import com.zxplat.plugin.elep.domain.prescription.command.ElepClonePrescriptionCommand;
import com.zxplat.plugin.elep.domain.prescription.command.ElepMedResultQuery;
import com.zxplat.plugin.elep.domain.prescription.result.ElepMedResultResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepPatientHistoryQuery;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPatientHistoryResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPrescriptionDraft;
import com.zxplat.plugin.elep.domain.prescription.command.ElepQueryCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepQueryResult;
import com.zxplat.plugin.elep.domain.snapshot.ElepRxNoSnapshot;
import com.zxplat.plugin.elep.domain.prescription.command.ElepUploadCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepUploadResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepFileUploadCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepFileUploadResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepPdfGenerateCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPdfDownloadResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPdfGenerateResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepPreCheckCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPreCheckResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepCloneCommand;
import com.zxplat.plugin.elep.domain.prescription.command.ElepEncounterListQuery;
import com.zxplat.plugin.elep.domain.prescription.command.ElepPharmacyListQuery;
import com.zxplat.plugin.elep.domain.prescription.result.ElepEncounterPrescriptionItem;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPharmacyListResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepHistoryDetail;
import com.zxplat.plugin.elep.domain.prescription.command.ElepPlatformMedResultQueryCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPlatformMedResultResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepPlatformQueryCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPlatformQueryResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepHisproxyRevokeCommand;
import com.zxplat.plugin.elep.domain.prescription.command.ElepRevokeCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepHisproxyRevokeResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepRevokeResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepEncounterContextQuery;
import com.zxplat.plugin.elep.domain.prescription.result.ElepEncounterContextResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPharmacistReviewerResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepReviewCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepReviewAndUploadResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepReviewResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepSaveDraftCommand;
import com.zxplat.plugin.elep.domain.prescription.command.ElepSignCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepSignResult;

import java.util.List;
import java.util.Optional;

/** 电子处方领域操作端口（由 application {@code ElepPrescriptionOrchestrator} 实现；host Remote 透传）。 */
public interface ElepPrescriptionOperations {

    boolean supportsContract(Long contractId);

    ElepPreCheckResult preCheck(ElepPreCheckCommand command);

    ElepFileUploadResult uploadFile(ElepFileUploadCommand command);

    ElepPdfGenerateResult generatePdf(ElepPdfGenerateCommand command);

    /**
     * 下载已生成处方 PDF（Base64），供医生站预览。
     *
     * @param prescriptionId 处方主键
     * @return PDF 内容
     */
    ElepPdfDownloadResult downloadPdf(Long prescriptionId);

    ElepSignResult sign(ElepSignCommand command);

    ElepHisproxyRevokeResult revokeFromHisproxy(ElepHisproxyRevokeCommand command);

    ElepUploadResult upload(ElepUploadCommand command);

    ElepRevokeResult revoke(ElepRevokeCommand command);

    ElepQueryResult query(ElepQueryCommand command);

    ElepMedResultResult queryMedResult(ElepMedResultQuery query);

    Optional<ElepRxNoSnapshot> findRxNoByPrescription(Long prescriptionGroupId);

    Optional<ElepRxNoSnapshot> findRxNoByPrescriptionNo(String prescriptionNo);

    List<ElepEncounterPrescriptionItem> listEncounterPrescriptions(ElepEncounterListQuery query);

    /**
     * 药房电子处方管理分页（待审方 / 已审方 / 全部）。
     *
     * @param query 关键字、状态、审方范围、分页
     * @return 分页结果
     */
    ElepPharmacyListResult listPharmacyPrescriptions(ElepPharmacyListQuery query);

    ElepPatientHistoryResult listPatientHistory(ElepPatientHistoryQuery query);

    ElepHistoryDetail getHistoryDetail(Long prescriptionId);

    ElepPrescriptionDraft cloneToNewEncounter(ElepClonePrescriptionCommand command);

    ElepPrescriptionDraft cloneToEncounter(ElepCloneCommand command);

    ElepPrescriptionDraft saveDraft(ElepSaveDraftCommand command);

    /**
     * 装载当前就诊只读上下文（挂号 map(11) + 医师/科室医保码）。
     *
     * @param query 就诊、患者、契约
     * @return 上下文；不允许开方时 {@code allowed=false}
     */
    ElepEncounterContextResult loadEncounterContext(ElepEncounterContextQuery query);

    /**
     * 装载当前登录药师门禁投影（药房 UI）。
     *
     * @return 药师投影；不可审时 {@code allowed=false}
     */
    ElepPharmacistReviewerResult loadCurrentPharmacist();

    /**
     * 院内医保药师审方（写入 phar_*，状态仍为草稿）。
     *
     * @param command 处方主键
     * @return 审方结果
     */
    ElepReviewResult review(ElepReviewCommand command);

    /**
     * 药房一键：审方（如需）→ A0001 → PDF → A0002 → A0003。
     *
     * @param command 处方主键与契约
     * @return 串联结果；中途失败时 {@code success=false} 并带 {@code failedStep}
     */
    ElepReviewAndUploadResult reviewAndUpload(ElepReviewCommand command);

    ElepPlatformQueryResult queryPlatform(ElepPlatformQueryCommand command);

    ElepPlatformMedResultResult queryMedResultPlatform(ElepPlatformMedResultQueryCommand command);

    /**
     * 处方出站审计日志（开/审/签/传/撤流水）。
     *
     * @param prescriptionId 处方主键
     * @return 日志列表
     */
    com.zxplat.plugin.elep.domain.prescription.result.ElepUploadLogListResult listUploadLogs(Long prescriptionId);

    /**
     * 平台审核结果通知回调（rxChkInfoCallback）。
     *
     * @param payload 通知体（含 hiRxno / 状态码）
     * @return 是否找到并更新本地方
     */
    com.zxplat.plugin.elep.domain.prescription.result.ElepPlatformNotifyResult applyRxChkNotify(
            java.util.Map<String, Object> payload);

    /**
     * 平台取药结果通知回调（rxSetlInfoCallback）。
     *
     * @param payload 通知体
     * @return 是否找到并更新本地方
     */
    com.zxplat.plugin.elep.domain.prescription.result.ElepPlatformNotifyResult applyRxSetlNotify(
            java.util.Map<String, Object> payload);

    /**
     * 地方电子处方药品目录查询（circDrugQuery）；地方未启用则平台可能返回空或报错。
     *
     * @param contractBusNo 契约
     * @param keyword       可选关键字
     * @return 平台 JSON
     */
    com.zxplat.plugin.elep.domain.prescription.result.ElepCircDrugQueryResult queryCircDrug(
            String contractBusNo, String keyword);
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.application.prescription.workflow;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.zxplat.plugin.elep.domain.prescription.command.ElepRevokeCommand;
import com.zxplat.plugin.elep.domain.prescription.command.ElepUploadCommand;
import com.zxplat.plugin.elep.domain.prescription.command.ElepQueryCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepRevokeResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepUploadResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepQueryResult;
import com.zxplat.plugin.elep.domain.prescription.access.ElepA0001InvokeAccess;
import com.zxplat.plugin.elep.domain.prescription.access.ElepA0002InvokeAccess;
import com.zxplat.plugin.elep.domain.prescription.access.ElepA0003InvokeAccess;
import com.zxplat.plugin.elep.domain.prescription.access.ElepA0004InvokeAccess;
import com.zxplat.plugin.elep.domain.prescription.access.ElepA0005InvokeAccess;
import com.zxplat.plugin.elep.domain.prescription.access.ElepA0006InvokeAccess;
import com.zxplat.plugin.elep.domain.prescription.access.ElepCircDrugInvokeAccess;
import com.zxplat.plugin.elep.domain.prescription.repository.YbElepUploadLogRepository;
import com.zxplat.plugin.elep.domain.prescription.entity.YbElepUploadLog;
import com.zxplat.plugin.elep.domain.prescription.result.ElepCircDrugQueryResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPlatformNotifyResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepUploadLogItem;
import com.zxplat.plugin.elep.domain.prescription.result.ElepUploadLogListResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPlatformInvokeResult;
import com.zxplat.plugin.elep.domain.config.ElepContractConfig;
import com.zxplat.plugin.elep.domain.config.ElepContractConfigLoader;
import com.zxplat.plugin.elep.application.prescription.pdf.ElepPdfDrawService;
import com.zxplat.plugin.elep.application.prescription.pdf.ElepPdfInputEnricher;
import com.zxplat.plugin.elep.application.prescription.pdf.ElepPdfPathSupport;
import com.zxplat.plugin.elep.application.prescription.pdf.ElepPdfTemplateService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.plugin.elep.gateway.support.ElepCurrentOperatorResolver;
import com.zxplat.plugin.elep.domain.gateway.ElepOpCode;
import com.zxplat.plugin.elep.domain.prescription.ElepLocalStatus;
import com.zxplat.plugin.elep.application.prescription.support.ElepHistoryDetailMapper;
import com.zxplat.plugin.elep.application.prescription.support.ElepPrescriptionCloneService;
import com.zxplat.plugin.elep.application.prescription.support.ElepPrescriptionContinuationRules;
import com.zxplat.plugin.elep.application.prescription.support.ElepUploadLogWriter;
import com.zxplat.plugin.elep.domain.prescription.command.ElepPdfGenerateCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPdfDownloadResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPdfGenerateResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPdfInput;
import com.zxplat.plugin.elep.domain.prescription.command.ElepCloneCommand;
import com.zxplat.plugin.elep.domain.prescription.command.ElepEncounterListQuery;
import com.zxplat.plugin.elep.domain.prescription.command.ElepPharmacyListQuery;
import com.zxplat.plugin.elep.domain.prescription.result.ElepEncounterPrescriptionItem;
import com.zxplat.plugin.elep.domain.prescription.result.ElepHistoryDetail;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPharmacyListItem;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPharmacyListResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepPlatformMedResultQueryCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPlatformMedResultResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepPlatformQueryCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPlatformQueryResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepSaveDraftCommand;
import com.zxplat.plugin.elep.domain.prescription.command.ElepSignCommand;
import com.alibaba.fastjson2.JSONArray;
import com.zxplat.plugin.elep.domain.prescription.result.ElepSignResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepFileUploadCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepFileUploadResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepPreCheckCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPreCheckResult;
import com.zxplat.plugin.elep.domain.prescription.entity.YbElepPrescription;
import com.zxplat.plugin.elep.domain.prescription.entity.YbElepPrescriptionSnapshot;
import com.zxplat.plugin.elep.domain.prescription.access.ElepPrescriptionOperations;
import com.zxplat.plugin.elep.domain.prescription.repository.YbElepPrescriptionRepository;
import com.zxplat.plugin.elep.domain.prescription.repository.YbElepPrescriptionSnapshotRepository;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import com.zxplat.plugin.elep.domain.prescription.access.ElepEncounterContextAccess;
import com.zxplat.plugin.elep.application.prescription.support.ElepA0001BodyAssembler;
import com.zxplat.plugin.elep.domain.prescription.command.ElepEncounterContextQuery;
import com.zxplat.plugin.elep.domain.prescription.result.ElepEncounterContextResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepReviewCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepReviewAndUploadResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepReviewResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPharmacistReviewerResult;
import com.zxplat.plugin.elep.domain.prescription.constants.ElepPrescriptionConstants;
import com.zxplat.plugin.elep.domain.prescription.command.ElepClonePrescriptionCommand;
import com.zxplat.plugin.elep.domain.prescription.command.ElepMedResultQuery;
import com.zxplat.plugin.elep.domain.prescription.result.ElepMedResultResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPatientHistoryItem;
import com.zxplat.plugin.elep.domain.prescription.command.ElepPatientHistoryQuery;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPatientHistoryResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPrescriptionDraft;
import com.zxplat.plugin.elep.domain.snapshot.ElepRxNoSnapshot;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 电子处方多步编排（实现 {@link ElepPrescriptionOperations}；不对外 REST，前端经 {@code ElepPrescriptionAppService}）。
 * <p>上传主链：A0001 预核验 → 本地 PDF → A0002 签名 → A0003 上传；查询/撤销分别走 A0005/A0004/A0006。</p>
 * <p>写路径参与调用方 {@code *AppService} 由 {@link com.zxplat.framework.core.infrastructure.transaction.AppServiceAspect} 开启的 UoW；本类禁止 {@code @Transactional}。</p>
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "zxplat.elep.deployment.mode", havingValue = "embedded", matchIfMissing = true)
public class ElepPrescriptionOrchestrator implements ElepPrescriptionOperations {

    private final ElepA0001InvokeAccess a0001Invoker;
    private final ElepA0002InvokeAccess a0002Invoker;
    private final ElepA0003InvokeAccess a0003Invoker;
    private final ElepA0004InvokeAccess a0004Invoker;
    private final ElepA0005InvokeAccess a0005Invoker;
    private final ElepA0006InvokeAccess a0006Invoker;
    private final ElepCircDrugInvokeAccess circDrugInvoker;
    private final YbElepPrescriptionRepository prescriptionRepository;
    private final YbElepPrescriptionSnapshotRepository snapshotRepository;
    private final YbElepUploadLogRepository uploadLogRepository;
    private final ElepUploadLogWriter uploadLogWriter;
    private final ElepCurrentOperatorResolver operatorResolver;
    private final PractitionerQueryService practitionerQueryService;
    private final ElepPrescriptionCloneService cloneService;
    private final ElepEncounterContextAccess encounterContextAccess;
    private final ElepA0001BodyAssembler a0001BodyAssembler;

    @Override
    public boolean supportsContract(Long contractId) {
        return contractId != null;
    }

    /**
     * 装载当前就诊只读上下文（挂号 map(11) + 医师/科室医保码）。
     *
     * @param query 就诊、患者、契约
     * @return 上下文；不允许开方时 {@code allowed=false}
     */
    @Override
    public ElepEncounterContextResult loadEncounterContext(ElepEncounterContextQuery query) {
        return encounterContextAccess.load(query);
    }

    /**
     * 院内医保药师审方：写入 phar_*，不新增状态；未审不得 A0001。
     *
     * @param command 处方主键
     * @return 审方结果
     */
    @Override
    public ElepReviewResult review(ElepReviewCommand command) {
        // Gate：必须已有草稿主键
        if (command.getPrescriptionId() == null) {
            throw new BusinessException("ELEP_RX_ID_REQUIRED", "prescriptionId 不能为空");
        }
        Long operatorId = operatorResolver.requireOperatorId();
        YbElepPrescription prescription = loadActivePrescription(command.getPrescriptionId());
        String status = prescription.getLocalStatus();
        // 草稿/失败可审；已预核验/已签名若药师=医师可重审纠错并回草稿
        boolean repairSamePerson = (ElepLocalStatus.PRE_CHECKED.equals(status)
                        || ElepLocalStatus.SIGNED.equals(status))
                && isPharmacistSameAsPrescriber(prescription, prescription.getPharCode());
        if (!ElepLocalStatus.DRAFT.equals(status)
                && !ElepLocalStatus.FAILED.equals(status)
                && !repairSamePerson) {
            throw new BusinessException("ELEP_STATUS_INVALID", "仅草稿或失败状态可审方");
        }
        ElepPharmacistReviewerResult pharmacist = resolveReviewPharmacist(command);
        // Gate：审方人须已维护国家医保码（可指定 UI 药师或当前登录）
        if (!pharmacist.isAllowed()) {
            throw new BusinessException("ELEP_REVIEWER_BLOCKED", pharmacist.getBlockReason());
        }
        rejectIfPharmacistSameAsPrescriber(prescription, pharmacist.getPharCode());
        // Cmd：审方信息只写电子处方表，不写 HIS 发药审方
        prescription.setPharCode(pharmacist.getPharCode());
        prescription.setPharName(pharmacist.getPharName());
        prescription.setPharDeptCode(pharmacist.getPharDeptCode());
        prescription.setPharDeptName(pharmacist.getPharDeptName());
        prescription.setPharProfttlCodg(pharmacist.getPharProfttlCodg());
        prescription.setPharPracCertNo(pharmacist.getPharPracCertNo());
        if (isEmpty(prescription.getPharDeptCode())) {
            String tip = firstNonEmpty(pharmacist.getPharDeptName(), "审方药师科室");
            throw new BusinessException(
                    "ELEP_PHAR_DEPT_REQUIRED",
                    tip + "未维护医保编码(yb_no)，请在科室管理中维护后再审方");
        }
        prescription.setReviewedAt(Instant.now());
        prescription.setReviewedBy(operatorId);
        // 重审或失败纠错后一律回草稿，需重新预核验/签名/上传
        if (!ElepLocalStatus.DRAFT.equals(status)) {
            prescription.setLocalStatus(ElepLocalStatus.DRAFT);
        }
        prescription.setUpdatedAt(LocalDateTime.now());
        prescription.setUpdatedBy(operatorId);
        prescriptionRepository.save(prescription);
        // 清旧签名域后按审方药师信息重绘处方单，供药房预览
        clearPdfArtifacts(prescription.getId(), operatorId);
        String busNo = firstNonEmpty(command.getContractBusNo(), prescription.getContractBusNo());
        if (isNotEmpty(busNo)) {
            doGeneratePdf(busNo, prescription, new ElepPdfInput(), operatorId);
        }
        return new ElepReviewResult()
                .setSuccess(true)
                .setPrescriptionId(prescription.getId())
                .setPharCode(pharmacist.getPharCode())
                .setPharName(pharmacist.getPharName())
                .setMessage(repairSamePerson ? "已换药师重审并更新处方单" : "审方通过，已更新处方单");
    }

    /**
     * 药房一键：按需审方后自动预核验、生成处方单、签名并上传。
     *
     * @param command 处方主键与契约
     * @return 串联结果
     */
    @Override
    public ElepReviewAndUploadResult reviewAndUpload(ElepReviewCommand command) {
        if (command.getPrescriptionId() == null) {
            throw new BusinessException("ELEP_RX_ID_REQUIRED", "prescriptionId 不能为空");
        }
        Long operatorId = operatorResolver.requireOperatorId();
        YbElepPrescription prescription = loadActivePrescription(command.getPrescriptionId());
        String busNo = firstNonEmpty(command.getContractBusNo(), prescription.getContractBusNo());
        validateBusNo(busNo);
        command.setContractBusNo(busNo);

        String status = prescription.getLocalStatus();
        if (ElepLocalStatus.UPLOADED.equals(status)) {
            String hiRxno = prescription.getHiRxno();
            return new ElepReviewAndUploadResult()
                    .setSuccess(true)
                    .setPrescriptionId(prescription.getId())
                    .setPharCode(prescription.getPharCode())
                    .setPharName(prescription.getPharName())
                    .setHiRxno(hiRxno)
                    .setLocalStatus(status)
                    .setMessage("已上传医保")
                    .setPatientGuideMessage(ElepPrescriptionConstants.patientGuideAfterUpload(hiRxno));
        }
        if (ElepLocalStatus.REVOKED.equals(status)) {
            throw new BusinessException("ELEP_STATUS_INVALID", "已撤销处方不可再提交医保");
        }

        boolean repairSamePerson = (ElepLocalStatus.PRE_CHECKED.equals(status)
                        || ElepLocalStatus.SIGNED.equals(status))
                && isPharmacistSameAsPrescriber(prescription, prescription.getPharCode());
        boolean canDoReview = ElepLocalStatus.DRAFT.equals(status)
                || ElepLocalStatus.FAILED.equals(status)
                || repairSamePerson;
        boolean missingReview = isEmpty(prescription.getPharCode()) || prescription.getReviewedAt() == null;
        if (canDoReview && (missingReview || repairSamePerson)) {
            ElepReviewResult reviewed = review(command);
            if (!reviewed.isSuccess()) {
                String msg = firstNonEmpty(reviewed.getMessage(), "审方失败");
                recordFailure(command.getPrescriptionId(), "REVIEW", msg, operatorId);
                return new ElepReviewAndUploadResult()
                        .setSuccess(false)
                        .setPrescriptionId(command.getPrescriptionId())
                        .setFailedStep("REVIEW")
                        .setMessage(msg);
            }
        }

        try {
            prescription = loadActivePrescription(command.getPrescriptionId());
            status = prescription.getLocalStatus();
            // 审方时尚无科室码、后来补了 yb_no：按指定/登录药师科室刷新，不回落到开方科室
            if (isEmpty(prescription.getPharDeptCode())) {
                refreshPharmacistDept(prescription, command.getReviewerPractitionerId());
                status = prescription.getLocalStatus();
            }

            if (ElepLocalStatus.DRAFT.equals(status) || ElepLocalStatus.FAILED.equals(status)) {
                ElepPreCheckResult pre = preCheck(new ElepPreCheckCommand()
                        .setContractBusNo(busNo)
                        .setPrescriptionId(prescription.getId())
                        .setEncounterId(prescription.getEncounterId())
                        .setPatientId(prescription.getPatientId()));
                if (!pre.isSuccess()) {
                    prescription = loadActivePrescription(command.getPrescriptionId());
                    String msg = firstNonEmpty(pre.getMessage(), "预核验失败");
                    // preCheck 已写失败字段；兜底再记一次保证列表可见
                    recordFailure(prescription.getId(), "A0001", msg, operatorId);
                    return new ElepReviewAndUploadResult()
                            .setSuccess(false)
                            .setPrescriptionId(prescription.getId())
                            .setPharCode(prescription.getPharCode())
                            .setPharName(prescription.getPharName())
                            .setLocalStatus(prescription.getLocalStatus())
                            .setFailedStep("A0001")
                            .setMessage(msg);
                }
            }

            prescription = loadActivePrescription(command.getPrescriptionId());
            status = prescription.getLocalStatus();

            if (ElepLocalStatus.PRE_CHECKED.equals(status)) {
                // 预核验已重绘 PDF；若缺文件再补生成，保证签名前有未签名处方单
                YbElepPrescriptionSnapshot snap = loadSnapshot(prescription.getId());
                if (isEmpty(snap.getPdfFilePath())) {
                    generatePdf(new ElepPdfGenerateCommand()
                            .setContractBusNo(busNo)
                            .setPrescriptionId(prescription.getId())
                            .setPdfInput(new ElepPdfInput()));
                }
                ElepSignResult sign = sign(new ElepSignCommand()
                        .setContractBusNo(busNo)
                        .setPrescriptionId(prescription.getId()));
                if (!sign.isSuccess()) {
                    prescription = loadActivePrescription(command.getPrescriptionId());
                    String msg = firstNonEmpty(sign.getMessage(), "签名失败");
                    recordFailure(prescription.getId(), "A0002", msg, operatorId);
                    return new ElepReviewAndUploadResult()
                            .setSuccess(false)
                            .setPrescriptionId(prescription.getId())
                            .setPharCode(prescription.getPharCode())
                            .setPharName(prescription.getPharName())
                            .setLocalStatus(prescription.getLocalStatus())
                            .setFailedStep("A0002")
                            .setMessage(msg);
                }
                ElepFileUploadResult upload = uploadFile(new ElepFileUploadCommand()
                        .setContractBusNo(busNo)
                        .setPrescriptionId(prescription.getId()));
                if (!upload.isSuccess()) {
                    prescription = loadActivePrescription(command.getPrescriptionId());
                    String msg = firstNonEmpty(upload.getMessage(), "上传失败");
                    recordFailure(prescription.getId(), "A0003", msg, operatorId);
                    return new ElepReviewAndUploadResult()
                            .setSuccess(false)
                            .setPrescriptionId(prescription.getId())
                            .setPharCode(prescription.getPharCode())
                            .setPharName(prescription.getPharName())
                            .setLocalStatus(prescription.getLocalStatus())
                            .setFailedStep("A0003")
                            .setMessage(msg);
                }
                prescription = loadActivePrescription(command.getPrescriptionId());
                String hiRxno = firstNonEmpty(upload.getHiRxno(), prescription.getHiRxno());
                return new ElepReviewAndUploadResult()
                        .setSuccess(true)
                        .setPrescriptionId(prescription.getId())
                        .setPharCode(prescription.getPharCode())
                        .setPharName(prescription.getPharName())
                        .setHiRxno(hiRxno)
                        .setLocalStatus(prescription.getLocalStatus())
                        .setMessage("审方通过并已上传医保")
                        .setPatientGuideMessage(ElepPrescriptionConstants.patientGuideAfterUpload(hiRxno));
            }

            if (ElepLocalStatus.SIGNED.equals(status)) {
                ElepFileUploadResult upload = uploadFile(new ElepFileUploadCommand()
                        .setContractBusNo(busNo)
                        .setPrescriptionId(prescription.getId()));
                if (!upload.isSuccess()) {
                    prescription = loadActivePrescription(command.getPrescriptionId());
                    String msg = firstNonEmpty(upload.getMessage(), "上传失败");
                    recordFailure(prescription.getId(), "A0003", msg, operatorId);
                    return new ElepReviewAndUploadResult()
                            .setSuccess(false)
                            .setPrescriptionId(prescription.getId())
                            .setPharCode(prescription.getPharCode())
                            .setPharName(prescription.getPharName())
                            .setLocalStatus(prescription.getLocalStatus())
                            .setFailedStep("A0003")
                            .setMessage(msg);
                }
                prescription = loadActivePrescription(command.getPrescriptionId());
                String hiRxno = firstNonEmpty(upload.getHiRxno(), prescription.getHiRxno());
                return new ElepReviewAndUploadResult()
                        .setSuccess(true)
                        .setPrescriptionId(prescription.getId())
                        .setPharCode(prescription.getPharCode())
                        .setPharName(prescription.getPharName())
                        .setHiRxno(hiRxno)
                        .setLocalStatus(prescription.getLocalStatus())
                        .setMessage("已补传医保")
                        .setPatientGuideMessage(ElepPrescriptionConstants.patientGuideAfterUpload(hiRxno));
            }

            String blocked = "当前状态不可提交医保：" + status;
            recordFailure(prescription.getId(), "REVIEW", blocked, operatorId);
            return new ElepReviewAndUploadResult()
                    .setSuccess(false)
                    .setPrescriptionId(prescription.getId())
                    .setPharCode(prescription.getPharCode())
                    .setPharName(prescription.getPharName())
                    .setLocalStatus(status)
                    .setFailedStep("REVIEW")
                    .setMessage(blocked);
        } catch (BusinessException ex) {
            prescription = loadActivePrescription(command.getPrescriptionId());
            String step = resolveFailedStepFromMessage(ex.getMessage(), prescription.getLocalStatus());
            recordFailure(prescription.getId(), step, ex.getMessage(), operatorId);
            return new ElepReviewAndUploadResult()
                    .setSuccess(false)
                    .setPrescriptionId(prescription.getId())
                    .setPharCode(prescription.getPharCode())
                    .setPharName(prescription.getPharName())
                    .setLocalStatus(prescription.getLocalStatus())
                    .setFailedStep(step)
                    .setMessage(ex.getMessage());
        }
    }

    /**
     * 按异常文案与当前状态粗分失败步骤，便于药房提示。
     */
    private static String resolveFailedStepFromMessage(String message, String localStatus) {
        String text = message == null ? "" : message;
        if (text.contains("审方") || text.contains("药师")) {
            return "REVIEW";
        }
        if (text.contains("PDF") || text.contains("处方单")) {
            return "PDF";
        }
        if (text.contains("签名") || text.contains("A0002")) {
            return "A0002";
        }
        if (text.contains("上传") || text.contains("A0003")) {
            return "A0003";
        }
        if (ElepLocalStatus.DRAFT.equals(localStatus) || ElepLocalStatus.FAILED.equals(localStatus)) {
            return "A0001";
        }
        if (ElepLocalStatus.PRE_CHECKED.equals(localStatus)) {
            return "PDF";
        }
        if (ElepLocalStatus.SIGNED.equals(localStatus)) {
            return "A0003";
        }
        return "A0001";
    }

    @Override
    public ElepPreCheckResult preCheck(ElepPreCheckCommand command) {
        validateBusNo(command.getContractBusNo());
        // Gate：必须先保存草稿；禁止前端直传完整 A0001 跳过审方
        if (command.getPrescriptionId() == null) {
            throw new BusinessException("ELEP_RX_ID_REQUIRED", "请先保存草稿并完成审方后再预核验");
        }
        Long operatorId = operatorResolver.requireOperatorId();
        YbElepPrescription prescription = loadActivePrescription(command.getPrescriptionId());
        if (!ElepLocalStatus.DRAFT.equals(prescription.getLocalStatus())
                && !ElepLocalStatus.FAILED.equals(prescription.getLocalStatus())) {
            throw new BusinessException("ELEP_STATUS_INVALID", "仅草稿或失败状态可预核验");
        }
        // Gate：3-03 上传门禁，未审方不得出站 A0001
        if (isEmpty(prescription.getPharCode()) || prescription.getReviewedAt() == null) {
            throw new BusinessException("ELEP_REVIEW_REQUIRED", "请先由院内医保药师审方后再预核验");
        }
        rejectIfPharmacistSameAsPrescriber(prescription, prescription.getPharCode());
        // Pre：刷新挂号 map(11) 与定点机构，慢病仍只用挂号号
        ElepEncounterContextResult context = encounterContextAccess.load(new ElepEncounterContextQuery()
                .setEncounterId(prescription.getEncounterId())
                .setPatientId(prescription.getPatientId())
                .setContractBusNo(command.getContractBusNo()));
        if (!context.isAllowed()) {
            throw new BusinessException("ELEP_CONTEXT_BLOCKED", context.getBlockReason());
        }
        YbElepPrescriptionSnapshot snapshot = loadSnapshot(prescription.getId());
        if (isEmpty(snapshot.getUploadRequestJson())) {
            throw new BusinessException("ELEP_SNAPSHOT_REQUIRED", "缺少草稿快照，请先保存");
        }
        JSONObject draftBody = JSONObject.parseObject(snapshot.getUploadRequestJson());
        JSONObject body = a0001BodyAssembler.refreshForPreCheck(prescription, context, draftBody);
        ElepPlatformInvokeResult response = a0001Invoker.invoke(
                command.getContractBusNo(), body, context.getInsuplcAdmdvs());
        boolean success = response.isSuccess();
        uploadLogWriter.write(
                prescription.getId(),
                ElepOpCode.A0001,
                body,
                response,
                success,
                failLogMessage(success, response),
                operatorId);
        if (!success) {
            prescription.setLocalStatus(ElepLocalStatus.FAILED);
            applyFailureFields(prescription, "A0001", response.getMessage());
            prescription.setUpdatedAt(LocalDateTime.now());
            prescription.setUpdatedBy(operatorId);
            prescriptionRepository.save(prescription);
            return new ElepPreCheckResult().setSuccess(false).setMessage(response.getMessage());
        }
        JSONObject output = JSON.parseObject(response.getBodyJson());
        String rxTraceCode = jsonString(output, "rxTraceCode");
        String hiRxno = jsonString(output, "hiRxno");
        prescription.setRxTraceCode(rxTraceCode);
        if (isNotEmpty(hiRxno)) {
            prescription.setHiRxno(hiRxno);
        }
        clearFailureFields(prescription);
        prescription.setLocalStatus(ElepLocalStatus.PRE_CHECKED);
        prescription.setUpdatedAt(LocalDateTime.now());
        prescription.setUpdatedBy(operatorId);
        prescriptionRepository.save(prescription);
        saveSnapshot(prescription.getId(), body, response.getBodyJson(), null, null, operatorId);
        // 预核验后带回追溯码：作废旧签名并重绘（含审方药师 + rxTraceCode）
        clearPdfArtifacts(prescription.getId(), operatorId);
        String pdfFilePath = doGeneratePdf(
                command.getContractBusNo(),
                prescription,
                command.getPdfInput() != null ? command.getPdfInput() : new ElepPdfInput(),
                operatorId);
        return new ElepPreCheckResult()
                .setSuccess(true)
                .setPrescriptionId(prescription.getId())
                .setHospRxno(prescription.getHospRxno())
                .setRxTraceCode(rxTraceCode)
                .setHiRxno(hiRxno)
                .setPdfFilePath(pdfFilePath)
                .setMessage("预核验成功");
    }

    @Override
    public ElepFileUploadResult uploadFile(ElepFileUploadCommand command) {
        validateBusNo(command.getContractBusNo());
        if (command.getPrescriptionId() == null) {
            throw new BusinessException("ELEP_RX_ID_REQUIRED", "prescriptionId 不能为空");
        }
        Long operatorId = operatorResolver.requireOperatorId();
        YbElepPrescription prescription = prescriptionRepository.findById(command.getPrescriptionId())
                .filter(rx -> !Boolean.TRUE.equals(rx.getIsDeleted()))
                .orElseThrow(() -> new BusinessException("ELEP_RX_NOT_FOUND", "电子处方不存在"));
        if (!ElepLocalStatus.SIGNED.equals(prescription.getLocalStatus())) {
            throw new BusinessException("ELEP_STATUS_INVALID", "请先完成 A0002 签名后再上传");
        }
        YbElepPrescriptionSnapshot snapshot = loadSnapshot(prescription.getId());
        ElepContractConfig config = requireConfig(command.getContractBusNo());
        JSONObject body = buildUploadBody(command, config, prescription, snapshot);
        ElepPlatformInvokeResult response = a0003Invoker.invoke(command.getContractBusNo(), body);
        boolean success = response.isSuccess();
        uploadLogWriter.write(
                prescription.getId(),
                ElepOpCode.A0003,
                body,
                response,
                success,
                failLogMessage(success, response),
                operatorId);
        if (!success) {
            prescription.setLocalStatus(ElepLocalStatus.FAILED);
            applyFailureFields(prescription, "A0003", response.getMessage());
            prescription.setUpdatedAt(LocalDateTime.now());
            prescription.setUpdatedBy(operatorId);
            prescriptionRepository.save(prescription);
            return new ElepFileUploadResult().setSuccess(false).setMessage(response.getMessage());
        }
        JSONObject output = JSON.parseObject(response.getBodyJson());
        String hiRxno = jsonString(output, "hiRxno");
        prescription.setHiRxno(hiRxno);
        if (output != null) {
            prescription.setRxStasCodg(output.getString("rxStasCodg"));
        }
        enrichPrescriptionSummary(prescription, body);
        clearFailureFields(prescription);
        prescription.setLocalStatus(ElepLocalStatus.UPLOADED);
        prescription.setUpdatedAt(LocalDateTime.now());
        prescription.setUpdatedBy(operatorId);
        prescriptionRepository.save(prescription);
        updateSnapshotConfirmJson(prescription.getId(), response.getBodyJson(), operatorId);
        return new ElepFileUploadResult()
                .setSuccess(true)
                .setPrescriptionId(prescription.getId())
                .setHiRxno(hiRxno)
                .setRxStasCodg(prescription.getRxStasCodg())
                .setMessage("上传成功");
    }

    @Override
    public ElepPdfGenerateResult generatePdf(ElepPdfGenerateCommand command) {
        validateBusNo(command.getContractBusNo());
        if (command.getPrescriptionId() == null) {
            throw new BusinessException("ELEP_RX_ID_REQUIRED", "prescriptionId 不能为空");
        }
        Long operatorId = operatorResolver.requireOperatorId();
        YbElepPrescription prescription = loadActivePrescription(command.getPrescriptionId());
        String status = prescription.getLocalStatus();
        if (!ElepLocalStatus.DRAFT.equals(status)
                && !ElepLocalStatus.FAILED.equals(status)
                && !ElepLocalStatus.PRE_CHECKED.equals(status)) {
            throw new BusinessException("ELEP_STATUS_INVALID", "当前状态不可生成处方单");
        }
        // 重新生成前清掉旧签名响应，输出无签名域空白处方单
        clearPdfArtifacts(prescription.getId(), operatorId);
        String pdfFilePath = doGeneratePdf(
                command.getContractBusNo(),
                prescription,
                command.getPdfInput(),
                operatorId);
        return new ElepPdfGenerateResult()
                .setSuccess(true)
                .setPrescriptionId(prescription.getId())
                .setPdfFilePath(pdfFilePath)
                .setMessage("PDF 生成成功");
    }

    @Override
    public ElepPdfDownloadResult downloadPdf(Long prescriptionId) {
        if (prescriptionId == null) {
            throw new BusinessException("ELEP_RX_ID_REQUIRED", "prescriptionId 不能为空");
        }
        YbElepPrescription prescription = loadActivePrescription(prescriptionId);
        YbElepPrescriptionSnapshot snapshot = loadSnapshot(prescriptionId);
        if (isEmpty(snapshot.getPdfFilePath())) {
            throw new BusinessException("ELEP_PDF_REQUIRED", "尚未生成处方单 PDF");
        }
        String pdfBase64 = ElepPdfTemplateService.readPdfBase64(snapshot.getPdfFilePath());
        if (isEmpty(pdfBase64)) {
            throw new BusinessException("ELEP_PDF_READ_FAILED", "读取 PDF 文件失败");
        }
        String fileName = firstNonEmpty(prescription.getHospRxno(), String.valueOf(prescriptionId)) + ".pdf";
        return new ElepPdfDownloadResult()
                .setSuccess(true)
                .setPrescriptionId(prescriptionId)
                .setFileName(fileName)
                .setPdfBase64(pdfBase64)
                .setMessage("OK");
    }

    @Override
    public ElepSignResult sign(ElepSignCommand command) {
        validateBusNo(command.getContractBusNo());
        if (command.getPrescriptionId() == null) {
            throw new BusinessException("ELEP_RX_ID_REQUIRED", "prescriptionId 不能为空");
        }
        Long operatorId = operatorResolver.requireOperatorId();
        YbElepPrescription prescription = loadActivePrescription(command.getPrescriptionId());
        requireStatus(prescription, ElepLocalStatus.PRE_CHECKED);
        YbElepPrescriptionSnapshot snapshot = loadSnapshot(prescription.getId());
        if (isEmpty(snapshot.getPdfFilePath())) {
            throw new BusinessException("ELEP_PDF_REQUIRED", "请先生成 PDF 后再签名");
        }
        if (isEmpty(snapshot.getUploadRequestJson())) {
            throw new BusinessException("ELEP_SNAPSHOT_REQUIRED", "缺少预核验快照");
        }
        ElepContractConfig config = requireConfig(command.getContractBusNo());
        String pdfBase64 = ElepPdfTemplateService.readPdfBase64(snapshot.getPdfFilePath());
        if (isEmpty(pdfBase64)) {
            throw new BusinessException("ELEP_PDF_READ_FAILED", "读取 PDF 文件失败");
        }
        JSONObject body = buildSignBody(command, config, prescription, snapshot, pdfBase64);
        ElepPlatformInvokeResult response = a0002Invoker.invoke(command.getContractBusNo(), body);
        boolean success = response.isSuccess();
        uploadLogWriter.write(
                prescription.getId(),
                ElepOpCode.A0002,
                body,
                response,
                success,
                failLogMessage(success, response),
                operatorId);
        if (!success) {
            prescription.setLocalStatus(ElepLocalStatus.FAILED);
            applyFailureFields(prescription, "A0002", response.getMessage());
            prescription.setUpdatedAt(LocalDateTime.now());
            prescription.setUpdatedBy(operatorId);
            prescriptionRepository.save(prescription);
            return new ElepSignResult().setSuccess(false).setMessage(response.getMessage());
        }
        JSONObject output = JSON.parseObject(response.getBodyJson());
        String rxFile = jsonString(output, "rxFile");
        String signDigest = jsonString(output, "signDigest");
        ElepPdfTemplateService.writeSignedPdf(rxFile, snapshot.getPdfFilePath());
        snapshot.setSignResponseJson(response.getBodyJson());
        snapshot.setUpdatedAt(LocalDateTime.now());
        snapshot.setUpdatedBy(operatorId);
        snapshotRepository.save(snapshot);
        prescription.setLocalStatus(ElepLocalStatus.SIGNED);
        prescription.setUpdatedAt(LocalDateTime.now());
        prescription.setUpdatedBy(operatorId);
        prescriptionRepository.save(prescription);
        return new ElepSignResult()
                .setSuccess(true)
                .setPrescriptionId(prescription.getId())
                .setSignDigest(signDigest)
                .setPdfFilePath(snapshot.getPdfFilePath())
                .setMessage("签名成功");
    }

    @Override
    public com.zxplat.plugin.elep.domain.prescription.result.ElepHisproxyRevokeResult revokeFromHisproxy(
            com.zxplat.plugin.elep.domain.prescription.command.ElepHisproxyRevokeCommand command) {
        if (command.getPrescriptionId() == null) {
            throw new BusinessException("ELEP_RX_ID_REQUIRED", "prescriptionId 不能为空");
        }
        YbElepPrescription prescription = loadActivePrescription(command.getPrescriptionId());
        if (ElepLocalStatus.REVOKED.equals(prescription.getLocalStatus())) {
            throw new BusinessException("ELEP_ALREADY_REVOKED", "电子处方已撤销");
        }
        // 未上传医保：医生撤回「发送给药房审核」，只改本地状态，不出站 A0004
        if (!ElepLocalStatus.UPLOADED.equals(prescription.getLocalStatus())) {
            Long operatorId = operatorResolver.requireOperatorId();
            clearFailureFields(prescription);
            prescription.setLocalStatus(ElepLocalStatus.REVOKED);
            prescription.setUpdatedAt(LocalDateTime.now());
            prescription.setUpdatedBy(operatorId);
            prescriptionRepository.save(prescription);
            clearPdfArtifacts(prescription.getId(), operatorId);
            return new com.zxplat.plugin.elep.domain.prescription.result.ElepHisproxyRevokeResult()
                    .setSuccess(true)
                    .setMessage("已撤销，药房不再处理该方；可重新开方发送")
                    .setPrescriptionId(command.getPrescriptionId());
        }
        UndoDoctor undoDoctor = resolveUndoDoctor(prescription);
        ElepRevokeResult portResult = revoke(
                new ElepRevokeCommand()
                .setContractBusNo(command.getContractBusNo())
                .setPrescriptionId(command.getPrescriptionId())
                .setRevokeReason(command.getRevokeReason())
                .setDrCode(firstNonEmpty(undoDoctor.drCode, resolvePrscDrCode(prescription)))
                .setUndoDrName(firstNonEmpty(
                        undoDoctor.name, prescription.getPrscDrName(), "撤销医师"))
                .setUndoDrCertType(undoDoctor.certType)
                .setUndoDrCertno(undoDoctor.certno)
                .setHiRxno(prescription.getHiRxno())
                .setPlatformBody(command.getPlatformBody()));
        return new com.zxplat.plugin.elep.domain.prescription.result.ElepHisproxyRevokeResult()
                .setSuccess(portResult.isSuccess())
                .setMessage(portResult.getMessage())
                .setPrescriptionId(command.getPrescriptionId());
    }

    @Override
    public ElepUploadResult upload(ElepUploadCommand command) {
        throw new BusinessException("ELEP_USE_BRIDGE", "请使用 preCheck → generatePdf → sign → uploadFile 分步上传");
    }

    @Override
    public com.zxplat.plugin.elep.domain.prescription.result.ElepRevokeResult revoke(
            ElepRevokeCommand command) {
        if (command.getPrescriptionId() == null) {
            throw new BusinessException("ELEP_RX_ID_REQUIRED", "prescriptionId 不能为空");
        }
        Long operatorId = operatorResolver.requireOperatorId();
        YbElepPrescription prescription = loadActivePrescription(command.getPrescriptionId());
        if (ElepLocalStatus.REVOKED.equals(prescription.getLocalStatus())) {
            throw new BusinessException("ELEP_ALREADY_REVOKED", "电子处方已撤销");
        }
        String contractBusNo = firstNonEmpty(
                command.getContractBusNo(), prescription.getContractBusNo());
        validateBusNo(contractBusNo);
        ElepContractConfig config = requireConfig(contractBusNo);
        JSONObject body = buildRevokeBody(command, config, prescription);
        ElepPlatformInvokeResult response = a0004Invoker.invoke(contractBusNo, body);
        boolean success = response.isSuccess();
        uploadLogWriter.write(
                prescription.getId(),
                ElepOpCode.A0004,
                body,
                response,
                success,
                failLogMessage(success, response),
                operatorId);
        if (!success) {
            applyFailureFields(prescription, "A0004", response.getMessage());
            prescription.setUpdatedAt(LocalDateTime.now());
            prescription.setUpdatedBy(operatorId);
            prescriptionRepository.save(prescription);
            return new com.zxplat.plugin.elep.domain.prescription.result.ElepRevokeResult()
                    .setSuccess(false).setMessage(response.getMessage());
        }
        clearFailureFields(prescription);
        prescription.setLocalStatus(ElepLocalStatus.REVOKED);
        prescription.setUpdatedAt(LocalDateTime.now());
        prescription.setUpdatedBy(operatorId);
        prescriptionRepository.save(prescription);
        return new com.zxplat.plugin.elep.domain.prescription.result.ElepRevokeResult()
                .setSuccess(true).setMessage("已向医保撤销，可重新开方发送");
    }

    @Override
    public ElepQueryResult query(ElepQueryCommand command) {
        YbElepPrescription prescription = resolvePrescriptionForQuery(command);
        String contractBusNo = firstNonEmpty(command.getContractBusNo(), prescription.getContractBusNo());
        validateBusNo(contractBusNo);
        ElepContractConfig config = requireConfig(contractBusNo);
        JSONObject body = buildQueryBody(command, config, prescription);
        Long operatorId = operatorResolver.requireOperatorId();
        ElepPlatformInvokeResult response = a0005Invoker.invoke(contractBusNo, body);
        boolean success = response.isSuccess();
        uploadLogWriter.write(
                prescription.getId(),
                ElepOpCode.A0005,
                body,
                response,
                success,
                failLogMessage(success, response),
                operatorId);
        if (!success) {
            return new ElepQueryResult().setSuccess(false).setMessage(response.getMessage());
        }
        JSONObject output = JSON.parseObject(response.getBodyJson());
        boolean refreshLocal = command.getRefreshLocal() == null || command.getRefreshLocal();
        if (refreshLocal) {
            applyPlatformQueryFields(prescription, output, operatorId);
        }
        return new ElepQueryResult()
                .setSuccess(true)
                .setRxStasCodg(jsonString(output, "rxStasCodg"))
                .setRxUsedStasCodg(jsonString(output, "rxUsedStasCodg"))
                .setQueryJson(response.getBodyJson())
                .setMessage("查询成功");
    }

    @Override
    public ElepPlatformQueryResult queryPlatform(ElepPlatformQueryCommand command) {
        ElepQueryResult portResult = query(new ElepQueryCommand()
                .setPrescriptionId(command.getPrescriptionId())
                .setContractId(command.getContractId())
                .setContractBusNo(command.getContractBusNo())
                .setHiRxno(command.getHiRxno())
                .setPlatformBody(command.getPlatformBody())
                .setRefreshLocal(command.getRefreshLocal()));
        return new ElepPlatformQueryResult()
                .setSuccess(portResult.isSuccess())
                .setMessage(portResult.getMessage())
                .setRxStasCodg(portResult.getRxStasCodg())
                .setRxUsedStasCodg(portResult.getRxUsedStasCodg())
                .setPlatformJson(portResult.getQueryJson());
    }

    @Override
    public ElepMedResultResult queryMedResult(ElepMedResultQuery query) {
        if (isEmpty(query.getHiRxno())) {
            throw new BusinessException("ELEP_HI_RXNO_REQUIRED", "hiRxno 不能为空");
        }
        String contractBusNo = query.getContractBusNo();
        if (isEmpty(contractBusNo)) {
            throw new BusinessException("ELEP_BUSNO_REQUIRED", "contractBusNo 不能为空");
        }
        validateBusNo(contractBusNo);
        ElepContractConfig config = requireConfig(contractBusNo);
        JSONObject body;
        if (query.getPlatformBody() != null && !query.getPlatformBody().isEmpty()) {
            body = new JSONObject(query.getPlatformBody());
        } else {
            body = buildMedResultBody(query.getHiRxno(), config);
        }
        ElepPlatformInvokeResult response = a0006Invoker.invoke(contractBusNo, body);
        if (!response.isSuccess()) {
            return new ElepMedResultResult().setSuccess(false).setMessage(response.getMessage());
        }
        return new ElepMedResultResult()
                .setSuccess(true)
                .setMedResultJson(response.getBodyJson())
                .setMessage("查询成功");
    }

    @Override
    public ElepPlatformMedResultResult queryMedResultPlatform(ElepPlatformMedResultQueryCommand command) {
        String hiRxno = command.getHiRxno();
        String contractBusNo = command.getContractBusNo();
        if (command.getPrescriptionId() != null) {
            YbElepPrescription rx = loadActivePrescription(command.getPrescriptionId());
            if (!ElepLocalStatus.UPLOADED.equals(rx.getLocalStatus())) {
                throw new BusinessException("ELEP_STATUS_INVALID", "仅已上传处方可查询取药结果");
            }
            hiRxno = firstNonEmpty(hiRxno, rx.getHiRxno());
            contractBusNo = firstNonEmpty(contractBusNo, rx.getContractBusNo());
        }
        ElepMedResultResult portResult = queryMedResult(new ElepMedResultQuery()
                .setContractId(command.getContractId())
                .setContractBusNo(contractBusNo)
                .setHiRxno(hiRxno)
                .setPlatformBody(command.getPlatformBody()));
        return new ElepPlatformMedResultResult()
                .setSuccess(portResult.isSuccess())
                .setMessage(portResult.getMessage())
                .setMedResultJson(portResult.getMedResultJson());
    }

    /**
     * 当前登录药师门禁投影（药房 UI 禁用审方按钮用）。
     *
     * @return 药师投影
     */
    @Override
    public ElepPharmacistReviewerResult loadCurrentPharmacist() {
        return encounterContextAccess.loadCurrentPharmacist();
    }

    @Override
    public ElepUploadLogListResult listUploadLogs(Long prescriptionId) {
        if (prescriptionId == null) {
            throw new BusinessException("ELEP_RX_ID_REQUIRED", "prescriptionId 不能为空");
        }
        loadActivePrescription(prescriptionId);
        ElepUploadLogListResult result = new ElepUploadLogListResult().setPrescriptionId(prescriptionId);
        for (YbElepUploadLog log : uploadLogRepository.findByPrescriptionIdOrderByCreatedAtDesc(prescriptionId)) {
            result.getItems().add(new ElepUploadLogItem()
                    .setId(log.getId())
                    .setPrescriptionId(log.getPrescriptionId())
                    .setOpCode(log.getOpCode())
                    .setSuccess(log.getSuccess())
                    .setErrorMessage(log.getErrorMessage())
                    .setCreatedAt(log.getCreatedAt())
                    .setCreatedBy(log.getCreatedBy()));
        }
        return result;
    }

    @Override
    public ElepPlatformNotifyResult applyRxChkNotify(java.util.Map<String, Object> payload) {
        return applyPlatformStatusNotify(payload, "审核结果通知");
    }

    @Override
    public ElepPlatformNotifyResult applyRxSetlNotify(java.util.Map<String, Object> payload) {
        return applyPlatformStatusNotify(payload, "取药结果通知");
    }

    /**
     * 按 hiRxno 回写平台状态码（回调入口）。
     *
     * @param payload 通知体
     * @param label   日志用途
     * @return 处理结果
     */
    private ElepPlatformNotifyResult applyPlatformStatusNotify(
            java.util.Map<String, Object> payload, String label) {
        if (payload == null || payload.isEmpty()) {
            return new ElepPlatformNotifyResult().setSuccess(false).setMessage(label + "报文为空");
        }
        Object hiObj = payload.get("hiRxno");
        String hiRxno = hiObj == null ? null : trimToNull(String.valueOf(hiObj));
        if (hiRxno == null) {
            return new ElepPlatformNotifyResult().setSuccess(false).setMessage("缺少 hiRxno");
        }
        YbElepPrescription rx = prescriptionRepository
                .findFirstByHiRxnoAndIsDeletedFalseOrderByUpdatedAtDesc(hiRxno)
                .orElse(null);
        if (rx == null) {
            return new ElepPlatformNotifyResult()
                    .setSuccess(false)
                    .setHiRxno(hiRxno)
                    .setMessage("本地无此医保处方号");
        }
        Object rxStas = payload.get("rxStasCodg");
        Object rxUsed = payload.get("rxUsedStasCodg");
        if (rxStas != null) {
            rx.setRxStasCodg(String.valueOf(rxStas));
        }
        if (rxUsed != null) {
            rx.setRxUsedStasCodg(String.valueOf(rxUsed));
        }
        rx.setPlatformSyncedAt(Instant.now());
        rx.setUpdatedAt(LocalDateTime.now());
        prescriptionRepository.save(rx);
        return new ElepPlatformNotifyResult()
                .setSuccess(true)
                .setPrescriptionId(rx.getId())
                .setHiRxno(hiRxno)
                .setMessage(label + "已回写本地状态");
    }

    @Override
    public ElepCircDrugQueryResult queryCircDrug(String contractBusNo, String keyword) {
        validateBusNo(contractBusNo);
        ElepContractConfig config = requireConfig(contractBusNo);
        JSONObject body = new JSONObject();
        body.put("fixmedinsCode", config.getFixmedinsCode());
        if (isNotEmpty(keyword)) {
            body.put("drugName", keyword.trim());
        }
        ElepPlatformInvokeResult response = circDrugInvoker.invoke(contractBusNo, body);
        if (!response.isSuccess()) {
            return new ElepCircDrugQueryResult()
                    .setSuccess(false)
                    .setMessage(firstNonEmpty(response.getMessage(), "目录查询失败（地方可能未启用）"));
        }
        return new ElepCircDrugQueryResult()
                .setSuccess(true)
                .setCatalogJson(response.getBodyJson())
                .setMessage("查询成功");
    }

    @Override
    public Optional<ElepRxNoSnapshot> findRxNoByPrescription(Long prescriptionGroupId) {
        if (prescriptionGroupId == null) {
            return Optional.empty();
        }
        return prescriptionRepository.findById(prescriptionGroupId)
                .filter(rx -> !Boolean.TRUE.equals(rx.getIsDeleted()))
                .filter(rx -> ElepLocalStatus.UPLOADED.equals(rx.getLocalStatus()))
                .map(this::toRxNoSnapshot);
    }

    @Override
    public Optional<ElepRxNoSnapshot> findRxNoByPrescriptionNo(String prescriptionNo) {
        if (isEmpty(prescriptionNo)) {
            return Optional.empty();
        }
        return prescriptionRepository
                .findByPrescriptionNoAndLocalStatusAndIsDeletedFalse(
                        prescriptionNo.trim(), ElepLocalStatus.UPLOADED)
                .map(this::toRxNoSnapshot);
    }

    @Override
    public List<ElepEncounterPrescriptionItem> listEncounterPrescriptions(ElepEncounterListQuery query) {
        if (query.getEncounterId() == null) {
            return List.of();
        }
        List<ElepEncounterPrescriptionItem> items = new ArrayList<>();
        for (YbElepPrescription rx : prescriptionRepository
                .findByEncounterIdAndIsDeletedFalseOrderByUpdatedAtDesc(query.getEncounterId())) {
            items.add(new ElepEncounterPrescriptionItem()
                    .setPrescriptionId(rx.getId())
                    .setHospRxno(rx.getHospRxno())
                    .setHiRxno(rx.getHiRxno())
                    .setPrescriptionNo(rx.getPrescriptionNo())
                    .setLocalStatus(rx.getLocalStatus())
                    .setMainDiagName(rx.getMainDiagName())
                    .setDrugSummary(rx.getDrugSummary())
                    .setPrscTime(rx.getPrscTime())
                    .setPrscDrName(rx.getPrscDrName()));
        }
        return items;
    }

    /**
     * 药房电子处方管理分页：按租户筛待审/已审，供发药管理入口使用。
     *
     * @param query 关键字、状态、审方范围、分页
     * @return 分页结果
     */
    @Override
    public ElepPharmacyListResult listPharmacyPrescriptions(ElepPharmacyListQuery query) {
        Long tenantId = TenantUtils.getCurrentTenantId();
        int page = Math.max(query.getPage(), 0);
        int pageSize = query.getPageSize();
        if (pageSize <= 0) {
            pageSize = 20;
        }
        if (pageSize > 100) {
            pageSize = 100;
        }
        String keyword = trimToNull(query.getKeyword());
        String localStatus = trimToNull(query.getLocalStatus());
        String reviewScope = normalizeReviewScope(query.getReviewScope());
        Page<YbElepPrescription> pageResult = prescriptionRepository.pageForPharmacy(
                tenantId,
                keyword == null,
                keyword == null ? "" : keyword,
                localStatus == null,
                localStatus == null ? "" : localStatus,
                reviewScope,
                PageRequest.of(page, pageSize, Sort.by(Sort.Direction.DESC, "updatedAt")));
        ElepPharmacyListResult result = new ElepPharmacyListResult()
                .setTotal(pageResult.getTotalElements())
                .setPage(page)
                .setPageSize(pageSize);
        for (YbElepPrescription rx : pageResult.getContent()) {
            result.getItems().add(toPharmacyListItem(rx));
        }
        fillPharmacyBoardCounts(result, tenantId);
        return result;
    }

    /**
     * 填充药房看板计数（与当前筛选项无关，便于一眼看积压）。
     *
     * @param result   列表结果
     * @param tenantId 租户
     */
    private void fillPharmacyBoardCounts(ElepPharmacyListResult result, Long tenantId) {
        result.setPendingReviewCount(prescriptionRepository.countPendingReview(tenantId));
        long failed = 0;
        long processing = 0;
        long uploaded = 0;
        for (Object[] row : prescriptionRepository.countActiveByLocalStatus(tenantId)) {
            String status = row[0] == null ? "" : String.valueOf(row[0]);
            long cnt = row[1] instanceof Number ? ((Number) row[1]).longValue() : 0L;
            if (ElepLocalStatus.FAILED.equals(status)) {
                failed = cnt;
            } else if (ElepLocalStatus.PRE_CHECKED.equals(status) || ElepLocalStatus.SIGNED.equals(status)) {
                processing += cnt;
            } else if (ElepLocalStatus.UPLOADED.equals(status)) {
                uploaded = cnt;
            }
        }
        result.setFailedCount(failed);
        result.setProcessingCount(processing);
        result.setUploadedCount(uploaded);
    }

    /**
     * 已上传方映射为收费挂接用的处方号快照。
     *
     * @param rx 电子处方
     * @return hiRxno 快照
     */
    private ElepRxNoSnapshot toRxNoSnapshot(YbElepPrescription rx) {
        return new ElepRxNoSnapshot()
                .setHiRxno(rx.getHiRxno())
                .setHospRxno(rx.getHospRxno())
                .setLocalStatus(rx.getLocalStatus());
    }

    @Override
    public ElepPatientHistoryResult listPatientHistory(ElepPatientHistoryQuery query) {
        if (query.getPatientId() == null) {
            return new ElepPatientHistoryResult()
                    .setPage(query.getPage())
                    .setPageSize(query.getPageSize());
        }
        int page = Math.max(query.getPage(), 0);
        int pageSize = query.getPageSize();
        if (pageSize <= 0) {
            pageSize = 20;
        }
        Page<YbElepPrescription> pageResult = prescriptionRepository
                .findByPatientIdAndLocalStatusAndIsDeletedFalseOrderByPrscTimeDesc(
                        query.getPatientId(),
                        ElepLocalStatus.UPLOADED,
                        PageRequest.of(page, pageSize));
        ElepPatientHistoryResult result = new ElepPatientHistoryResult()
                .setTotal(pageResult.getTotalElements())
                .setPage(page)
                .setPageSize(pageSize);
        for (YbElepPrescription rx : pageResult.getContent()) {
            if (query.getCurrentEncounterId() != null
                    && query.getCurrentEncounterId().equals(rx.getEncounterId())) {
                continue;
            }
            String deny = ElepPrescriptionContinuationRules.denyReason(rx);
            result.getItems().add(new ElepPatientHistoryItem()
                    .setPrescriptionId(rx.getId())
                    .setHiRxno(rx.getHiRxno())
                    .setHospRxno(rx.getHospRxno())
                    .setLocalStatus(rx.getLocalStatus())
                    .setPrscDrName(rx.getPrscDrName())
                    .setPrscDeptName(rx.getPrscDeptName())
                    .setMainDiagName(rx.getMainDiagName())
                    .setDrugSummary(rx.getDrugSummary())
                    .setPrscTime(rx.getPrscTime())
                    .setCanContinuationRx(deny == null)
                    .setContinuationDenyReason(deny));
        }
        return result;
    }

    @Override
    public ElepHistoryDetail getHistoryDetail(Long prescriptionId) {
        if (prescriptionId == null) {
            throw new BusinessException("ELEP_RX_ID_REQUIRED", "prescriptionId 不能为空");
        }
        YbElepPrescription rx = loadActivePrescription(prescriptionId);
        YbElepPrescriptionSnapshot snapshot = snapshotRepository.findById(prescriptionId).orElse(null);
        return ElepHistoryDetailMapper.toDetail(rx, snapshot);
    }

    @Override
    public ElepPrescriptionDraft cloneToNewEncounter(ElepClonePrescriptionCommand command) {
        return cloneService.clone(command, operatorResolver.requireOperatorId());
    }

    @Override
    public ElepPrescriptionDraft cloneToEncounter(ElepCloneCommand command) {
        return cloneService.clone(new ElepClonePrescriptionCommand()
                .setSourcePrescriptionId(command.getSourcePrescriptionId())
                .setTargetEncounterId(command.getTargetEncounterId())
                .setPatientId(command.getPatientId())
                .setContractId(command.getContractId())
                .setContractBusNo(command.getContractBusNo())
                .setContinuationRx(command.getContinuationRx())
                .setCopyDiagnosis(command.getCopyDiagnosis())
                .setNewHospRxno(command.getNewHospRxno())
                .setMdtrtinfoPatch(command.getMdtrtinfoPatch()),
                operatorResolver.requireOperatorId());
    }

    @Override
    public ElepPrescriptionDraft saveDraft(ElepSaveDraftCommand command) {
        Long operatorId = operatorResolver.requireOperatorId();
        ElepPrescriptionDraft draft = cloneService.saveDraft(command, operatorId);
        // 医生发送给药房即生成处方单（此时尚无审方药师）；审方后再更新 PDF
        YbElepPrescription prescription = loadActivePrescription(draft.getPrescriptionId());
        String busNo = firstNonEmpty(command.getContractBusNo(), prescription.getContractBusNo());
        validateBusNo(busNo);
        String pdfFilePath = doGeneratePdf(busNo, prescription, new ElepPdfInput(), operatorId);
        return draft.setPdfFilePath(pdfFilePath);
    }

    /**
     * 清除本地 PDF 路径与签名响应，强制下一轮重新生成未签名处方单。
     *
     * @param prescriptionId 处方主键
     * @param operatorId     操作人
     */
    private void clearPdfArtifacts(Long prescriptionId, Long operatorId) {
        snapshotRepository.findById(prescriptionId).ifPresent(snapshot -> {
            snapshot.setPdfFilePath(null);
            snapshot.setPdfFileHash(null);
            snapshot.setSignResponseJson(null);
            snapshot.setUpdatedAt(LocalDateTime.now());
            snapshot.setUpdatedBy(operatorId);
            snapshotRepository.save(snapshot);
        });
    }

    /**
     * 解析审方药师：优先命令指定主键，否则当前登录。
     *
     * @param command 审方命令
     * @return 药师投影
     */
    private ElepPharmacistReviewerResult resolveReviewPharmacist(ElepReviewCommand command) {
        if (command != null && command.getReviewerPractitionerId() != null) {
            return encounterContextAccess.loadPharmacist(command.getReviewerPractitionerId());
        }
        return encounterContextAccess.loadCurrentPharmacist();
    }

    /**
     * 处方上缺药师科室码时，按指定/登录药师所属科室回写；仍无 yb_no 则明确提示。
     * <p>已签名但原文缺科室码时回退预核验并清 PDF，须重签。</p>
     *
     * @param prescription             主表（会被保存）
     * @param reviewerPractitionerId   指定药师主键，可空
     */
    private void refreshPharmacistDept(YbElepPrescription prescription, Long reviewerPractitionerId) {
        Long operatorId = operatorResolver.requireOperatorId();
        ElepPharmacistReviewerResult pharmacist = reviewerPractitionerId != null
                ? encounterContextAccess.loadPharmacist(reviewerPractitionerId)
                : encounterContextAccess.loadCurrentPharmacist();
        if (!pharmacist.isAllowed()) {
            throw new BusinessException("ELEP_REVIEWER_BLOCKED", pharmacist.getBlockReason());
        }
        if (isEmpty(pharmacist.getPharDeptCode())) {
            String tip = firstNonEmpty(
                    firstNonEmpty(pharmacist.getPharDeptName(), prescription.getPharDeptName()),
                    "审方药师科室");
            throw new BusinessException(
                    "ELEP_PHAR_DEPT_REQUIRED",
                    tip + "未维护医保编码(yb_no)，请在科室管理中维护后再提交");
        }
        boolean needResign = ElepLocalStatus.SIGNED.equals(prescription.getLocalStatus());
        prescription.setPharDeptCode(pharmacist.getPharDeptCode());
        if (isNotEmpty(pharmacist.getPharDeptName())) {
            prescription.setPharDeptName(pharmacist.getPharDeptName());
        }
        if (needResign) {
            prescription.setLocalStatus(ElepLocalStatus.PRE_CHECKED);
        }
        prescription.setUpdatedAt(LocalDateTime.now());
        prescription.setUpdatedBy(operatorId);
        prescriptionRepository.save(prescription);
        if (needResign) {
            clearPdfArtifacts(prescription.getId(), operatorId);
        }
    }

    /**
     * 写入或更新预核验快照（请求/响应 JSON）。
     *
     * @param prescriptionId 处方主键
     * @param request        出站请求
     * @param responseJson   平台响应
     * @param signJson       签名响应，可空
     * @param confirmJson    上传确认，可空
     * @param operatorId     操作人
     */
    private void saveSnapshot(
            Long prescriptionId,
            JSONObject request,
            String responseJson,
            String signJson,
            String confirmJson,
            Long operatorId) {
        var existing = snapshotRepository.findById(prescriptionId);
        YbElepPrescriptionSnapshot snapshot = existing.orElseGet(YbElepPrescriptionSnapshot::new);
        if (existing.isEmpty()) {
            snapshot.setId(prescriptionId);
            snapshot.markNew();
        }
        snapshot.setTenantId(TenantUtils.getCurrentTenantId());
        snapshot.setUploadRequestJson(request.toJSONString());
        snapshot.setUploadResponseJson(responseJson);
        if (signJson != null) {
            snapshot.setSignResponseJson(signJson);
        }
        if (confirmJson != null) {
            snapshot.setUploadConfirmJson(confirmJson);
        }
        if (snapshot.getCreatedAt() == null) {
            snapshot.setCreatedAt(LocalDateTime.now());
            snapshot.setCreatedBy(operatorId);
        }
        snapshot.setUpdatedAt(LocalDateTime.now());
        snapshot.setUpdatedBy(operatorId);
        snapshot.setIsDeleted(false);
        snapshotRepository.save(snapshot);
    }

    /**
     * 回写 A0003 确认 JSON。
     *
     * @param prescriptionId 处方主键
     * @param confirmJson    平台确认
     * @param operatorId     操作人
     */
    private void updateSnapshotConfirmJson(Long prescriptionId, String confirmJson, Long operatorId) {
        snapshotRepository.findById(prescriptionId).ifPresent(snapshot -> {
            snapshot.setUploadConfirmJson(confirmJson);
            snapshot.setUpdatedAt(LocalDateTime.now());
            snapshot.setUpdatedBy(operatorId);
            snapshotRepository.save(snapshot);
        });
    }

    /**
     * 契约 bus_no 不能为空（密钥只从 elep-contract 取）。
     *
     * @param contractBusNo 契约编号
     */
    private static void validateBusNo(String contractBusNo) {
        if (isEmpty(contractBusNo)) {
            throw new BusinessException("ELEP_BUSNO_REQUIRED", "contractBusNo 不能为空");
        }
    }

    /**
     * 加载未删除的电子处方。
     *
     * @param prescriptionId 主键
     * @return 主表
     */
    private YbElepPrescription loadActivePrescription(Long prescriptionId) {
        return prescriptionRepository.findById(prescriptionId)
                .filter(rx -> !Boolean.TRUE.equals(rx.getIsDeleted()))
                .orElseThrow(() -> new BusinessException("ELEP_RX_NOT_FOUND", "电子处方不存在"));
    }

    /**
     * 加载处方快照。
     *
     * @param prescriptionId 主键
     * @return 快照
     */
    private YbElepPrescriptionSnapshot loadSnapshot(Long prescriptionId) {
        return snapshotRepository.findById(prescriptionId)
                .orElseThrow(() -> new BusinessException("ELEP_SNAPSHOT_NOT_FOUND", "电子处方快照不存在"));
    }

    /**
     * 校验本地状态机，防止跳步签名/上传。
     *
     * @param prescription   主表
     * @param expectedStatus 期望状态 code
     */
    private static void requireStatus(YbElepPrescription prescription, String expectedStatus) {
        if (!expectedStatus.equals(prescription.getLocalStatus())) {
            throw new BusinessException(
                    "ELEP_STATUS_INVALID",
                    "当前状态 " + prescription.getLocalStatus() + " 不允许此操作，期望 " + expectedStatus);
        }
    }

    /**
     * 读取启用中的 elep-contract 段。
     *
     * @param contractBusNo 契约 bus_no
     * @return 配置
     */
    private ElepContractConfig requireConfig(String contractBusNo) {
        ElepContractConfig config = ElepContractConfigLoader.getByBusNo(contractBusNo);
        if (config == null || !config.isEnabled()) {
            throw new BusinessException("ELEP_CONFIG_NOT_FOUND", "未找到电子处方契约配置: " + contractBusNo);
        }
        return config;
    }

    /**
     * OpenPDF 直接绘制处方签并写入快照路径（不依赖 template_path）。
     *
     * @param contractBusNo 契约
     * @param prescription  主表
     * @param pdfInput      填单数据（可稀疏，服务端用快照补齐）
     * @param operatorId    操作人
     * @return 输出文件路径
     */
    private String doGeneratePdf(
            String contractBusNo,
            YbElepPrescription prescription,
            ElepPdfInput pdfInput,
            Long operatorId) {
        ElepContractConfig config = requireConfig(contractBusNo);
        var existing = snapshotRepository.findById(prescription.getId());
        YbElepPrescriptionSnapshot snapshot = existing.orElseGet(YbElepPrescriptionSnapshot::new);
        if (existing.isEmpty()) {
            snapshot.setId(prescription.getId());
            snapshot.markNew();
        }
        ElepPdfInput enriched = ElepPdfInputEnricher.enrich(pdfInput, prescription, snapshot, config);
        String outputPath = ElepPdfPathSupport.buildOutputFilePath(config, prescription.getHospRxno());
        ElepPdfDrawService.drawPrescriptionPdf(outputPath, config.getHospitalSealPath(), enriched);
        snapshot.setTenantId(TenantUtils.getCurrentTenantId());
        snapshot.setPdfFilePath(outputPath);
        if (snapshot.getCreatedAt() == null) {
            snapshot.setCreatedAt(LocalDateTime.now());
            snapshot.setCreatedBy(operatorId);
        }
        snapshot.setUpdatedAt(LocalDateTime.now());
        snapshot.setUpdatedBy(operatorId);
        snapshot.setIsDeleted(false);
        snapshotRepository.save(snapshot);
        return outputPath;
    }

    /**
     * 组装 A0002 签名体；密钥不在此出现。
     * <p>{@code originalValue} 为 3-03 §3.3.4.1 字段 1–20 的 JSON Base64（含 fixmedinsCode），
     * 不得直接塞 A0001 预核验全文。</p>
     */
    private JSONObject buildSignBody(
            ElepSignCommand command,
            ElepContractConfig config,
            YbElepPrescription prescription,
            YbElepPrescriptionSnapshot snapshot,
            String pdfBase64) {
        if (command.getPlatformBody() != null && !command.getPlatformBody().isEmpty()) {
            JSONObject body = new JSONObject(command.getPlatformBody());
            body.remove("prescriptionNo");
            return body;
        }
        if (isEmpty(config.getFixmedinsCode())) {
            throw new BusinessException("ELEP_FIXMEDINS_REQUIRED", "契约未配置 fixmedins_code");
        }
        JSONObject original = buildSignOriginalValue(config, prescription, snapshot);
        rejectIfPharmacistSameAsPrescriber(
                prescription, original.getString("pharCode"), original.getString("drCode"));
        String originalValue = Base64.getEncoder().encodeToString(
                original.toJSONString().getBytes(StandardCharsets.UTF_8));
        JSONObject body = new JSONObject();
        body.put("fixmedinsCode", config.getFixmedinsCode());
        body.put("originalValue", originalValue);
        body.put("originalRxFile", pdfBase64);
        return body;
    }

    /**
     * A0002 originalValue 明文：对齐旧 HIS {@code rxFileUpldReq} / 规范上传入参 1–20。
     */
    private static JSONObject buildSignOriginalValue(
            ElepContractConfig config,
            YbElepPrescription prescription,
            YbElepPrescriptionSnapshot snapshot) {
        JSONObject draft = JSON.parseObject(snapshot.getUploadRequestJson());
        JSONObject mdtrt = draft == null ? null : draft.getJSONObject("mdtrtinfo");
        JSONObject original = new JSONObject();
        original.put("rxTraceCode", firstNonEmpty(prescription.getRxTraceCode(), jsonString(draft, "rxTraceCode")));
        original.put("hiRxno", firstNonEmpty(prescription.getHiRxno(), jsonString(draft, "hiRxno")));
        original.put(
                "mdtrtId",
                firstNonEmpty(
                        prescription.getMdtrtId(),
                        mdtrt == null ? null : mdtrt.getString("mdtrtId")));
        original.put(
                "patnName",
                firstNonEmpty(
                        mdtrt == null ? null : mdtrt.getString("patnName"),
                        draft == null ? null : draft.getString("patnName")));
        original.put(
                "psnCertType",
                firstNonEmpty(
                        mdtrt == null ? null : mdtrt.getString("psnCertType"),
                        firstNonEmpty(
                                draft == null ? null : draft.getString("psnCertType"),
                                ElepPrescriptionConstants.PSN_CERT_TYPE_ID_CARD)));
        original.put(
                "certno",
                firstNonEmpty(
                        mdtrt == null ? null : mdtrt.getString("certno"),
                        firstNonEmpty(
                                draft == null ? null : draft.getString("certno"),
                                draft == null ? null : draft.getString("mdtrtCertNo"))));
        original.put("fixmedinsName", config.getFixmedinsName());
        original.put("fixmedinsCode", config.getFixmedinsCode());
        original.put(
                "drCode",
                mdtrt == null ? null : mdtrt.getString("drCode"));
        original.put(
                "prscDrName",
                firstNonEmpty(
                        prescription.getPrscDrName(),
                        mdtrt == null ? null : mdtrt.getString("prscDrName")));
        original.put("pharDeptName", prescription.getPharDeptName());
        original.put("pharDeptCode", prescription.getPharDeptCode());
        original.put("pharProfttlCodg", prescription.getPharProfttlCodg());
        original.put(
                "pharProfttlName",
                ElepPrescriptionConstants.pharProfttlNameOf(prescription.getPharProfttlCodg()));
        original.put("pharCode", prescription.getPharCode());
        original.put("pharName", prescription.getPharName());
        original.put("pharPracCertNo", prescription.getPharPracCertNo());
        Instant chkTime = prescription.getReviewedAt();
        if (chkTime == null) {
            chkTime = Instant.now();
        }
        original.put(
                "pharChkTime",
                LocalDateTime.ofInstant(chkTime, ZoneId.systemDefault())
                        .format(ElepPrescriptionConstants.PRSC_TIME_FORMATTER));
        return original;
    }

    /**
     * 组装 A0003 上传体：§3.3.4.1 字段 1–20 + rxFile/signDigest。
     * <p>与 A0002 {@code originalValue} 同结构，不可直接复用 A0001 嵌套报文。</p>
     */
    private JSONObject buildUploadBody(
            ElepFileUploadCommand command,
            ElepContractConfig config,
            YbElepPrescription prescription,
            YbElepPrescriptionSnapshot snapshot) {
        if (command.getPlatformBody() != null && !command.getPlatformBody().isEmpty()) {
            return new JSONObject(command.getPlatformBody());
        }
        if (isEmpty(snapshot.getUploadRequestJson())) {
            throw new BusinessException("ELEP_SNAPSHOT_REQUIRED", "缺少预核验快照");
        }
        if (isEmpty(snapshot.getPdfFilePath())) {
            throw new BusinessException("ELEP_PDF_REQUIRED", "缺少签名 PDF");
        }
        String pdfBase64 = ElepPdfTemplateService.readPdfBase64(snapshot.getPdfFilePath());
        if (isEmpty(pdfBase64)) {
            throw new BusinessException("ELEP_PDF_READ_FAILED", "读取 PDF 文件失败");
        }
        if (isEmpty(config.getFixmedinsCode())) {
            throw new BusinessException("ELEP_FIXMEDINS_REQUIRED", "契约未配置 fixmedins_code");
        }
        JSONObject body = buildSignOriginalValue(config, prescription, snapshot);
        requireUploadPatientFields(body);
        rejectIfPharmacistSameAsPrescriber(prescription, body.getString("pharCode"), body.getString("drCode"));
        body.put("rxFile", pdfBase64);
        if (isNotEmpty(snapshot.getSignResponseJson())) {
            JSONObject signOutput = JSON.parseObject(snapshot.getSignResponseJson());
            if (signOutput != null && isNotEmpty(signOutput.getString("signDigest"))) {
                body.put("signDigest", signOutput.getString("signDigest"));
            }
        }
        if (isEmpty(body.getString("signDigest"))) {
            throw new BusinessException("ELEP_SIGN_DIGEST_REQUIRED", "缺少签名摘要，请先完成 A0002");
        }
        return body;
    }

    /**
     * 平台规则：院内审核药师医保码不得等于开方医师医保码。
     */
    private void rejectIfPharmacistSameAsPrescriber(YbElepPrescription prescription, String pharCode) {
        rejectIfPharmacistSameAsPrescriber(prescription, pharCode, resolvePrscDrCode(prescription));
    }

    private void rejectIfPharmacistSameAsPrescriber(
            YbElepPrescription prescription, String pharCode, String drCode) {
        if (isPharmacistSameAsPrescriber(pharCode, drCode)) {
            String phar = trimToNull(pharCode);
            throw new BusinessException(
                    "ELEP_PHAR_SAME_AS_DR",
                    "审核药师不能与开方医师为同一人（医保码 "
                            + phar
                            + "），请改用其他药师账号审方后再上传");
        }
    }

    private boolean isPharmacistSameAsPrescriber(YbElepPrescription prescription, String pharCode) {
        return isPharmacistSameAsPrescriber(pharCode, resolvePrscDrCode(prescription));
    }

    private static boolean isPharmacistSameAsPrescriber(String pharCode, String drCode) {
        String phar = trimToNull(pharCode);
        String dr = trimToNull(drCode);
        return phar != null && dr != null && phar.equalsIgnoreCase(dr);
    }

    /** 从预核验快照 mdtrtinfo.drCode 取开方医师国家医保码。 */
    private String resolvePrscDrCode(YbElepPrescription prescription) {
        if (prescription == null || prescription.getId() == null) {
            return null;
        }
        return snapshotRepository.findById(prescription.getId())
                .map(YbElepPrescriptionSnapshot::getUploadRequestJson)
                .map(json -> {
                    try {
                        JSONObject draft = JSON.parseObject(json);
                        JSONObject mdtrt = draft == null ? null : draft.getJSONObject("mdtrtinfo");
                        return mdtrt == null ? null : trimToNull(mdtrt.getString("drCode"));
                    } catch (Exception e) {
                        return null;
                    }
                })
                .orElse(null);
    }

    /** 上传必填患者三件套：缺则本地拦截，避免平台笼统报错。 */
    private static void requireUploadPatientFields(JSONObject body) {
        List<String> missing = new ArrayList<>();
        if (isEmpty(body.getString("patnName"))) {
            missing.add("patnName");
        }
        if (isEmpty(body.getString("psnCertType"))) {
            missing.add("psnCertType");
        }
        if (isEmpty(body.getString("certno"))) {
            missing.add("certno");
        }
        if (!missing.isEmpty()) {
            throw new BusinessException(
                    "ELEP_UPLOAD_PATIENT_REQUIRED",
                    "上传缺少患者信息: " + String.join(",", missing) + "（请确认预核验快照 mdtrtinfo）");
        }
    }

    /**
     * 组装 A0004 撤销体（对齐 3-03 §3.4：含 undoDrCertType / undoDrCertno / undoTime）。
     *
     * <p>旧版仅组 hiRxno/drCode/undoDrName/undoRea，局端报三字段不能为空（流水号如 52019352329）。</p>
     *
     * @param command      撤销命令
     * @param config       契约
     * @param prescription 主表
     * @return 出站 JSON
     */
    private JSONObject buildRevokeBody(
            com.zxplat.plugin.elep.domain.prescription.command.ElepRevokeCommand command,
            ElepContractConfig config,
            YbElepPrescription prescription) {
        if (command.getPlatformBody() != null && !command.getPlatformBody().isEmpty()) {
            JSONObject body = new JSONObject(command.getPlatformBody());
            enrichRevokeRequiredFields(body, command, prescription);
            return body;
        }
        UndoDoctor undoDoctor = resolveUndoDoctor(prescription);
        String drCode = firstNonEmpty(command.getDrCode(), undoDoctor.drCode, resolvePrscDrCode(prescription));
        String undoDrName = firstNonEmpty(
                command.getUndoDrName(), undoDoctor.name, prescription.getPrscDrName(), "撤销医师");
        if (isEmpty(drCode) || isEmpty(undoDrName)) {
            throw new BusinessException(
                    "ELEP_REVOKE_BODY_REQUIRED",
                    "撤销需提供 platformBody，或当前操作人医保码/姓名（drCode + undoDrName）");
        }
        String hiRxno = firstNonEmpty(command.getHiRxno(), prescription.getHiRxno());
        if (isEmpty(hiRxno)) {
            throw new BusinessException("ELEP_HI_RXNO_REQUIRED", "hiRxno 不能为空");
        }
        String undoDrCertType = firstNonEmpty(
                command.getUndoDrCertType(),
                undoDoctor.certType,
                ElepPrescriptionConstants.PSN_CERT_TYPE_ID_CARD);
        String undoDrCertno = firstNonEmpty(command.getUndoDrCertno(), undoDoctor.certno);
        String undoTime = LocalDateTime.now().format(ElepPrescriptionConstants.PRSC_TIME_FORMATTER);
        requireRevokeDoctorCert(undoDrCertType, undoDrCertno, undoTime);
        JSONObject body = new JSONObject();
        body.put("hiRxno", hiRxno);
        body.put("fixmedinsCode", config.getFixmedinsCode());
        body.put("drCode", drCode);
        body.put("undoDrName", undoDrName);
        body.put("undoDrCertType", undoDrCertType);
        body.put("undoDrCertno", undoDrCertno);
        body.put("undoRea", firstNonEmpty(command.getRevokeReason(), "医生撤销"));
        body.put("undoTime", undoTime);
        return body;
    }

    /** platformBody 路径也补齐证件与时间，避免局端拒收。 */
    private void enrichRevokeRequiredFields(
            JSONObject body,
            ElepRevokeCommand command,
            YbElepPrescription prescription) {
        UndoDoctor undoDoctor = resolveUndoDoctor(prescription);
        if (isEmpty(body.getString("drCode"))) {
            body.put(
                    "drCode",
                    firstNonEmpty(command.getDrCode(), undoDoctor.drCode, resolvePrscDrCode(prescription)));
        }
        if (isEmpty(body.getString("undoDrName"))) {
            body.put(
                    "undoDrName",
                    firstNonEmpty(
                            command.getUndoDrName(),
                            undoDoctor.name,
                            prescription.getPrscDrName(),
                            "撤销医师"));
        }
        if (isEmpty(body.getString("undoDrCertType"))) {
            body.put(
                    "undoDrCertType",
                    firstNonEmpty(
                            command.getUndoDrCertType(),
                            undoDoctor.certType,
                            ElepPrescriptionConstants.PSN_CERT_TYPE_ID_CARD));
        }
        if (isEmpty(body.getString("undoDrCertno"))) {
            body.put(
                    "undoDrCertno",
                    firstNonEmpty(command.getUndoDrCertno(), undoDoctor.certno));
        }
        if (isEmpty(body.getString("undoRea"))) {
            body.put("undoRea", firstNonEmpty(command.getRevokeReason(), "医生撤销"));
        }
        if (isEmpty(body.getString("undoTime"))) {
            body.put(
                    "undoTime",
                    LocalDateTime.now().format(ElepPrescriptionConstants.PRSC_TIME_FORMATTER));
        }
        requireRevokeDoctorCert(
                body.getString("undoDrCertType"),
                body.getString("undoDrCertno"),
                body.getString("undoTime"));
        // 校验后再次写回，避免空串被 normalizeFsiBody 丢掉
        body.put("undoDrCertType", firstNonEmpty(
                body.getString("undoDrCertType"), ElepPrescriptionConstants.PSN_CERT_TYPE_ID_CARD));
        body.put("undoDrCertno", trimToNull(body.getString("undoDrCertno")));
        body.put(
                "undoTime",
                firstNonEmpty(
                        body.getString("undoTime"),
                        LocalDateTime.now().format(ElepPrescriptionConstants.PRSC_TIME_FORMATTER)));
    }

    private static void requireRevokeDoctorCert(String certType, String certno, String undoTime) {
        if (isEmpty(certno)) {
            throw new BusinessException(
                    "ELEP_UNDO_DR_CERT_REQUIRED",
                    "撤销医师证件号码不能为空：请在医务人员档案维护「职业资格证编号」后再撤销"
                            + "（对齐旧 HIS certno；局端 undoDrCertType/undoDrCertno/undoTime 均必填）");
        }
        if (isEmpty(certType)) {
            throw new BusinessException(
                    "ELEP_UNDO_DR_CERT_REQUIRED",
                    "撤销医师证件类型不能为空");
        }
        if (isEmpty(undoTime)) {
            throw new BusinessException(
                    "ELEP_UNDO_TIME_REQUIRED",
                    "撤销时间 undoTime 不能为空");
        }
    }

    /**
     * 撤销医师：当前操作人优先；证件号空时回落开方医师档案（药房代撤场景）。
     * <p>院内无独立身份证字段时，证件号用 {@code phar_prac_cert_no}（职业资格证编号）。</p>
     */
    private UndoDoctor resolveUndoDoctor(YbElepPrescription prescription) {
        UndoDoctor doctor = new UndoDoctor();
        doctor.certType = ElepPrescriptionConstants.PSN_CERT_TYPE_ID_CARD;
        Long userId = operatorResolver.requireOperatorId();
        Practitioner operator = practitionerQueryService.findByUserId(userId);
        if (operator != null) {
            doctor.drCode = trimToNull(operator.getYbNo());
            doctor.name = trimToNull(operator.getName());
            doctor.certno = trimToNull(operator.getPharPracCertNo());
        }
        if (isNotEmpty(doctor.certno)) {
            return doctor;
        }
        String prscName = prescription == null ? null : trimToNull(prescription.getPrscDrName());
        if (prscName == null) {
            return doctor;
        }
        Practitioner prescriber = practitionerQueryService.findFirstByExactNamePreferringPracCert(prscName);
        if (prescriber == null) {
            return doctor;
        }
        if (isEmpty(doctor.drCode)) {
            doctor.drCode = trimToNull(prescriber.getYbNo());
        }
        if (isEmpty(doctor.name)) {
            doctor.name = trimToNull(prescriber.getName());
        }
        doctor.certno = trimToNull(prescriber.getPharPracCertNo());
        return doctor;
    }

    private static final class UndoDoctor {
        private String drCode;
        private String name;
        private String certType;
        private String certno;
    }

    /**
     * 写入最近失败步骤与原文（截断），不改状态机。
     *
     * @param prescriptionId 处方主键
     * @param step           REVIEW / A0001 / PDF / A0002 / A0003 / A0004
     * @param message        失败原文
     * @param operatorId     操作人
     */
    private void recordFailure(Long prescriptionId, String step, String message, Long operatorId) {
        if (prescriptionId == null) {
            return;
        }
        YbElepPrescription rx = loadActivePrescription(prescriptionId);
        applyFailureFields(rx, step, message);
        rx.setUpdatedAt(LocalDateTime.now());
        rx.setUpdatedBy(operatorId);
        prescriptionRepository.save(rx);
    }

    private static void applyFailureFields(YbElepPrescription prescription, String step, String message) {
        prescription.setLastFailedStep(trimToNull(step));
        prescription.setLastErrorMessage(truncateMessage(message));
    }

    private static void clearFailureFields(YbElepPrescription prescription) {
        prescription.setLastFailedStep(null);
        prescription.setLastErrorMessage(null);
    }

    private static String truncateMessage(String message) {
        if (message == null) {
            return null;
        }
        String text = message.trim();
        if (text.isEmpty()) {
            return null;
        }
        if (text.length() <= 1024) {
            return text;
        }
        return text.substring(0, 1024);
    }

    /**
     * 按处方主键定位查询对象。
     *
     * @param command 查询命令
     * @return 主表
     */
    private YbElepPrescription resolvePrescriptionForQuery(ElepQueryCommand command) {
        if (command.getPrescriptionId() != null) {
            return loadActivePrescription(command.getPrescriptionId());
        }
        if (isNotEmpty(command.getHiRxno())) {
            throw new BusinessException("ELEP_RX_ID_REQUIRED", "按 hiRxno 查询需提供 prescriptionId");
        }
        throw new BusinessException("ELEP_RX_ID_REQUIRED", "prescriptionId 不能为空");
    }

    /**
     * 组装 A0005 查询体。
     *
     * @param command      查询命令
     * @param config       契约
     * @param prescription 主表
     * @return 出站 JSON
     */
    private JSONObject buildQueryBody(
            ElepQueryCommand command,
            ElepContractConfig config,
            YbElepPrescription prescription) {
        if (command.getPlatformBody() != null && !command.getPlatformBody().isEmpty()) {
            return new JSONObject(command.getPlatformBody());
        }
        String hiRxno = firstNonEmpty(command.getHiRxno(), prescription.getHiRxno());
        if (isEmpty(hiRxno)) {
            throw new BusinessException("ELEP_HI_RXNO_REQUIRED", "hiRxno 不能为空");
        }
        JSONObject body = new JSONObject();
        body.put("fixmedinsCode", config.getFixmedinsCode());
        body.put("hiRxno", hiRxno);
        return body;
    }

    /**
     * 组装 A0006 取药结果查询体。
     *
     * @param hiRxno 医保处方号
     * @param config 契约
     * @return 出站 JSON
     */
    private static JSONObject buildMedResultBody(String hiRxno, ElepContractConfig config) {
        JSONObject body = new JSONObject();
        body.put("fixmedinsCode", config.getFixmedinsCode());
        body.put("hiRxno", hiRxno);
        return body;
    }

    /**
     * 把 A0005 平台状态码回写本地，不改 HIS。
     *
     * @param prescription 主表
     * @param output       平台输出
     * @param operatorId   操作人
     */
    private void applyPlatformQueryFields(YbElepPrescription prescription, JSONObject output, Long operatorId) {
        if (output == null) {
            return;
        }
        prescription.setRxStasCodg(output.getString("rxStasCodg"));
        prescription.setRxUsedStasCodg(output.getString("rxUsedStasCodg"));
        prescription.setReptFlag(output.getString("reptFlag"));
        if (output.get("maxReptCnt") != null) {
            prescription.setMaxReptCnt(output.getInteger("maxReptCnt"));
        }
        if (output.get("reptdCnt") != null) {
            prescription.setReptdCnt(output.getInteger("reptdCnt"));
        }
        prescription.setRxTypeCode(output.getString("rxTypeCode"));
        Instant valiEnd = parseInstant(output.getString("valiEndTime"));
        if (valiEnd != null) {
            prescription.setValiEndTime(valiEnd);
        }
        prescription.setPlatformSyncedAt(Instant.now());
        prescription.setUpdatedAt(LocalDateTime.now());
        prescription.setUpdatedBy(operatorId);
        prescriptionRepository.save(prescription);
    }

    /**
     * 解析平台时间串为 Instant。
     *
     * @param text ISO 或 yyyy-MM-dd HH:mm:ss
     * @return 瞬时；无法解析则空
     */
    private static Instant parseInstant(String text) {
        if (isEmpty(text)) {
            return null;
        }
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException ignored) {
            // continue
        }
        try {
            return LocalDateTime.parse(text, ElepPrescriptionConstants.PRSC_TIME_FORMATTER)
                    .atZone(ZoneId.systemDefault())
                    .toInstant();
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    /**
     * 上传成功后用报文刷新药品摘要与主诊断。
     *
     * @param prescription 主表
     * @param body         A0003 报文
     */
    private static void enrichPrescriptionSummary(YbElepPrescription prescription, JSONObject body) {
        JSONArray drugLines = body.getJSONArray("rxdrugdetail");
        if (drugLines != null) {
            prescription.setLineCount(drugLines.size());
            StringBuilder summary = new StringBuilder();
            for (int i = 0; i < drugLines.size(); i++) {
                JSONObject line = drugLines.getJSONObject(i);
                if (line == null) {
                    continue;
                }
                if (summary.length() > 0) {
                    summary.append("；");
                }
                String drugName = line.getString("drugName");
                if (drugName == null) {
                    drugName = "";
                }
                summary.append(drugName);
                if (line.get("drugCnt") != null) {
                    summary.append("×").append(line.getString("drugCnt"));
                }
            }
            if (summary.length() > 0) {
                prescription.setDrugSummary(summary.toString());
            }
        }
        JSONObject diseinfo = ElepA0001BodyAssembler.firstDiseinfo(body);
        if (diseinfo != null) {
            prescription.setMainDiagCode(diseinfo.getString("diagCode"));
            prescription.setMainDiagName(diseinfo.getString("diagName"));
        }
        if (prescription.getPrscTime() == null) {
            prescription.setPrscTime(Instant.now());
        }
    }

    /**
     * 主表 → 药房列表行。
     *
     * @param rx 电子处方
     * @return 列表项
     */
    private static ElepPharmacyListItem toPharmacyListItem(YbElepPrescription rx) {
        return new ElepPharmacyListItem()
                .setPrescriptionId(rx.getId())
                .setEncounterId(rx.getEncounterId())
                .setPatientId(rx.getPatientId())
                .setContractBusNo(rx.getContractBusNo())
                .setHospRxno(rx.getHospRxno())
                .setHiRxno(rx.getHiRxno())
                .setLocalStatus(rx.getLocalStatus())
                .setMainDiagName(rx.getMainDiagName())
                .setDrugSummary(rx.getDrugSummary())
                .setPrscTime(rx.getPrscTime())
                .setPrscDrName(rx.getPrscDrName())
                .setPrscDeptName(rx.getPrscDeptName())
                .setPharCode(rx.getPharCode())
                .setPharName(rx.getPharName())
                .setReviewedAt(rx.getReviewedAt())
                .setRxStasCodg(rx.getRxStasCodg())
                .setRxUsedStasCodg(rx.getRxUsedStasCodg())
                .setPlatformSyncedAt(rx.getPlatformSyncedAt())
                .setLastFailedStep(rx.getLastFailedStep())
                .setLastErrorMessage(rx.getLastErrorMessage());
    }

    /**
     * 审方范围归一：非法值按待审方。
     *
     * @param reviewScope 入参
     * @return PENDING / REVIEWED / ALL
     */
    private static String normalizeReviewScope(String reviewScope) {
        String scope = trimToNull(reviewScope);
        if (scope == null) {
            return "PENDING";
        }
        String upper = scope.toUpperCase();
        if ("REVIEWED".equals(upper) || "ALL".equals(upper) || "PENDING".equals(upper)) {
            return upper;
        }
        return "PENDING";
    }

    /**
     * 成功时日志错误字段留空，失败时记下平台提示。
     *
     * @param success  是否成功
     * @param response 平台回执
     * @return 失败原因或 null
     */
    private static String failLogMessage(boolean success, ElepPlatformInvokeResult response) {
        if (success) {
            return null;
        }
        return response.getMessage();
    }

    /**
     * 空 JSON 对象上取字符串字段。
     *
     * @param output 平台输出
     * @param key    字段名
     * @return 值或 null
     */
    private static String jsonString(JSONObject output, String key) {
        if (output == null) {
            return null;
        }
        return output.getString(key);
    }

    /**
     * 取第一个非空字符串。
     *
     * @param first  优先
     * @param second 回落
     * @return 非空或 null
     */
    private static String firstNonEmpty(String first, String second) {
        String left = trimToNull(first);
        if (left != null) {
            return left;
        }
        return trimToNull(second);
    }

    private static String firstNonEmpty(String first, String second, String... rest) {
        String hit = firstNonEmpty(first, second);
        if (hit != null || rest == null) {
            return hit;
        }
        for (String candidate : rest) {
            String value = trimToNull(candidate);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    /**
     * 非空才写入 JSON，避免把空审方码送给平台。
     *
     * @param body  JSON
     * @param key   字段
     * @param value 值
     */
    private static void putIfNotEmpty(JSONObject body, String key, String value) {
        if (isEmpty(value)) {
            return;
        }
        body.put(key, value);
    }
}

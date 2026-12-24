/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.mrms.caserecord.service;

import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.mrms.caserecord.command.RefreshAutoFillCommand;
import com.zxplat.domain.mrms.caserecord.command.SubmitCaseRecordCommand;
import com.zxplat.domain.mrms.caserecord.command.TransitionCaseRecordCommand;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecord;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecordHomepage;
import com.zxplat.domain.mrms.caserecord.entity.HomepageDiagnosis;
import com.zxplat.domain.mrms.caserecord.entity.HomepageProcedure;
import com.zxplat.domain.mrms.caserecord.command.HomepageSaveCommand;
import com.zxplat.domain.mrms.caserecord.repository.CaseRecordHomepageRepository;
import com.zxplat.domain.mrms.caserecord.repository.CaseRecordRepository;
import com.zxplat.domain.mrms.caserecord.support.CaseRecordIdempotentPersistSupport;
import com.zxplat.domain.mrms.caserecord.support.MedcasnoGenerator;
import com.zxplat.domain.share.constants.MrmsErrorCodes;
import com.zxplat.domain.share.enums.CaseRecordStatus;
import com.zxplat.domain.share.enums.CaseRecordTransitionAction;
import com.zxplat.domain.share.enums.HomepageDiagType;
import com.zxplat.domain.share.enums.WorkflowRole;
import com.zxplat.domain.share.events.mrms.caserecord.CaseRecordArchiveRejectedEvent;
import com.zxplat.domain.share.events.mrms.caserecord.CaseRecordArchiveSubmittedEvent;
import com.zxplat.domain.share.events.mrms.caserecord.CaseRecordArchivedEvent;
import com.zxplat.domain.share.events.mrms.caserecord.CaseRecordCreatedEvent;
import com.zxplat.domain.share.events.mrms.caserecord.CaseRecordReceivedEvent;
import com.zxplat.domain.share.events.mrms.caserecord.CaseRecordReturnedEvent;
import com.zxplat.domain.share.events.mrms.caserecord.CaseRecordSubmittedEvent;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.exception.EntityNotFoundException;
import com.zxplat.framework.core.domain.event.IDomainEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 病案主档（{@code mrms_case_record}）聚合写侧领域服务。
 *
 * <p>职责：幂等建档并发病案号、入院登记 bootstrap、首页保存、取消入院回收病案号、
 * 自动取值、医生提交、工作流状态迁移与领域事件发布。</p>
 * <p>不变量：状态迁移委托聚合根 {@link CaseRecord}；持久化先于 {@code publish} 领域事件；
 * {@code medcasno} 在建档时由 {@link MedcasnoGenerator} 写入；取消入院（登记侧已过门禁）时
 * 一律清号软删并 {@link MedcasnoGenerator#releaseIfTip}，不区分是否保存过首页。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CaseRecordDomainService {

    private final CaseRecordRepository caseRecordRepository;
    private final CaseRecordHomepageRepository homepageRepository;
    private final CaseRecordHomepageDomainService caseRecordHomepageDomainService;
    private final CaseRecordIdempotentPersistSupport idempotentPersistSupport;
    private final MedcasnoGenerator medcasnoGenerator;
    /** 有效住院次数（排除取消/删除/未办结申请）。 */
    private final EncounterQueryService encounterQueryService;
    private final IDomainEventPublisher domainEventPublisher;

    /**
     * 幂等建档：同租户同就诊已存在则直接返回；新建后立即发号（与住院号同生命周期）。
     *
     * <p>并发打开首页（仅 encounterId）时两请求可能同时「未见主档」；后到者撞
     * {@code uk_mrms_case_encounter} 后回读胜出方行，避免整事务 aborted。
     * 已存在但历史缺号时补发号（幂等）。</p>
     *
     * @param tenantId 租户
     * @param patientId 患者
     * @param encounterId 就诊
     * @param operatorId 操作人
     * @return 新建或已存在的病案主档
     */
    @Transactional(rollbackFor = Exception.class)
    public CaseRecord createIfAbsent(Long tenantId, Long patientId, Long encounterId, Long operatorId) {
        // Pre：同就诊已建档则幂等返回（历史缺号则补发）
        Optional<CaseRecord> existing = caseRecordRepository
                .findByTenantIdAndEncounterIdAndIsDeletedFalse(tenantId, encounterId);
        if (existing.isPresent()) {
            CaseRecord present = existing.get();
            // 存量主档可能仍空号：补发后返回，避免久住无号
            this.ensureMedcasnoAssigned(present, operatorId);
            return present;
        }
        // Cmd：初始化聚合根（病案号稍后发号）与住院次
        CaseRecord record = new CaseRecord();
        // Asm：有效历史 IMP +1；排除当前就诊、取消/删除/PLANNED（与登记弹窗同口径）
        int iptCnt = encounterQueryService.resolveNextInpatientAdmissionCount(
                Collections.singletonList(patientId), encounterId);
        record.initNewRecord(
                tenantId,
                patientId,
                encounterId,
                null,
                iptCnt,
                operatorId);
        CaseRecord saved;
        try {
            // 独立事务 flush：并发撞 uk_mrms_case_encounter 时仅新建事务回滚
            saved = idempotentPersistSupport.insertCaseRecordNew(record);
        } catch (DataIntegrityViolationException integrityViolationException) {
            // 另一事务已插入同就诊主档：回读；若仍空则非预期唯一键，原样抛出
            Optional<CaseRecord> raced = caseRecordRepository
                    .findByTenantIdAndEncounterIdAndIsDeletedFalse(tenantId, encounterId);
            if (raced.isPresent()) {
                CaseRecord racedRecord = raced.get();
                this.ensureMedcasnoAssigned(racedRecord, operatorId);
                return racedRecord;
            }
            throw integrityViolationException;
        }
        // Cmd：建档即发号（取消入院时可回收尖端）
        this.ensureMedcasnoAssigned(saved, operatorId);
        // 发布建档事件供 bootstrap/质控订阅（仅真正插入方发布；此时 medcasno 已非空）
        domainEventPublisher.publish(new CaseRecordCreatedEvent(
                saved.getId(),
                saved.getTenantId(),
                operatorId,
                saved.getPatientId(),
                saved.getEncounterId(),
                saved.getMedcasno()));
        return saved;
    }

    /**
     * 入院登记 bootstrap：幂等建档（含发号）+ 懒创建首页；新建时全量 HIS 自动取值并刷新列表冗余。
     *
     * <p>主触发：住院登记提交 IF-IP-REG-03（与住院号同时机）；款台 IF-IP-REG-10 补录；
     * 医生打开/保存首页；首次分床/入科、出院医嘱兜底。autoFill 空值不挤已有非空。</p>
     *
     * @param tenantId 租户
     * @param patientId 患者
     * @param encounterId 就诊
     * @param operatorId 操作人
     * @return 病案主档主键
     */
    @Transactional(rollbackFor = Exception.class)
    public Long bootstrapIfAbsent(Long tenantId, Long patientId, Long encounterId, Long operatorId) {
        // Pre：判断是否新建（createIfAbsent 幂等返回后无法再区分）
        boolean isNew = findByEncounterId(tenantId, encounterId).isEmpty();
        CaseRecord record = createIfAbsent(tenantId, patientId, encounterId, operatorId);
        // Cmd：懒创建首页
        caseRecordHomepageDomainService.ensureHomepage(record.getId(), record.getTenantId(), operatorId);
        // 新建病案时全量自动取值（失败不阻断 bootstrap）
        if (isNew) {
            runBootstrapAutoFill(record, operatorId);
        }
        return record.getId();
    }

    /**
     * 按主键加载病案主档，不存在时抛 {@link EntityNotFoundException}。
     *
     * @param caseRecordId 病案主档主键
     * @return 未软删的病案主档
     */
    public CaseRecord requireById(Long caseRecordId) {
        return caseRecordRepository.findByIdAndIsDeletedFalse(caseRecordId)
                .orElseThrow(() -> new EntityNotFoundException("病案主档", caseRecordId));
    }

    /**
     * 按租户与就诊查找病案主档（幂等建档判重）。
     *
     * @param tenantId 租户
     * @param encounterId 就诊
     * @return 存在则 Optional 含实体，否则 empty
     */
    public Optional<CaseRecord> findByEncounterId(Long tenantId, Long encounterId) {
        return caseRecordRepository.findByTenantIdAndEncounterIdAndIsDeletedFalse(tenantId, encounterId);
    }

    /**
     * 按租户 + 就诊主键集合批量加载未删除主档（登记队列归档门禁 enrich）。
     *
     * <p>供住院登记队列一次查出本页就诊对应病案，避免逐行查档；无主档就诊不出现在结果中。</p>
     *
     * @param tenantId     租户
     * @param encounterIds 就诊主键集合；空则空列表
     * @return 命中的主档；无档就诊不在结果中
     */
    public List<CaseRecord> listByEncounterIds(Long tenantId, Collection<Long> encounterIds) {
        // Gate：缺租户或空集合无法查档，直接空列表
        if (tenantId == null || encounterIds == null || encounterIds.isEmpty()) {
            return Collections.emptyList();
        }
        return caseRecordRepository.findByTenantIdAndEncounterIdInAndIsDeletedFalse(
                tenantId, encounterIds);
    }

    /**
     * 医生保存首页：缺号则兜底发号，再委托首页写侧并刷新列表冗余。
     *
     * <p>不打「已保存」标：取消入院能否回收号由登记侧门禁决定，与是否保存过首页无关。</p>
     *
     * @param command 首页保存命令
     * @return 保存后的首页
     */
    @Transactional(rollbackFor = Exception.class)
    public CaseRecordHomepage saveHomepage(HomepageSaveCommand command) {
        // Pre：加载主档并断言医生可编辑（含已归档）
        CaseRecord record = requireById(command.getCaseRecordId());
        record.assertEditableByDoctor();
        // 已归档冻结时先解冻，否则首页保存会被冻结拦住
        caseRecordHomepageDomainService.unfreeze(command.getCaseRecordId(), command.getOperatorId());
        // Cmd：历史缺号兜底发号（主路径已在建档发号）
        this.ensureMedcasnoAssigned(record, command.getOperatorId());
        // Cmd：首页写侧保存
        CaseRecordHomepage homepage = caseRecordHomepageDomainService.save(command);
        // Cmd：持久化主档冗余摘要（姓名/科别/主诊等）
        refreshSummary(record, homepage);
        return homepage;
    }

    /**
     * 取消住院登记后回收病案号：清号软删主档，并尝试回退流水尖端。
     *
     * <p>调用方须已通过取消入院业务门禁；能取消则一律回收，不区分是否保存过首页。
     * 无主档幂等 no-op。</p>
     *
     * @param tenantId    租户
     * @param encounterId 已取消的住院就诊
     * @param operatorId  取消操作人
     */
    @Transactional(rollbackFor = Exception.class)
    public void releaseUnusedOnAdmissionCancelled(Long tenantId, Long encounterId, Long operatorId) {
        // Gate：缺键无法定位主档
        if (tenantId == null || encounterId == null) {
            return;
        }
        // Pre：无档则无需回收
        Optional<CaseRecord> existing = caseRecordRepository
                .findByTenantIdAndEncounterIdAndIsDeletedFalse(tenantId, encounterId);
        if (existing.isEmpty()) {
            return;
        }
        CaseRecord record = existing.get();
        String medcasno = trimToNull(record.getMedcasno());
        Long recordTenantId = record.getTenantId();
        // Cmd：清号并软删主档（释放 uk_mrms_case_medcasno / uk_mrms_case_encounter）
        record.clearMedcasnoAndSoftDeleteForUnusedCancel(operatorId);
        caseRecordRepository.save(record);
        // Cmd：仅尖端可回退 last_seq，避免流水空洞
        if (medcasno != null) {
            medcasnoGenerator.releaseIfTip(recordTenantId, medcasno);
        }
    }

    /**
     * 从 HIS 快照刷新首页指定分区并同步主档冗余。
     *
     * @param command 含 caseRecordId、sections、forceOverwrite
     * @return 合并后的首页
     */
    @Transactional(rollbackFor = Exception.class)
    public CaseRecordHomepage refreshAutoFill(RefreshAutoFillCommand command) {
        // Pre：主档可编辑；已归档先解冻再导入
        CaseRecord record = requireById(command.getCaseRecordId());
        record.assertEditableByDoctor();
        caseRecordHomepageDomainService.unfreeze(command.getCaseRecordId(), command.getOperatorId());
        CaseRecordHomepage homepage = requireHomepage(command.getCaseRecordId());
        homepage.assertEditable();
        // Cmd：跨聚合读 HIS 并合并到首页
        CaseRecordHomepage merged = caseRecordHomepageDomainService.mergeAutoFillFromHis(
                record,
                command.getSections(),
                command.isForceOverwrite(),
                command.getOperatorId());
        refreshSummary(record, merged);
        return merged;
    }

    /**
     * 医生提交病案归档审批：草稿或已归档进入待审；待审中再次提交保持待审。
     *
     * @param command 含 caseRecordId 与 operatorId
     * @return 提交后的主档
     */
    @Transactional(rollbackFor = Exception.class)
    public CaseRecord submit(SubmitCaseRecordCommand command) {
        return submitArchive(command);
    }

    /**
     * 提交归档审批（权威写入口）。
     *
     * @param command 含 caseRecordId 与 operatorId
     * @return 提交后的主档
     */
    @Transactional(rollbackFor = Exception.class)
    public CaseRecord submitArchive(SubmitCaseRecordCommand command) {
        // Pre：主档可编辑且首页满足提交校验
        CaseRecord record = requireById(command.getCaseRecordId());
        record.assertEditableByDoctor();
        this.ensureMedcasnoAssigned(record, command.getOperatorId());
        caseRecordHomepageDomainService.unfreeze(command.getCaseRecordId(), command.getOperatorId());
        CaseRecordHomepage homepage = requireHomepage(command.getCaseRecordId());
        List<HomepageDiagnosis> diagnoses = caseRecordHomepageDomainService.listDiagnoses(command.getCaseRecordId());
        List<HomepageProcedure> procedures =
                caseRecordHomepageDomainService.listProcedures(command.getCaseRecordId());
        // Gate：全量必填（住院信息/附页 Wave1 + 诊断手术业务必填，含病理损伤成对与主手术）
        homepage.assertReadyToSubmit(diagnoses, procedures);
        // Cmd：草稿或已归档进入待审；待审再次提交只刷新提交人与时间
        record.submitArchive(command.getOperatorId());
        CaseRecord saved = caseRecordRepository.save(record);
        domainEventPublisher.publish(new CaseRecordArchiveSubmittedEvent(
                saved.getId(),
                saved.getTenantId(),
                command.getOperatorId(),
                saved.getEncounterId(),
                saved.getPatientId(),
                java.time.LocalDateTime.now()));
        return saved;
    }

    /**
     * 病案管理员同意归档：PENDING_ARCHIVE → ARCHIVED，冻结首页（不升 version_no）。
     *
     * @param caseRecordId 病案
     * @param operatorId 审批人
     * @param qualityGradeCode 可选质量等级
     * @return 归档后主档
     */
    @Transactional(rollbackFor = Exception.class)
    public CaseRecord approveArchive(Long caseRecordId, Long operatorId, String qualityGradeCode) {
        CaseRecord record = requireById(caseRecordId);
        record.approveArchive(operatorId, qualityGradeCode);
        CaseRecord saved = caseRecordRepository.save(record);
        caseRecordHomepageDomainService.freeze(caseRecordId, operatorId);
        domainEventPublisher.publish(new CaseRecordArchivedEvent(
                saved.getId(),
                saved.getTenantId(),
                operatorId,
                saved.getEncounterId(),
                saved.getPatientId(),
                saved.getArchivedAt()));
        return saved;
    }

    /**
     * 病案管理员驳回归档：PENDING_ARCHIVE → DRAFT。
     *
     * @param caseRecordId 病案
     * @param rejectReason 驳回原因
     * @param operatorId 审批人
     * @return 驳回后主档
     */
    @Transactional(rollbackFor = Exception.class)
    public CaseRecord rejectArchive(Long caseRecordId, String rejectReason, Long operatorId) {
        CaseRecord record = requireById(caseRecordId);
        record.rejectArchive(rejectReason, operatorId);
        CaseRecord saved = caseRecordRepository.save(record);
        domainEventPublisher.publish(new CaseRecordArchiveRejectedEvent(
                saved.getId(),
                saved.getTenantId(),
                operatorId,
                saved.getReturnReason()));
        return saved;
    }

    /**
     * 病案室工作流状态迁移。
     *
     * <p>主档仅归档三态。{@code RECEIVE}/{@code RETURN}/{@code START_QC}/{@code UNARCHIVE} 由实体拒绝。
     * 推荐新代码走 {@link #submitArchive}/{@link #approveArchive}/{@link #rejectArchive}。</p>
     *
     * @param command 迁移动作、角色、原因与操作人
     * @return 迁移后的主档
     */
    @Transactional(rollbackFor = Exception.class)
    public CaseRecord transition(TransitionCaseRecordCommand command) {
        // Pre：加载主档
        CaseRecord record = requireById(command.getCaseRecordId());
        String reason = command.getReturnReason();
        if (command.getAction() == CaseRecordTransitionAction.UNARCHIVE) {
            reason = command.getUnarchiveReason();
        }
        // Cmd：实体 Gate（质控相关动作直接拒绝）
        record.applyTransition(
                command.getAction(),
                command.getRole(),
                reason,
                command.getOperatorId());
        // 归档：写入归档元数据并冻结首页
        if (command.getAction() == CaseRecordTransitionAction.ARCHIVE) {
            record.applyArchiveMetadata(command.getOperatorId(), command.getQualityGradeCode());
            caseRecordHomepageDomainService.freeze(command.getCaseRecordId(), command.getOperatorId());
        }
        // 持久化先于事件发布
        CaseRecord saved = caseRecordRepository.save(record);
        publishTransitionEvent(saved, command);
        return saved;
    }

    /**
     * 从首页刷新主档列表冗余字段并持久化。
     *
     * @param record 病案主档
     * @param homepage 首页
     * @return 保存后的主档
     */
    @Transactional(rollbackFor = Exception.class)
    public CaseRecord refreshSummary(CaseRecord record, CaseRecordHomepage homepage) {
        // Cmd：从首页冗余字段回写主档列表摘要（主诊断名由读侧解析）
        record.refreshSummaryFrom(homepage, resolveMainDiagName(record.getId()));
        // 持久化主档冗余列
        return caseRecordRepository.save(record);
    }

    /**
     * 病案号为空时发号并持久化主档（已有号则幂等跳过；建档主路径与保存/提交兜底共用）。
     *
     * @param record     病案主档
     * @param operatorId 操作人
     */
    private void ensureMedcasnoAssigned(CaseRecord record, Long operatorId) {
        // 已有病案号：不再发号，避免改号
        if (trimToNull(record.getMedcasno()) != null) {
            return;
        }
        // Cmd：按年流水生成 CR+yyMM+#### 并写回主档
        String medcasno = medcasnoGenerator.nextMedcasno(record.getTenantId());
        record.assignMedcasnoIfAbsent(medcasno, operatorId);
        caseRecordRepository.save(record);
    }

    /**
     * 按迁移动作发布对应领域事件（接收/退回/归档）。
     *
     * @param saved 已持久化的主档
     * @param command 迁移动作与操作人
     */
    private void publishTransitionEvent(CaseRecord saved, TransitionCaseRecordCommand command) {
        // 接收：通知下游开始病案室流程
        if (command.getAction() == CaseRecordTransitionAction.RECEIVE) {
            domainEventPublisher.publish(new CaseRecordReceivedEvent(
                    saved.getId(),
                    saved.getTenantId(),
                    command.getOperatorId(),
                    saved.getEncounterId()));
            return;
        }
        // 退回：携带退回原因供医生端展示
        if (command.getAction() == CaseRecordTransitionAction.RETURN) {
            domainEventPublisher.publish(new CaseRecordReturnedEvent(
                    saved.getId(),
                    saved.getTenantId(),
                    command.getOperatorId(),
                    saved.getEncounterId(),
                    saved.getReturnReason()));
            return;
        }
        // 归档：携带患者与归档时间供 4401/统计订阅
        if (command.getAction() == CaseRecordTransitionAction.ARCHIVE) {
            domainEventPublisher.publish(new CaseRecordArchivedEvent(
                    saved.getId(),
                    saved.getTenantId(),
                    command.getOperatorId(),
                    saved.getEncounterId(),
                    saved.getPatientId(),
                    saved.getArchivedAt()));
        }
    }

    /**
     * 4401 成功后隐性推进：将病案推到已归档并冻结首页（自动管理病案，用户无感）。
     *
     * <p>仅走归档三态：{@code DRAFT}→submitArchive→{@code PENDING_ARCHIVE}→approveArchive→{@code ARCHIVED}。</p>
     *
     * @param caseRecordId 病案主档主键
     * @param operatorId 操作人（与现有迁移口径一致）
     * @return 推进后的主档
     */
    @Transactional(rollbackFor = Exception.class)
    public CaseRecord ensureArchivedAndFrozenForUpload(Long caseRecordId, Long operatorId) {
        CaseRecord record = requireById(caseRecordId);
        // 已归档：仅确保首页冻结
        if (record.getStatusEnum() == CaseRecordStatus.ARCHIVED) {
            caseRecordHomepageDomainService.freeze(caseRecordId, operatorId);
            return requireById(caseRecordId);
        }
        // 草稿：先提交归档审批
        if (record.getStatusEnum() == CaseRecordStatus.DRAFT) {
            SubmitCaseRecordCommand submit = new SubmitCaseRecordCommand();
            submit.setCaseRecordId(caseRecordId);
            submit.setOperatorId(operatorId);
            submitArchive(submit);
            record = requireById(caseRecordId);
        }
        // 待审：直接同意归档（隐性推进，无人工审批）
        if (record.getStatusEnum() == CaseRecordStatus.PENDING_ARCHIVE) {
            approveArchive(caseRecordId, operatorId, null);
            record = requireById(caseRecordId);
        }
        // 终态仍非归档则阻断（避免半吊子）
        if (record.getStatusEnum() != CaseRecordStatus.ARCHIVED) {
            throw new BusinessException(
                    MrmsErrorCodes.UPLOAD_PRECONDITION,
                    "隐性推进后病案仍未归档，当前状态=" + record.getStatusCode());
        }
        return record;
    }

    /**
     * 以病案室角色执行单步状态迁移。
     *
     * @param caseRecordId 病案主键
     * @param action 迁移动作
     * @param operatorId 操作人
     */
    private void runRoomTransition(Long caseRecordId, CaseRecordTransitionAction action, Long operatorId) {
        TransitionCaseRecordCommand command = new TransitionCaseRecordCommand();
        command.setCaseRecordId(caseRecordId);
        command.setAction(action);
        command.setRole(WorkflowRole.RECORD_ROOM);
        command.setOperatorId(operatorId);
        transition(command);
    }

    /**
     * 加载首页，不存在时抛业务异常。
     *
     * @param caseRecordId 病案主档主键
     * @return 首页实体
     */
    private CaseRecordHomepage requireHomepage(Long caseRecordId) {
        return homepageRepository.findByCaseRecordIdAndIsDeletedFalse(caseRecordId)
                .orElseThrow(() -> new BusinessException(MrmsErrorCodes.CASE_RECORD_NOT_FOUND, "病案首页不存在"));
    }

    /** 解析出院主诊断名称，供主档冗余字段 {@code main_diag_name}。 */
    private String resolveMainDiagName(Long caseRecordId) {
        // 遍历诊断子表，取 discharge_main 类型首条
        for (HomepageDiagnosis row : caseRecordHomepageDomainService.listDiagnoses(caseRecordId)) {
            if (HomepageDiagType.DISCHARGE_MAIN.getCode().equals(row.getDiagTypeCode())) {
                return trimToNull(row.getDiagName());
            }
        }
        return null;
    }

    /**
     * 建档后全量自动取值（与打开页 soft 合并同路径：直接 {@code mergeAutoFillFromHis}）。
     *
     * <p>失败打 error 日志且不阻断建档（空壳可由打开页/补录 force 再刷）；
     * 空 HIS 不挤已有非空。禁止再绕 {@link #refreshAutoFill} 以免与建档事务语义纠缠。</p>
     *
     * @param record     刚建或已存在的主档
     * @param operatorId 操作人
     */
    private void runBootstrapAutoFill(CaseRecord record, Long operatorId) {
        try {
            // Cmd：与 loadPage soft 同口径——all 分区、force=false、无显式清空
            caseRecordHomepageDomainService.mergeAutoFillFromHis(
                    record, List.of("all"), false, operatorId);
            // Cmd：列表冗余与首页对齐（姓名/住院号等）
            caseRecordHomepageDomainService.findOptionalByCaseRecordId(record.getId())
                    .ifPresent(homepage -> this.refreshSummary(record, homepage));
        } catch (Exception ex) {
            // 可观测：建档空壳须靠打开页/补录补齐；error 便于现场捞日志
            log.error("建档自动取值失败 caseRecordId={} encounterId={} patientId={}",
                    record.getId(), record.getEncounterId(), record.getPatientId(), ex);
        }
    }
}

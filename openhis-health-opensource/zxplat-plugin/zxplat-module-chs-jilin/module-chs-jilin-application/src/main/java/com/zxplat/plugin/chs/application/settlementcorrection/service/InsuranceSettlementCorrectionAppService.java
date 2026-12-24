/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.application.settlementcorrection.service;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.plugin.chs.application.settlementcorrection.request.CorrectByInvokeLogIdsRequest;
import com.zxplat.plugin.chs.application.settlementcorrection.request.QueryCorrectablePageRequest;
import com.zxplat.plugin.chs.application.settlementcorrection.response.CorrectTxnBatchResult;
import com.zxplat.plugin.chs.application.settlementcorrection.response.CorrectTxnItemResult;
import com.zxplat.plugin.chs.application.settlementcorrection.response.CorrectableTxnRowResult;
import com.zxplat.plugin.chs.domain.invoke.entity.YbInvokeLog;
import com.zxplat.plugin.chs.domain.invoke.queries.InvokeLogPageQuery;
import com.zxplat.plugin.chs.domain.invoke.service.YbInvokeLogPageQueryService;
import com.zxplat.plugin.chs.domain.invoke.service.YbInvokeLogQueryService;
import com.zxplat.plugin.chs.domain.outpatient.entity.YbClinicPreSettle;
import com.zxplat.plugin.chs.domain.outpatient.service.YbClinicPreSettleQueryService;
import com.zxplat.plugin.chs.domain.settlement.YbSettlementVoucherStatus;
import com.zxplat.plugin.chs.domain.settlement.access.SettlementCorrectInvoker;
import com.zxplat.plugin.chs.domain.settlement.command.SettlementCorrectionCommand;
import com.zxplat.plugin.chs.domain.settlement.entity.YbSettlementCorrection;
import com.zxplat.plugin.chs.domain.settlement.entity.YbSettlementRecord;
import com.zxplat.plugin.chs.domain.settlement.repository.YbSettlementCorrectionRepository;
import com.zxplat.plugin.chs.domain.settlement.service.ManualSettlementCorrectionCommandFactory;
import com.zxplat.plugin.chs.domain.settlement.service.YbSettlementRecordQueryService;
import com.zxplat.plugin.chs.domain.settlement.support.ChsRequestPsnNoSupport;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
import com.zxplat.plugin.chs.domain.share.constants.ChsPlatformCodes;
import com.zxplat.domain.administration.encounter.entity.Encounter;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.framework.core.application.dto.PagedResult;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 医保冲正运维台（POST /api/app/insuranceSettlementCorrection/*）。
 *
 * <p>列出规范可冲正交易，勾选后发起 【2601】。</p>
 */
@Service
@RequiredArgsConstructor
public class InsuranceSettlementCorrectionAppService {

    private static final long MAX_RANGE_DAYS = 31L;
    private static final int PATIENT_NAME_MATCH_LIMIT = 100;
    private static final int ENCOUNTER_IDS_FROM_NAME_LIMIT = 500;
    private static final int MAX_BATCH_SIZE = 20;

    private final YbInvokeLogPageQueryService pageQueryService;
    private final YbInvokeLogQueryService invokeLogQueryService;
    private final YbSettlementCorrectionRepository correctionRepository;
    private final YbSettlementRecordQueryService settlementRecordQueryService;
    private final YbClinicPreSettleQueryService clinicPreSettleQueryService;
    private final ManualSettlementCorrectionCommandFactory commandFactory;
    private final SettlementCorrectInvoker settlementCorrectInvoker;
    private final CurrentOperatorResolver currentOperatorResolver;
    private final EncounterQueryService encounterQueryService;
    private final PatientQueryService patientQueryService;

    /**
     * 分页查询可冲正原交易清单。
     */
    public PagedResult<CorrectableTxnRowResult> queryCorrectablePage(QueryCorrectablePageRequest request) {
        if (request == null) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "查询请求不能为空");
        }
        assertTimeWindow(request.getCreatedFrom(), request.getCreatedTo());

        EncounterFilterScope scope = resolveEncounterFilterScope(request);
        if (scope.emptyBecauseUnresolved()) {
            return emptyPage(request);
        }

        String oinfno = trimToNull(request.getOinfno());
        if (oinfno != null && !ChsInfNo.isCorrectableInfno(oinfno)) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "原交易编号不在可冲正范围：" + oinfno);
        }

        InvokeLogPageQuery query = new InvokeLogPageQuery()
            .setCreatedFrom(request.getCreatedFrom())
            .setCreatedTo(request.getCreatedTo())
            .setInfno(oinfno)
            .setInfnos(oinfno == null ? new ArrayList<>(ChsInfNo.CORRECTABLE_INFNOS) : null)
            .setSuccess(request.getSuccess())
            .setMsgid(request.getMsgid())
            .setContractBusNo(request.getContractBusNo())
            .setEncounterId(scope.singleEncounterId())
            .setEncounterIds(scope.encounterIds())
            .setChrgBchno(request.getChrgBchno())
            .setPaymentDraftId(request.getPaymentDraftId())
            .setSettlementRecordId(request.getSettlementRecordId())
            .setPageNo(request.getPageNo())
            .setPageSize(request.getPageSize());

        Long tenantId = TenantUtils.getCurrentTenantId();
        Page<YbInvokeLog> page = pageQueryService.page(tenantId, query);
        boolean excludeCorrected = !Boolean.FALSE.equals(request.getExcludeCorrected());

        Set<String> omsgids = new LinkedHashSet<>();
        for (YbInvokeLog row : page.getContent()) {
            if (row != null && isNotEmpty(row.getMsgid())) {
                omsgids.add(row.getMsgid().trim());
            }
        }
        Set<String> correctedOmsgids = loadCorrectedOmsgids(omsgids, tenantId);
        EncounterEnrichment enrichment = loadEncounterEnrichment(page.getContent());

        List<CorrectableTxnRowResult> rows = new ArrayList<>(page.getContent().size());
        for (YbInvokeLog row : page.getContent()) {
            if (row == null) {
                continue;
            }
            CorrectableTxnRowResult mapped = toRow(row, enrichment, correctedOmsgids, tenantId);
            if (excludeCorrected && Boolean.TRUE.equals(mapped.getAlreadyCorrected())) {
                continue;
            }
            rows.add(mapped);
        }

        PagedResult<CorrectableTxnRowResult> result = new PagedResult<>();
        result.setContent(rows);
        // excludeCorrected 在页内内存过滤：total 仍用 DB 总数（可能略大于本页可见行）
        result.setTotalCount(page.getTotalElements());
        result.setPageNo(page.getNumber() + 1);
        result.setPageSize(page.getSize());
        return result;
    }

    /**
     * 按调用日志 ID 批量发起 2601；单条失败不阻断其余。
     */
    public CorrectTxnBatchResult correctByInvokeLogIds(CorrectByInvokeLogIdsRequest request) {
        if (request == null || request.getInvokeLogIds() == null || request.getInvokeLogIds().isEmpty()) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "请选择要冲正的交易");
        }
        LinkedHashSet<Long> ids = new LinkedHashSet<>();
        for (Long id : request.getInvokeLogIds()) {
            if (id != null) {
                ids.add(id);
            }
        }
        if (ids.isEmpty()) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "请选择要冲正的交易");
        }
        if (ids.size() > MAX_BATCH_SIZE) {
            throw new BusinessException(
                ChsErrorCodes.CONTRACT_INVALID,
                "单次最多冲正 " + MAX_BATCH_SIZE + " 笔");
        }

        Long operatorId = currentOperatorResolver.requireOperatorId("AUTH_REQUIRED", "请先登录后再冲正");
        Long tenantId = TenantUtils.getCurrentTenantId();
        CorrectTxnBatchResult batch = new CorrectTxnBatchResult().setTotal(ids.size());
        int ok = 0;
        int fail = 0;
        for (Long invokeLogId : ids) {
            CorrectTxnItemResult item = new CorrectTxnItemResult().setInvokeLogId(invokeLogId);
            try {
                YbInvokeLog log = invokeLogQueryService.findOptionalById(invokeLogId)
                    .orElseThrow(() -> new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "调用日志不存在"));
                if (tenantId != null && log.getTenantId() != null && !tenantId.equals(log.getTenantId())) {
                    throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "调用日志不属于当前租户");
                }
                item.setOmsgid(log.getMsgid());
                item.setOinfno(log.getInfno());
                SettlementCorrectionCommand command = commandFactory.buildFromInvokeLog(
                    log, operatorId, tenantId);
                settlementCorrectInvoker.invoke(command);
                item.setSuccess(true);
                item.setMessage("冲正成功");
                ok++;
            } catch (BusinessException ex) {
                item.setSuccess(false);
                item.setMessage(ex.getMessage());
                fail++;
            } catch (RuntimeException ex) {
                item.setSuccess(false);
                item.setMessage(ex.getMessage() != null ? ex.getMessage() : "冲正失败");
                fail++;
            }
            batch.getItems().add(item);
        }
        batch.setSuccessCount(ok);
        batch.setFailCount(fail);
        return batch;
    }

    private CorrectableTxnRowResult toRow(
        YbInvokeLog row,
        EncounterEnrichment enrichment,
        Set<String> correctedOmsgids,
        Long tenantId) {
        String omsgid = trimToNull(row.getMsgid());
        boolean alreadyCorrected = omsgid != null && correctedOmsgids.contains(omsgid);
        boolean success = ChsPlatformCodes.INFCODE_SUCCESS.equals(row.getInfcode());

        String uncorrectableReason = null;
        boolean correctable = true;
        if (isEmpty(omsgid)) {
            correctable = false;
            uncorrectableReason = "缺少 msgid";
        } else if (alreadyCorrected) {
            correctable = false;
            uncorrectableReason = "已冲正";
        } else if (isEmpty(row.getContractBusNo())) {
            correctable = false;
            uncorrectableReason = "缺少契约号";
        }

        YbSettlementRecord record = null;
        if (row.getSettlementRecordId() != null && tenantId != null) {
            record = settlementRecordQueryService
                .findOptionalByIdAndTenant(row.getSettlementRecordId(), tenantId)
                .orElse(null);
        }
        if (correctable && record != null && YbSettlementVoucherStatus.REVOKED.equals(record.getStatus())) {
            correctable = false;
            uncorrectableReason = "结算回执已撤销";
        }

        String psnNo = resolvePsnNoForDisplay(row, record, tenantId);
        if (correctable && isEmpty(psnNo)) {
            correctable = false;
            uncorrectableReason = "无法解析 psn_no";
        }

        String riskHint = null;
        if (success && (ChsInfNo.OUTPATIENT_SETTLE.equals(row.getInfno())
            || ChsInfNo.INPATIENT_SETTLE.equals(row.getInfno())
            || ChsInfNo.PHARMACY_SETTLE.equals(row.getInfno()))) {
            riskHint = "原交易平台成功：冲正将取消平台侧该笔数据，请确认后再操作";
        } else if (success && (ChsInfNo.OUTPATIENT_SETTLE_REVOKE.equals(row.getInfno())
            || ChsInfNo.INPATIENT_SETTLE_REVOKE.equals(row.getInfno())
            || ChsInfNo.INPATIENT_ADMISSION.equals(row.getInfno()))) {
            riskHint = "冲正成功交易会影响平台侧状态，请谨慎操作";
        }

        Long encounterId = row.getEncounterId();
        return new CorrectableTxnRowResult()
            .setInvokeLogId(row.getId())
            .setCreatedAt(row.getCreatedAt())
            .setOinfno(row.getInfno())
            .setOinfname(isNotEmpty(row.getInfname())
                ? row.getInfname()
                : ChsInfNo.resolveDisplayName(row.getInfno()))
            .setOmsgid(omsgid)
            .setInfcode(row.getInfcode())
            .setSuccess(success)
            .setErrMsg(row.getErrMsg())
            .setContractBusNo(row.getContractBusNo())
            .setEncounterId(encounterId)
            .setEncounterBusNo(
                encounterId == null ? null : enrichment.busNoByEncounterId().get(encounterId))
            .setPatientName(
                encounterId == null ? null : enrichment.patientNameByEncounterId().get(encounterId))
            .setPsnNo(psnNo)
            .setChrgBchno(row.getChrgBchno())
            .setPaymentDraftId(row.getPaymentDraftId())
            .setSettlementRecordId(row.getSettlementRecordId())
            .setAlreadyCorrected(alreadyCorrected)
            .setCorrectable(correctable)
            .setUncorrectableReason(uncorrectableReason)
            .setRiskHint(riskHint);
    }

    private String resolvePsnNoForDisplay(YbInvokeLog row, YbSettlementRecord record, Long tenantId) {
        if (record != null && isNotEmpty(record.getPsnNo())) {
            return record.getPsnNo().trim();
        }
        String fromRequest = ChsRequestPsnNoSupport.extractPsnNo(row.getRequestJson());
        if (isNotEmpty(fromRequest)) {
            return fromRequest;
        }
        if (row.getPaymentDraftId() != null && tenantId != null) {
            Optional<YbClinicPreSettle> pre = clinicPreSettleQueryService.findOptionalLatestByPaymentDraftId(
                row.getPaymentDraftId(), tenantId);
            if (pre.isPresent() && isNotEmpty(pre.get().getPsnNo())) {
                return pre.get().getPsnNo().trim();
            }
        }
        return null;
    }

    private Set<String> loadCorrectedOmsgids(Set<String> omsgids, Long tenantId) {
        if (omsgids == null || omsgids.isEmpty() || tenantId == null) {
            return Set.of();
        }
        List<YbSettlementCorrection> rows = correctionRepository
            .findAllByOmsgidInAndTenantIdAndIsDeletedFalse(omsgids, tenantId);
        Set<String> corrected = new HashSet<>();
        for (YbSettlementCorrection row : rows) {
            if (row != null && isNotEmpty(row.getOmsgid())) {
                corrected.add(row.getOmsgid().trim());
            }
        }
        return corrected;
    }

    private EncounterFilterScope resolveEncounterFilterScope(QueryCorrectablePageRequest request) {
        Long fromBusNoOrId = null;
        boolean busNoUnresolved = false;
        String busNo = trimToNull(request.getEncounterBusNo());
        if (busNo != null) {
            Optional<Encounter> encounter = encounterQueryService.findOptionalEncounterEntityByBusNo(busNo);
            if (encounter.isEmpty()) {
                busNoUnresolved = true;
            } else {
                fromBusNoOrId = encounter.get().getId();
            }
        } else if (request.getEncounterId() != null) {
            fromBusNoOrId = request.getEncounterId();
        }

        List<Long> fromPatientName = null;
        boolean patientNameUnresolved = false;
        String patientName = trimToNull(request.getPatientName());
        if (patientName != null) {
            List<Long> patientIds =
                patientQueryService.listPatientIdsByNameKeyword(patientName, PATIENT_NAME_MATCH_LIMIT);
            if (patientIds.isEmpty()) {
                patientNameUnresolved = true;
            } else {
                List<Long> encounterIds = encounterQueryService.listEncounterIdsByPatientIds(patientIds);
                if (encounterIds.isEmpty()) {
                    patientNameUnresolved = true;
                } else if (encounterIds.size() > ENCOUNTER_IDS_FROM_NAME_LIMIT) {
                    fromPatientName = new ArrayList<>(encounterIds.subList(0, ENCOUNTER_IDS_FROM_NAME_LIMIT));
                } else {
                    fromPatientName = encounterIds;
                }
            }
        }

        if (busNoUnresolved || patientNameUnresolved) {
            return EncounterFilterScope.unresolved();
        }
        if (fromBusNoOrId == null && fromPatientName == null) {
            return EncounterFilterScope.none();
        }
        if (fromBusNoOrId != null && fromPatientName == null) {
            return EncounterFilterScope.single(fromBusNoOrId);
        }
        if (fromBusNoOrId == null) {
            return EncounterFilterScope.many(fromPatientName);
        }
        if (!fromPatientName.contains(fromBusNoOrId)) {
            return EncounterFilterScope.unresolved();
        }
        return EncounterFilterScope.single(fromBusNoOrId);
    }

    private EncounterEnrichment loadEncounterEnrichment(List<YbInvokeLog> rows) {
        Set<Long> encounterIds = new HashSet<>();
        for (YbInvokeLog row : rows) {
            if (row != null && row.getEncounterId() != null) {
                encounterIds.add(row.getEncounterId());
            }
        }
        if (encounterIds.isEmpty()) {
            return EncounterEnrichment.empty();
        }
        List<Encounter> encounters = encounterQueryService.listEncounterEntitiesByIds(encounterIds);
        Map<Long, String> busNoByEncounterId = new HashMap<>();
        Set<Long> patientIds = new HashSet<>();
        Map<Long, Long> patientIdByEncounterId = new HashMap<>();
        for (Encounter encounter : encounters) {
            if (encounter == null || encounter.getId() == null) {
                continue;
            }
            if (isNotEmpty(encounter.getBusNo())) {
                busNoByEncounterId.put(encounter.getId(), encounter.getBusNo().trim());
            }
            if (encounter.getPatientId() != null) {
                patientIds.add(encounter.getPatientId());
                patientIdByEncounterId.put(encounter.getId(), encounter.getPatientId());
            }
        }
        Map<Long, String> nameByPatientId = new HashMap<>();
        if (!patientIds.isEmpty()) {
            List<Long> idList = new ArrayList<>(patientIds);
            final int batchSize = 100;
            for (int i = 0; i < idList.size(); i += batchSize) {
                int end = Math.min(i + batchSize, idList.size());
                nameByPatientId.putAll(
                    patientQueryService.findPatientNamesByIds(idList.subList(i, end)));
            }
        }
        Map<Long, String> patientNameByEncounterId = new HashMap<>();
        for (Map.Entry<Long, Long> entry : patientIdByEncounterId.entrySet()) {
            String name = nameByPatientId.get(entry.getValue());
            if (isNotEmpty(name)) {
                patientNameByEncounterId.put(entry.getKey(), name);
            }
        }
        return new EncounterEnrichment(busNoByEncounterId, patientNameByEncounterId);
    }

    private static void assertTimeWindow(LocalDateTime from, LocalDateTime to) {
        if (from == null || to == null) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "请选择起止时间");
        }
        if (to.isBefore(from)) {
            throw new BusinessException(ChsErrorCodes.CONTRACT_INVALID, "结束时间不能早于开始时间");
        }
        long days = ChronoUnit.DAYS.between(from.toLocalDate(), to.toLocalDate());
        if (days > MAX_RANGE_DAYS) {
            throw new BusinessException(
                ChsErrorCodes.CONTRACT_INVALID,
                "查询时间跨度不能超过 " + MAX_RANGE_DAYS + " 天");
        }
    }

    private static PagedResult<CorrectableTxnRowResult> emptyPage(QueryCorrectablePageRequest request) {
        int pageNo = request.getPageNo() != null && request.getPageNo() > 0 ? request.getPageNo() : 1;
        int pageSize = request.getPageSize() != null && request.getPageSize() > 0 ? request.getPageSize() : 20;
        PagedResult<CorrectableTxnRowResult> result = new PagedResult<>();
        result.setContent(List.of());
        result.setTotalCount(0L);
        result.setPageNo(pageNo);
        result.setPageSize(pageSize);
        return result;
    }

    private static final class EncounterFilterScope {
        private final boolean unresolved;
        private final Long singleId;
        private final List<Long> ids;

        private EncounterFilterScope(boolean unresolved, Long singleId, List<Long> ids) {
            this.unresolved = unresolved;
            this.singleId = singleId;
            this.ids = ids;
        }

        static EncounterFilterScope unresolved() {
            return new EncounterFilterScope(true, null, null);
        }

        static EncounterFilterScope none() {
            return new EncounterFilterScope(false, null, null);
        }

        static EncounterFilterScope single(Long id) {
            return new EncounterFilterScope(false, id, null);
        }

        static EncounterFilterScope many(List<Long> ids) {
            return new EncounterFilterScope(false, null, ids);
        }

        boolean emptyBecauseUnresolved() {
            return unresolved;
        }

        Long singleEncounterId() {
            return singleId;
        }

        List<Long> encounterIds() {
            return ids;
        }
    }

    private static final class EncounterEnrichment {
        private final Map<Long, String> busNoByEncounterId;
        private final Map<Long, String> patientNameByEncounterId;

        private EncounterEnrichment(
            Map<Long, String> busNoByEncounterId,
            Map<Long, String> patientNameByEncounterId) {
            this.busNoByEncounterId = busNoByEncounterId;
            this.patientNameByEncounterId = patientNameByEncounterId;
        }

        static EncounterEnrichment empty() {
            return new EncounterEnrichment(Map.of(), Map.of());
        }

        Map<Long, String> busNoByEncounterId() {
            return busNoByEncounterId;
        }

        Map<Long, String> patientNameByEncounterId() {
            return patientNameByEncounterId;
        }
    }
}

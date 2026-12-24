/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.surgeryanesthworkstation;

import com.zxplat.application.shared.financial.EncounterContractDisplayAssembler;
import com.zxplat.application.shared.inpatient.AdmissionPrimaryDiagnosisAssembler;
import com.zxplat.application.shared.inpatient.InpatientAccountBalanceDisplayAssembler;
import com.zxplat.application.shared.inpatient.InpatientAccountBalanceDisplayDtoApplier;
import com.zxplat.application.shared.inpatient.InpatientAccountBalanceDisplayResult;
import com.zxplat.application.shared.surgeryanesthworkstation.dto.SurgeryAnesthWorkstationPatientQueueItemDto;
import com.zxplat.domain.administration.account.entity.Account;
import com.zxplat.domain.administration.account.service.AccountQueryService;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.patient.queries.model.BatchPatientDetailQueryModel;
import com.zxplat.domain.administration.patient.queries.model.PatientCoreQueryModel;
import com.zxplat.domain.administration.patient.queries.model.PatientDetailQueryModel;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.share.enums.AdministrativeGender;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 手麻工作站患者卡片组装（手术站 / 麻醉站共用）。
 *
 * <p>在就诊上下文基础上批量补全费用性质、险种、诊断、病房、余额与医护姓名，
 * 对齐护士站左侧卡片主信息口径（不含待校/待执任务计数）。</p>
 */
@Component
@RequiredArgsConstructor
public class SurgeryAnesthWorkstationPatientQueueAssembler {

    /** 默认挂账账户（医保优先），供右侧划价/执行回传 accountId。 */
    private final AccountQueryService accountQueryService;

    /** 费用性质（合同展示名）批量装配。 */
    private final EncounterContractDisplayAssembler encounterContractDisplayAssembler;

    /** 诊断摘要解析（diagnosisJson → 展示文案）。 */
    private final AdmissionPrimaryDiagnosisAssembler admissionPrimaryDiagnosisAssembler;

    /** 床位 → 病房名（parent HOUSE）。 */
    private final LocationQueryService locationQueryService;

    /** 收费明细读侧：待结算/已结算合计（余额展示与护士站同口径）。 */
    private final ChargeItemQueryService chargeItemQueryService;

    /** 支付对账读侧：反结待再结就诊集合（余额展示模式切换）。 */
    private final PaymentReconciliationQueryService paymentReconciliationQueryService;

    /** 患者主档读侧：身份证号/联系电话批量回填（读模型未投影）。 */
    private final PatientQueryService patientQueryService;

    /**
     * 单行就诊上下文 → 左侧患者卡片（不含批量补全字段）。
     *
     * @param row 住院就诊上下文
     * @return 卡片；row 空则 null
     */
    public SurgeryAnesthWorkstationPatientQueueItemDto toPatientQueueItem(
        InpatientEncounterContextQueryModel row) {
        if (row == null) {
            return null;
        }
        SurgeryAnesthWorkstationPatientQueueItemDto dto = new SurgeryAnesthWorkstationPatientQueueItemDto();
        dto.setEncounterId(row.getEncounterId());
        dto.setEncounterBusNo(row.getEncounterBusNo());
        dto.setStatusEnum(row.getStatusEnum());
        dto.setStatusEnumText(row.getStatusEnumText());
        dto.setPatientId(row.getPatientId());
        dto.setPatientName(row.getPatientName());
        dto.setGenderEnum(row.getGenderEnum());
        AdministrativeGender gender = EnumUtil.fromCode(AdministrativeGender.class, row.getGenderEnum());
        // 性别码非法时留空展示，避免脏码污染卡片
        if (gender != null) {
            dto.setGenderEnumText(gender.getDisplay());
        }
        dto.setAgeText(row.getAgeText());
        dto.setOrganizationId(row.getOrganizationId());
        dto.setOrganizationName(row.getOrganizationName());
        dto.setWardId(row.getWardId());
        dto.setWardName(row.getWardName());
        dto.setBedId(row.getBedId());
        dto.setBedName(row.getBedName());
        dto.setStartTime(row.getStartTime());
        dto.setAttendingDoctorName(row.getAttendingDoctorName());
        dto.setPrimaryNurseName(row.getPrimaryNurseName());
        dto.setPaidAmount(row.getPaidAmount());
        // Pre：诊断摘要由读模型 diagnosisJson 拼装，与护士站列表同口径（含 [主] 前缀）
        dto.setDiagnosisSummary(
            this.admissionPrimaryDiagnosisAssembler.resolveDiagnosisSummary(row.getDiagnosisJson()));
        return dto;
    }

    /**
     * 分页内容批量组装为卡片行（跳过 null），并回填挂账账户与护士站级展示字段。
     *
     * @param pageContent 本页就诊上下文
     * @return 卡片列表（非 null）
     */
    public List<SurgeryAnesthWorkstationPatientQueueItemDto> toPatientQueueItems(
        List<InpatientEncounterContextQueryModel> pageContent) {
        List<SurgeryAnesthWorkstationPatientQueueItemDto> rows = new ArrayList<>();
        if (pageContent == null || pageContent.isEmpty()) {
            return rows;
        }
        for (InpatientEncounterContextQueryModel row : pageContent) {
            SurgeryAnesthWorkstationPatientQueueItemDto item = this.toPatientQueueItem(row);
            // 空行不入队，避免前端渲染异常卡片
            if (item != null) {
                rows.add(item);
            }
        }
        this.enrichChargeAccountIds(rows);
        this.enrichNurseStationAlignedDisplay(rows);
        this.enrichPatientContactFields(rows);
        return rows;
    }

    /**
     * 本页批量回填身份证号与联系电话（与医生站/护士站队列同口径；禁 N+1）。
     *
     * @param rows 已组装卡片
     */
    private void enrichPatientContactFields(List<SurgeryAnesthWorkstationPatientQueueItemDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Set<Long> patientIds = new LinkedHashSet<>();
        for (SurgeryAnesthWorkstationPatientQueueItemDto row : rows) {
            if (row != null && row.getPatientId() != null) {
                patientIds.add(row.getPatientId());
            }
        }
        if (patientIds.isEmpty()) {
            return;
        }
        // Pre：读模型未投影证件/电话，当前页患者主键一次性批量补全
        Map<Long, BatchPatientDetailQueryModel> batchDetails =
            this.patientQueryService.batchLoadPatientDetails(new ArrayList<>(patientIds));
        Map<Long, String> idCardByPatientId = new HashMap<>();
        Map<Long, String> phoneByPatientId = new HashMap<>();
        for (Long patientId : patientIds) {
            BatchPatientDetailQueryModel batchItem = batchDetails.get(patientId);
            if (batchItem == null || batchItem.getPatientDetail() == null) {
                continue;
            }
            PatientDetailQueryModel detail = batchItem.getPatientDetail();
            if (detail.getPatient() == null) {
                continue;
            }
            PatientCoreQueryModel core = detail.getPatient();
            // 信息条/大屏展示完整证件号，不做脱敏
            if (StringUtils.isNotEmpty(core.getIdCard())) {
                idCardByPatientId.put(patientId, core.getIdCard().trim());
            }
            if (StringUtils.isNotEmpty(core.getPhone())) {
                phoneByPatientId.put(patientId, core.getPhone().trim());
            }
        }
        for (SurgeryAnesthWorkstationPatientQueueItemDto row : rows) {
            if (row == null || row.getPatientId() == null) {
                continue;
            }
            Long patientId = row.getPatientId();
            String idCard = idCardByPatientId.get(patientId);
            if (StringUtils.isNotEmpty(idCard)) {
                row.setIdCard(idCard);
            }
            String phone = phoneByPatientId.get(patientId);
            if (StringUtils.isNotEmpty(phone)) {
                row.setPhone(phone);
            }
        }
    }

    /**
     * 本页批量回填默认挂账账户（与护士站队列同口径）。
     *
     * @param rows 已组装卡片
     */
    private void enrichChargeAccountIds(List<SurgeryAnesthWorkstationPatientQueueItemDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Set<Long> encounterIds = this.collectEncounterIds(rows);
        if (encounterIds.isEmpty()) {
            return;
        }
        // Pre：批量取医保优先挂账户，禁止逐行查账户
        Map<Long, Account> chargeAccountByEncounterId =
            this.accountQueryService.mapDefaultChargeAccountsByEncounterIds(encounterIds);
        for (SurgeryAnesthWorkstationPatientQueueItemDto row : rows) {
            if (row == null || row.getEncounterId() == null) {
                continue;
            }
            Account chargeAccount = chargeAccountByEncounterId.get(row.getEncounterId());
            if (chargeAccount != null) {
                row.setAccountId(chargeAccount.getId());
            }
        }
    }

    /**
     * 批量补全费用性质、险种、病房名、余额（对齐护士站卡片主信息）。
     *
     * @param rows 本页卡片
     */
    private void enrichNurseStationAlignedDisplay(List<SurgeryAnesthWorkstationPatientQueueItemDto> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Set<Long> encounterIds = this.collectEncounterIds(rows);
        if (encounterIds.isEmpty()) {
            return;
        }
        // Pre：费用性质（合同展示名）
        Map<Long, String> contractDisplayByEncounterId =
            this.encounterContractDisplayAssembler.mapContractDisplayByEncounterIds(encounterIds);
        // Pre：医保账户险种
        Map<Long, Account> miAccountByEncounterId =
            this.accountQueryService.mapMedicalInsuranceAccountsByEncounterIds(encounterIds);
        // Pre：个人现金户（余额展示真源）
        Map<Long, Account> registrationAccountByEncounterId =
            this.accountQueryService.mapRegistrationAccountsByEncounterIds(encounterIds);
        // Pre：待结算/已结算/反结待再结（与护士站 IF-IP-NUR-02 同批量口径，禁止 pending 恒 0）
        Map<Long, BigDecimal> pendingSettlementByEncounterId =
            this.chargeItemQueryService.mapPendingSettlementTotalPriceByEncounterIds(encounterIds);
        Map<Long, BigDecimal> settledTotalByEncounterId =
            this.chargeItemQueryService.mapSettledTotalPriceByEncounterIds(encounterIds);
        Set<Long> reversedPendingResettleEncounterIds =
            this.paymentReconciliationQueryService.filterReversedPendingResettleEncounterIds(encounterIds);
        // Pre：床位 → 病房名
        Map<Long, String> houseNameByBedId = this.mapHouseNameByBedIds(rows);
        for (SurgeryAnesthWorkstationPatientQueueItemDto row : rows) {
            if (row == null || row.getEncounterId() == null) {
                continue;
            }
            Long encounterId = row.getEncounterId();
            String contractDisplay = contractDisplayByEncounterId.get(encounterId);
            // 有合同名才写入，避免空串覆盖前端「—」
            if (StringUtils.isNotEmpty(contractDisplay)) {
                row.setContractDisplay(contractDisplay.trim());
            }
            Account miAccount = miAccountByEncounterId.get(encounterId);
            if (miAccount != null && StringUtils.isNotEmpty(miAccount.getInsutype())) {
                row.setInsutype(miAccount.getInsutype().trim());
            }
            if (row.getBedId() != null) {
                String houseName = houseNameByBedId.get(row.getBedId());
                if (StringUtils.isNotEmpty(houseName)) {
                    row.setHouseName(houseName);
                }
            }
            // Asm：余额展示与护士站 resolveAccountBalanceDisplay 同口径
            InpatientAccountBalanceDisplayResult balance =
                this.resolveAccountBalanceDisplay(
                    encounterId,
                    registrationAccountByEncounterId.get(encounterId),
                    pendingSettlementByEncounterId,
                    settledTotalByEncounterId,
                    reversedPendingResettleEncounterIds);
            InpatientAccountBalanceDisplayDtoApplier.apply(row, balance);
        }
    }

    /**
     * 解析单就诊账户余额展示读模型（批量 Map 预取，禁止 N+1；对齐护士站）。
     *
     * @param encounterId                         就诊主键；可 null
     * @param account                             个人现金户；可 null
     * @param pendingSettlementByEncounterId      待结算合计 Map
     * @param settledTotalByEncounterId           已结算合计 Map（已结清文案）
     * @param reversedPendingResettleEncounterIds 反结待再结就诊集合
     * @return 展示读模型
     */
    private InpatientAccountBalanceDisplayResult resolveAccountBalanceDisplay(
        Long encounterId,
        Account account,
        Map<Long, BigDecimal> pendingSettlementByEncounterId,
        Map<Long, BigDecimal> settledTotalByEncounterId,
        Set<Long> reversedPendingResettleEncounterIds) {
        BigDecimal pending = BigDecimal.ZERO;
        BigDecimal settled = BigDecimal.ZERO;
        boolean reversedPendingResettle = false;
        if (encounterId != null) {
            BigDecimal pendingTotal = pendingSettlementByEncounterId.get(encounterId);
            // 有待结算合计则扣减，否则按 0（无费不虚减）
            if (pendingTotal != null) {
                pending = pendingTotal;
            }
            BigDecimal settledTotal = settledTotalByEncounterId.get(encounterId);
            // 有已结算合计则写入结清文案分支
            if (settledTotal != null) {
                settled = settledTotal;
            }
            // 反结待再结切换主展示模式
            if (reversedPendingResettleEncounterIds != null
                && reversedPendingResettleEncounterIds.contains(encounterId)) {
                reversedPendingResettle = true;
            }
        }
        return InpatientAccountBalanceDisplayAssembler.assemble(
            account,
            pending,
            settled,
            reversedPendingResettle);
    }

    /**
     * 收集本页就诊主键。
     *
     * @param rows 卡片行
     * @return 就诊主键集合
     */
    private Set<Long> collectEncounterIds(List<SurgeryAnesthWorkstationPatientQueueItemDto> rows) {
        Set<Long> encounterIds = new LinkedHashSet<>();
        for (SurgeryAnesthWorkstationPatientQueueItemDto row : rows) {
            if (row != null && row.getEncounterId() != null) {
                encounterIds.add(row.getEncounterId());
            }
        }
        return encounterIds;
    }

    /**
     * 按床位主键批量解析病房名称（床位 parentId → HOUSE 名）。
     *
     * @param rows 卡片行
     * @return bedId → 病房名
     */
    private Map<Long, String> mapHouseNameByBedIds(List<SurgeryAnesthWorkstationPatientQueueItemDto> rows) {
        Set<Long> bedIds = new HashSet<>();
        for (SurgeryAnesthWorkstationPatientQueueItemDto row : rows) {
            if (row != null && row.getBedId() != null) {
                bedIds.add(row.getBedId());
            }
        }
        Map<Long, String> houseNameByBedId = new HashMap<>();
        // 无床位则无需查位置
        if (bedIds.isEmpty()) {
            return houseNameByBedId;
        }
        Map<Long, Location> bedById = this.locationQueryService.loadLocationEntityMapByIds(bedIds);
        Set<Long> houseIds = new HashSet<>();
        for (Location bed : bedById.values()) {
            if (bed != null && bed.getParentId() != null) {
                houseIds.add(bed.getParentId());
            }
        }
        Map<Long, String> houseNameById = this.locationQueryService.mapNamesByIds(houseIds);
        for (Map.Entry<Long, Location> entry : bedById.entrySet()) {
            Location bed = entry.getValue();
            if (bed == null || bed.getParentId() == null) {
                continue;
            }
            String houseName = houseNameById.get(bed.getParentId());
            if (StringUtils.isNotEmpty(houseName)) {
                houseNameByBedId.put(entry.getKey(), houseName);
            }
        }
        return houseNameByBedId;
    }
}

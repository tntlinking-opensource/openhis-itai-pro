/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.inpatient.context;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;

import com.zxplat.plugin.chs.domain.catalog.access.ChsContractPropertiesAccess;
import com.zxplat.plugin.chs.domain.inpatient.command.IpAdmissionCommand;
import com.zxplat.plugin.chs.domain.inpatient.command.IpEncounterCommand;
import com.zxplat.plugin.chs.domain.inpatient.command.IpEncounterPlatformCommand;
import com.zxplat.plugin.chs.domain.inpatient.command.IpPreSettleCommand;
import com.zxplat.plugin.chs.domain.inpatient.command.IpRevokeFeeDetailCommand;
import com.zxplat.plugin.chs.domain.inpatient.command.IpSettleChargeLine;
import com.zxplat.plugin.chs.domain.inpatient.command.IpSettleContext;
import com.zxplat.plugin.chs.domain.inpatient.entity.YbInpatientPreSettle;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientFeeUploadQueryService;
import com.zxplat.plugin.chs.domain.inpatient.service.YbInpatientPreSettleQueryService;
import com.zxplat.plugin.chs.domain.inpatient.loader.IpSettleContextLoader;
import com.zxplat.plugin.chs.domain.share.support.AcctUsedFlagPolicy;
import com.zxplat.plugin.chs.domain.outpatient.entity.YbEncounterPlatformMap;
import com.zxplat.plugin.chs.domain.outpatient.entity.YbPersonCache;
import com.zxplat.plugin.chs.domain.outpatient.service.YbPersonCacheDomainService;
import com.zxplat.plugin.chs.domain.outpatient.service.YbEncounterPlatformMapQueryService;
import com.zxplat.plugin.chs.domain.settlement.support.SettlementTraceCountSupport;
import com.zxplat.domain.administration.account.entity.Account;
import com.zxplat.domain.administration.account.service.AccountQueryService;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.chargeitemdefinition.entity.ChargeItemDefinition;
import com.zxplat.domain.administration.chargeitemdefinition.service.ChargeItemDefinitionQueryService;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterContextQueryService;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.product.service.ProductDefinitionQueryService;
import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.clinical.conditiondefinition.service.ConditionDefinitionQueryService;
import com.zxplat.domain.financial.contract.entity.Contract;
import com.zxplat.domain.medication.medicationdefinition.entity.MedicationDefinition;
import com.zxplat.domain.medication.medicationdefinition.service.MedicationDefinitionQueryService;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.plugin.chs.domain.invoke.entity.YbInvokeLog;
import com.zxplat.plugin.chs.domain.invoke.service.YbInvokeLogQueryService;
import com.zxplat.plugin.chs.domain.share.enums.MdtrtCertType;
import com.zxplat.plugin.chs.domain.share.enums.MedType;
import com.zxplat.plugin.chs.domain.share.constants.ChsDetailAuditConstants;
import com.zxplat.plugin.chs.domain.share.constants.ChsErrorCodes;
import com.zxplat.plugin.chs.domain.share.constants.ChsInfNo;
import com.zxplat.plugin.chs.domain.share.constants.ChsPlatformCodes;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.share.query.ProductDefinitionCatalogQueryModel;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.plugin.chs.bridge.catalog.ChsInsuranceContractReaderImpl;
import com.zxplat.plugin.chs.bridge.notice.CatalogNoticeComplianceAssertSupport;
import com.zxplat.plugin.chs.bridge.outpatient.assembler.InsuranceDiagnosisCodeAssembler;
import com.zxplat.plugin.chs.bridge.settlement.support.ChsActivityPackageFeeExpandSupport;
import com.zxplat.plugin.chs.bridge.settlement.support.ChsUnmappedCatalogMessageSupport;
import com.zxplat.plugin.chs.bridge.settlement.support.ChsFeeRefundInitFeedetlSupport;
import com.zxplat.plugin.chs.bridge.settlement.support.ChsFeeUploadSlice;
import com.zxplat.plugin.chs.bridge.inpatient.support.IpSettleContextUploadSessionCache;
import com.zxplat.plugin.chs.bridge.settlement.support.ChsSettlementDrugTraceRatioResolver;
import com.zxplat.plugin.chs.bridge.settlement.support.SettlementFeeUnitConvertSupport;
import com.zxplat.plugin.chs.bridge.settlement.support.TcmdrugUsedWayResolver;
import com.zxplat.plugin.chs.domain.catalog.repository.YbNationalCatalogItemLookup;
import com.zxplat.plugin.chs.domain.catalog.support.NationalCatalogPackHint;
import com.zxplat.plugin.chs.domain.notice.entity.YbNationalCatalogNoticeOverlay;
import com.zxplat.plugin.chs.bridge.settlement.support.SettlementRetailUploadDiffSupport;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.session.CurrentOperatorResolver;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * HIS 主数据组装 {@link IpSettleContext}（住院 bridge HIS→CHS 上下文加载）。
 *
 * <p>加载范围：就诊、患者姓名/性别/出生日期（3101 patient_dtos）、科室/医师 yb_no、收费项、
 * 国家目录编码、诊断、追溯码数量、契约行政区划等；
 * 依赖 health-domain Encounter/ChargeItem/ProductDefinition/Condition 等查询服务；
 * 实现 {@link IpSettleContextLoader}。
 * 带子项诊疗有子项时经 {@link ChsActivityPackageFeeExpandSupport} 只上传子项行。
 * {@link #enrichPreSettle}：先廉价装收费项，再按<strong>金额内容指纹</strong>命中会话缓存；
 * 改价/冲销后指纹变则重做套餐展开/目录对照。禁止只按 chargeItemIds 复用。</p>
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "zxplat.modules.chs.enabled", havingValue = "true", matchIfMissing = true)
public class ChsInpatientInsuranceContextLoader implements IpSettleContextLoader {

    private final EncounterContextQueryService encounterContextQueryService;
    private final EncounterQueryService encounterQueryService;
    private final ChargeItemQueryService chargeItemQueryService;
    private final ConditionDefinitionQueryService conditionDefinitionQueryService;
    private final OrganizationQueryService organizationQueryService;
    private final PractitionerQueryService practitionerQueryService;
    private final ChargeItemDefinitionQueryService chargeItemDefinitionQueryService;
    private final ProductDefinitionQueryService productDefinitionQueryService;
    private final MedicationDefinitionQueryService medicationDefinitionQueryService;
    private final ChsInsuranceContractReaderImpl contractReader;
    private final CurrentOperatorResolver currentOperatorResolver;
    private final ChsContractPropertiesAccess contractPropertiesAccess;
    private final YbEncounterPlatformMapQueryService encounterPlatformMapQueryService;
    private final CatalogNoticeComplianceAssertSupport catalogNoticeComplianceAssertSupport;
    private final ChsActivityPackageFeeExpandSupport activityPackageFeeExpandSupport;
    /** 住院费用上传只读：套餐展开前批量取子账单历史 feedetl 粘性。 */
    private final YbInpatientFeeUploadQueryService inpatientFeeUploadQueryService;
    private final ChsSettlementDrugTraceRatioResolver settlementDrugTraceRatioResolver;
    private final YbNationalCatalogItemLookup nationalCatalogItemLookup;
    /** 出院医嘱计划时间（业务出院真源）。 */
    private final ServiceRequestQueryService serviceRequestQueryService;
    /** 登记账户险种，供医护站无卡试算回填。 */
    private final AccountQueryService accountQueryService;
    /** 历史住院预结算快照，供无卡试算回填参保地。 */
    private final YbInpatientPreSettleQueryService inpatientPreSettleQueryService;
    /** 1101 人员缓存（含过期），供无卡试算回填人员编号与险种，不复用卡密。 */
    private final YbPersonCacheDomainService personCacheDomainService;
    /** 2401 成功报文，供 2403/2404/2405 沿用入院时的参保地医保区划。 */
    private final YbInvokeLogQueryService invokeLogQueryService;
    /** 分批上传会话缓存：键含收费项金额内容指纹。 */
    private final IpSettleContextUploadSessionCache settleContextUploadSessionCache;
    /** 预结算出站 {@code acct_used_flag} 策略（吉林主线 / 院点覆盖）。 */
    private final AcctUsedFlagPolicy acctUsedFlagPolicy;

    /**
     * 单笔预结算上下文：装收费项后按金额指纹复用或现装 {@link IpSettleContext}。
     *
     * <p>先查库得金额/数量/状态，再指纹命中缓存；费用未变时跳过套餐展开与目录对照。</p>
     *
     * @param command 预结算命令
     * @return 结算上下文（草稿主键与命令对齐）
     */
    @Override
    public IpSettleContext enrichPreSettle(IpPreSettleCommand command) {
        // Pre：廉价装收费项（金额真源），供内容指纹
        List<ChargeItem> chargeItems = loadChargeItems(command.getChargeItemIds());
        String billFingerprint = IpSettleContextUploadSessionCache.fingerprintChargeItems(chargeItems);
        // Cmd：指纹命中则复用 enrich；未命中则套餐/目录全量组装
        return settleContextUploadSessionCache.getOrCompute(
            command,
            billFingerprint,
            () -> buildContext(command, chargeItems));
    }

    /**
     * 出院办理上下文：只装 2402/2405 的就诊、科室、诊断和参保身份，不展开收费明细。
     *
     * <p>确认时若用 {@link #enrichPreSettle} 组 2402，会把整单费用的套餐和目录再装一遍。
     * 缓存键含医疗类别和账单指纹，确认成功后再补打 2402 必然未命中。2402 报文没有费用行。</p>
     *
     * @param command 预结算快照上的就诊、契约、险种与结算模式
     * @return 费用行为空的出院上下文
     */
    @Override
    public IpSettleContext enrichDischargeForSettle(IpPreSettleCommand command) {
        Contract contract = contractReader.requireContractEntity(null, command.getContractId());
        String contractBusNo = contractReader.requireContractBusNo(contract);
        InpatientEncounterContextQueryModel encounter = encounterContextQueryService
            .mustGetInpatientContextByEncounterId(command.getEncounterId());
        DiagnosisHeader diagnosis = resolveDiagnosis(command.getEncounterId());
        Organization organization = null;
        // 无科室时 2402 科室码由组装器落成占位，不因此拒绝出院
        if (encounter.getOrganizationId() != null) {
            organization = organizationQueryService.loadOrganizationByIdForDisplay(encounter.getOrganizationId());
        }
        Practitioner doctor = null;
        // 无主治或无医保码时诊断医生落成占位，与正式结算上下文一致
        if (encounter.getAttendingDoctorId() != null) {
            doctor = practitionerQueryService.findById(encounter.getAttendingDoctorId());
        }
        Long operatorId = currentOperatorResolver.requireOperatorId(
            ErrorCodeConstants.PRACTITIONER_INVALID_ARGUMENT, "当前会话操作人不能为空");
        String medType = MedType.GENERAL_HOSPITALIZATION.getCode();
        // 快照带了医疗类别就沿用，避免 2402 报文头与入院 2401 不一致
        if (isNotEmpty(command.getMedType())) {
            medType = command.getMedType().trim();
        }
        String mdtrtareaAdmvs = contractPropertiesAccess.findAdmVs(contractBusNo).orElse(null);
        String admDeptCodg = null;
        String admDeptName = null;
        String dscgDeptCodg = null;
        String dscgDeptName = null;
        if (organization != null) {
            admDeptCodg = organization.getYbNo();
            admDeptName = organization.getName();
            dscgDeptCodg = organization.getYbNo();
            dscgDeptName = organization.getName();
        }
        String atddrNo = null;
        String chfpdrName = null;
        if (doctor != null) {
            atddrNo = doctor.getYbNo();
            chfpdrName = doctor.getName();
        }
        IpSettleContext ctx = new IpSettleContext()
            .setContractId(contract.getId())
            .setContractBusNo(contractBusNo)
            .setEncounterId(command.getEncounterId())
            .setEncounterBusNo(encounter.getEncounterBusNo())
            .setPatientId(encounter.getPatientId())
            .setPatientName(encounter.getPatientName())
            .setPatientGender(encounter.getGenderEnum())
            .setBrdy(this.formatBirthDateFor3101(encounter))
            .setAdmissionTime(encounter.getStartTime())
            .setDischargeTime(this.resolveBusinessDischargeTime(encounter.getEncounterId(), encounter.getEndTime()))
            .setSettleMode(command.getSettleMode())
            .setAdmDeptCodg(admDeptCodg)
            .setAdmDeptName(admDeptName)
            .setDscgDeptCodg(dscgDeptCodg)
            .setDscgDeptName(dscgDeptName)
            .setAdmBed(encounter.getBedName())
            .setDscgBed(encounter.getBedName())
            .setDscgWay(encounter.getOutWayCode())
            .setAtddrNo(atddrNo)
            .setChfpdrName(chfpdrName)
            .setMainDiagCode(diagnosis.code())
            .setMainDiagName(diagnosis.name())
            .setAdmDiagDscr(diagnosis.name())
            .setCardlessTrial(command.getCardlessTrial())
            .setMdtrtCertType(command.getMdtrtCertType())
            .setMdtrtCertNo(command.getMdtrtCertNo())
            .setPsnNo(command.getPsnNo())
            .setInsuplcAdmdvs(command.getInsuplcAdmdvs())
            .setInsutype(command.getInsutype())
            .setMedType(medType)
            .setMdtrtareaAdmvs(mdtrtareaAdmvs)
            .setChargeLines(List.of())
            .setMedfeeSumamt(BigDecimal.ZERO)
            .setPaymentDraftId(command.getPaymentDraftId())
            .setOperatorId(operatorId)
            .setTenantId(TenantUtils.getCurrentTenantId())
            .setPsnSetlway(command.getPsnSetlway());
        // Pre：缺人员编号/险种/参保地时用入院资料补齐，2402 报文头才能和 2401 一致
        this.backfillInsuredIdentity(ctx, encounter);
        ctx.setAcctUsedFlag(acctUsedFlagPolicy.resolveForPreSettleOutbound(
            command.getAcctUsedFlag(),
            ctx.getInsuplcAdmdvs(),
            ctx.getMdtrtareaAdmvs()));
        return ctx;
    }

    /** 入院登记上下文：不含收费明细，medfeeSumamt=0。 */
    @Override
    public IpSettleContext enrichAdmission(IpAdmissionCommand command) {
        return buildAdmissionContext(command);
    }

    /**
     * 平台就诊撤销上下文：从 yb_encounter_platform_map 解析 mdtrt_id/psn_no，
     * 并补齐入院时参保地医保区划（供 2404/2405/2302 报文头，避免回落就医地 229900）。
     *
     * @param command 含 encounterId、contractId
     * @return 可供 2404/2405 出站的完整平台就诊命令
     */
    @Override
    public IpEncounterPlatformCommand enrichEncounterPlatform(IpEncounterCommand command) {
        Contract contract = contractReader.requireContractEntity(null, command.getContractId());
        String contractBusNo = contractReader.requireContractBusNo(contract);
        Long tenantId = TenantUtils.getCurrentTenantId();
        String medType = MedType.GENERAL_HOSPITALIZATION.getCode();
        YbEncounterPlatformMap mapped = encounterPlatformMapQueryService
            .findOptionalByEncounterContractMedType(
                command.getEncounterId(), command.getContractId(), medType, tenantId)
            .orElseThrow(() -> new BusinessException(
                ErrorCodeConstants.PRACTITIONER_INVALID_ARGUMENT, "未找到医保就诊映射，无法撤销"));
        Long operatorId = currentOperatorResolver.requireOperatorId(
            ErrorCodeConstants.PRACTITIONER_INVALID_ARGUMENT, "当前会话操作人不能为空");
        // Pre：省平台要求与 2401 入院登记参保地一致；空区划会回落合同就医地 229900 被拒
        InpatientEncounterContextQueryModel encounter = encounterContextQueryService
            .mustGetInpatientContextByEncounterId(command.getEncounterId());
        String encounterBusNo = null;
        if (encounter != null) {
            encounterBusNo = encounter.getEncounterBusNo();
        }
        String insuplcAdmdvs = this.resolveRegisteredInsuplcAdmdvs(
            command.getEncounterId(), tenantId, encounterBusNo);
        // Pre：入院调用日志缺失时回落本次住院预结算快照（与 2305 同源）
        if (isEmpty(insuplcAdmdvs)) {
            insuplcAdmdvs = this.resolveInsuplcFromPreSettle(
                command.getEncounterId(), command.getContractId(), tenantId);
        }
        // Gate：2404/2405/2302 禁止空参保地出站（网关会回落合同就医地 229900 被省平台拒）
        if (isEmpty(insuplcAdmdvs)) {
            throw new BusinessException(
                ChsErrorCodes.INSUPLC_ADMDVS_REQUIRED,
                "无法解析入院参保地医保区划，禁止用就医地冒充；请核对 2401/预结算参保地后再撤销出院或费用");
        }
        return new IpEncounterPlatformCommand()
            .setEncounterId(command.getEncounterId())
            .setContractId(command.getContractId())
            .setContractBusNo(contractBusNo)
            .setMdtrtId(mapped.getMdtrtId())
            .setMedType(mapped.getMedType())
            .setPsnNo(mapped.getPsnNo())
            .setInsuplcAdmdvs(insuplcAdmdvs)
            .setOperatorId(operatorId)
            .setTenantId(tenantId);
    }

    /**
     * 费用明细撤销上下文：复用 enrichEncounterPlatform 补全平台字段（含参保地）。
     *
     * @param command 含 encounterId、contractId、chargeItemIds
     * @return 可供 2302 出站的费用明细撤销命令
     */
    @Override
    public IpRevokeFeeDetailCommand enrichRevokeFeeDetail(IpRevokeFeeDetailCommand command) {
        IpEncounterPlatformCommand platform = enrichEncounterPlatform(
            new IpEncounterCommand()
                .setEncounterId(command.getEncounterId())
                .setContractId(command.getContractId()));
        return new IpRevokeFeeDetailCommand()
            .setEncounterId(platform.getEncounterId())
            .setContractId(platform.getContractId())
            .setContractBusNo(platform.getContractBusNo())
            .setMdtrtId(platform.getMdtrtId())
            .setPsnNo(platform.getPsnNo())
            .setInsuplcAdmdvs(platform.getInsuplcAdmdvs())
            .setOperatorId(platform.getOperatorId())
            .setTenantId(platform.getTenantId())
            .setChargeItemIds(command.getChargeItemIds());
    }

    /**
     * 组装入院登记上下文：不含收费明细，medfeeSumamt=0。
     *
     * @param command 调用方传入的入院登记部分字段
     * @return 可供 2401 使用的完整入院上下文
     */
    private IpSettleContext buildAdmissionContext(IpAdmissionCommand command) {
        Contract contract = contractReader.requireContractEntity(null, command.getContractId());
        String contractBusNo = contractReader.requireContractBusNo(contract);
        InpatientEncounterContextQueryModel encounter = encounterContextQueryService
            .mustGetInpatientContextByEncounterId(command.getEncounterId());
        DiagnosisHeader diagnosis = resolveDiagnosis(command.getEncounterId());
        Organization organization = null;
        if (encounter.getOrganizationId() != null) {
            organization = organizationQueryService.loadOrganizationByIdForDisplay(encounter.getOrganizationId());
        }
        Practitioner doctor = null;
        if (encounter.getAttendingDoctorId() != null) {
            doctor = practitionerQueryService.findById(encounter.getAttendingDoctorId());
        }
        Long operatorId = currentOperatorResolver.requireOperatorId(
            ErrorCodeConstants.PRACTITIONER_INVALID_ARGUMENT, "当前会话操作人不能为空");
        String medType = MedType.GENERAL_HOSPITALIZATION.getCode();
        if (isNotEmpty(command.getMedType())) {
            medType = command.getMedType().trim();
        }
        String mdtrtareaAdmvs = contractPropertiesAccess.findAdmVs(contractBusNo).orElse(null);

        IpSettleContext ctx = new IpSettleContext();
        ctx.setContractId(contract.getId());
        ctx.setContractBusNo(contractBusNo);
        ctx.setEncounterId(command.getEncounterId());
        ctx.setEncounterBusNo(encounter.getEncounterBusNo());
        ctx.setPatientId(encounter.getPatientId());
        // Pre：3101 patient_dtos 姓名/性别/出生日期（对齐门诊 ContextLoader）
        this.applyPatientDemographics(ctx, encounter);
        ctx.setAdmissionTime(encounter.getStartTime());
        ctx.setDischargeTime(this.resolveBusinessDischargeTime(encounter.getEncounterId(), encounter.getEndTime()));
        if (organization != null) {
            ctx.setAdmDeptCodg(organization.getYbNo());
            ctx.setAdmDeptName(organization.getName());
            ctx.setDscgDeptCodg(organization.getYbNo());
            ctx.setDscgDeptName(organization.getName());
        }
        ctx.setAdmBed(encounter.getBedName());
        ctx.setDscgBed(encounter.getBedName());
        ctx.setDscgWay(encounter.getOutWayCode());
        if (doctor == null) {
            throw new BusinessException("INS-011", "2401 医保入院须选择主治医生");
        }
        if (isEmpty(doctor.getYbNo())) {
            throw new BusinessException("INS-011", "2401 主治医生缺少医保编码(yb_no): " + doctor.getName());
        }
        ctx.setAtddrNo(doctor.getYbNo());
        ctx.setChfpdrName(doctor.getName());
        ctx.setMainDiagCode(diagnosis.code());
        ctx.setMainDiagName(diagnosis.name());
        ctx.setAdmDiagDscr(diagnosis.name());
        ctx.setMdtrtCertType(command.getMdtrtCertType());
        ctx.setMdtrtCertNo(command.getMdtrtCertNo());
        ctx.setPsnNo(command.getPsnNo());
        // 登记窗口更正入院科室：不再次读卡，用患者身份证补齐 2403 就诊凭证
        if (Boolean.TRUE.equals(command.getIdCardAsMdtrtCert())) {
            if (isEmpty(ctx.getMdtrtCertType())) {
                ctx.setMdtrtCertType(MdtrtCertType.ID_CARD.getCode());
            }
            if (isEmpty(ctx.getMdtrtCertNo())) {
                if (isEmpty(encounter.getIdCard())) {
                    throw new BusinessException("INS-011", "患者缺少身份证号，无法向医保变更入院科室");
                }
                ctx.setMdtrtCertNo(encounter.getIdCard().trim());
            }
        }
        ctx.setInsuplcAdmdvs(command.getInsuplcAdmdvs());
        ctx.setInsutype(command.getInsutype());
        ctx.setMedType(medType);
        ctx.setMdtrtareaAdmvs(mdtrtareaAdmvs);
        ctx.setChargeLines(List.of());
        ctx.setMedfeeSumamt(BigDecimal.ZERO);
        ctx.setOperatorId(operatorId);
        ctx.setTenantId(TenantUtils.getCurrentTenantId());
        // 科室变更不再读卡：空参保地会落成医院就医地，平台要求与 2401 报文头一致
        if (isEmpty(ctx.getInsuplcAdmdvs())) {
            String registeredAdmdvs = this.resolveRegisteredInsuplcAdmdvs(
                command.getEncounterId(), ctx.getTenantId(), encounter.getEncounterBusNo());
            if (isNotEmpty(registeredAdmdvs)) {
                ctx.setInsuplcAdmdvs(registeredAdmdvs);
            }
        }
        return ctx;
    }

    /**
     * 从本次住院预结算快照取参保地医保区划（入院日志缺失时的回落）。
     *
     * @param encounterId 住院就诊主键
     * @param contractId  费用性质主键；非空时优先同契约行
     * @param tenantId    租户主键
     * @return 区划编码；无快照或字段空时 null
     */
    private String resolveInsuplcFromPreSettle(Long encounterId, Long contractId, Long tenantId) {
        if (encounterId == null || tenantId == null) {
            return null;
        }
        List<YbInpatientPreSettle> preRows = inpatientPreSettleQueryService.listByEncounterIds(
            List.of(encounterId), tenantId);
        if (preRows == null || preRows.isEmpty()) {
            return null;
        }
        String anyAdmdvs = null;
        for (YbInpatientPreSettle row : preRows) {
            // 空行或未记参保地不能当回落源
            if (row == null || isEmpty(row.getInsuplcAdmdvs())) {
                continue;
            }
            String admdvs = row.getInsuplcAdmdvs().trim();
            // 同契约预结算优先，避免串到别的费用性质
            if (contractId != null && contractId.equals(row.getContractId())) {
                return admdvs;
            }
            if (isEmpty(anyAdmdvs)) {
                anyAdmdvs = admdvs;
            }
        }
        return anyAdmdvs;
    }

    /**
     * 取本次住院 2401 成功报文里的参保地医保区划。
     *
     * <p>调用日志只存 input。2401 的 {@code mdtrtinfo.insuplc_admdvs} 与当时报文头相同。</p>
     *
     * @param encounterId    住院就诊主键
     * @param tenantId       租户主键
     * @param encounterBusNo 住院号，日志未挂就诊主键时用它到 2401 报文里对
     * @return 区划编码；没有成功入院报文时 null
     */
    private String resolveRegisteredInsuplcAdmdvs(Long encounterId, Long tenantId, String encounterBusNo) {
        if (tenantId == null) {
            return null;
        }
        if (encounterId != null) {
            List<YbInvokeLog> logs = invokeLogQueryService.listByEncounterIdAndInfno(
                encounterId, ChsInfNo.INPATIENT_ADMISSION, tenantId);
            String fromEncounter = this.firstAdmissionInsuplc(logs, null);
            if (isNotEmpty(fromEncounter)) {
                return fromEncounter;
            }
        }
        // 这条 2401 没写下 encounter_id，报文里的住院号和参保地还在
        if (isEmpty(encounterBusNo)) {
            return null;
        }
        List<YbInvokeLog> byIptNo = invokeLogQueryService.listSuccessfulAdmissionsContainingIptNo(
            encounterBusNo, tenantId);
        return this.firstAdmissionInsuplc(byIptNo, encounterBusNo.trim());
    }

    /**
     * 从 2401 日志里取参保地。传入住院号时必须和报文 {@code ipt_no} 一致。
     *
     * @param logs           候选日志，新的在前
     * @param requiredIptNo  要求的住院号；空则不核对
     * @return 参保地区划；没有则 null
     */
    private String firstAdmissionInsuplc(List<YbInvokeLog> logs, String requiredIptNo) {
        if (logs == null) {
            return null;
        }
        for (YbInvokeLog row : logs) {
            // 失败的 2401 不能当参保地来源
            if (row == null || !ChsPlatformCodes.INFCODE_SUCCESS.equals(row.getInfcode())) {
                continue;
            }
            if (isNotEmpty(requiredIptNo)) {
                String iptNo = this.readMdtrtField(row.getRequestJson(), "ipt_no");
                // 模糊命中了别的住院号，不能拿它的参保地
                if (!requiredIptNo.equals(iptNo)) {
                    continue;
                }
            }
            String admdvs = this.readMdtrtField(row.getRequestJson(), "insuplc_admdvs");
            if (isNotEmpty(admdvs)) {
                return admdvs;
            }
        }
        return null;
    }

    /**
     * 从 2401 input JSON 读取 {@code mdtrtinfo} 下的字段。
     *
     * @param requestJson 调用日志中的请求 JSON
     * @param fieldName   平台字段名，如 {@code insuplc_admdvs}、{@code ipt_no}
     * @return 去空白后的值；缺失或无法解析时 null
     */
    private String readMdtrtField(String requestJson, String fieldName) {
        if (isEmpty(requestJson)) {
            return null;
        }
        JSONObject root;
        try {
            root = JSON.parseObject(requestJson);
        } catch (RuntimeException ex) {
            // 报文损坏时不当成参保地，避免把医院就医地再送上去
            return null;
        }
        if (root == null) {
            return null;
        }
        JSONObject mdtrtinfo = root.getJSONObject("mdtrtinfo");
        if (mdtrtinfo == null) {
            return null;
        }
        String admdvs = mdtrtinfo.getString(fieldName);
        if (isEmpty(admdvs)) {
            return null;
        }
        return admdvs.trim();
    }

    /**
     * 按 ID 批量加载收费项，数量与请求不一致时抛错。
     *
     * @param chargeItemIds 收费项 ID 列表（不可空）
     * @return 与请求 ID 一一对应的收费项实体
     */
    private List<ChargeItem> loadChargeItems(List<Long> chargeItemIds) {
        // Gate：禁止对空列表调 size，避免 NPE
        if (chargeItemIds == null || chargeItemIds.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.CHARGE_ITEM_NOT_FOUND, "收费项 ID 不能为空");
        }
        // Pre：快照/展开可能带重复 id；库查询为集合语义，按去重后条数校验
        List<Long> distinctIds = new ArrayList<>(new LinkedHashSet<>(chargeItemIds));
        ChargeItemQueryCommand query = new ChargeItemQueryCommand();
        query.setIds(distinctIds);
        List<ChargeItem> chargeItems = chargeItemQueryService.loadChargeItemsByIds(query);
        if (chargeItems.size() != distinctIds.size()) {
            throw new BusinessException(ErrorCodeConstants.CHARGE_ITEM_NOT_FOUND, "收费项不完整");
        }
        return chargeItems;
    }

    /**
     * 核心组装：契约、就诊、收费明细行、诊断、追溯码计数、操作员等写入 {@link IpSettleContext}。
     *
     * @param command 调用方已填写的参保人/凭证等字段
     * @param chargeItems 本组收费项
     * @return 可供 2301/2303/2304 使用的完整上下文
     */
    private IpSettleContext buildContext(IpPreSettleCommand command, List<ChargeItem> chargeItems) {
        Contract contract = contractReader.requireContractEntity(null, command.getContractId());
        String contractBusNo = contractReader.requireContractBusNo(contract);
        InpatientEncounterContextQueryModel encounter = encounterContextQueryService
            .mustGetInpatientContextByEncounterId(command.getEncounterId());

        DiagnosisHeader diagnosis = resolveDiagnosis(command.getEncounterId());
        Organization organization = null;
        if (encounter.getOrganizationId() != null) {
            organization = organizationQueryService.loadOrganizationByIdForDisplay(encounter.getOrganizationId());
        }
        Practitioner doctor = null;
        if (encounter.getAttendingDoctorId() != null) {
            doctor = practitionerQueryService.findById(encounter.getAttendingDoctorId());
        }

        // Pre：父/子/混传统一归父根，只按根展开子冻价，禁止父+子双计
        List<ChargeItem> expandRoots = activityPackageFeeExpandSupport.normalizeToExpandRoots(chargeItems);
        Map<Long, ChargeItemDefinition> definitionMap = buildDefinitionMap(expandRoots);
        Map<String, ProductDefinitionCatalogQueryModel> productMap = loadProducts(expandRoots, definitionMap);
        // Pre：国家目录包装/计价单位（2301 限价折算优先于院内药典）
        Map<String, NationalCatalogPackHint> packHintByYbNo = nationalCatalogItemLookup
            .loadPackHintsByHilistCodes(
                contract.getId(),
                TenantUtils.getCurrentTenantId(),
                collectYbNos(productMap));
        // Pre：收费行→药品申请/发放批号，供 DD §4.3 主表比例优先
        ChsSettlementDrugTraceRatioResolver.SettlementDrugTraceBatchContext drugTraceContext =
            settlementDrugTraceRatioResolver.prepare(expandRoots);
        // Pre：父产品映射 → 套餐子表一次预取（仅判断是否套餐，不取定价）
        Map<Long, ProductDefinitionCatalogQueryModel> parentProductByItemId = new HashMap<>();
        for (ChargeItem item : expandRoots) {
            if (item == null || item.getId() == null) {
                continue;
            }
            parentProductByItemId.put(item.getId(), this.resolveProduct(item, productMap, definitionMap));
        }
        ChsActivityPackageFeeExpandSupport.PackageExpandBatchContext packageBatch =
            activityPackageFeeExpandSupport.prepare(expandRoots, parentProductByItemId);
        // Pre：按就诊一次拉粘性流水（含 REVOKED），禁止再扫子账单树 + 大 IN
        Map<Long, String> stickyFeedetlByChargeItemId =
            inpatientFeeUploadQueryService.mapFeedetlSnByEncounterId(
                command.getEncounterId(), TenantUtils.getCurrentTenantId());
        packageBatch = packageBatch.withStickyFeedetl(stickyFeedetlByChargeItemId);
        // Pre：冲销源收费项一次装载，供 2301 init_feedetl_sn（根+原子，覆盖反结链）
        Map<Long, ChargeItem> refundSourceById =
            ChsFeeRefundInitFeedetlSupport.loadRefundSources(chargeItemQueryService, chargeItems);
        // Pre：先展开全部 slice，收集 yb_no 后一次加载局文 overlay
        List<IpFeeSliceWork> sliceWorks = new ArrayList<>();
        LinkedHashSet<String> hilistCodes = new LinkedHashSet<>();
        LinkedHashSet<String> missingCatalogParts = new LinkedHashSet<>();
        for (ChargeItem item : expandRoots) {
            // Gate：归并后仍出现子行则跳过，避免与父根展开重复计费
            if (item == null || item.getParentId() != null) {
                continue;
            }
            ProductDefinitionCatalogQueryModel parentProduct = parentProductByItemId.get(item.getId());
            ChargeItemDefinition definitionForGate = null;
            if (item.getDefinitionId() != null) {
                definitionForGate = definitionMap.get(item.getDefinitionId());
            }
            String parentDisplayName = null;
            if (definitionForGate != null && isNotEmpty(definitionForGate.getChargeName())) {
                parentDisplayName = definitionForGate.getChargeName().trim();
            }
            // Pre：带子项诊疗只展开子项账单（父项通常无 yb_no）
            List<ChsFeeUploadSlice> slices = activityPackageFeeExpandSupport.expandToUploadSlices(
                item, parentProduct, parentDisplayName, packageBatch);
            for (ChsFeeUploadSlice slice : slices) {
                ProductDefinitionCatalogQueryModel product = slice.getProduct();
                String itemDisplayName = slice.getDisplayName();
                if (isEmpty(itemDisplayName)) {
                    itemDisplayName = parentDisplayName;
                }
                // Gate：无国家目录编码先记下项目编码，本批扫完再整单拒绝 2301
                if (product == null || isEmpty(product.getYbNo())) {
                    String itemCode = null;
                    if (product != null) {
                        itemCode = product.getProductBusNo();
                    }
                    missingCatalogParts.add(
                        ChsUnmappedCatalogMessageSupport.formatItem(itemCode, itemDisplayName));
                    continue;
                }
                hilistCodes.add(product.getYbNo().trim());
                sliceWorks.add(new IpFeeSliceWork(item, slice, product, itemDisplayName, definitionForGate));
            }
        }
        // Gate：任一行未对码则整单不上传，提示带项目编码
        String missingCatalogMessage = ChsUnmappedCatalogMessageSupport.joinBlockMessage(missingCatalogParts);
        if (isNotEmpty(missingCatalogMessage)) {
            throw new BusinessException("INS-011", missingCatalogMessage);
        }
        Map<String, YbNationalCatalogNoticeOverlay> overlayByHilist =
            catalogNoticeComplianceAssertSupport.preloadOverlays(
                TenantUtils.getCurrentTenantId(), contract.getId(), hilistCodes);
        List<IpSettleChargeLine> lines = new ArrayList<>();
        List<TcmdrugUsedWayResolver.HerbLine> herbMetas = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        int drugTracCnt = 0;
        int mcsTracCnt = 0;
        Map<Long, MedicationDefinition> medicationById = new HashMap<>();
        for (IpFeeSliceWork work : sliceWorks) {
            ChargeItem item = work.item();
            ChsFeeUploadSlice slice = work.slice();
            ProductDefinitionCatalogQueryModel product = work.product();
            String itemDisplayName = work.itemDisplayName();
            catalogNoticeComplianceAssertSupport.assertAllowed(
                TenantUtils.getCurrentTenantId(),
                contract.getId(),
                product.getYbNo().trim(),
                product.getProductBusNo(),
                slice.getPric(),
                itemDisplayName,
                product.getProductDefinitionId(),
                product.getProductTableName(),
                overlayByHilist);
            MedicationDefinition medForFee = null;
            if (isNotEmpty(product.getProductTableName())) {
                // DD §4.3：药品两分支 floor；比例=收费行对应 req/发药批号→主表优先，否则药典
                if (SettlementTraceCountSupport.isMedication(product.getProductTableName())) {
                    // 有药品定义才加载药典贴码单位/比例
                    if (product.getProductDefinitionId() != null) {
                        medForFee = medicationById.get(product.getProductDefinitionId());
                        // 本批未缓存：读药典实体
                        if (medForFee == null) {
                            medForFee = medicationDefinitionQueryService
                                .findOptionalMedicationDefinitionEntityById(product.getProductDefinitionId())
                                .orElse(null);
                            // 读到药典实体：写入本批缓存防 N+1
                            if (medForFee != null) {
                                medicationById.put(product.getProductDefinitionId(), medForFee);
                            }
                        }
                    }
                    String chargeUnit = item.getQuantityUnit();
                    String catalogUnit = null;
                    BigDecimal catalogRatio = null;
                    // 药典命中：作为主表缺失时的回落
                    if (medForFee != null) {
                        catalogUnit = medForFee.getTraceUnitCode();
                        catalogRatio = medForFee.getTraceUnitRatio();
                    }
                    ChsSettlementDrugTraceRatioResolver.ResolvedDrugTraceUnit resolved =
                        settlementDrugTraceRatioResolver.resolve(
                            item,
                            product.getProductDefinitionId(),
                            catalogUnit,
                            catalogRatio,
                            drugTraceContext);
                    // 追溯码计数仍按收费单位数量（勿用折片后 cnt）
                    drugTracCnt += SettlementTraceCountSupport.countDrugTracUnits(
                        product.getProductTableName(),
                        slice.getCnt(),
                        chargeUnit,
                        resolved.traceUnitCode(),
                        resolved.traceUnitRatio());
                } else {
                    // 耗材：仍按 mcs_trac_cnt 原口径 floor
                    mcsTracCnt += SettlementTraceCountSupport.countMcsTracUnits(
                        product.getProductTableName(), slice.getCnt());
                }
            }
            // Pre：药品按盒收费时 cnt/pric 折成目录计价单位，对齐医保限价口径；
            // 权威行额=totalPrice，禁止已是片时用舍入 unit×qty 盖掉（拆零包装锚分差）
            String fullYbNo = product.getYbNo().trim();
            NationalCatalogPackHint packHint = resolvePackHint(packHintByYbNo, fullYbNo, contract.getId());
            SettlementFeeUnitConvertSupport.FeeUploadQtyPrice uploadQtyPrice =
                SettlementFeeUnitConvertSupport.toSplitUnit(
                    medForFee,
                    item.getQuantityUnit(),
                    slice.getCnt(),
                    slice.getPric(),
                    packHint,
                    slice.getDetItemFeeSumamt());
            IpSettleChargeLine line = new IpSettleChargeLine();
            line.setChargeItemId(slice.getChargeItemId());
            line.setFeedetlSn(slice.getFeedetlSn());
            // Pre：退单行写原费用流水（refund_id → 正数行 feedetl_sn）
            String initFeedetlSn = ChsFeeRefundInitFeedetlSupport.resolveInitFeedetlSn(
                item, slice.getFeedetlSn(), refundSourceById);
            if (isNotEmpty(initFeedetlSn)) {
                line.setInitFeedetlSn(initFeedetlSn);
            }
            // 2301 耗材：低值 med_list_codg 截前15；高值传完整 yb_no；medins_list_codg 始终完整码
            line.setMedListCodg(SettlementTraceCountSupport.toPlatformMedListCodg(
                product.getProductTableName(), fullYbNo, product.getHvcmFlag()));
            line.setMedinsListCodg(resolveMedinsListCodg(product, fullYbNo));
            line.setItemName(resolveChargeItemDisplayName(
                itemDisplayName, product, work.definitionForGate()));
            // Pre：平台拒付回写须带院内项目编码，避免只剩截断后的目录码
            if (isNotEmpty(product.getProductBusNo())) {
                line.setItemBusNo(product.getProductBusNo().trim());
            }
            // Pre：失败提示须写明药品/耗材/诊疗，避免只剩平台截断码
            line.setCatalogKind(SettlementTraceCountSupport.catalogKindLabel(product.getProductTableName()));
            // Pre：折片后金额须与 pric×cnt 一致（2204/2301 费用分割校验；6 位单价平摊）
            line.setDetItemFeeSumamt(uploadQtyPrice.sumamtOr(slice.getDetItemFeeSumamt()));
            line.setCnt(uploadQtyPrice.cnt());
            line.setPric(uploadQtyPrice.pric());
            // Gate：负数 cnt 必须已带 init_feedetl_sn，避免平台 HospFeeDtlBO_121
            ChsFeeRefundInitFeedetlSupport.assertNegativeCntHasInit(
                line.getCnt(), line.getInitFeedetlSn(), line.getFeedetlSn());
            line.setFeeOcurTime(item.getOccurrenceTime());
            if (isNotEmpty(item.getPrescriptionNo())) {
                line.setDrordNo(item.getPrescriptionNo().trim());
            }
            if (organization != null) {
                line.setBilgDeptCodg(organization.getYbNo());
                line.setBilgDeptName(organization.getName());
            }
            if (doctor != null) {
                line.setBilgDrCodg(doctor.getYbNo());
                line.setBilgDrName(doctor.getName());
            }
            lines.add(line);
            herbMetas.add(TcmdrugUsedWayResolver.of(
                item.getPrescriptionNo(),
                product.getProductDefinitionId(),
                fullYbNo,
                slice.getChargeItemId(),
                TcmdrugUsedWayResolver.isHerbalMedication(medForFee)));
            // Pre：medfee_sumamt 与上传明细合计一致（6 位单价平摊后通常=院内合计）
            total = total.add(MonetaryAmountSupport.nullToZero(line.getDetItemFeeSumamt()));
        }
        // Pre：同处方中草药味数 >5 传复方，否则单方；非中草药不填
        Map<String, String> tcmdrugUsedWayByRx =
            TcmdrugUsedWayResolver.resolveCodeByPrescription(herbMetas);
        for (int i = 0; i < lines.size(); i++) {
            String usedWay = TcmdrugUsedWayResolver.codeOrNull(herbMetas.get(i), tcmdrugUsedWayByRx);
            // 非中草药：报文不传 tcmdrug_used_way
            if (isEmpty(usedWay)) {
                continue;
            }
            lines.get(i).setTcmdrugUsedWay(usedWay);
        }

        Long operatorId = currentOperatorResolver.requireOperatorId(
            ErrorCodeConstants.PRACTITIONER_INVALID_ARGUMENT, "当前会话操作人不能为空");
        String medType = MedType.GENERAL_HOSPITALIZATION.getCode();
        if (isNotEmpty(command.getMedType())) {
            medType = command.getMedType().trim();
        }
        String mdtrtareaAdmvs = contractPropertiesAccess.findAdmVs(contractBusNo).orElse(null);

        String admDeptCodg = null;
        String admDeptName = null;
        String dscgDeptCodg = null;
        String dscgDeptName = null;
        if (organization != null) {
            admDeptCodg = organization.getYbNo();
            admDeptName = organization.getName();
            dscgDeptCodg = organization.getYbNo();
            dscgDeptName = organization.getName();
        }
        String atddrNo = null;
        String chfpdrName = null;
        if (doctor != null) {
            atddrNo = doctor.getYbNo();
            chfpdrName = doctor.getName();
        }
        // Pre：零售/上传分差落上下文，供预结算/正式结算快照与日结勾稽
        SettlementRetailUploadDiffSupport.RetailUploadDiffAmounts retailUploadDiff =
            SettlementRetailUploadDiffSupport.of(sumChargeItemRetailTotal(chargeItems), total);

        IpSettleContext ctx = new IpSettleContext()
            .setContractId(contract.getId())
            .setContractBusNo(contractBusNo)
            .setEncounterId(command.getEncounterId())
            .setEncounterBusNo(encounter.getEncounterBusNo())
            .setPatientId(encounter.getPatientId())
            // Pre：3101 patient_dtos 姓名/性别/出生日期（对齐门诊 ContextLoader）
            .setPatientName(encounter.getPatientName())
            .setPatientGender(encounter.getGenderEnum())
            .setBrdy(this.formatBirthDateFor3101(encounter))
            .setAdmissionTime(encounter.getStartTime())
            .setDischargeTime(this.resolveBusinessDischargeTime(encounter.getEncounterId(), encounter.getEndTime()))
            .setSettleMode(command.getSettleMode())
            .setAdmDeptCodg(admDeptCodg)
            .setAdmDeptName(admDeptName)
            .setDscgDeptCodg(dscgDeptCodg)
            .setDscgDeptName(dscgDeptName)
            .setAdmBed(encounter.getBedName())
            .setDscgBed(encounter.getBedName())
            .setDscgWay(encounter.getOutWayCode())
            .setAtddrNo(atddrNo)
            .setChfpdrName(chfpdrName)
            .setMainDiagCode(diagnosis.code())
            .setMainDiagName(diagnosis.name())
            .setAdmDiagDscr(diagnosis.name())
            .setCardlessTrial(command.getCardlessTrial())
            .setMdtrtCertType(command.getMdtrtCertType())
            .setMdtrtCertNo(command.getMdtrtCertNo())
            .setPsnNo(command.getPsnNo())
            .setInsuplcAdmdvs(command.getInsuplcAdmdvs())
            .setInsutype(command.getInsutype())
            .setMedType(medType)
            .setMdtrtareaAdmvs(mdtrtareaAdmvs)
            .setChargeLines(lines)
            .setMedfeeSumamt(total)
            .setRetailMedfeeSumamt(retailUploadDiff.retailMedfeeSumamt())
            .setUploadMedfeeSumamt(retailUploadDiff.uploadMedfeeSumamt())
            .setRetailUploadDiffAmt(retailUploadDiff.retailUploadDiffAmt())
            .setPaymentDraftId(command.getPaymentDraftId())
            .setOperatorId(operatorId)
            .setTenantId(TenantUtils.getCurrentTenantId())
            .setPsnSetlway(command.getPsnSetlway())
            .setMinpacuntDrugTracCnt(drugTracCnt)
            .setMcsTracCnt(mcsTracCnt);
        // Pre：缺人员编号/险种/参保地/就诊凭证时用入院资料与人缓存补齐
        this.backfillInsuredIdentity(ctx, encounter);
        // Pre：回填后再解析 acct_used_flag（省外主线可放开 3；院点策略可覆盖）
        ctx.setAcctUsedFlag(acctUsedFlagPolicy.resolveForPreSettleOutbound(
            command.getAcctUsedFlag(),
            ctx.getInsuplcAdmdvs(),
            ctx.getMdtrtareaAdmvs()));
        return ctx;
    }

    /**
     * 预结算/费用上传上下文缺参保身份或就诊凭证时，从入院映射、登记账户、历史预结算和人员缓存回填。
     *
     * <p>收费处常已带回 {@code psnNo} 但漏传 {@code mdtrtCert*}：旧逻辑早退导致 2301 抛「就诊凭证不能为空」。
     * 缺凭证时优先人缓存当日读卡结果，再回落患者身份证（类型 02）；无卡试算同样不复用社保卡卡密。</p>
     *
     * @param ctx       已写入请求字段的住院结算上下文
     * @param encounter 住院就诊投影（含身份证号）
     */
    private void backfillInsuredIdentity(IpSettleContext ctx, InpatientEncounterContextQueryModel encounter) {
        boolean needPsn = isEmpty(ctx.getPsnNo());
        boolean needInsutype = isEmpty(ctx.getInsutype());
        boolean needAdmdvs = isEmpty(ctx.getInsuplcAdmdvs());
        boolean needCertType = isEmpty(ctx.getMdtrtCertType());
        boolean needCertNo = isEmpty(ctx.getMdtrtCertNo());
        // Gate：参保身份与就诊凭证都齐则无需回填
        if (!needPsn && !needInsutype && !needAdmdvs && !needCertType && !needCertNo) {
            return;
        }
        Long tenantId = ctx.getTenantId();
        String medType = ctx.getMedType();
        if (isEmpty(medType)) {
            medType = MedType.GENERAL_HOSPITALIZATION.getCode();
        }
        if (needPsn && ctx.getEncounterId() != null && ctx.getContractId() != null && tenantId != null) {
            YbEncounterPlatformMap mapped = encounterPlatformMapQueryService
                .findOptionalByEncounterContractMedType(ctx.getEncounterId(), ctx.getContractId(), medType, tenantId)
                .orElse(null);
            if (mapped != null && isNotEmpty(mapped.getPsnNo())) {
                ctx.setPsnNo(mapped.getPsnNo().trim());
                needPsn = false;
            }
        }
        if (needInsutype && encounter != null && encounter.getPatientId() != null && ctx.getEncounterId() != null) {
            Account registrationAccount = accountQueryService.getRegistrationAccount(
                encounter.getPatientId(), ctx.getEncounterId());
            if (registrationAccount != null && isNotEmpty(registrationAccount.getInsutype())) {
                ctx.setInsutype(registrationAccount.getInsutype().trim());
                needInsutype = false;
            }
        }
        if ((needPsn || needInsutype || needAdmdvs || needCertType || needCertNo)
            && ctx.getEncounterId() != null
            && tenantId != null) {
            List<YbInpatientPreSettle> preRows = inpatientPreSettleQueryService.listByEncounterIds(
                List.of(ctx.getEncounterId()), tenantId);
            YbInpatientPreSettle matched = null;
            for (YbInpatientPreSettle row : preRows) {
                if (row == null) {
                    continue;
                }
                if (ctx.getContractId() != null && !ctx.getContractId().equals(row.getContractId())) {
                    continue;
                }
                matched = row;
                break;
            }
            if (matched != null) {
                if (needPsn && isNotEmpty(matched.getPsnNo())) {
                    ctx.setPsnNo(matched.getPsnNo().trim());
                    needPsn = false;
                }
                if (needInsutype && isNotEmpty(matched.getInsutype())) {
                    ctx.setInsutype(matched.getInsutype().trim());
                    needInsutype = false;
                }
                if (needAdmdvs && isNotEmpty(matched.getInsuplcAdmdvs())) {
                    ctx.setInsuplcAdmdvs(matched.getInsuplcAdmdvs().trim());
                    needAdmdvs = false;
                }
                // Pre：历史预结曾落过就诊凭证，收费处漏传时先复用
                if (needCertType && isNotEmpty(matched.getMdtrtCertType())) {
                    ctx.setMdtrtCertType(matched.getMdtrtCertType().trim());
                    needCertType = false;
                }
                if (needCertNo && isNotEmpty(matched.getMdtrtCertNo())) {
                    ctx.setMdtrtCertNo(matched.getMdtrtCertNo().trim());
                    needCertNo = false;
                }
            }
        }
        if ((needPsn || needInsutype || needAdmdvs || needCertType || needCertNo)
            && ctx.getContractId() != null
            && tenantId != null
            && encounter != null
            && isNotEmpty(encounter.getIdCard())) {
            YbPersonCache cache = personCacheDomainService.findLatestByContractIdAndIdCard(
                ctx.getContractId(), encounter.getIdCard().trim(), tenantId).orElse(null);
            if (cache != null) {
                if (needPsn && isNotEmpty(cache.getPsnNo())) {
                    ctx.setPsnNo(cache.getPsnNo().trim());
                }
                if (needInsutype && isNotEmpty(cache.getInsutype())) {
                    ctx.setInsutype(cache.getInsutype().trim());
                }
                if (needAdmdvs && isNotEmpty(cache.getInsuplcAdmdvs())) {
                    ctx.setInsuplcAdmdvs(cache.getInsuplcAdmdvs().trim());
                }
                // Pre：人缓存当日读卡凭证优先于身份证兜底（含社保卡卡密）
                if (needCertType && isNotEmpty(cache.getMdtrtCertType())) {
                    ctx.setMdtrtCertType(cache.getMdtrtCertType().trim());
                    needCertType = false;
                }
                if (needCertNo && isNotEmpty(cache.getMdtrtCertNo())) {
                    ctx.setMdtrtCertNo(cache.getMdtrtCertNo().trim());
                    needCertNo = false;
                }
            }
        }
        // Pre：仍缺则用患者身份证（02）；无卡试算与收费处漏传同口径，避免省平台 FMI 空凭证失败
        if (needCertType) {
            ctx.setMdtrtCertType(MdtrtCertType.ID_CARD.getCode());
        }
        if (needCertNo
            && encounter != null
            && isNotEmpty(encounter.getIdCard())) {
            ctx.setMdtrtCertNo(encounter.getIdCard().trim());
        }
    }

    /**
     * 业务出院时间：出院医嘱计划时间优先，回落 Encounter.endTime。
     *
     * @param encounterId      就诊主键
     * @param encounterEndTime 就诊 end_time；可空
     * @return 计划出院或 endTime；皆空则 null
     */
    private LocalDateTime resolveBusinessDischargeTime(Long encounterId, LocalDateTime encounterEndTime) {
        if (encounterId == null) {
            return encounterEndTime;
        }
        Map<Long, LocalDateTime> planned =
            serviceRequestQueryService.mapDischargePlannedTimeByEncounterIds(Set.of(encounterId));
        LocalDateTime fromAdvice = planned.get(encounterId);
        if (fromAdvice != null) {
            return fromAdvice;
        }
        return encounterEndTime;
    }

    /**
     * 将 Encounter 患者姓名/性别/出生日期写入住院结算上下文，供 3101 {@code patient_dtos}。
     *
     * @param ctx       待补齐的住院上下文
     * @param encounter 已装载的住院就诊投影（含患者人口学）
     */
    private void applyPatientDemographics(
            IpSettleContext ctx,
            InpatientEncounterContextQueryModel encounter) {
        // Gate：无就诊投影则无法补患者节点
        if (ctx == null || encounter == null) {
            return;
        }
        ctx.setPatientName(encounter.getPatientName());
        ctx.setPatientGender(encounter.getGenderEnum());
        ctx.setBrdy(this.formatBirthDateFor3101(encounter));
    }

    /**
     * Encounter 出生日期 → 3101 {@code brdy}（yyyy-MM-dd）；缺失则返回 null。
     *
     * @param encounter 住院就诊投影
     * @return 平台出生日期串；无出生日期时为 null
     */
    private String formatBirthDateFor3101(InpatientEncounterContextQueryModel encounter) {
        // Gate：无出生日期则 3101 会缺 brdy，由门禁本地总检拦截
        if (encounter == null || encounter.getBirthDate() == null) {
            return null;
        }
        return encounter.getBirthDate().toLocalDate()
            .format(GeneralSharedConstants.DATE_DISPLAY_FORMATTER);
    }

    /**
     * 从就诊诊断链解析主诊断，供 2401/2303 及费用明细上传使用。
     *
     * @param encounterId 就诊 ID
     * @return 主诊断编码与名称
     */
    private DiagnosisHeader resolveDiagnosis(Long encounterId) {
        InsuranceDiagnosisCodeAssembler.MainDiagnosis diagnosis = InsuranceDiagnosisCodeAssembler.resolveMainDiagnosis(
            encounterId, encounterQueryService, conditionDefinitionQueryService);
        return new DiagnosisHeader(diagnosis.code(), diagnosis.name());
    }

    /** 主诊断编码与名称的内部载体。 */
    private record DiagnosisHeader(String code, String name) {
    }

    /**
     * 展开后待门禁/组行的工作单元（先批 overlay 再逐行 assert）。
     *
     * @param item              院内收费项
     * @param slice             上传逻辑行
     * @param product           产品投影（已含 yb_no）
     * @param itemDisplayName   展示名
     * @param definitionForGate 定价定义（可空）
     */
    private record IpFeeSliceWork(
        ChargeItem item,
        ChsFeeUploadSlice slice,
        ProductDefinitionCatalogQueryModel product,
        String itemDisplayName,
        ChargeItemDefinition definitionForGate) {
    }

    /**
     * 汇总本组收费项院内零售合计（父项 total_price；与账单一致）。
     *
     * @param chargeItems 收费项
     * @return 行金额加总（未两位化；分差支持内会 scaleSettle）
     */
    private static BigDecimal sumChargeItemRetailTotal(List<ChargeItem> chargeItems) {
        BigDecimal retail = BigDecimal.ZERO;
        if (chargeItems == null || chargeItems.isEmpty()) {
            return retail;
        }
        for (ChargeItem item : chargeItems) {
            if (item == null) {
                continue;
            }
            retail = retail.add(MonetaryAmountSupport.nullToZero(item.getTotalPrice()));
        }
        return retail;
    }

    /** 从已加载产品投影收集国家码（供批量读目录包装）。 */
    private static LinkedHashSet<String> collectYbNos(
        Map<String, ProductDefinitionCatalogQueryModel> productMap) {
        LinkedHashSet<String> codes = new LinkedHashSet<>();
        if (productMap == null || productMap.isEmpty()) {
            return codes;
        }
        for (ProductDefinitionCatalogQueryModel product : productMap.values()) {
            if (product != null && isNotEmpty(product.getYbNo())) {
                codes.add(product.getYbNo().trim());
            }
        }
        return codes;
    }

    /**
     * 取目录包装 hint；套餐子项码未预载时补查一次写入缓存。
     */
    private NationalCatalogPackHint resolvePackHint(
        Map<String, NationalCatalogPackHint> packHintByYbNo,
        String ybNo,
        Long contractId) {
        if (isEmpty(ybNo) || packHintByYbNo == null) {
            return null;
        }
        String code = ybNo.trim();
        if (packHintByYbNo.containsKey(code)) {
            return packHintByYbNo.get(code);
        }
        Map<String, NationalCatalogPackHint> loaded = nationalCatalogItemLookup.loadPackHintsByHilistCodes(
            contractId, TenantUtils.getCurrentTenantId(), List.of(code));
        NationalCatalogPackHint hint = loaded.get(code);
        packHintByYbNo.put(code, hint);
        return hint;
    }

    /**
     * 批量加载收费项关联的国家目录产品定义。
     *
     * @param chargeItems 收费项列表
     * @param definitionMap chargeItemDefinitionId → 定义
     * @return 复合键 → 目录查询模型；无关联产品时返回空 Map
     */
    private Map<String, ProductDefinitionCatalogQueryModel> loadProducts(
        List<ChargeItem> chargeItems,
        Map<Long, ChargeItemDefinition> definitionMap) {
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        for (ChargeItem item : chargeItems) {
            ChargeItemDefinition definition = null;
            if (item.getDefinitionId() != null) {
                definition = definitionMap.get(item.getDefinitionId());
            }
            ProductDefinitionBatchLookup lookup = resolveCatalogLookup(item, definition);
            if (lookup != null) {
                lookups.add(lookup);
            }
        }
        if (lookups.isEmpty()) {
            return Map.of();
        }
        return productDefinitionQueryService.batchLoadAsMap(lookups);
    }

    /**
     * 解析收费项对应的国家目录查询键：优先 chargeItem 上的 product，否则回退 definition.instance。
     *
     * @param row 收费项
     * @param definition 收费项定义（可为 null）
     * @return 批量查询键；无法解析时返回 null
     */
    private ProductDefinitionBatchLookup resolveCatalogLookup(ChargeItem row, ChargeItemDefinition definition) {
        if (row.getProductId() != null && isNotEmpty(row.getProductTable())) {
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductDefinitionId(row.getProductId());
            lookup.setProductTableName(row.getProductTable().trim());
            return lookup;
        }
        if (definition != null && definition.getInstanceId() != null && isNotEmpty(definition.getInstanceTable())) {
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductDefinitionId(definition.getInstanceId());
            lookup.setProductTableName(definition.getInstanceTable().trim());
            return lookup;
        }
        return null;
    }

    /**
     * 收集本批收费项涉及的 chargeItemDefinitionId 并批量查询。
     *
     * @param chargeItems 收费项列表
     * @return definitionId → 收费项定义
     */
    private Map<Long, ChargeItemDefinition> buildDefinitionMap(List<ChargeItem> chargeItems) {
        LinkedHashSet<Long> definitionIds = new LinkedHashSet<>();
        for (ChargeItem item : chargeItems) {
            if (item.getDefinitionId() != null) {
                definitionIds.add(item.getDefinitionId());
            }
        }
        return chargeItemDefinitionQueryService.findAllDefinitionsByIdIn(definitionIds);
    }

    /**
     * 从已加载的目录 Map 中取出单条收费项对应的国家目录产品。
     *
     * @param item 收费项
     * @param productMap loadProducts 返回的目录 Map
     * @param definitionMap buildDefinitionMap 返回的定义 Map
     * @return 国家目录查询模型；无关联键时返回 null
     */
    private ProductDefinitionCatalogQueryModel resolveProduct(
        ChargeItem item,
        Map<String, ProductDefinitionCatalogQueryModel> productMap,
        Map<Long, ChargeItemDefinition> definitionMap) {
        ChargeItemDefinition definition = null;
        if (item.getDefinitionId() != null) {
            definition = definitionMap.get(item.getDefinitionId());
        }
        ProductDefinitionBatchLookup lookup = resolveCatalogLookup(item, definition);
        if (lookup == null) {
            return null;
        }
        return productMap.get(ProductDefinitionKeyUtil.buildCompositeKey(
            lookup.getProductTableName(), lookup.getProductDefinitionId()));
    }

    /**
     * 2301 {@code medins_list_codg}（医药机构目录编码）。
     *
     * <p>耗材：传完整医保编码 {@code yb_no}（与 {@code med_list_codg} 成对；低值短码/高值完整码）；
     * 院内已废弃 {@code yb_org_no}，禁止回落短业务码 {@code bus_no}。</p>
     * <p>药品/诊疗：仍优先 {@code yb_org_no} → {@code bus_no} → 定义主键。</p>
     *
     * @param product  产品目录投影
     * @param fullYbNo 完整医保编码（未截断）
     * @return 机构目录编码
     */
    private static String resolveMedinsListCodg(
        ProductDefinitionCatalogQueryModel product,
        String fullYbNo) {
        if (product == null) {
            return "";
        }
        // 耗材：只用完整医保编码，与 med_list_codg 短码成对
        if (SettlementTraceCountSupport.isDevice(product.getProductTableName())) {
            if (isNotEmpty(fullYbNo)) {
                return fullYbNo.trim();
            }
            return "";
        }
        if (isNotEmpty(product.getYbOrgNo())) {
            return product.getYbOrgNo().trim();
        }
        if (isNotEmpty(product.getProductBusNo())) {
            return product.getProductBusNo().trim();
        }
        if (product.getProductDefinitionId() != null) {
            return String.valueOf(product.getProductDefinitionId());
        }
        return "";
    }

    /**
     * 解析 3101 项目展示名：切片名 → 产品名 → 定价定义名 → 占位。
     */
    private static String resolveChargeItemDisplayName(
        String sliceDisplayName,
        ProductDefinitionCatalogQueryModel product,
        ChargeItemDefinition definition) {
        if (isNotEmpty(sliceDisplayName)) {
            return sliceDisplayName.trim();
        }
        if (product != null && isNotEmpty(product.getProductName())) {
            return product.getProductName().trim();
        }
        if (definition != null && isNotEmpty(definition.getChargeName())) {
            return definition.getChargeName().trim();
        }
        return ChsDetailAuditConstants.DEFAULT_SPEC;
    }
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.orderexecute.service;

import static com.zxplat.framework.core.application.util.StringUtils.trimToEmpty;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.application.shared.validator.CurrentManagedWardLocationIdsResolver;
import com.zxplat.application.shared.validator.CurrentManagedOrganizationIdsResolver;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.application.shared.advice.InpatientMedicationRequestExecutionMeasureHelper;
import com.zxplat.application.shared.advice.InpatientNursingOrderGate;
import com.zxplat.application.shared.advice.InpatientEntrustOrderGateSupport;
import com.zxplat.application.shared.advice.InpatientStandingOrderSplittableSettingResolver;
import com.zxplat.application.shared.advice.LongTermFirstExecutionSlotSupport;
import com.zxplat.application.shared.advice.StandingOrderPackageBatchEligibilitySupport;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.domain.custom.frequency.queries.model.FrequencyExecutionTimePointQueryModel;
import com.zxplat.domain.custom.frequency.service.FrequencyQueryService;
import com.zxplat.application.shared.validator.InpatientPendingSettlementClinicalGate;
import com.zxplat.application.shared.product.ClinicalCatalogPriceResolver;
import com.zxplat.application.inpatient.nursestation.orderexecute.assembler.NurseStationExecutionInventoryAssembler;
import com.zxplat.application.inpatient.nursestation.orderexecute.assembler.NurseStationOrderExecuteListAssembler;
import com.zxplat.application.inpatient.nursestation.orderexecute.dto.NurseStationOrderExecuteBindItemDto;
import com.zxplat.application.inpatient.nursestation.orderexecute.dto.NurseStationOrderExecuteWriteSlotDto;
import com.zxplat.application.inpatient.nursestation.orderexecute.mapper.NurseStationOrderExecuteMapper;
import com.zxplat.application.inpatient.nursestation.orderexecute.request.CancelSkippedNurseStationOrderSlotsRequest;
import com.zxplat.application.inpatient.nursestation.orderexecute.request.ExecuteNurseStationOrdersRequest;
import com.zxplat.application.inpatient.nursestation.orderexecute.request.ListNurseStationOrderExecuteForPrintRequest;
import com.zxplat.application.inpatient.nursestation.orderexecute.request.ListNurseStationOrderExecuteRequest;
import com.zxplat.application.inpatient.nursestation.orderexecute.request.SkipNurseStationOrderSlotsRequest;
import com.zxplat.application.inpatient.nursestation.orderexecute.response.CancelSkippedNurseStationOrderSlotsResponse;
import com.zxplat.application.inpatient.nursestation.orderexecute.response.ExecuteNurseStationOrdersResponse;
import com.zxplat.application.inpatient.nursestation.orderexecute.response.ListNurseStationOrderExecuteResponse;
import com.zxplat.application.inpatient.nursestation.orderexecute.response.SkipNurseStationOrderSlotsResponse;
import com.zxplat.application.inpatient.nursestation.orderexecute.support.InpatientTcmDecoctionExecuteOrchestrator;
import com.zxplat.application.inpatient.nursestation.orderexecute.support.InpatientNurseStationTcmOrchestrator;
import com.zxplat.application.inpatient.nursestation.orderexecute.support.NurseStationCancelSkippedWriteAssembler;
import com.zxplat.application.inpatient.nursestation.orderexecute.support.NurseStationOrderExecuteBindPricingOrchestrator;
import com.zxplat.application.shared.advice.InpatientOrderLookupLoader;
import com.zxplat.application.inpatient.nursestation.orderexecute.support.NurseStationOrderExecuteListLoader;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemDomainService;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.chargeitemdefinition.entity.ChargeItemDefinition;
import com.zxplat.domain.administration.chargeitemdefinition.query.ChargeItemDefinitionQueryCommand;
import com.zxplat.domain.administration.chargeitemdefinition.service.ChargeItemDefinitionQueryService;
import com.zxplat.domain.administration.account.entity.Account;
import com.zxplat.domain.administration.account.service.AccountQueryService;
import com.zxplat.domain.financial.contract.queries.model.ContractListItemQueryModel;
import com.zxplat.domain.financial.contract.service.ContractQueryService;
import com.zxplat.application.shared.financial.EncounterChargeAccountOpener;
import com.zxplat.application.shared.financial.SelfPayCatalogChargePolicy;
import com.zxplat.domain.clinical.allergyintolerance.queries.model.AllergyIntoleranceRecordQueryModel;
import com.zxplat.domain.clinical.allergyintolerance.service.AllergyIntoleranceQueryService;
import com.zxplat.domain.clinical.procedure.command.CreateProcedureRecordCommand;
import com.zxplat.domain.clinical.procedure.queries.model.ProcedureRecordQueryModel;
import com.zxplat.domain.clinical.procedure.service.ProcedureDomainService;
import com.zxplat.domain.clinical.procedure.service.ProcedureQueryService;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseDomainService;
import com.zxplat.domain.medication.medicationdispense.service.MedicationDispenseQueryService;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.application.shared.encounter.EncounterContextReader;
import com.zxplat.domain.administration.encounter.queries.InpatientEncounterPageQuery;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.application.shared.advice.InpatientOrderListSkeleton;
import com.zxplat.application.shared.advice.InpatientOrderListMergeAssembler;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.application.shared.product.ClinicalCatalogDispenseLocationResolver;
import com.zxplat.domain.share.constants.MedicationCommonConstants;
import com.zxplat.domain.share.constants.DoctorStationAdviceConstants;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.share.constants.ReadModelOrderTypeConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.domain.share.enums.TherapyType;
import com.zxplat.application.inpatient.nursestation.orderexecute.support.NurseStationProcedureOccurrenceConcurrencyGate;
import com.zxplat.application.shared.medicaltech.MedicalTechBilateralHomologySupport;
import com.zxplat.application.shared.nursestation.InpatientNurseStationAnesthesiaApplyScopeSupport;
import com.zxplat.application.shared.nursestation.InpatientNurseStationSurgeryApplyScopeSupport;
import com.zxplat.application.shared.nursestation.ProcedureExecutionPerformerOrchestrator;
import com.zxplat.application.shared.surgeryanesthworkstation.SurgeryAnesthWorkstationOrgScopeSupport;
import com.zxplat.application.inpatient.surgeryworkstation.constants.InpatientSurgeryWorkstationConstants;
import com.zxplat.application.shared.activitydefinition.ActivityDefinitionPackageChargePersistSupport;
import com.zxplat.domain.workflow.inventoryitem.service.InventoryItemDomainService;
import com.zxplat.domain.workflow.servicerequest.entity.ServiceRequest;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 住院护士站医嘱执行应用服务（AS-IP-NUR-004，IF-IP-EXE-01/02/04/05；打印中心读列表另见
 * {@link #listNurseStationOrderExecuteForPrint}）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li><b>读路径 IF-IP-EXE-01</b>：可见性收窄 → OrderInfo 骨架 → 域明细预热 → 频次展开槽位 → bindItems 挂载 → Tab 过滤</li>
 *   <li><b>写路径 IF-IP-EXE-02</b>：Gate 校验 → <b>仅药嘱</b>库存 FIFO dry-run → Procedure 三态 → 长临分轨发药/账单
 *       → 绑定项按医嘱补费同构落 {@code nurse-pricing}</li>
 *   <li><b>写路径 IF-IP-EXE-04</b>：Gate 校验（不做库存 Gate）→ Procedure STOPPED 登记</li>
 *   <li><b>写路径 IF-IP-EXE-05</b>：对净 STOPPED 追加 CANCEL 对冲 → 释放 occurrence → 读侧<strong>仅</strong>回待执行
 *       （不对 cancelled 双 Tab；无发药/账单回退）</li>
 * </ul>
 *
 * <p>接入：{@code AppServiceControllerRegistrar} →
 * {@code POST /api/app/nurseStationOrderExecute/{methodName}}。</p>
 *
 * <p>关键业务口径（与 AS-IP-NUR-004 v2.64 对齐）：</p>
 * <ul>
 *   <li>BR-IP-EXE-014：药嘱库存 Gate <b>仅主药嘱</b>；绑定耗材不参与该 Gate（可走划价两轨自动扣库）</li>
 *   <li>BR-IP-EXE-019：绑定诊疗/耗材 = 医嘱补费同构（{@code nurse-pricing} + based_on 主医嘱；
 *       可进 AS-IP-NUR-005 已划价并冲销；取消执行见 AS-IP-NUR-012）</li>
 *   <li>BR-IP-EXE-022：批量写路径在同一 AppService UoW 内提交，任一槽位失败整批回滚</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NurseStationOrderExecuteAppService {

    /** 写路径操作人门控。 */
    private final CurrentPractitionerResolver currentPractitionerResolver;
    /** 管理病区范围。 */
    private final CurrentManagedWardLocationIdsResolver managedWardLocationIdsResolver;
    /** 登录工作科室（写入 Procedure.org_id）。 */
    private final CurrentManagedOrganizationIdsResolver managedOrganizationIdsResolver;
    /** 住院就诊上下文：可见 encounter 收窄。 */
    private final EncounterQueryService encounterQueryService;
    private final EncounterContextReader EncounterContextReader;
    /** 医嘱全景读模型。 */
    private final InpatientOrderListMergeAssembler inpatientOrderListMergeAssembler;
    private final InpatientOrderLookupLoader inpatientOrderLookupLoader;
    /** 药品申请读侧。 */
    private final MedicationRequestQueryService medicationRequestQueryService;
    /** 诊疗申请读侧。 */
    private final ServiceRequestQueryService serviceRequestQueryService;
    /** 皮试登记读侧（BR-IP-EXE-034 上次批号）。 */
    private final AllergyIntoleranceQueryService allergyIntoleranceQueryService;
    /** Procedure 读侧。 */
    private final ProcedureQueryService procedureQueryService;
    /** 发药读侧。 */
    private final MedicationDispenseQueryService medicationDispenseQueryService;
    /** Procedure 写侧。 */
    private final ProcedureDomainService procedureDomainService;
    /** 发药写侧。 */
    private final MedicationDispenseDomainService medicationDispenseDomainService;
    /** 收费写侧。 */
    private final ChargeItemDomainService chargeItemDomainService;
    /** 带子项诊疗：父待结算行落库后冻价写子项账单。 */
    private final ActivityDefinitionPackageChargePersistSupport activityDefinitionPackageChargePersistSupport;
    /** 收费读侧。 */
    private final ChargeItemQueryService chargeItemQueryService;
    /** 收费定价读侧（执行新建费用时补全 definitionId）。 */
    private final ChargeItemDefinitionQueryService chargeItemDefinitionQueryService;
    private final ClinicalCatalogPriceResolver clinicalCatalogPriceResolver;
    /** Procedure 完成后登记主执行人（cln_procedure_performer，1:1）。 */
    private final ProcedureExecutionPerformerOrchestrator procedureExecutionPerformerOrchestrator;
    /** 频次展开（开嘱日首次槽判定）。 */
    private final FrequencyQueryService frequencyQueryService;
    private final InventoryItemDomainService inventoryItemDomainService;
    /** 映射器。 */
    private final NurseStationOrderExecuteMapper nurseStationOrderExecuteMapper;
    /** 列表装配。 */
    private final NurseStationOrderExecuteListAssembler nurseStationOrderExecuteListAssembler;
    private final NurseStationOrderExecuteListLoader nurseStationOrderExecuteListLoader;
    /** 库存 Gate FIFO。 */
    private final NurseStationExecutionInventoryAssembler nurseStationExecutionInventoryAssembler;
    private final NurseStationProcedureOccurrenceConcurrencyGate procedureOccurrenceConcurrencyGate;
    /** BR-IP-EXE-027：护理级别禁止护士站执行/不执行。 */
    private final InpatientNursingOrderGate inpatientNursingOrderGate;
    /** BR-IP-ORD-028：嘱托识别（执行写路径禁止建账单）。 */
    private final InpatientEntrustOrderGateSupport inpatientEntrustOrderGateSupport;
    /** 就诊待结算禁止执行/不执行写路径。 */
    private final InpatientPendingSettlementClinicalGate inpatientPendingSettlementClinicalGate;

    /** 中药整方 / 西药成组写扩行。 */
    private final InpatientNurseStationTcmOrchestrator inpatientNurseStationTcmOrchestrator;

    /** IF-IP-EXE-05：取消不执行写编排（STOPPED → CANCEL 对冲）。 */
    private final NurseStationCancelSkippedWriteAssembler nurseStationCancelSkippedWriteAssembler;

    /** 住院执行代煎费（BR-IP-TCM-008）。 */
    private final InpatientTcmDecoctionExecuteOrchestrator inpatientTcmDecoctionExecuteOrchestrator;
    /** 药品目录批量读侧（执行新建 Charge 比例换算单价）。 */
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;
    /** 发放库房模板解析（绑定耗材 performLocation，对齐护士划价）。 */
    private final ClinicalCatalogDispenseLocationResolver clinicalCatalogDispenseLocationResolver;
    /** 执行绑定项 → 护士划价补费同构写核。 */
    private final NurseStationOrderExecuteBindPricingOrchestrator nurseStationOrderExecuteBindPricingOrchestrator;
    /** 麻醉申请范围：命中则写路径不落自动带派生。 */
    private final InpatientNurseStationAnesthesiaApplyScopeSupport anesthesiaApplyScopeSupport;
    /** 手术本体：普通护士站禁止执行（巡回护士工作站负责）。 */
    private final InpatientNurseStationSurgeryApplyScopeSupport surgeryApplyScopeSupport;
    /** 手术工作站手麻科室管辖（巡回执行可见性）。 */
    private final SurgeryAnesthWorkstationOrgScopeSupport surgeryAnesthWorkstationOrgScopeSupport;
    /** 护士/医技 Procedure 分侧：写 Gate 净态仅计护士侧。 */
    private final MedicalTechBilateralHomologySupport medicalTechBilateralHomologySupport;
    /** 就诊挂账账户：医保入院强制医保户。 */
    private final AccountQueryService accountQueryService;

    /** 医生所开费用性质合同读取（执行挂账按合同匹配账户）。 */
    private final ContractQueryService contractQueryService;

    /** 按合同 bus_no 解析就诊挂账账户。 */
    private final EncounterChargeAccountOpener encounterChargeAccountOpener;

    /** 目录医保等级=自费时强制自费合同（全程自费，不上传医保）。 */
    private final SelfPayCatalogChargePolicy selfPayCatalogChargePolicy;
    /** 住院长嘱是否可拆；不可拆时口服长嘱一盒一点整包装写量。 */
    private final InpatientStandingOrderSplittableSettingResolver standingOrderSplittableSettingResolver;
    /** 用法术语码 → 展示名（口服类判定）。 */
    private final TerminologyOptionLoader terminologyOptionLoader;

    /**
     * IF-IP-EXE-01：医嘱执行列表查询（医嘱执行页）。
     *
     * <p>仅上界 {@code executionDeadline}；打印中心日期区间请走
     * {@link #listNurseStationOrderExecuteForPrint}。</p>
     *
     * @param request 多选就诊、Tab、长临、截止时间
     * @return 按就诊分组的医嘱行（含槽位与 bindItems）
     */
    public ListNurseStationOrderExecuteResponse listNurseStationOrderExecute(ListNurseStationOrderExecuteRequest request) {
        // Pre：Request → EXE-01 读查询（无打印区间字段）
        // Asm：Loader 装载后映射分组响应
        return nurseStationOrderExecuteMapper.toListResponse(
            nurseStationOrderExecuteListLoader.listNurseStationOrderExecute(
                nurseStationOrderExecuteMapper.toListQuery(request)));
    }

    /**
     * 打印中心 · 医嘱执行列表查询（与 IF-IP-EXE-01 契约隔离）。
     *
     * <p>可选 {@code planTimeFrom}/{@code executionDeadline} 组成计划点闭区间；
     * 可选 {@code reqOpenedTimeFrom}/{@code reqOpenedTimeTo} 按开嘱日收窄行。</p>
     *
     * @param request 打印中心列表请求（含区间字段）
     * @return 按就诊分组的医嘱行（含槽位与 bindItems）
     */
    public ListNurseStationOrderExecuteResponse listNurseStationOrderExecuteForPrint(
        ListNurseStationOrderExecuteForPrintRequest request) {
        // Pre：Request → 打印读查询（计划点下界 + 开嘱日区间）
        // Asm：与 EXE-01 共用 Loader，仅入参契约隔离
        return nurseStationOrderExecuteMapper.toListResponse(
            nurseStationOrderExecuteListLoader.listNurseStationOrderExecute(
                nurseStationOrderExecuteMapper.toListQueryForPrint(request)));
    }

    /**
     * IF-IP-EXE-02：批量执行医嘱计划点。
     *
     * <p>成功响应可附带 {@code warnings} 软提示（BR-IP-EXE-034 长嘱皮试药跨批）；不拒绝执行。</p>
     *
     * @param request 待执行槽位列表
     * @return 处理结果（含可选软提示）
     */
    public ExecuteNurseStationOrdersResponse executeNurseStationOrders(ExecuteNurseStationOrdersRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "请求不能为空");
        }
        // Gate：写槽位入参——批量上限 50、锚点完整、执行路径要求 actualTime（BR-IP-EXE-014 前置）
        this.assertWriteSlotsGate(request.getItems(), true);
        // operatorId = 登录账号；performerId = 当前医务人员（可能不同，如代执行场景）
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            InpatientNurseStationConstants.EX_IP_EXE_303,
            "未登录或登录已失效，无法执行医嘱");
        // performerId 写入 Procedure/Charge 的执行人维度
        Long performerId = currentPractitionerResolver.requirePractitionerId(
            InpatientNurseStationConstants.EX_IP_EXE_303,
            "未解析到当前医务人员，无法执行医嘱");
        // Pre·药嘱写扩行：同 planTime 扩中药整方 / 西药成组成员（Gate 已按扩行前计）
        List<NurseStationOrderExecuteWriteSlotDto> items =
            this.expandExecuteWriteSlotsByTcmPrescription(request.getItems());
        boolean surgeryWorkstation = Boolean.TRUE.equals(request.getSurgeryWorkstationExecute());
        // Pre：OrderInfo、可见性、药诊明细、Procedure 历史——避免写循环内单条查库
        WriteContextBundle context = this.prepareWriteContext(items, surgeryWorkstation);
        // Pre：医保入院费用挂医保户（覆盖前端可能回传的个人现金户）
        this.applyAuthoritativeChargeAccounts(items, context);
        // Pre：首次槽 actualTime 默认开立延后；其余回落 planTime（BR-IP-ORD-030⑥ / BR-IP-EXE-030/032）
        this.applyExecutionActualTimeDefaults(items, context);
        // Pre：临嘱/嘱托双轨收敛——planTime 与 actualTime 强制同值（改不改时分都一样；BR-IP-EXE-042）
        this.alignTemporaryExecutePlanAndActualTimes(items, context);
        // Pre：成组/整方扩行后抬齐 actualTime，避免代表行较早开立撞后开成员 BR-IP-EXE-024
        this.liftExpandedExecuteActualTimesNotBeforeOpened(items, context);
        // Pre：批量预热产品定义/定价行/临时发药单，避免写循环内按槽位重复查库
        this.warmWritePathCatalogCaches(items, context);
        // Gate：逐槽位——可见性 + VERIFIED + 停嘱/开立时间边界 + occurrence 净态（EX-IP-EXE-301/303）
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            this.assertWriteSlotExecutable(item, context, performerId, surgeryWorkstation);
        }
        // === 库存 Gate 阶段（整批 dry-run，任一药品不足则本批全部拒绝）===
        List<NurseStationExecutionInventoryAssembler.InventoryGateDemandLine> gateLines =
            this.buildInventoryGateDemands(items, context);
        // FIFO dry-run：按槽位顺序分段分配，跨批时 working 库存逐行扣减（BR-IP-EXE-014/016）
        NurseStationExecutionInventoryAssembler.MedicationFifoBatchPlan fifoBatchPlan =
            nurseStationExecutionInventoryAssembler.prepareMedicationFifoBatchPlan(gateLines);
        Map<String, List<NurseStationExecutionInventoryAssembler.MedicationFifoSegment>> fifoSegmentsBySlotKey =
            this.indexFifoSegmentsByMedicationSlot(gateLines, items, context, fifoBatchPlan);
        int processed = 0;
        Set<String> decoctionKeys = new LinkedHashSet<>();
        // Cmd：逐槽位写 Procedure + Dispense/Charge + bindItems；同事务，失败即回滚整批
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            try {
                List<NurseStationExecutionInventoryAssembler.MedicationFifoSegment> fifoSegments =
                    fifoSegmentsBySlotKey.get(this.buildMedicationGateSlotKey(item));
                // 防超发仅靠同一 planTime 净态（执行/取消一对一，EX-IP-EXE-301）；不做自然月用量推算
                this.executeSingleSlot(item, context, operatorId, performerId, fifoSegments, decoctionKeys);
                processed = processed + 1;
            } catch (BusinessException ex) {
                // 业务拒绝（Gate/库存/槽位变更）整批回滚
                throw ex;
            } catch (RuntimeException ex) {
                if (procedureOccurrenceConcurrencyGate.isProcedureOccurrenceConflict(ex)) {
                    throw procedureOccurrenceConcurrencyGate.procedureOccurrenceConflictException();
                }
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_EXE_304,
                    "医嘱执行失败，请稍后重试");
            }
        }
        if (!context.getDeviceInventoryDecreaseAccumulator().isEmpty()) {
            inventoryItemDomainService.decreaseQuantitiesMerged(
                operatorId, context.getDeviceInventoryDecreaseAccumulator());
        }
        // Asm：整批成功后附带软提示（BR-IP-EXE-034）；软提示永不抛错
        List<String> warnings =
            this.collectLongTermSkinTestCrossLotWarnings(items, context, fifoSegmentsBySlotKey);
        return nurseStationOrderExecuteMapper.toExecuteResponse(processed, warnings);
    }

    /**
     * IF-IP-EXE-04：批量登记计划点不执行。
     *
     * @param request 待不执行槽位列表
     * @return 处理结果
     */
    public SkipNurseStationOrderSlotsResponse skipNurseStationOrderSlots(SkipNurseStationOrderSlotsRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "请求不能为空");
        }
        // 不执行路径：不要求 actualTime，且 deliberately 不做库存 Gate（BR-IP-EXE-021）
        this.assertWriteSlotsGate(request.getItems(), false);
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            InpatientNurseStationConstants.EX_IP_EXE_403,
            "未登录或登录已失效，无法登记不执行");
        // Pre·药嘱写扩行：不执行亦须覆盖中药整方 / 西药成组全部成员行
        List<NurseStationOrderExecuteWriteSlotDto> items =
            this.expandExecuteWriteSlotsByTcmPrescription(request.getItems());
        WriteContextBundle context = this.prepareWriteContext(items, false);
        LocalDateTime recordedTime = LocalDateTime.now();
        // 仅允许该 planTime 尚未被 Procedure 终态占用（EX-IP-EXE-401）
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            this.assertWriteSlotSkippable(item, context);
        }
        int processed = 0;
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            try {
                // 从预加载上下文取 OrderInfo，避免写循环内再查读模型
                InpatientOrderListSkeleton order = context.orderByKey.get(this.buildOrderKey(item));
                OrderExecutionContext orderCtx = context.resolveOrderContext(item);
                // Gate（BR-IP-EXE-027）：护理级别仅校对，禁止登记不执行
                this.assertServiceOrderNotNursingLevel(orderCtx);
                String requestTable = this.resolveRequestTable(item.getOrderType());
                Long requestId = item.getOrderId();
                // categoryEnum 写入 Procedure，供后续报表按长临归类
                String categoryEnum = this.resolveProcedureCategory(order, orderCtx);
                // 写 Procedure STOPPED，skipDuplicate 允许同一 planTime 幂等登记
                procedureDomainService.skipProcedureRecord(
                    nurseStationOrderExecuteMapper.toSkipProcedureRecordCommand(
                        item,
                        requestId,
                        requestTable,
                        order.getEncounterId(),
                        order.getPatientId(),
                        categoryEnum,
                        operatorId,
                        recordedTime));
                processed = processed + 1;
            } catch (BusinessException ex) {
                throw ex;
            } catch (RuntimeException ex) {
                // 不执行写失败统一 EX-IP-EXE-403，同事务回滚
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_EXE_403,
                    "不执行登记失败，请稍后重试");
            }
        }
        return nurseStationOrderExecuteMapper.toSkipResponse(processed);
    }

    /**
     * IF-IP-EXE-05：批量取消不执行（STOPPED → CANCEL 对冲，槽位回待执行）。
     *
     * <p>不写 Dispense/Charge 回退（不执行本就未落发药/账单）。中药整方按 prescription_no + occurrence
     * 扩行；读侧净态为 pending（仅回待执行，不进取消执行 Tab，BR-IP-EXE-043）。</p>
     *
     * @param request 就诊、净 STOPPED procedureId 与取消原因
     * @return 成功对冲的原 STOPPED 主键列表
     */
    public CancelSkippedNurseStationOrderSlotsResponse cancelSkippedNurseStationOrderSlots(
        CancelSkippedNurseStationOrderSlotsRequest request) {
        try {
            // Gate：入参非空、procedureId 去重、批上限、取消原因（EX-IP-EXE-503）
            List<Long> rawProcedureIds = null;
            if (request != null) {
                rawProcedureIds = request.getProcedureIds();
            }
            List<Long> distinctProcedureIds =
                nurseStationCancelSkippedWriteAssembler.normalizeDistinctProcedureIds(rawProcedureIds);
            this.assertCancelSkippedGate(request, distinctProcedureIds);
            List<Long> requestedEncounterIds = this.distinctEncounterIds(request.getEncounterIds());
            // Gate：就诊须在护士管辖病区可见范围内
            List<Long> managedWardIds = managedWardLocationIdsResolver.listManagedWardLocationIdsOrEmpty();
            InpatientEncounterPageQuery visibilityQuery =
                nurseStationOrderExecuteMapper.toInpatientEncounterPageQuery(
                    requestedEncounterIds, managedWardIds);
            List<InpatientEncounterContextQueryModel> visibleRows =
                EncounterContextReader.listInpatientEncounterContexts(visibilityQuery);
            List<Long> visibleEncounterIdList =
                this.retainRequestedVisibleEncounterIds(requestedEncounterIds, visibleRows);
            Set<Long> visibleEncounterIds = new HashSet<>(visibleEncounterIdList);
            List<InpatientEncounterContextQueryModel> matchedVisibleRows = new ArrayList<>();
            if (visibleRows != null) {
                for (InpatientEncounterContextQueryModel row : visibleRows) {
                    if (row == null || row.getEncounterId() == null) {
                        continue;
                    }
                    // 仅保留本批勾选且可见的就诊行，供结算 Gate
                    if (visibleEncounterIds.contains(row.getEncounterId())) {
                        matchedVisibleRows.add(row);
                    }
                }
            }
            // Gate：待结算就诊禁止取消不执行（EX-IP-EXE-307）
            inpatientPendingSettlementClinicalGate.assertEncountersAllowOrderClinicalMutation(
                matchedVisibleRows,
                InpatientNurseStationConstants.EX_IP_EXE_307,
                InpatientNurseStationConstants.MSG_ENCOUNTER_PENDING_SETTLEMENT_ORDER_FORBIDDEN);
            if (visibleEncounterIds.isEmpty()) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_EXE_501,
                    "该计划点不可取消不执行，请刷新后重试");
            }
            // Pre：中药方按 prescription_no + occurrence 扩全方净 STOPPED（扩行前已 Gate 条数）
            List<Long> expandedProcedureIds =
                nurseStationCancelSkippedWriteAssembler.expandSkippedProcedureIdsByTcmPrescription(
                    distinctProcedureIds, visibleEncounterIds);
            Long operatorId = currentPractitionerResolver.requireOperatorId(
                InpatientNurseStationConstants.EX_IP_EXE_502,
                "未登录或登录已失效，无法取消不执行");
            String statusReasonText = request.getStatusReasonText().trim();
            // Pre：批量加载 STOPPED 行并校验可取消不执行（EX-IP-EXE-501）
            Map<Long, ProcedureRecordQueryModel> skippedRowByProcedureId = new HashMap<>();
            for (Long procedureId : expandedProcedureIds) {
                ProcedureRecordQueryModel row =
                    nurseStationCancelSkippedWriteAssembler.mustResolveCancellableSkippedProcedure(
                        procedureId, visibleEncounterIds);
                skippedRowByProcedureId.put(procedureId, row);
            }
            List<Long> cancelledSkippedProcedureIds = new ArrayList<>();
            // Cmd：逐 STOPPED 追加 CANCEL 对冲并释放 occurrence（BR-IP-EXE-043）
            for (Long skippedProcedureId : expandedProcedureIds) {
                ProcedureRecordQueryModel skippedRow = skippedRowByProcedureId.get(skippedProcedureId);
                if (skippedRow == null) {
                    continue;
                }
                nurseStationCancelSkippedWriteAssembler.appendProcedureCancelOffsetAgainstSkipped(
                    skippedRow, statusReasonText, operatorId, skippedProcedureId);
                cancelledSkippedProcedureIds.add(skippedProcedureId);
            }
            // Asm：回传成功对冲的原 STOPPED 主键
            return nurseStationOrderExecuteMapper.toCancelSkippedResponse(cancelledSkippedProcedureIds);
        } catch (BusinessException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("cancelSkippedNurseStationOrderSlots failed", ex);
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_502,
                "取消不执行失败，请稍后重试");
        }
    }

    /**
     * Gate：取消不执行入参组合校验（EX-IP-EXE-503）。
     *
     * @param request              HTTP 请求
     * @param distinctProcedureIds 去重后的 procedureId
     */
    private void assertCancelSkippedGate(
        CancelSkippedNurseStationOrderSlotsRequest request,
        List<Long> distinctProcedureIds) {
        if (request == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_503,
                "请选择已登记不执行的计划点");
        }
        if (request.getEncounterIds() == null || request.getEncounterIds().isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_503,
                "请选择已登记不执行的计划点");
        }
        if (request.getProcedureIds() == null || request.getProcedureIds().isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_503,
                "请选择已登记不执行的计划点");
        }
        if (distinctProcedureIds == null || distinctProcedureIds.isEmpty()) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_503,
                "请选择已登记不执行的计划点");
        }
        int nonNullCount = 0;
        for (Long procedureId : request.getProcedureIds()) {
            if (procedureId != null) {
                nonNullCount++;
            }
        }
        // 同批重复 procedureId → 拒绝，防止扩行前重复对冲
        if (distinctProcedureIds.size() != nonNullCount) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_503,
                "请选择已登记不执行的计划点");
        }
        if (distinctProcedureIds.size() > InpatientNurseStationConstants.EXECUTE_WRITE_BATCH_MAX) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_503,
                "单批取消不执行不得超过 " + InpatientNurseStationConstants.EXECUTE_WRITE_BATCH_MAX + " 个计划点");
        }
        if (StringUtils.isEmpty(request.getStatusReasonText())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_503,
                "取消原因不能为空");
        }
    }

    /**
     * 单槽位执行编排（Procedure + 长临 Dispense/Charge + 绑定项）。
     *
     * <p>主路径：create → start → complete 三态 Procedure（BR-IP-EXE-015）；
     * occurrence=planTime，recorded=actualTime；随后按 orderType 分轨写发药/账单，
     * 最后处理前端勾选的 bindItems（BR-IP-EXE-019～020）。</p>
     *
     * @param item             写槽位（含 planTime、actualTime、bindItems）
     * @param context          预加载上下文
     * @param operatorId       登录操作人
     * @param performerId      当前医务人员（执行人）
     * @param fifoSegments 本槽位 FIFO 分段（仅药嘱；诊嘱为 null 或空）
     */
    private void executeSingleSlot(
        NurseStationOrderExecuteWriteSlotDto item,
        WriteContextBundle context,
        Long operatorId,
        Long performerId,
        List<NurseStationExecutionInventoryAssembler.MedicationFifoSegment> fifoSegments,
        Set<String> decoctionKeys) {
        InpatientOrderListSkeleton order = context.orderByKey.get(this.buildOrderKey(item));
        OrderExecutionContext orderCtx = context.resolveOrderContext(item);
        // Gate（BR-IP-EXE-027）：护理级别仅校对，禁止护士站执行
        this.assertServiceOrderNotNursingLevel(orderCtx);
        // requestTable/requestId 供 Procedure 锚定到具体 Request 聚合
        String requestTable = this.resolveRequestTable(item.getOrderType());
        Long requestId = item.getOrderId();
        // Procedure category 取自药/诊明细的长临，回落 OrderInfo
        String categoryEnum = this.resolveProcedureCategory(order, orderCtx);
        LocalDateTime actualTime = item.getActualTime();
        if (actualTime == null) {
            // 护士未改时分：默认按计划时点登记（BR-IP-EXE-030）；禁止回落点击瞬间 now 干扰展示
            actualTime = item.getPlanTime();
        }
        // ① 创建 Procedure 锚点（skipDuplicate=true，防并发重复创建）；org_id=登录工作科室
        CreateProcedureRecordCommand createCmd = nurseStationOrderExecuteMapper.toCreateProcedureRecordCommand(
            item, requestId, requestTable, order.getEncounterId(), order.getPatientId(), categoryEnum, operatorId);
        Long loginWorkOrgId = context.loginWorkOrgId;
        createCmd.setOrgId(loginWorkOrgId);
        Long procedureId = procedureDomainService.createProcedureRecord(createCmd);
        // ② 启动执行
        procedureDomainService.startProcedureExecution(
            nurseStationOrderExecuteMapper.toStartProcedureExecutionCommand(procedureId, operatorId));
        // Cmd：执行人须在 COMPLETED 前挂入（DM-CLN-004 §6.1.3 PREPARATION/IN_PROGRESS）
        if (Boolean.TRUE.equals(item.getSurgeryAnesthExecuteFlag())) {
            // 手术/麻醉弹窗：多角色拷贝，不登记 PRIMARY
            this.registerSurgeryAnesthPerformers(item, orderCtx, procedureId, operatorId, actualTime);
        } else {
            // 普通医嘱执行：登记当前医务人员为主执行人
            procedureExecutionPerformerOrchestrator.registerPrimaryPerformer(
                procedureId, performerId, operatorId, actualTime);
        }
        // ③ 完成执行：recorded_time=actualTime（展示）；occurrence 已在 create 写入 planTime（逻辑）
        procedureDomainService.completeProcedureRecord(
            nurseStationOrderExecuteMapper.toCompleteProcedureRecordCommand(procedureId, operatorId, actualTime, item));
        Long orgId = context.encounterOrgIds.get(order.getEncounterId());
        // ④ 主医嘱联动：药嘱 FIFO 分段新建 Dispense+Charge；诊嘱新建 Charge（长临同构，BR-IP-EXE-016/018）
        if (ReadModelOrderTypeConstants.MED_REQUEST.equals(item.getOrderType())) {
            this.executeMedicationPath(item, order, orderCtx, procedureId, operatorId, orgId, fifoSegments, context);
            this.maybeCreateTcmDecoctionChargeAfterExecute(
                item, order, orderCtx, procedureId, operatorId, orgId, decoctionKeys);
        } else if (ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(item.getOrderType())) {
            this.executeServicePath(item, order, orderCtx, procedureId, operatorId, orgId, context);
        }
        // ⑤ 绑定项派生：列表回传 bindItems 非空时，按 activityId/deviceId 分支写下游聚合
        this.executeBindItems(
            item,
            order,
            operatorId,
            performerId,
            actualTime,
            procedureId,
            orgId,
            context);
    }

    /**
     * 药品执行：FIFO 分段新建 Dispense + Charge（长临同构，BR-IP-EXE-016/026）。
     *
     * <p>每次执行（含取消后再执行）均新建发放行与 {@code ORDER_EXECUTE} 待结算费用行，
     * 跨批时按段写入库位/批号/数量，与药房 1:1 分段口径一致。</p>
     */
    private void executeMedicationPath(
        NurseStationOrderExecuteWriteSlotDto item,
        InpatientOrderListSkeleton order,
        OrderExecutionContext orderCtx,
        Long procedureId,
        Long operatorId,
        Long orgId,
        List<NurseStationExecutionInventoryAssembler.MedicationFifoSegment> fifoSegments,
        WriteContextBundle context) {
        MedicationRequestListQueryModel med = orderCtx.medDetail;
        if (med == null) {
            throw new BusinessException(InpatientNurseStationConstants.EX_IP_EXE_303, "药品明细不存在");
        }
        if (fifoSegments == null || fifoSegments.isEmpty()) {
            throw new BusinessException(InpatientNurseStationConstants.EX_IP_EXE_302, "库存 Gate 未通过");
        }
        ProductDefinitionDisplayDto medicationProduct =
            this.loadMedicationProductDefinition(context, med.getMedicationId());
        boolean packageBatch = this.isStandingOrderPackageBatchExecution(context, med, medicationProduct);
        String packageUnitCode = null;
        if (medicationProduct != null) {
            packageUnitCode = medicationProduct.getPackageUnitCode();
        }
        InpatientMedicationRequestExecutionMeasureHelper.BillableMeasure billable =
            InpatientMedicationRequestExecutionMeasureHelper.resolveBillableDispenseMeasureForExecutionSlot(
                med.getTherapyEnum(),
                med.getQuantity(),
                med.getFirstDose(),
                med.getUnitCode(),
                med.getFirstDoseUnitCode(),
                item.getPlanTime(),
                this.resolveFirstPlanTimeOnOpenedDay(med),
                packageBatch,
                packageUnitCode,
                medicationProduct,
                med.getQuantitySchedule(),
                this.resolveQuantityScheduleSlotIndex(med, item.getPlanTime()));
        String unitCode = billable.getUnitCode();
        ChargeItem template = this.findChargeTemplate(context, order.getEncounterId(),
            TableNameConstants.MED_MEDICATION_REQUEST, med.getId());
        // Cmd：每 FIFO 分段各建一条 Dispense(PREPARATION) 与一条待结算 Charge
        for (NurseStationExecutionInventoryAssembler.MedicationFifoSegment segment : fifoSegments) {
            if (segment == null || segment.getQuantity() == null) {
                continue;
            }
            BigDecimal segmentQuantity = segment.getQuantity();
            Long dispenseId = medicationDispenseDomainService.generateDispenseFromExecution(
                nurseStationOrderExecuteMapper.toGenerateDispenseFromExecutionCommand(
                    med.getId(),
                    procedureId,
                    // 发药 plannedDispenseTime = 频次计划槽位（汇总领药勾选/截止/归组逻辑用）；展示实际时间读 Procedure.recorded
                    item.getPlanTime(),
                    segment.getLocationId(),
                    segment.getLocationStoreId(),
                    segment.getLotNumber(),
                    segmentQuantity,
                    unitCode,
                    med.getMedicationId(),
                    order.getEncounterId(),
                    order.getPatientId()));
            ChargeItemDefinition priceLine = this.requirePriceLineForExecution(
                context,
                TableNameConstants.MED_MEDICATION_DEFINITION,
                med.getMedicationId(),
                null,
                segment.getLotNumber());
            chargeItemDomainService.createPlannedChargeItemFromOrderExecution(
                nurseStationOrderExecuteMapper.toCreatePlannedChargeItemFromOrderExecutionCommand(
                    order,
                    template,
                    priceLine,
                    item.getAccountId(),
                    procedureId,
                    // 账单 occurrence = 计划槽位（费用归并/汇总逻辑）；展示执行时刻读 Procedure.recorded_time
                    item.getPlanTime(),
                    segmentQuantity,
                    unitCode,
                    medicationProduct,
                    dispenseId,
                    TableNameConstants.MED_MEDICATION_DISPENSE,
                    operatorId,
                    orgId));
        }
    }

    /**
     * 诊疗执行：每次 planTime 新建待结算 Charge（长临同构，BR-IP-EXE-018）。
     *
     * <p>嘱托例外（BR-IP-ORD-028⑤ / BR-IP-EXE-033）：仅写 Procedure，禁止创建 ChargeItem。</p>
     * <p>手术术式例外：有 {@code procedure_definition_id} 的行仅写 Procedure，本行不计费（费用走加收/医嘱计费）。</p>
     */
    private void executeServicePath(
        NurseStationOrderExecuteWriteSlotDto item,
        InpatientOrderListSkeleton order,
        OrderExecutionContext orderCtx,
        Long procedureId,
        Long operatorId,
        Long orgId,
        WriteContextBundle context) {
        ServiceRequestListModel svc = orderCtx.svcDetail;
        if (svc == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_303,
                DoctorStationAdviceConstants.MSG_CHARGE_QUANTITY_REQUIRED);
        }
        // 手术术式行：临床执行不计费（与嘱托同构；加收行无 PD id，仍走下方 AD 计费）
        if (svc.getProcedureDefinitionId() != null) {
            return;
        }
        Long activityId = order.getActivityId();
        if (svc.getActivityId() != null) {
            activityId = svc.getActivityId();
        }
        ProductDefinitionDisplayDto activityProduct =
            this.loadProductDefinition(context, TableNameConstants.WKF_ACTIVITY_DEFINITION, activityId);
        String activityName = null;
        if (activityProduct != null) {
            activityName = activityProduct.getProductName();
        }
        // 嘱托：校对/执行写 Procedure，但禁止建账单（BR-IP-ORD-028⑤ → BR-IP-EXE-033）
        if (inpatientEntrustOrderGateSupport.isEntrustActivity(svc.getCategoryEnum(), activityName)) {
            return;
        }
        if (svc.getQuantity() == null || svc.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_303,
                DoctorStationAdviceConstants.MSG_CHARGE_QUANTITY_REQUIRED);
        }
        BigDecimal quantity = svc.getQuantity();
        String unitCode = trimToNull(svc.getUnitCode());
        Long serviceId = item.getOrderId();
        ChargeItem template = this.findChargeTemplate(context, order.getEncounterId(),
            TableNameConstants.WKF_SERVICE_REQUEST, serviceId);
        Long preferredDefinitionId = null;
        if (template != null) {
            preferredDefinitionId = template.getDefinitionId();
        }
        ChargeItemDefinition priceLine = this.requirePriceLineForExecution(
            context,
            TableNameConstants.WKF_ACTIVITY_DEFINITION,
            activityId,
            preferredDefinitionId,
            null);
        // Cmd：优先复用反结再生 PLANNED 叶再激活；无则新建执行族待结算（BR-IP-RVS-011 / BR-IP-CXL-008）
        Long parentChargeId = chargeItemDomainService.createOrReactivateOrderExecuteChargeFromExecution(
            nurseStationOrderExecuteMapper.toCreatePlannedChargeItemFromOrderExecutionCommand(
                order,
                template,
                priceLine,
                item.getAccountId(),
                procedureId,
                // 账单 occurrence = 计划槽位（逻辑归并）；展示执行时刻读 Procedure.recorded
                item.getPlanTime(),
                quantity,
                unitCode,
                activityProduct,
                null,
                null,
                operatorId,
                orgId));
        // Cmd：带子项诊疗在父待结算行后补写子项账单（复用再生父叶时子叶已一并激活，此处幂等跳过）
        activityDefinitionPackageChargePersistSupport.persistPackageChildChargeItemsAfterParent(
            parentChargeId, activityId, operatorId);
    }

    /**
     * 绑定项写路径（BR-IP-EXE-019～020；成组 **BR-IP-NUR-004-GRP-003**）。
     *
     * <p>前端勾选/回传的 bindItems 逐条处理：诊疗/耗材均按医嘱补费同构落 {@code nurse-pricing}
     *（委托 {@link NurseStationOrderExecuteBindPricingOrchestrator}）。无 bindItems 时直接返回。
     * 成组扩行后仅代表行携带 bindItems，故同组自动带整组只落一次。</p>
     *
     * @param item               主医嘱写槽位
     * @param order              主医嘱骨架
     * @param operatorId         操作人
     * @param performerId        执行人
     * @param actualTime         兼容签名；绑定 occurrence 锚 planTime
     * @param parentProcedureId  主医嘱 Procedure（耗材 Charge 挂接）
     * @param orgId              机构
     * @param context            写上下文
     */
    private void executeBindItems(
        NurseStationOrderExecuteWriteSlotDto item,
        InpatientOrderListSkeleton order,
        Long operatorId,
        Long performerId,
        LocalDateTime actualTime,
        Long parentProcedureId,
        Long orgId,
        WriteContextBundle context) {
        // 麻醉申请：不走用法/诊疗自动带写路径（前端误传 bindItems 亦忽略）
        if (this.shouldSkipAnesthesiaAutoBind(order, context)) {
            return;
        }
        if (item.getBindItems() == null || item.getBindItems().isEmpty()) {
            // 护士未勾选绑定项：主医嘱执行完成即可，不落补费行
            return;
        }
        for (NurseStationOrderExecuteBindItemDto bindItem : item.getBindItems()) {
            if (bindItem == null) {
                // 忽略前端误传的空元素
                continue;
            }
            // 数量 ≤0：本趟不带出，不建补费 Request/Charge（BR-IP-EXE-013a 写侧）
            BigDecimal bindQuantity = this.resolveBindItemQuantity(bindItem);
            if (bindQuantity.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            if (bindItem.getActivityId() != null) {
                // 绑定诊疗：nurse-pricing 补费同构（可进已划价/冲销）
                this.executeBindActivityItem(
                    item, order, bindItem, operatorId, performerId, actualTime, orgId, context);
            } else if (bindItem.getDeviceId() != null) {
                // 绑定耗材：nurse-pricing + 划价两轨发放；不参与主药嘱库存 Gate
                this.executeBindDeviceItem(
                    item, order, bindItem, operatorId, performerId, parentProcedureId, orgId, context);
            }
            // activityId 与 deviceId 均为空时跳过：模板数据异常，不阻断主医嘱
        }
    }

    /**
     * 麻醉申请内容跳过自动带（列表与写路径同口径）。
     *
     * @param order   主医嘱骨架
     * @param context 写上下文（取药嘱明细与就诊）
     * @return true=跳过 bindItems
     */
    private boolean shouldSkipAnesthesiaAutoBind(
        InpatientOrderListSkeleton order,
        WriteContextBundle context) {
        // 空骨架：不跳过，交由后续空行保护
        if (order == null) {
            return false;
        }
        MedicationRequestListQueryModel medDetail = null;
        // 药嘱：从写上下文取明细方号，供 AA 前缀判定（骨架可能尚未带 prescriptionNo）
        if (context != null
            && context.medDetailById != null
            && order.getOrderId() != null
            && ReadModelOrderTypeConstants.MED_REQUEST.equals(order.getOrderType())) {
            medDetail = context.medDetailById.get(order.getOrderId());
        }
        return anesthesiaApplyScopeSupport.shouldSkipAutoBind(order, medDetail);
    }

    /**
     * 绑定诊疗（BR-IP-EXE-019 activity 分支）：按医嘱补费同构落 nurse-pricing。
     *
     * <p>与 IF-IP-PRC-04 手动补费同核：{@code createFromNursePricing} + Procedure +
     * {@code priceByNurseStation}；可在医嘱计费已划价看见并冲销。</p>
     *
     * @param item         主医嘱写槽位
     * @param order        主医嘱骨架
     * @param bindItem     绑定诊疗项
     * @param operatorId   操作人
     * @param performerId  执行人
     * @param actualTime   兼容调用签名；绑定 occurrence 锚 planTime，本参数不写入
     * @param orgId        机构
     * @param context      写上下文（价目/产品缓存）
     */
    private void executeBindActivityItem(
        NurseStationOrderExecuteWriteSlotDto item,
        InpatientOrderListSkeleton order,
        NurseStationOrderExecuteBindItemDto bindItem,
        Long operatorId,
        Long performerId,
        LocalDateTime actualTime,
        Long orgId,
        WriteContextBundle context) {
        // Pre：数量/单位与价目（actualTime 仅保留调用签名；绑定 occurrence 锚 planTime 供按槽冲销）
        BigDecimal quantity = this.resolveBindItemQuantity(bindItem);
        String unitCode = trimToNull(bindItem.getUnitCode());
        ChargeItemDefinition priceLine = this.requirePriceLineForExecution(
            context,
            TableNameConstants.WKF_ACTIVITY_DEFINITION,
            bindItem.getActivityId(),
            bindItem.getChargeItemDefinitionId(),
            null);
        ProductDefinitionDisplayDto activityProduct =
            this.loadProductDefinition(context, TableNameConstants.WKF_ACTIVITY_DEFINITION, bindItem.getActivityId());
        // Cmd：委托补费同构编排（不写 order-execute 派生）
        nurseStationOrderExecuteBindPricingOrchestrator.priceBindActivityAsNurseSupplement(
            item,
            order,
            bindItem,
            quantity,
            unitCode,
            priceLine,
            activityProduct,
            operatorId,
            performerId,
            context.loginWorkOrgId,
            orgId);
    }

    /**
     * 绑定耗材（BR-IP-EXE-019 device 分支）：按医嘱补费同构落 nurse-pricing。
     *
     * <p>DeviceRequest/Charge 来源 nurse-pricing、based_on 主医嘱；Charge 挂主 Procedure
     * 供取消执行按槽冲销。</p>
     *
     * @param item               主医嘱写槽位
     * @param order              主医嘱骨架
     * @param bindItem           绑定耗材项
     * @param operatorId         操作人
     * @param performerId        执行人
     * @param parentProcedureId  主医嘱 Procedure（Charge 关联）
     * @param orgId              机构
     * @param context            写上下文
     */
    private void executeBindDeviceItem(
        NurseStationOrderExecuteWriteSlotDto item,
        InpatientOrderListSkeleton order,
        NurseStationOrderExecuteBindItemDto bindItem,
        Long operatorId,
        Long performerId,
        Long parentProcedureId,
        Long orgId,
        WriteContextBundle context) {
        Long deviceDefId = bindItem.getDeviceId();
        BigDecimal quantity = this.resolveBindItemQuantity(bindItem);
        ProductDefinitionDisplayDto deviceProduct =
            this.loadProductDefinition(context, TableNameConstants.ADM_DEVICE_DEFINITION, deviceDefId);
        String unitCode = this.resolveBindItemUnitCode(bindItem, deviceProduct);
        Long performLocation = this.resolveBindDevicePerformLocation(orgId, deviceDefId, deviceProduct);
        // 组套：与主药嘱 package_id 对齐（成组输液组内任一行同源即可）
        Long packageId = null;
        if (context != null) {
            OrderExecutionContext orderCtx = context.resolveOrderContext(item);
            if (orderCtx != null && orderCtx.medDetail != null) {
                packageId = orderCtx.medDetail.getPackageId();
            }
        }
        // Pre：无实发批号时允许先用绑定项 definitionId；有批号由编排器重定价
        Long preferredDefinitionId = bindItem.getChargeItemDefinitionId();
        ChargeItemDefinition initialPriceLine = this.requirePriceLineForExecution(
            context,
            TableNameConstants.ADM_DEVICE_DEFINITION,
            deviceDefId,
            preferredDefinitionId,
            null);
        // Cmd：委托补费同构编排
        nurseStationOrderExecuteBindPricingOrchestrator.priceBindDeviceAsNurseSupplement(
            item,
            order,
            bindItem,
            quantity,
            unitCode,
            deviceProduct,
            performLocation,
            packageId,
            initialPriceLine,
            preferredDefinitionId,
            operatorId,
            performerId,
            parentProcedureId,
            orgId,
            context.getDeviceInventoryDecreaseAccumulator(),
            (defId, preferredId, lotNumber) -> this.requirePriceLineForExecution(
                context,
                TableNameConstants.ADM_DEVICE_DEFINITION,
                defId,
                preferredId,
                lotNumber));
    }

    /**
     * 绑定耗材默认发放库房：适用候选（单品→种类→仅大类）后按 {@code BR-SLT-005} 有库存下探。
     *
     * <p>与药品目录/FIFO 同口径：先比匹配粒度（同档单品优先），再在竞争组内按 {@code priority}
     * 向下找有正库存的库房；均无正库存时回落序首。</p>
     *
     * @param orgId          住院科室（就诊 organizationId）
     * @param deviceDefId    耗材定义主键
     * @param deviceProduct  耗材读模型；可 null
     * @return 发放库房主键
     */
    private Long resolveBindDevicePerformLocation(
        Long orgId,
        Long deviceDefId,
        ProductDefinitionDisplayDto deviceProduct) {
        // Gate：无住院科室则无法命中取药科室模板
        if (orgId == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_304,
                "绑定耗材执行失败：未配置该住院科室的发放库房");
        }
        String distributionCategory = MedicationCommonConstants.DEFAULT_SERVICE_LOCATION_DISTRIBUTION_CATEGORY_CODE;
        if (deviceProduct != null && StringUtils.isNotEmpty(deviceProduct.getCategoryCode())) {
            distributionCategory = deviceProduct.getCategoryCode();
        }
        String typeCode = null;
        if (deviceProduct != null) {
            typeCode = deviceProduct.getTypeCode();
        }
        // Pre/Cmd：listApplicable + 正库存下探（耗材种类维；药品对称路径为用法维）
        Long performLocation = clinicalCatalogDispenseLocationResolver.matchDefaultDeviceDispenseLocationId(
            orgId, deviceDefId, distributionCategory, typeCode);
        // Gate：种类/单品/仅大类均未命中适用模板时拒绝（非「有配置但算错」）
        if (performLocation == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_304,
                "绑定耗材执行失败：未配置该住院科室的发放库房");
        }
        return performLocation;
    }

    /**
     * 绑定项数量换算：分子/分母；缺省为 1。
     *
     * @param bindItem 绑定项；可 null
     * @return 业务数量；null 分子时返回 1
     */
    private BigDecimal resolveBindItemQuantity(NurseStationOrderExecuteBindItemDto bindItem) {
        if (bindItem == null || bindItem.getQuantityNumerator() == null) {
            // 模板未配置数量时按 1 次/1 个处理
            return BigDecimal.ONE;
        }
        BigDecimal denominator = bindItem.getQuantityDenominator();
        if (denominator == null || denominator.compareTo(BigDecimal.ZERO) == 0) {
            // 分母缺失或为 0 时按 1 处理，避免除零
            denominator = BigDecimal.ONE;
        }
        return bindItem.getQuantityNumerator().divide(denominator, 6, java.math.RoundingMode.HALF_UP);
    }

    /**
     * 绑定耗材单位：优先 bindItem.unitCode，否则回落耗材目录住院默认/拆零/包装单位。
     *
     * @param bindItem      绑定项
     * @param deviceProduct 耗材读模型；可 null
     * @return 业务单位编码
     */
    private String resolveBindItemUnitCode(
        NurseStationOrderExecuteBindItemDto bindItem,
        ProductDefinitionDisplayDto deviceProduct) {
        String rawUnitCode = null;
        if (bindItem != null) {
            rawUnitCode = bindItem.getUnitCode();
        }
        String unitCode = trimToNull(rawUnitCode);
        if (unitCode != null) {
            return unitCode;
        }
        if (deviceProduct != null) {
            unitCode = org.apache.commons.lang3.StringUtils.firstNonBlank(
                deviceProduct.getDefInhospitalUnitCode(),
                deviceProduct.getSplitUnitCode(),
                deviceProduct.getPackageUnitCode(),
                deviceProduct.getStockUnitCode());
        }
        if (unitCode == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_304,
                "绑定耗材执行失败：缺少单位编码");
        }
        return unitCode;
    }

    /**
     * 临嘱/嘱托执行写路径：强制 {@code planTime == actualTime}（BR-IP-EXE-006 / BR-IP-EXE-042）。
     *
     * <p>长期双轨允许 occurrence≠recorded；临时与嘱托无频次「第几次」身份，预计与执行存库永远同值——
     * 护士不改时分则同为开立锚点，改了 HH:mm 则两字段一起变为改后时刻（发药 plannedDispenseTime /
     * 账单 occurrence / Procedure.occurrence / recorded 均同此值）。</p>
     *
     * @param items   已补齐 actualTime 默认值的写槽位
     * @param context 预加载上下文（解析长临）
     */
    private void alignTemporaryExecutePlanAndActualTimes(
        List<NurseStationOrderExecuteWriteSlotDto> items,
        WriteContextBundle context) {
        if (items == null || context == null) {
            return;
        }
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            if (item == null || item.getActualTime() == null) {
                continue;
            }
            OrderExecutionContext orderCtx = context.resolveOrderContext(item);
            // 临嘱 / 嘱托：整单仅一次，双轨收敛同值（BR-IP-EXE-006 / BR-IP-EXE-042）
            if (!this.isTemporaryOrEntrustSingleSlotExecute(orderCtx)) {
                // 常规长期保持双轨：planTime 锚频次槽，actualTime 可同日改时分
                continue;
            }
            // 临嘱/嘱托：occurrence/发药/账单/recorded 全部落到同一时刻
            item.setPlanTime(item.getActualTime());
        }
    }

    /**
     * 中药整方 / 西药成组扩行后：共用 {@code actualTime} 若早于某成员自身开立，抬到该成员开立时刻。
     *
     * <p>与中药方展示取最晚开立（BR-IP-NUR-004-TCM-002）、西药成组前端合并取组内最晚开立
     * （BR-IP-NUR-004-GRP-001）同口径；写 Gate {@link #assertActualTimeNotBeforeOpened} 仍按各成员
     * 自身开立秒级校验（BR-IP-EXE-024）。抬升须与 {@code planTime} 同自然日（BR-IP-EXE-030）；
     * 临嘱抬升后同步 {@code planTime=actualTime}（BR-IP-EXE-006）。</p>
     *
     * @param items   已扩行且已补默认 / 临嘱对齐的写槽位
     * @param context 预加载上下文（解析开立与长临）
     */
    private void liftExpandedExecuteActualTimesNotBeforeOpened(
        List<NurseStationOrderExecuteWriteSlotDto> items,
        WriteContextBundle context) {
        if (items == null || context == null) {
            return;
        }
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            if (item == null || item.getActualTime() == null) {
                continue;
            }
            OrderExecutionContext orderCtx = context.resolveOrderContext(item);
            LocalDateTime openedTime = null;
            if (ReadModelOrderTypeConstants.MED_REQUEST.equals(item.getOrderType())) {
                openedTime = this.resolveMedicationOpenedTime(orderCtx.medDetail);
            } else if (ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(item.getOrderType())) {
                openedTime = this.resolveServiceOpenedTime(orderCtx.svcDetail);
            }
            // 缺开立字段：与 Gate「缺字段不拦」一致，此处不抬
            if (openedTime == null) {
                continue;
            }
            LocalDateTime actualTime = item.getActualTime();
            // 已不早于开立：无需抬升
            if (!actualTime.withNano(0).isBefore(openedTime.withNano(0))) {
                continue;
            }
            LocalDateTime planTime = item.getPlanTime();
            // 抬到开立会跨出 planTime 自然日：无法同时满足同日 Gate，仍按原 Gate 文案拒绝
            if (planTime != null && !openedTime.toLocalDate().equals(planTime.toLocalDate())) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_EXE_303,
                    InpatientNurseStationConstants.MSG_ACTUAL_TIME_BEFORE_OPENED);
            }
            // 最小抬升：等于该成员开立（秒级相等允许）
            item.setActualTime(openedTime);
            // 临嘱/嘱托双轨：抬升 actual 后 plan 必须同值（BR-IP-EXE-006 / BR-IP-EXE-042）
            if (this.isTemporaryOrEntrustSingleSlotExecute(orderCtx)) {
                item.setPlanTime(item.getActualTime());
            }
        }
    }

    /**
     * 执行写路径：补齐 actualTime 默认值并校验与 planTime 同自然日。
     *
     * <p>开嘱日首次槽默认开立延后（BR-IP-EXE-032）；已停嘱时停嘱日末槽默认停嘱时刻
     * （同槽开嘱优先）；其余默认 planTime（BR-IP-EXE-030）。
     * 仅当请求未带 {@code actualTime} 时盖默认；已带值（含等于 planTime）一律保留，
     * 避免临嘱双轨同值或护士改回计划时分被误盖成开立延后。</p>
     *
     * @param items   写槽位
     * @param context 预加载上下文
     */
    private void applyExecutionActualTimeDefaults(
        List<NurseStationOrderExecuteWriteSlotDto> items,
        WriteContextBundle context) {
        if (items == null) {
            return;
        }
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            if (item == null || item.getPlanTime() == null) {
                continue;
            }
            LocalDateTime planTime = item.getPlanTime();
            LocalDateTime actualTime = item.getActualTime();
            // Gate：已传 actualTime 须与 planTime 同一自然日（禁止跨日改展示时刻）
            if (actualTime != null && !actualTime.toLocalDate().equals(planTime.toLocalDate())) {
                throw new BusinessException(
                    ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT,
                    InpatientNurseStationConstants.MSG_ACTUAL_TIME_DATE_MUST_MATCH_PLAN);
            }
            // Pre：边界默认 actualTime（开嘱优先于停嘱）
            LocalDateTime boundaryOverride = this.resolveBoundaryActualTimeOverride(item, context);
            if (boundaryOverride != null) {
                // 仅 actualTime 为空才盖边界默认。禁止用「actual==plan」推断未改时分：
                // 临嘱前端常把 planTime 写成 actualTime（双轨同值），且护士也可能故意改成与 plan 同时刻
                // 以覆盖开立+2 分钟默认；误判会把改时盖回默认，表现为「修改执行时间不生效」。
                if (actualTime == null) {
                    item.setActualTime(boundaryOverride);
                }
            } else if (actualTime == null) {
                // 非边界槽：空则回落计划时点（禁止落点击瞬间 now）
                item.setActualTime(planTime);
            }
            if (!item.getActualTime().toLocalDate().equals(planTime.toLocalDate())) {
                throw new BusinessException(
                    ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT,
                    InpatientNurseStationConstants.MSG_ACTUAL_TIME_DATE_MUST_MATCH_PLAN);
            }
        }
    }

    /**
     * 写路径边界默认 actualTime：开嘱日首次=开立延后；已停嘱停嘱日末=停嘱；同槽开嘱优先。
     *
     * <p>临时单槽 planTime=开立时亦按首次槽盖延后默认（无频次裁剪，BR-IP-EXE-032）。</p>
     *
     * @param item    写槽位
     * @param context 预加载上下文
     * @return 覆盖时刻；非边界槽 null
     */
    private LocalDateTime resolveBoundaryActualTimeOverride(
        NurseStationOrderExecuteWriteSlotDto item,
        WriteContextBundle context) {
        OrderExecutionContext orderCtx = context.resolveOrderContext(item);
        LocalDateTime planTime = item.getPlanTime();
        String therapy = trimToEmpty(orderCtx.therapyEnum);
        if (ReadModelOrderTypeConstants.MED_REQUEST.equals(item.getOrderType())) {
            MedicationRequestListQueryModel med = orderCtx.medDetail;
            LocalDateTime openedTime = this.resolveMedicationOpenedTime(med);
            // 临嘱单槽：planTime 锚开立 → 默认 actualTime 开立延后
            if (TherapyType.TEMPORARY.getCode().equals(therapy)
                && openedTime != null
                && planTime.withNano(0).equals(openedTime.withNano(0))) {
                return LongTermFirstExecutionSlotSupport.resolveFirstSlotDefaultActualTime(openedTime);
            }
            LocalDateTime firstPlanTime = this.resolveFirstPlanTimeOnOpenedDay(med);
            if (LongTermFirstExecutionSlotSupport.isFirstExecutionSlot(planTime, firstPlanTime)
                && openedTime != null) {
                return LongTermFirstExecutionSlotSupport.resolveFirstSlotDefaultActualTime(openedTime);
            }
            // 仅已停嘱才盖停嘱日末槽默认，避免未停嘱误用残留 stop_time
            if (med != null
                && RequestStatus.STOPPED.getCode().equals(med.getStatusEnum())
                && med.getStopTime() != null) {
                LocalDateTime lastOnStop = this.resolveLastPlanTimeOnStopDay(med);
                if (LongTermFirstExecutionSlotSupport.isLastExecutionSlotOnStopDay(planTime, lastOnStop)) {
                    return med.getStopTime();
                }
            }
            return null;
        }
        if (ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(item.getOrderType())) {
            ServiceRequestListModel svc = orderCtx.svcDetail;
            LocalDateTime openedTime = this.resolveServiceOpenedTime(svc);
            // 临嘱/嘱托诊疗单槽：开立锚点盖延后默认（嘱托无视频次，BR-IP-EXE-042）
            if (this.isTemporaryOrEntrustSingleSlotExecute(orderCtx)
                && openedTime != null
                && planTime.withNano(0).equals(openedTime.withNano(0))) {
                return LongTermFirstExecutionSlotSupport.resolveFirstSlotDefaultActualTime(openedTime);
            }
            LocalDateTime firstPlanTime = this.resolveFirstPlanTimeOnOpenedDayForService(svc);
            if (LongTermFirstExecutionSlotSupport.isFirstExecutionSlot(planTime, firstPlanTime)
                && openedTime != null) {
                return LongTermFirstExecutionSlotSupport.resolveFirstSlotDefaultActualTime(openedTime);
            }
            if (svc != null
                && RequestStatus.STOPPED.getCode().equals(svc.getStatusEnum())
                && svc.getStopTime() != null) {
                LocalDateTime lastOnStop = this.resolveLastPlanTimeOnStopDayForService(svc);
                if (LongTermFirstExecutionSlotSupport.isLastExecutionSlotOnStopDay(planTime, lastOnStop)) {
                    return svc.getStopTime();
                }
            }
        }
        return null;
    }

    /**
     * 解析开立日首次频次 planTime（与列表裁剪同源；禁止写死时钟）。
     *
     * @param med 药品明细
     * @return 首次 planTime；无法解析时 null
     */
    private LocalDateTime resolveFirstPlanTimeOnOpenedDay(MedicationRequestListQueryModel med) {
        LocalDateTime openedTime = this.resolveMedicationOpenedTime(med);
        if (openedTime == null) {
            return null;
        }
        if (StringUtils.isEmpty(med.getRateCode())) {
            return null;
        }
        LocalDateTime dayStart = openedTime.toLocalDate().atStartOfDay();
        LocalDateTime dayEnd = openedTime.toLocalDate().atTime(23, 59, 59);
        try {
            List<FrequencyExecutionTimePointQueryModel> points =
                frequencyQueryService.computeExecutionTimePoints(med.getRateCode(), dayStart, dayEnd);
            List<LocalDateTime> rawTimes = new ArrayList<>();
            if (points != null) {
                for (FrequencyExecutionTimePointQueryModel point : points) {
                    if (point != null && point.getExecutionAt() != null) {
                        rawTimes.add(point.getExecutionAt());
                    }
                }
            }
            return LongTermFirstExecutionSlotSupport.resolveFirstPlanTimeOnOpenedDay(rawTimes, openedTime);
        } catch (BusinessException ex) {
            // 频次不可用：不阻断写路径默认 actualTime，仅无法识别首次槽
            return null;
        }
    }

    /**
     * 解析 planTime 在当日频次点中的 0-based 下标（供 quantity_schedule 取段；BR-IP-EXE-040）。
     *
     * @param med      药品明细
     * @param planTime 本槽
     * @return 下标；无法解析返回 -1
     */
    private int resolveQuantityScheduleSlotIndex(
        MedicationRequestListQueryModel med,
        LocalDateTime planTime) {
        if (med == null || planTime == null || StringUtils.isEmpty(med.getRateCode())) {
            return -1;
        }
        if (StringUtils.isBlank(med.getQuantitySchedule())) {
            return -1;
        }
        LocalDateTime dayStart = planTime.toLocalDate().atStartOfDay();
        LocalDateTime dayEnd = planTime.toLocalDate().atTime(23, 59, 59);
        try {
            List<FrequencyExecutionTimePointQueryModel> points =
                frequencyQueryService.computeExecutionTimePoints(med.getRateCode(), dayStart, dayEnd);
            List<LocalDateTime> ordered =
                InpatientMedicationRequestExecutionMeasureHelper.collectOrderedExecutionAts(points);
            return InpatientMedicationRequestExecutionMeasureHelper.resolveZeroBasedSlotIndexInOrderedDay(
                ordered, planTime);
        } catch (BusinessException ex) {
            // 频次不可用：跳过 schedule，回落常规量
            return -1;
        }
    }

    /**
     * 解析停嘱日末槽 planTime（药品；与列表同源）。
     *
     * @param med 药品明细
     * @return 末槽；无法解析 null
     */
    private LocalDateTime resolveLastPlanTimeOnStopDay(MedicationRequestListQueryModel med) {
        if (med == null || med.getStopTime() == null || StringUtils.isEmpty(med.getRateCode())) {
            return null;
        }
        LocalDateTime stopTime = med.getStopTime();
        LocalDateTime openedTime = this.resolveMedicationOpenedTime(med);
        LocalDateTime dayStart = stopTime.toLocalDate().atStartOfDay();
        if (!stopTime.isAfter(dayStart)) {
            return null;
        }
        try {
            List<FrequencyExecutionTimePointQueryModel> points =
                frequencyQueryService.computeExecutionTimePoints(med.getRateCode(), dayStart, stopTime);
            List<LocalDateTime> rawTimes = new ArrayList<>();
            if (points != null) {
                for (FrequencyExecutionTimePointQueryModel point : points) {
                    if (point != null && point.getExecutionAt() != null) {
                        rawTimes.add(point.getExecutionAt().withNano(0));
                    }
                }
            }
            // 开立日与停嘱日同一天时先裁首次槽，再取停嘱日末槽
            Set<LocalDateTime> clipped =
                LongTermFirstExecutionSlotSupport.applyOpenedDayFirstSlotRule(rawTimes, openedTime);
            return LongTermFirstExecutionSlotSupport.resolveLastPlanTimeOnStopDay(
                new ArrayList<>(clipped), stopTime);
        } catch (BusinessException ex) {
            return null;
        }
    }

    /**
     * 诊疗开立日首次 planTime（与药品同口径）。
     *
     * @param svc 诊疗明细
     * @return 首次 planTime；无法解析 null
     */
    private LocalDateTime resolveFirstPlanTimeOnOpenedDayForService(ServiceRequestListModel svc) {
        LocalDateTime openedTime = this.resolveServiceOpenedTime(svc);
        if (openedTime == null || svc == null || StringUtils.isEmpty(svc.getRateCode())) {
            return null;
        }
        LocalDateTime dayStart = openedTime.toLocalDate().atStartOfDay();
        LocalDateTime dayEnd = openedTime.toLocalDate().atTime(23, 59, 59);
        try {
            List<FrequencyExecutionTimePointQueryModel> points =
                frequencyQueryService.computeExecutionTimePoints(svc.getRateCode(), dayStart, dayEnd);
            List<LocalDateTime> rawTimes = new ArrayList<>();
            if (points != null) {
                for (FrequencyExecutionTimePointQueryModel point : points) {
                    if (point != null && point.getExecutionAt() != null) {
                        rawTimes.add(point.getExecutionAt());
                    }
                }
            }
            return LongTermFirstExecutionSlotSupport.resolveFirstPlanTimeOnOpenedDay(rawTimes, openedTime);
        } catch (BusinessException ex) {
            return null;
        }
    }

    /**
     * 解析停嘱日末槽 planTime（诊疗）。
     *
     * @param svc 诊疗明细
     * @return 末槽；无法解析 null
     */
    private LocalDateTime resolveLastPlanTimeOnStopDayForService(ServiceRequestListModel svc) {
        if (svc == null || svc.getStopTime() == null || StringUtils.isEmpty(svc.getRateCode())) {
            return null;
        }
        LocalDateTime stopTime = svc.getStopTime();
        LocalDateTime openedTime = this.resolveServiceOpenedTime(svc);
        LocalDateTime dayStart = stopTime.toLocalDate().atStartOfDay();
        if (!stopTime.isAfter(dayStart)) {
            return null;
        }
        try {
            List<FrequencyExecutionTimePointQueryModel> points =
                frequencyQueryService.computeExecutionTimePoints(svc.getRateCode(), dayStart, stopTime);
            List<LocalDateTime> rawTimes = new ArrayList<>();
            if (points != null) {
                for (FrequencyExecutionTimePointQueryModel point : points) {
                    if (point != null && point.getExecutionAt() != null) {
                        rawTimes.add(point.getExecutionAt().withNano(0));
                    }
                }
            }
            Set<LocalDateTime> clipped =
                LongTermFirstExecutionSlotSupport.applyOpenedDayFirstSlotRule(rawTimes, openedTime);
            return LongTermFirstExecutionSlotSupport.resolveLastPlanTimeOnStopDay(
                new ArrayList<>(clipped), stopTime);
        } catch (BusinessException ex) {
            return null;
        }
    }

    /**
     * 药品开立时刻：优先 {@code reqOpenedTime}，空回落 {@code reqAuthoredTime}（兼容存量）。
     *
     * @param med 药品明细
     * @return 开立时刻；med 为空时 null
     */
    private LocalDateTime resolveMedicationOpenedTime(MedicationRequestListQueryModel med) {
        if (med == null) {
            return null;
        }
        if (med.getReqOpenedTime() != null) {
            return med.getReqOpenedTime();
        }
        return med.getReqAuthoredTime();
    }

    /**
     * 诊疗开立时刻：优先 {@code reqOpenedTime}，空回落 {@code reqAuthoredTime}。
     *
     * @param svc 诊疗明细
     * @return 开立时刻；svc 为空时 null
     */
    private LocalDateTime resolveServiceOpenedTime(ServiceRequestListModel svc) {
        if (svc == null) {
            return null;
        }
        if (svc.getReqOpenedTime() != null) {
            return svc.getReqOpenedTime();
        }
        return svc.getReqAuthoredTime();
    }

    /**
     * 构建库存 Gate 需求行（BR-IP-EXE-014，<b>仅药嘱</b>）。
     *
     * <p>遍历批量写槽位，跳过非 MED_REQUEST、无 medicationId、therapy 非长临/出院带药的行；
     * 绑定耗材 deliberately 不进入 demandLines。</p>
     *
     * @param items   待执行槽位
     * @param context 预加载上下文
     * @return Gate 输入行；可能为空（全为诊嘱时）
     */
    private List<NurseStationExecutionInventoryAssembler.InventoryGateDemandLine> buildInventoryGateDemands(
        List<NurseStationOrderExecuteWriteSlotDto> items,
        WriteContextBundle context) {
        List<NurseStationExecutionInventoryAssembler.InventoryGateDemandLine> lines = new ArrayList<>();
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            if (!this.shouldIncludeMedicationSlotInInventoryGate(item, context)) {
                continue;
            }
            OrderExecutionContext orderCtx = context.resolveOrderContext(item);
            MedicationRequestListQueryModel med = orderCtx.medDetail;
            NurseStationExecutionInventoryAssembler.InventoryGateDemandLine line =
                new NurseStationExecutionInventoryAssembler.InventoryGateDemandLine();
            InpatientOrderListSkeleton order = context.orderByKey.get(this.buildOrderKey(item));
            // orgId 用于解析候选药房模板
            line.setOrgId(context.encounterOrgIds.get(order.getEncounterId()));
            line.setMedicationId(med.getMedicationId());
            line.setMethodCode(med.getMethodCode());
            // 患者姓名供库存不足 EX-IP-EXE-302 汇总「选中队列开立该药的患者」
            if (order.getEncounterId() != null && context.encounterPatientNames != null) {
                line.setPatientName(context.encounterPatientNames.get(order.getEncounterId()));
            }
            // categoryCode 由库存装配器按产品读模型 category_code 解析（与住院医生站 FIFO 口径一致）
            LocalDateTime firstPlanTime = this.resolveFirstPlanTimeOnOpenedDay(med);
            ProductDefinitionDisplayDto product =
                this.loadMedicationProductDefinition(context, med.getMedicationId());
            boolean packageBatch = this.isStandingOrderPackageBatchExecution(context, med, product);
            String packageUnitCode = null;
            if (product != null) {
                packageUnitCode = product.getPackageUnitCode();
            }
            // 计费/扣库量：一盒一点或拆零下限抬量后与 Charge/Dispense 同源（BR-IP-EXE-035/036）
            InpatientMedicationRequestExecutionMeasureHelper.BillableMeasure billable =
                InpatientMedicationRequestExecutionMeasureHelper.resolveBillableDispenseMeasureForExecutionSlot(
                    med.getTherapyEnum(),
                    med.getQuantity(),
                    med.getFirstDose(),
                    med.getUnitCode(),
                    med.getFirstDoseUnitCode(),
                    item.getPlanTime(),
                    firstPlanTime,
                    packageBatch,
                    packageUnitCode,
                    product,
                    med.getQuantitySchedule(),
                    this.resolveQuantityScheduleSlotIndex(med, item.getPlanTime()));
            line.setBusinessQuantity(billable.getQuantity());
            line.setUnitCode(billable.getUnitCode());
            lines.add(line);
        }
        return lines;
    }

    /**
     * 将 FIFO 分段计划按药嘱槽位键索引（与 {@link #buildInventoryGateDemands} 顺序一致）。
     */
    private Map<String, List<NurseStationExecutionInventoryAssembler.MedicationFifoSegment>> indexFifoSegmentsByMedicationSlot(
        List<NurseStationExecutionInventoryAssembler.InventoryGateDemandLine> gateLines,
        List<NurseStationOrderExecuteWriteSlotDto> items,
        WriteContextBundle context,
        NurseStationExecutionInventoryAssembler.MedicationFifoBatchPlan fifoBatchPlan) {
        Map<String, List<NurseStationExecutionInventoryAssembler.MedicationFifoSegment>> indexed = new HashMap<>();
        int gateIndex = 0;
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            if (!this.shouldIncludeMedicationSlotInInventoryGate(item, context)) {
                continue;
            }
            indexed.put(this.buildMedicationGateSlotKey(item), fifoBatchPlan.getSegments(gateIndex));
            gateIndex = gateIndex + 1;
        }
        if (gateLines != null && gateIndex != gateLines.size()) {
            throw new BusinessException(InpatientNurseStationConstants.EX_IP_EXE_302, "库存 Gate 索引不一致");
        }
        return indexed;
    }

    /**
     * 药嘱 therapy 是否参与库存 Gate（长/临/出院带药；数量语义均为执行扣减口径）。
     */
    private boolean isMedicationInventoryGateTherapy(String therapyEnum) {
        if (StringUtils.isEmpty(therapyEnum)) {
            return false;
        }
        String code = trimToEmpty(therapyEnum);
        return TherapyType.LONG_TERM.getCode().equals(code)
            || TherapyType.TEMPORARY.getCode().equals(code)
            || TherapyType.DISCHARGE_MEDICATION.getCode().equals(code);
    }

    /**
     * 槽位是否纳入药嘱库存 Gate（{@link #buildInventoryGateDemands} 与索引分段须同口径）。
     */
    private boolean shouldIncludeMedicationSlotInInventoryGate(
        NurseStationOrderExecuteWriteSlotDto item,
        WriteContextBundle context) {
        if (!ReadModelOrderTypeConstants.MED_REQUEST.equals(item.getOrderType())) {
            return false;
        }
        OrderExecutionContext orderCtx = context.resolveOrderContext(item);
        MedicationRequestListQueryModel med = orderCtx.medDetail;
        if (med == null || med.getMedicationId() == null) {
            return false;
        }
        return this.isMedicationInventoryGateTherapy(orderCtx.therapyEnum);
    }

    /**
     * 药嘱库存 Gate 槽位键：orderKey + planTime。
     */
    private String buildMedicationGateSlotKey(NurseStationOrderExecuteWriteSlotDto item) {
        String planTimeText = "";
        if (item.getPlanTime() != null) {
            planTimeText = item.getPlanTime().toString();
        }
        return this.buildOrderKey(item) + "|" + planTimeText;
    }

    /**
     * 加载单条药品定义读模型，供护士执行新建 Charge 时按单位槽换算单价。
     *
     * @param context      写上下文缓存
     * @param medicationId 药品定义主键
     * @return 读模型；未命中时 {@code null}
     */
    private ProductDefinitionDisplayDto loadMedicationProductDefinition(
        WriteContextBundle context,
        Long medicationId) {
        return this.loadProductDefinition(context, TableNameConstants.MED_MEDICATION_DEFINITION, medicationId);
    }

    /**
     * 按产品定义表与主键加载读模型，供执行计费比例换算（优先读写上下文缓存）。
     *
     * @param context              写上下文缓存
     * @param productTable         产品定义表
     * @param productDefinitionId  产品定义主键
     * @return 读模型；未命中时 {@code null}
     */
    private ProductDefinitionDisplayDto loadProductDefinition(
        WriteContextBundle context,
        String productTable,
        Long productDefinitionId) {
        if (productDefinitionId == null) {
            return null;
        }
        String cacheKey = ProductDefinitionKeyUtil.buildCompositeKey(productTable, productDefinitionId);
        ProductDefinitionDisplayDto cached = context.getProductDefinition(cacheKey);
        if (cached != null) {
            return cached;
        }
        ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
        lookup.setProductTableName(productTable);
        lookup.setProductDefinitionId(productDefinitionId);
        Map<String, ProductDefinitionDisplayDto> loaded =
            productDefinitionDisplayTerminologyAssembler.loadAsMap(List.of(lookup));
        ProductDefinitionDisplayDto product = loaded.get(cacheKey);
        if (product != null) {
            context.putProductDefinition(cacheKey, product);
        }
        return product;
    }

    /**
     * 执行写路径解析 {@link ChargeItemDefinition}（对齐列表 bindItems 已回填的 definitionId 与 BR-IP-EXE-026）。
     *
     * <p>优先顺序：① 调用方已解析的 {@code preferredDefinitionId}（绑定项/诊嘱模板）；② 按实例批量查价，
     * 药耗路径按 {@code executionLotNumber} 命中批号售价；③ 产品读模型 {@code chargeItemDefinitionId} 回落。</p>
     *
     * <p>绑定耗材在 {@code finalizeInpatientTemporaryPathDispense} 后须传入主发放 {@code lotNumber}，
     * 且有实发批号时 {@code preferredDefinitionId} 应为空，避免列表预填 definition 与 FIFO 批号串批。</p>
     *
     * @param context                写上下文缓存
     * @param instanceTable          定价实例表
     * @param instanceId             定价实例主键
     * @param preferredDefinitionId  列表或模板已选定价主键；无则 {@code null}
     * @param executionLotNumber     FIFO/执行批号（药嘱分段或绑定耗材主发放批号）
     * @return 用于比例换算的定价行
     * @throws BusinessException 实例与回落均无法命中开立口径定价时抛出
     */
    private ChargeItemDefinition requirePriceLineForExecution(
        WriteContextBundle context,
        String instanceTable,
        Long instanceId,
        Long preferredDefinitionId,
        String executionLotNumber) {
        if (instanceId == null && preferredDefinitionId == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_303,
                "产品定义主键缺失，无法生成执行费用");
        }
        // 列表 bindItems / 诊嘱费用模板已解析 definitionId 时直接复用，避免与 IF-IP-EXE-01 展示口径不一致。
        if (preferredDefinitionId != null) {
            ChargeItemDefinition preferred = context.getChargeDefinitionById(preferredDefinitionId);
            if (preferred == null) {
                Map<Long, ChargeItemDefinition> preferredById =
                    chargeItemDefinitionQueryService.findAllDefinitionsByIdIn(List.of(preferredDefinitionId));
                preferred = preferredById.get(preferredDefinitionId);
                if (preferred != null) {
                    context.putChargeDefinition(preferred);
                }
            }
            if (preferred != null) {
                return preferred;
            }
        }
        if (instanceId == null) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_ITEM_DEFINITION_INVALID_ARGUMENT,
                this.resolveExecutionChargeDefinitionMissingMessage(instanceTable));
        }
        List<ChargeItemDefinition> priceLines = context.getPriceLinesForInstance(instanceTable, instanceId);
        if (priceLines == null) {
            ChargeItemDefinitionQueryCommand priceQuery = new ChargeItemDefinitionQueryCommand();
            priceQuery.setInstanceTable(instanceTable);
            priceQuery.setInstanceIds(List.of(instanceId));
            priceLines = chargeItemDefinitionQueryService.findPriceLinesByProjects(priceQuery);
            context.putPriceLinesForInstance(instanceTable, instanceId, priceLines);
        }
        ChargeItemDefinition priceLine = clinicalCatalogPriceResolver.selectExecutionPriceLineForChargeDraft(
            instanceTable, priceLines, executionLotNumber);
        if (priceLine != null) {
            return priceLine;
        }
        // 与绑定列表 assemble 相同：产品定义行上挂接的 chargeItemDefinitionId 作末级回落。
        ProductDefinitionDisplayDto productRow = this.loadProductDefinition(context, instanceTable, instanceId);
        if (productRow != null && productRow.getChargeItemDefinitionId() != null) {
            ChargeItemDefinition fallback = context.getChargeDefinitionById(productRow.getChargeItemDefinitionId());
            if (fallback == null) {
                Map<Long, ChargeItemDefinition> fallbackById = chargeItemDefinitionQueryService.findAllDefinitionsByIdIn(
                    List.of(productRow.getChargeItemDefinitionId()));
                fallback = fallbackById.get(productRow.getChargeItemDefinitionId());
                if (fallback != null) {
                    context.putChargeDefinition(fallback);
                }
            }
            if (fallback != null) {
                return fallback;
            }
        }
        throw new BusinessException(
            ErrorCodeConstants.CHARGE_ITEM_DEFINITION_INVALID_ARGUMENT,
            this.resolveExecutionChargeDefinitionMissingMessage(instanceTable));
    }

    /**
     * 按产品表返回执行路径定价缺失文案（诊疗 SALE / 药耗 LOT_NUMBER_PRICE）。
     *
     * @param instanceTable 定价实例表
     * @return 业务异常提示
     */
    private String resolveExecutionChargeDefinitionMissingMessage(String instanceTable) {
        if (TableNameConstants.WKF_ACTIVITY_DEFINITION.equalsIgnoreCase(instanceTable)) {
            return DoctorStationAdviceConstants.MSG_CHARGE_DEFINITION_MISSING_FOR_SAVE;
        }
        return DoctorStationAdviceConstants.MSG_CHARGE_DEFINITION_MISSING_LOT_NUMBER_PRICE;
    }

    /**
     * 查找费用模板行（供 ORDER_EXECUTE 新建时复制 definitionId/科目/机构）。
     *
     * <p>仅命中父账单（{@code parent_id} 为空）。带子项子账单与父项共用 {@code service_id}，
     * 若误作模板会把二次执行父账的 product 盖成子项目录（BR-IP-EXE-041）。</p>
     *
     * @param context      写上下文缓存
     * @param encounterId  就诊主键
     * @param serviceTable 服务表名
     * @param serviceId    服务主键
     * @return 模板 ChargeItem；不存在时 null（由领域层决定是否允许）
     */
    private ChargeItem findChargeTemplate(
        WriteContextBundle context,
        Long encounterId,
        String serviceTable,
        Long serviceId) {
        List<ChargeItem> charges = context.chargesByEncounterId.get(encounterId);
        if (charges == null) {
            ChargeItemQueryCommand cmd = new ChargeItemQueryCommand();
            cmd.setEncounterId(encounterId);
            cmd.setExcludeSupersededSettledLines(true);
            charges = chargeItemQueryService.listChargeItemsByEncounterId(cmd);
            context.chargesByEncounterId.put(encounterId, charges);
        }
        for (ChargeItem row : charges) {
            if (row == null) {
                continue;
            }
            if (!serviceTable.equals(row.getServiceTable())) {
                continue;
            }
            if (!serviceId.equals(row.getServiceId())) {
                continue;
            }
            // 子项账单禁止作模板，避免取消未回干净后再执行污染父账 product
            if (row.getParentId() != null) {
                continue;
            }
            // 长期新建费用时复制首条匹配父行的单价/科目（不限状态）
            return row;
        }
        return null;
    }

    /**
     * 药嘱勾选槽位扩行：中药按 prescription_no / lineRequestIds；西药按 group_id / lineRequestIds（同 planTime）。
     *
     * @param items 原始写槽位
     * @return 扩行后的槽位（按 orderType+orderId+planTime 去重）
     */
    private List<NurseStationOrderExecuteWriteSlotDto> expandExecuteWriteSlotsByTcmPrescription(
        List<NurseStationOrderExecuteWriteSlotDto> items) {
        List<NurseStationOrderExecuteWriteSlotDto> expanded = new ArrayList<>();
        if (items == null || items.isEmpty()) {
            return expanded;
        }
        boolean needMedByEncounter = false;
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            if (item == null) {
                continue;
            }
            if (!ReadModelOrderTypeConstants.MED_REQUEST.equals(item.getOrderType())) {
                continue;
            }
            if (item.getLineRequestIds() == null || item.getLineRequestIds().isEmpty()) {
                needMedByEncounter = true;
                break;
            }
        }
        Map<Long, List<MedicationRequestListQueryModel>> medByEncounter = new HashMap<>();
        if (needMedByEncounter) {
            Set<Long> encounterIds = new LinkedHashSet<>();
            for (NurseStationOrderExecuteWriteSlotDto item : items) {
                if (item == null) {
                    continue;
                }
                Long encounterId = inpatientOrderLookupLoader.resolveEncounterId(item.getOrderType(), item.getOrderId());
                if (encounterId != null) {
                    encounterIds.add(encounterId);
                }
            }
            medByEncounter = this.loadMedByEncounterForExecuteWrite(encounterIds);
        }
        Set<String> dedupe = new LinkedHashSet<>();
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            if (item == null) {
                continue;
            }
            if (!ReadModelOrderTypeConstants.MED_REQUEST.equals(item.getOrderType())) {
                // 诊疗槽位原样进入写路径
                expanded.add(item);
                continue;
            }
            List<Long> requestIds = this.resolveExecuteWriteMedRequestIds(item, medByEncounter);
            // 成组/整方扩行：主药各行各自发药/账单；自动带 bindItems 仅挂代表行一次（BR-IP-NUR-004-GRP-003）
            boolean bindItemsAttached = false;
            for (Long requestId : requestIds) {
                String dedupeKey = item.getOrderType() + ":" + requestId + ":" + item.getPlanTime();
                if (dedupe.contains(dedupeKey)) {
                    continue;
                }
                dedupe.add(dedupeKey);
                NurseStationOrderExecuteWriteSlotDto clone = new NurseStationOrderExecuteWriteSlotDto();
                clone.setOrderId(requestId);
                clone.setOrderType(item.getOrderType());
                clone.setPlanTime(item.getPlanTime());
                clone.setActualTime(item.getActualTime());
                clone.setAccountId(item.getAccountId());
                clone.setPrescriptionNo(item.getPrescriptionNo());
                // 仅首个扩出行携带 bindItems；其余清空，避免同组自动带耗材/诊疗重复落库
                if (!bindItemsAttached) {
                    clone.setBindItems(item.getBindItems());
                    bindItemsAttached = true;
                } else {
                    clone.setBindItems(null);
                }
                // lineRequestIds 不必再下传：已按成员拆成单行
                expanded.add(clone);
            }
        }
        return expanded;
    }

    /**
     * 解析写槽位对应药品 req id：优先列表回传 {@code lineRequestIds}，否则中药整方 / 西药成组扩行。
     *
     * @param item           写槽位
     * @param medByEncounter 就诊药品明细（仅回退扩行时需要）
     * @return 本槽位应对应的全部 req id
     */
    private List<Long> resolveExecuteWriteMedRequestIds(
        NurseStationOrderExecuteWriteSlotDto item,
        Map<Long, List<MedicationRequestListQueryModel>> medByEncounter) {
        List<Long> fromList = item.getLineRequestIds();
        if (fromList != null && !fromList.isEmpty()) {
            List<Long> result = new ArrayList<>();
            for (Long requestId : fromList) {
                if (requestId != null) {
                    result.add(requestId);
                }
            }
            if (!result.isEmpty()) {
                return result;
            }
        }
        Long encounterId = inpatientOrderLookupLoader.resolveEncounterId(item.getOrderType(), item.getOrderId());
        List<MedicationRequestListQueryModel> encounterMeds = null;
        if (encounterId != null && medByEncounter != null) {
            encounterMeds = medByEncounter.get(encounterId);
        }
        return inpatientNurseStationTcmOrchestrator.expandMedRequestIdsForNurseWrite(
            encounterId, item.getOrderId(), encounterMeds);
    }

    /**
     * 加载写路径涉及的就诊药品明细（中药整方 / 西药成组扩行用）。
     *
     * @param encounterIds 就诊主键集合
     * @return 就诊 → 药品明细
     */
    private Map<Long, List<MedicationRequestListQueryModel>> loadMedByEncounterForExecuteWrite(Set<Long> encounterIds) {
        Map<Long, List<MedicationRequestListQueryModel>> map = new HashMap<>();
        if (encounterIds == null) {
            return map;
        }
        String doctorSource = GenerateSource.DOCTOR_PRESCRIPTION.getCode();
        for (Long encounterId : encounterIds) {
            if (encounterId == null) {
                continue;
            }
            map.put(encounterId,
                medicationRequestQueryService.listMedicationRequestsByEncounterForDoctorStation(
                    encounterId, doctorSource));
        }
        return map;
    }

    /**
     * BR-IP-TCM-008：中药方执行成功后按付数挂代煎费（同方同 planTime 仅一次）。
     *
     * @param item           当前槽位
     * @param order          OrderInfo 骨架
     * @param orderCtx       药诊明细上下文
     * @param procedureId    本槽位 Procedure 主键
     * @param operatorId     操作人
     * @param orgId          机构主键
     * @param decoctionKeys  已处理代煎费去重键
     */
    private void maybeCreateTcmDecoctionChargeAfterExecute(
        NurseStationOrderExecuteWriteSlotDto item,
        InpatientOrderListSkeleton order,
        OrderExecutionContext orderCtx,
        Long procedureId,
        Long operatorId,
        Long orgId,
        Set<String> decoctionKeys) {
        MedicationRequestListQueryModel med = orderCtx.medDetail;
        if (med == null || !Boolean.TRUE.equals(med.getTcmFlag())) {
            // 非中药方不挂代煎费
            return;
        }
        if (!Boolean.TRUE.equals(med.getSufferingFlag())) {
            // 方头未代煎则跳过
            return;
        }
        Long encounterId = order.getEncounterId();
        LocalDateTime planTime = item.getPlanTime();
        String prescriptionNo = trimToNull(item.getPrescriptionNo());
        if (prescriptionNo == null) {
            prescriptionNo = trimToNull(med.getPrescriptionNo());
        }
        String dedupeKey = String.valueOf(encounterId) + ":" + prescriptionNo + ":" + planTime;
        if (!decoctionKeys.add(dedupeKey)) {
            // 整方多味药行共享同一 planTime，代煎费只挂一次
            return;
        }
        inpatientTcmDecoctionExecuteOrchestrator.replaceOrderExecuteDecoctionChargeIfNeeded(
            encounterId,
            order.getPatientId(),
            item.getAccountId(),
            orgId,
            operatorId,
            procedureId,
            planTime,
            prescriptionNo,
            med.getSufferingFlag(),
            med.getChineseHerbsDoseQuantity(),
            med);
    }

    /**
     * 写路径预加载上下文，避免 Gate/写循环内逐条查库。
     *
     * <p>装载：OrderInfo、护士可见就诊、药诊明细索引、Procedure 历史、
     * Charge/Dispense 懒加载缓存容器。</p>
     *
     * @param items 写槽位列表
     * @return 写上下文 bundle
     */
    private WriteContextBundle prepareWriteContext(
        List<NurseStationOrderExecuteWriteSlotDto> items,
        boolean surgeryWorkstation) {
        WriteContextBundle bundle = new WriteContextBundle();
        // Pre：登录工作科室写入本批全部 Procedure.org_id（与医技侧按 class/org 隔离）
        bundle.loginWorkOrgId = this.managedOrganizationIdsResolver.requireSessionOrganizationUnitId(
            InpatientNurseStationConstants.EX_IP_EXE_201,
            "未登录或科室上下文缺失，无法执行");
        Set<Long> encounterIds = new LinkedHashSet<>();
        Set<String> loadedOrderKeys = new LinkedHashSet<>();
        // 批量解析 OrderInfo 骨架：同一医嘱多计划点只查一次
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            String orderKey = this.buildOrderKey(item);
            if (loadedOrderKeys.contains(orderKey)) {
                continue;
            }
            loadedOrderKeys.add(orderKey);
            InpatientOrderListSkeleton order = inpatientOrderLookupLoader.mustGetByOrderTypeAndId(
                item.getOrderType(), item.getOrderId());
            bundle.orderByKey.put(orderKey, order);
            if (order.getEncounterId() != null) {
                encounterIds.add(order.getEncounterId());
            }
        }
        List<InpatientEncounterContextQueryModel> visible;
        // 巡回手术站：按手麻科室收窄；普通护士站：管理病区
        if (surgeryWorkstation) {
            Long practitionerId = this.currentPractitionerResolver.requirePractitionerId(
                InpatientSurgeryWorkstationConstants.EX_IP_SUR_WS_101,
                "未绑定医务人员，无法操作手术工作站");
            List<Long> orgIds = this.surgeryAnesthWorkstationOrgScopeSupport.requireSurgeryAnesthOrganizationIds(
                practitionerId, InpatientSurgeryWorkstationConstants.EX_IP_SUR_WS_102);
            InpatientEncounterPageQuery orgQuery = new InpatientEncounterPageQuery();
            orgQuery.setOrganizationIds(orgIds);
            orgQuery.setEncounterIdsIn(new ArrayList<>(encounterIds));
            visible = EncounterContextReader.listInpatientEncounterContexts(orgQuery);
        } else {
            List<Long> managedWardIds = managedWardLocationIdsResolver.listManagedWardLocationIdsOrEmpty();
            InpatientEncounterPageQuery query = nurseStationOrderExecuteMapper.toInpatientEncounterPageQuery(
                new ArrayList<>(encounterIds), managedWardIds);
            visible = EncounterContextReader.listInpatientEncounterContexts(query);
        }
        List<Long> requestedEncounterIds = new ArrayList<>(encounterIds);
        List<Long> visibleEncounterIds = this.retainRequestedVisibleEncounterIds(requestedEncounterIds, visible);
        bundle.visibleEncounterIds = new HashSet<>(visibleEncounterIds);
        Set<Long> visibleEncounterIdSet = new HashSet<>(visibleEncounterIds);
        List<InpatientEncounterContextQueryModel> matchedVisibleRows = new ArrayList<>();
        for (InpatientEncounterContextQueryModel row : visible) {
            if (row == null || row.getEncounterId() == null) {
                continue;
            }
            if (visibleEncounterIdSet.contains(row.getEncounterId())) {
                matchedVisibleRows.add(row);
            }
        }
        bundle.encounterOrgIds = this.indexEncounterOrgIds(matchedVisibleRows);
        // Pre：就诊患者姓名索引，供 BR-IP-EXE-034 软提示文案（避免写循环再查）
        bundle.encounterPatientNames = this.indexEncounterPatientNames(matchedVisibleRows);
        // Gate：待结算就诊禁止执行/不执行（EX-IP-EXE-307）
        inpatientPendingSettlementClinicalGate.assertEncountersAllowOrderClinicalMutation(
            matchedVisibleRows,
            InpatientNurseStationConstants.EX_IP_EXE_307,
            InpatientNurseStationConstants.MSG_ENCOUNTER_PENDING_SETTLEMENT_ORDER_FORBIDDEN);
        // 按就诊预热药/诊域明细，供长临判定与 Gate 数量解析
        String doctorSource = GenerateSource.DOCTOR_PRESCRIPTION.getCode();
        for (Long encounterId : encounterIds) {
            List<MedicationRequestListQueryModel> medRows =
                medicationRequestQueryService.listMedicationRequestsByEncounterForDoctorStation(encounterId, doctorSource);
            for (MedicationRequestListQueryModel row : medRows) {
                if (row.getId() != null) {
                    bundle.medDetailById.put(row.getId(), row);
                }
            }
            List<ServiceRequestListModel> svcRows =
                serviceRequestQueryService.listServiceRequestsByGenerateSource(encounterId, doctorSource);
            for (ServiceRequestListModel row : svcRows) {
                if (row.getId() != null) {
                    bundle.svcDetailById.put(row.getId(), row);
                }
            }
        }
        // 按就诊预热费用行，供执行写路径定价模板复用
        for (Long encounterId : encounterIds) {
            ChargeItemQueryCommand cmd = new ChargeItemQueryCommand();
            cmd.setEncounterId(encounterId);
            cmd.setExcludeSupersededSettledLines(true);
            List<ChargeItem> charges = chargeItemQueryService.listChargeItemsByEncounterId(cmd);
            bundle.chargesByEncounterId.put(encounterId, charges);
        }
        // 写 Gate 需比对「当前 pending 槽位」与 DB 中 Procedure 历史是否一致（按医嘱去重）
        Set<String> loadedProcedureKeys = new LinkedHashSet<>();
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            String orderKey = this.buildOrderKey(item);
            if (loadedProcedureKeys.contains(orderKey)) {
                continue;
            }
            loadedProcedureKeys.add(orderKey);
            String requestTable = this.resolveRequestTable(item.getOrderType());
            List<ProcedureRecordQueryModel> procedures =
                procedureQueryService.getProcedureRecords(item.getOrderId(), requestTable);
            // Pre：写 Gate 净态仅护士侧；医技 TECH COMPLETED 不挡护士计费执行、不串已执行
            bundle.proceduresByOrderKey.put(
                orderKey,
                medicalTechBilateralHomologySupport.filterNurseSideProcedureRecords(procedures));
        }
        // Pre：不可拆开关 + 口服用法术语，供一盒一点整包装写量
        bundle.standingOrderPackageBatchEnabled = !standingOrderSplittableSettingResolver.isSplittable();
        if (bundle.standingOrderPackageBatchEnabled) {
            bundle.methodLabelByCode = terminologyOptionLoader.buildLabelMap(
                TerminologyCodeSystemNameConstants.METHOD_CODE);
        }
        return bundle;
    }

    /**
     * 执行写路径批量预热：产品读模型与定价行（避免按槽位 N 次重复查库）。
     *
     * @param items   待执行槽位
     * @param context 预加载写上下文
     */
    private void warmWritePathCatalogCaches(
        List<NurseStationOrderExecuteWriteSlotDto> items,
        WriteContextBundle context) {
        List<ProductDefinitionBatchLookup> productLookups = new ArrayList<>();
        Set<String> productLookupKeys = new LinkedHashSet<>();
        Map<String, Set<Long>> instanceIdsByTable = new HashMap<>();
        Set<Long> preferredDefinitionIds = new LinkedHashSet<>();
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            String orderKey = this.buildOrderKey(item);
            InpatientOrderListSkeleton order = context.orderByKey.get(orderKey);
            if (order == null) {
                continue;
            }
            OrderExecutionContext orderCtx = context.resolveOrderContext(item);
            if (ReadModelOrderTypeConstants.MED_REQUEST.equals(item.getOrderType())) {
                MedicationRequestListQueryModel med = orderCtx.medDetail;
                if (med != null && med.getMedicationId() != null) {
                    this.collectProductLookup(
                        productLookups, productLookupKeys,
                        TableNameConstants.MED_MEDICATION_DEFINITION, med.getMedicationId());
                    this.collectInstanceIdForPriceWarmup(
                        instanceIdsByTable, TableNameConstants.MED_MEDICATION_DEFINITION, med.getMedicationId());
                    ChargeItem template = this.findChargeTemplate(
                        context, order.getEncounterId(), TableNameConstants.MED_MEDICATION_REQUEST, med.getId());
                    if (template != null && template.getDefinitionId() != null) {
                        preferredDefinitionIds.add(template.getDefinitionId());
                    }
                }
            } else if (ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(item.getOrderType())) {
                ServiceRequestListModel svc = orderCtx.svcDetail;
                Long activityId = order.getActivityId();
                if (svc != null && svc.getActivityId() != null) {
                    activityId = svc.getActivityId();
                }
                if (activityId != null) {
                    this.collectProductLookup(
                        productLookups, productLookupKeys,
                        TableNameConstants.WKF_ACTIVITY_DEFINITION, activityId);
                    this.collectInstanceIdForPriceWarmup(
                        instanceIdsByTable, TableNameConstants.WKF_ACTIVITY_DEFINITION, activityId);
                }
                ChargeItem template = this.findChargeTemplate(
                    context, order.getEncounterId(), TableNameConstants.WKF_SERVICE_REQUEST, item.getOrderId());
                if (template != null && template.getDefinitionId() != null) {
                    preferredDefinitionIds.add(template.getDefinitionId());
                }
            }
            if (item.getBindItems() == null) {
                continue;
            }
            for (NurseStationOrderExecuteBindItemDto bindItem : item.getBindItems()) {
                if (bindItem == null) {
                    continue;
                }
                if (bindItem.getChargeItemDefinitionId() != null) {
                    preferredDefinitionIds.add(bindItem.getChargeItemDefinitionId());
                }
                if (bindItem.getActivityId() != null) {
                    this.collectProductLookup(
                        productLookups, productLookupKeys,
                        TableNameConstants.WKF_ACTIVITY_DEFINITION, bindItem.getActivityId());
                    this.collectInstanceIdForPriceWarmup(
                        instanceIdsByTable, TableNameConstants.WKF_ACTIVITY_DEFINITION, bindItem.getActivityId());
                }
                if (bindItem.getDeviceId() != null) {
                    this.collectProductLookup(
                        productLookups, productLookupKeys,
                        TableNameConstants.ADM_DEVICE_DEFINITION, bindItem.getDeviceId());
                    this.collectInstanceIdForPriceWarmup(
                        instanceIdsByTable, TableNameConstants.ADM_DEVICE_DEFINITION, bindItem.getDeviceId());
                }
            }
        }
        if (!productLookups.isEmpty()) {
            Map<String, ProductDefinitionDisplayDto> loadedProducts =
                productDefinitionDisplayTerminologyAssembler.loadAsMap(productLookups);
            for (Map.Entry<String, ProductDefinitionDisplayDto> entry : loadedProducts.entrySet()) {
                if (entry.getValue() != null) {
                    context.putProductDefinition(entry.getKey(), entry.getValue());
                    if (entry.getValue().getChargeItemDefinitionId() != null) {
                        preferredDefinitionIds.add(entry.getValue().getChargeItemDefinitionId());
                    }
                }
            }
        }
        if (!preferredDefinitionIds.isEmpty()) {
            Map<Long, ChargeItemDefinition> definitions =
                chargeItemDefinitionQueryService.findAllDefinitionsByIdIn(preferredDefinitionIds);
            for (ChargeItemDefinition definition : definitions.values()) {
                if (definition != null) {
                    context.putChargeDefinition(definition);
                }
            }
        }
        for (Map.Entry<String, Set<Long>> entry : instanceIdsByTable.entrySet()) {
            String instanceTable = entry.getKey();
            List<Long> instanceIds = new ArrayList<>(entry.getValue());
            if (instanceIds.isEmpty()) {
                continue;
            }
            ChargeItemDefinitionQueryCommand priceQuery = new ChargeItemDefinitionQueryCommand();
            priceQuery.setInstanceTable(instanceTable);
            priceQuery.setInstanceIds(instanceIds);
            List<ChargeItemDefinition> priceLines = chargeItemDefinitionQueryService.findPriceLinesByProjects(priceQuery);
            context.indexPriceLinesByInstance(instanceTable, priceLines);
        }
    }

    /**
     * 收集产品定义批量查询项（去重）。
     */
    private void collectProductLookup(
        List<ProductDefinitionBatchLookup> productLookups,
        Set<String> productLookupKeys,
        String productTable,
        Long productDefinitionId) {
        if (productDefinitionId == null) {
            return;
        }
        String cacheKey = ProductDefinitionKeyUtil.buildCompositeKey(productTable, productDefinitionId);
        if (productLookupKeys.contains(cacheKey)) {
            return;
        }
        productLookupKeys.add(cacheKey);
        ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
        lookup.setProductTableName(productTable);
        lookup.setProductDefinitionId(productDefinitionId);
        productLookups.add(lookup);
    }

    /**
     * 收集定价实例主键（按实例表分组去重）。
     */
    private void collectInstanceIdForPriceWarmup(
        Map<String, Set<Long>> instanceIdsByTable,
        String instanceTable,
        Long instanceId) {
        if (instanceId == null) {
            return;
        }
        Set<Long> bucket = instanceIdsByTable.get(instanceTable);
        if (bucket == null) {
            bucket = new LinkedHashSet<>();
            instanceIdsByTable.put(instanceTable, bucket);
        }
        bucket.add(instanceId);
    }

    /**
     * 执行写路径单槽位 Gate（BR-IP-EXE-014/023/024）。
     *
     * @param item                写槽位
     * @param context             预加载上下文
     * @param performerId         当前医务人员
     * @throws BusinessException EX-IP-EXE-301 槽位已变更；EX-IP-EXE-303 可见性/状态/时间边界不满足
     */
    private void assertWriteSlotExecutable(
        NurseStationOrderExecuteWriteSlotDto item,
        WriteContextBundle context,
        Long performerId,
        boolean surgeryWorkstation) {
        InpatientOrderListSkeleton order = context.orderByKey.get(this.buildOrderKey(item));
        if (order == null) {
            // 预加载阶段应已写入 orderByKey，缺失说明数据异常
            throw new BusinessException(InpatientNurseStationConstants.EX_IP_EXE_303, "医嘱不存在");
        }
        if (!context.visibleEncounterIds.contains(order.getEncounterId())) {
            // 越权防护：患者已转科/不在管理病区时不允许执行
            throw new BusinessException(InpatientNurseStationConstants.EX_IP_EXE_303, "就诊不在护士站可见范围");
        }
        OrderExecutionContext orderCtx = context.resolveOrderContext(item);
        // Gate：手术本体仅巡回手术站可执；普通护士站只读
        if (!surgeryWorkstation
            && orderCtx.svcDetail != null
            && surgeryApplyScopeSupport.matchesSurgeryApply(orderCtx.svcDetail)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_303,
                "手术医嘱须由巡回护士在手术工作站执行，普通护士站仅可只读查看");
        }
        if (item.getActualTime() == null) {
            // IF-IP-EXE-02 必填：护士录入的实际执行时刻
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "实际执行时刻不能为空");
        }
        if (!nurseStationOrderExecuteListAssembler.isRequestStatusExecutableForWrite(
            order, orderCtx.medDetail, orderCtx.svcDetail)) {
            // 与列表 Q-IP-EXE-001 对齐：已停嘱医嘱仍可在停嘱时刻前的 planTime 执行
            throw new BusinessException(InpatientNurseStationConstants.EX_IP_EXE_303, "仅已校对或已停嘱医嘱允许执行");
        }
        if (nurseStationOrderExecuteListAssembler.isPlanTimeAfterStopTime(
            order, orderCtx.medDetail, orderCtx.svcDetail, item.getPlanTime())) {
            throw new BusinessException(InpatientNurseStationConstants.EX_IP_EXE_303, "计划点晚于停嘱时间，不可执行");
        }
        // Gate：actualTime 不得早于开立（BR-IP-EXE-024；秒级；缺开立字段则跳过）
        this.assertActualTimeNotBeforeOpened(item, orderCtx);
        // occurrence 净态 Gate：仅 pending / cancelled 可正向执行；已执行/不执行拒绝（EX-IP-EXE-301）
        List<ProcedureRecordQueryModel> procedures = context.proceduresByOrderKey.get(this.buildOrderKey(item));
        boolean executable = nurseStationOrderExecuteListAssembler.isPlanTimeExecutable(
            order,
            orderCtx.medDetail,
            orderCtx.svcDetail,
            item.getPlanTime(),
            procedures);
        if (!executable) {
            throw new BusinessException(InpatientNurseStationConstants.EX_IP_EXE_301, "该计划点已执行或已登记不执行，请刷新后重试");
        }
    }

    /**
     * 执行写路径：拒绝 {@code actualTime} 早于医嘱开立时刻（BR-IP-EXE-024）。
     *
     * <p>开立优先 {@code reqOpenedTime}，空回落 {@code reqAuthoredTime}；缺开立字段不拦主路径。
     * 与前端 {@code validateNurseExecuteActualTimeBounds} 秒级口径一致（相等允许）。</p>
     *
     * @param item     已补齐默认 actualTime 的写槽位
     * @param orderCtx 药/诊明细上下文
     */
    private void assertActualTimeNotBeforeOpened(
        NurseStationOrderExecuteWriteSlotDto item,
        OrderExecutionContext orderCtx) {
        LocalDateTime actualTime = item.getActualTime();
        if (actualTime == null) {
            // 上游 assertWriteSlotExecutable 已要求非空；此处防御
            return;
        }
        LocalDateTime openedTime = null;
        if (ReadModelOrderTypeConstants.MED_REQUEST.equals(item.getOrderType())) {
            openedTime = this.resolveMedicationOpenedTime(orderCtx.medDetail);
        } else if (ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(item.getOrderType())) {
            openedTime = this.resolveServiceOpenedTime(orderCtx.svcDetail);
        }
        // 缺开立字段：无法判定，不阻断正常执行
        if (openedTime == null) {
            return;
        }
        // 秒级比较：去掉纳秒，避免同秒落库精度误伤
        if (actualTime.withNano(0).isBefore(openedTime.withNano(0))) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_EXE_303,
                InpatientNurseStationConstants.MSG_ACTUAL_TIME_BEFORE_OPENED);
        }
    }

    /**
     * 不执行写路径单槽位 Gate（BR-IP-EXE-021 前置）。
     *
     * @param item    写槽位
     * @param context 预加载上下文
     * @throws BusinessException EX-IP-EXE-401 非 pending 槽位
     */
    private void assertWriteSlotSkippable(NurseStationOrderExecuteWriteSlotDto item, WriteContextBundle context) {
        InpatientOrderListSkeleton order = context.orderByKey.get(this.buildOrderKey(item));
        if (order == null) {
            throw new BusinessException(InpatientNurseStationConstants.EX_IP_EXE_403, "医嘱不存在");
        }
        if (!context.visibleEncounterIds.contains(order.getEncounterId())) {
            throw new BusinessException(InpatientNurseStationConstants.EX_IP_EXE_403, "就诊不在护士站可见范围");
        }
        OrderExecutionContext orderCtx = context.resolveOrderContext(item);
        if (nurseStationOrderExecuteListAssembler.isPlanTimeAfterStopTime(
            order, orderCtx.medDetail, orderCtx.svcDetail, item.getPlanTime())) {
            throw new BusinessException(InpatientNurseStationConstants.EX_IP_EXE_403, "计划点晚于停嘱时间，不可登记不执行");
        }
        List<ProcedureRecordQueryModel> procedures = context.proceduresByOrderKey.get(this.buildOrderKey(item));
        boolean pending = nurseStationOrderExecuteListAssembler.isPlanTimePending(
            order,
            orderCtx.medDetail,
            orderCtx.svcDetail,
            item.getPlanTime(),
            procedures);
        if (!pending) {
            throw new BusinessException(InpatientNurseStationConstants.EX_IP_EXE_401, "该计划点已执行或已登记不执行");
        }
    }

    /**
     * 列表查询入参 Gate（IF-IP-EXE-01 前置）。
     *
     * @param request 列表请求
     * @throws BusinessException 参数不合法
     */
    private void assertListExecuteRequestValid(ListNurseStationOrderExecuteRequest request) {
        if (request == null || request.getEncounterIds() == null || request.getEncounterIds().isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "请选择至少一名患者");
        }
        if (request.getExecutionDeadline() == null) {
            // 截止时间驱动频次展开窗口上界
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "截止时间不能为空");
        }
        String tab = trimToEmpty(request.getExecuteTab());
        if (StringUtils.isEmpty(tab) || !this.isAllowedExecuteTab(tab)) {
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "执行 Tab 不合法");
        }
        inpatientNurseStationTcmOrchestrator.resolveMedicineCategoryTabOrDefault(request.getMedicineCategoryTab());
        String therapy = request.getTherapyType();
        if (StringUtils.isEmpty(therapy)) {
            // 未传长临筛选视为 all，不做额外校验
            return;
        }
        if (!this.isAllowedTherapyFilter(trimToEmpty(therapy))) {
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "长临筛选不合法");
        }
    }

    /**
     * 写路径批量入参 Gate：条数上限、锚点完整性、执行/不执行路径差异校验。
     *
     * @param items        写槽位列表
     * @param executePath  true=执行（要求 actualTime）；false=不执行
     */
    private void assertWriteSlotsGate(List<NurseStationOrderExecuteWriteSlotDto> items, boolean executePath) {
        if (items == null || items.isEmpty()) {
            throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "请勾选至少一条待执行槽位");
        }
        // 暂不卡 EXECUTE_WRITE_BATCH_MAX（现场大批量执行）；仍整批同事务回滚（BR-IP-EXE-022）
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            if (item == null || item.getOrderId() == null || StringUtils.isEmpty(item.getOrderType())) {
                throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "医嘱锚点不完整");
            }
            if (!ReadModelOrderTypeConstants.MED_REQUEST.equals(item.getOrderType())
                && !ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(item.getOrderType())) {
                // 本期仅支持药/诊两类医嘱执行
                throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "医嘱类型须为 MED_REQUEST 或 SERVICE_REQUEST");
            }
            if (item.getPlanTime() == null) {
                // planTime = Procedure occurrence_time，标识「哪一次计划」（如 22 日 8:00）；发药/账单/防重逻辑锚点
                throw new BusinessException(ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT, "计划执行时刻不能为空");
            }
            if (executePath) {
                LocalDateTime actualTime = item.getActualTime();
                if (actualTime == null) {
                    // 暂留空：预加载明细后由 applyExecutionActualTimeDefaults 填开立延后或 planTime
                    continue;
                }
                // Gate：仅允许同自然日调整时分，禁止改日期（展示用 recorded，逻辑仍用 planTime）
                if (!actualTime.toLocalDate().equals(item.getPlanTime().toLocalDate())) {
                    throw new BusinessException(
                        ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT,
                        InpatientNurseStationConstants.MSG_ACTUAL_TIME_DATE_MUST_MATCH_PLAN);
                }
            }
            if (executePath && item.getAccountId() == null) {
                // 执行新建费用须锚定就诊挂账账户；服务端会按医保优先覆盖，此处仅防空
                throw new BusinessException(
                    ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT,
                    DoctorStationAdviceConstants.MSG_SELF_PAY_ACCOUNT_REQUIRED_FOR_DRAFT_CHARGE);
            }
        }
    }

    /**
     * 写路径覆盖挂账账户：以医生开立医嘱所选费用性质合同为准，医生开什么户就挂什么户。
     *
     * <p>医嘱带合同（药/诊 {@code contract_id}、材 {@code contract_code}）时按合同匹配就诊账户 {@code contract_no}；
     * 医嘱未带合同（历史数据）才回落就诊默认挂账户（医保入院取医保户，纯自费取个人现金户）。
     * 护士执行不得改变医生所开账户；前端回传的 accountId 一律以服务端解析结果为准。</p>
     *
     * <p>预交金余额仍读个人现金户；本方法只改 ChargeItem {@code account_id} 真源。</p>
     *
     * @param items   写槽位（就地改 accountId）
     * @param context 已加载 OrderInfo 的写上下文
     */
    private void applyAuthoritativeChargeAccounts(
        List<NurseStationOrderExecuteWriteSlotDto> items,
        WriteContextBundle context) {
        // Gate：无槽位或上下文未就绪则跳过（不执行不计费）
        if (items == null || items.isEmpty() || context == null) {
            return;
        }
        // Pre：从已加载 OrderInfo 收集本批就诊与医嘱合同，批量解析（避免 N+1）
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        LinkedHashSet<String> deviceContractBusNos = new LinkedHashSet<>();
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            // 空槽位无需解析账户
            if (item == null) {
                continue;
            }
            InpatientOrderListSkeleton order = context.orderByKey.get(this.buildOrderKey(item));
            // 扩行/骨架缺失时跳过，后续 Gate 会拦空账户
            if (order == null) {
                continue;
            }
            // 收集就诊，供无合同医嘱回落默认挂账户
            if (order.getEncounterId() != null) {
                encounterIds.add(order.getEncounterId());
            }
            // 材嘱仅有合同业务号，需反查合同主键
            if (order.getContractId() == null && trimToNull(order.getContractBusNo()) != null) {
                deviceContractBusNos.add(trimToNull(order.getContractBusNo()));
            }
        }
        Map<Long, Account> chargeAccountByEncounterId =
            accountQueryService.mapDefaultChargeAccountsByEncounterIds(encounterIds);
        Map<String, Long> contractIdByBusNo = Map.of();
        // 有材嘱合同业务号才批量反查
        if (!deviceContractBusNos.isEmpty()) {
            contractIdByBusNo = contractQueryService.mapContractIdByBusNoIn(deviceContractBusNos);
        }
        // Pre：批量读本批医嘱目录医保等级，目录自费的医嘱无论开立时选了什么合同，一律按自费合同挂账
        List<ProductDefinitionBatchLookup> catalogLookups = new ArrayList<>();
        // 遍历本批槽位，收集各医嘱的目录定位键
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            // 空槽位无目录可查
            if (item == null) {
                continue;
            }
            ProductDefinitionBatchLookup lookup =
                this.resolveOrderCatalogLookup(context.orderByKey.get(this.buildOrderKey(item)));
            // 骨架缺目录锚点则不判定等级
            if (lookup != null) {
                catalogLookups.add(lookup);
            }
        }
        Map<String, Integer> chrgitmLvByProductKey =
            selfPayCatalogChargePolicy.loadChrgitmLvByProductKey(catalogLookups);
        Long selfPayContractId = null;
        // 本批存在自费等级目录才解析一次自费合同，避免逐行查库
        for (Integer chrgitmLv : chrgitmLvByProductKey.values()) {
            // 命中第一个自费等级即可确定自费合同，其余无需再查
            if (selfPayCatalogChargePolicy.isSelfPayLevel(chrgitmLv)) {
                selfPayContractId = selfPayCatalogChargePolicy.enforceContractId(chrgitmLv, null);
                break;
            }
        }
        Set<Long> orderContractIds = new LinkedHashSet<>();
        // 汇总本批全部医嘱合同主键，供一次性读取合同属性
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            // 空槽位不贡献合同
            if (item == null) {
                continue;
            }
            InpatientOrderListSkeleton order = context.orderByKey.get(this.buildOrderKey(item));
            Long contractId = this.resolveOrderContractId(
                order, contractIdByBusNo, chrgitmLvByProductKey, selfPayContractId);
            // 医嘱带合同才需要读合同属性
            if (contractId != null) {
                orderContractIds.add(contractId);
            }
        }
        Map<Long, ContractListItemQueryModel> contractById = new HashMap<>();
        // 有合同才读合同属性（busNo/医保标志）
        if (!orderContractIds.isEmpty()) {
            // 按合同主键建索引，供后续按医嘱合同匹配账户
            for (ContractListItemQueryModel contract : contractQueryService.listContractsByIds(orderContractIds)) {
                // 合同行缺主键无法索引，跳过
                if (contract != null && contract.getId() != null) {
                    contractById.put(contract.getId(), contract);
                }
            }
        }
        Map<String, Long> accountIdByEncounterAndContract = new HashMap<>();
        // Cmd：覆盖前端回传的 accountId——按医生所开合同挂账，无合同才回落默认户
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            // 空槽位无需覆盖
            if (item == null) {
                continue;
            }
            InpatientOrderListSkeleton order = context.orderByKey.get(this.buildOrderKey(item));
            // 扩行/骨架缺失时跳过，后续 Gate 会拦空账户
            if (order == null || order.getEncounterId() == null) {
                continue;
            }
            Long contractId = this.resolveOrderContractId(
                order, contractIdByBusNo, chrgitmLvByProductKey, selfPayContractId);
            ContractListItemQueryModel contract = null;
            // 医嘱带合同才可能命中合同属性
            if (contractId != null) {
                contract = contractById.get(contractId);
            }
            // 医嘱带合同且合同可读：按合同匹配账户，同就诊同合同只解析一次
            if (contract != null) {
                String cacheKey = order.getEncounterId() + "|" + contractId;
                Long contractAccountId = accountIdByEncounterAndContract.get(cacheKey);
                // 同就诊同合同首次出现才查账户，后续槽位复用缓存
                if (contractAccountId == null) {
                    contractAccountId = this.resolveAccountIdByOrderContract(order.getEncounterId(), contract);
                    accountIdByEncounterAndContract.put(cacheKey, contractAccountId);
                }
                item.setAccountId(contractAccountId);
                continue;
            }
            // 历史医嘱无合同：回落就诊默认挂账户
            Account chargeAccount = chargeAccountByEncounterId.get(order.getEncounterId());
            if (chargeAccount == null || chargeAccount.getId() == null) {
                throw new BusinessException(
                    ErrorCodeConstants.ENCOUNTER_INVALID_ARGUMENT,
                    DoctorStationAdviceConstants.MSG_SELF_PAY_ACCOUNT_REQUIRED_FOR_DRAFT_CHARGE);
            }
            item.setAccountId(chargeAccount.getId());
        }
    }

    /**
     * 由医嘱骨架解析三大目录定位键（药/诊/材），供批量读医保等级。
     *
     * @param order 医嘱骨架；可空
     * @return 目录定位键；骨架缺失、类型未知或缺目录主键时 null
     */
    private ProductDefinitionBatchLookup resolveOrderCatalogLookup(InpatientOrderListSkeleton order) {
        // 骨架缺失无目录可查
        if (order == null) {
            return null;
        }
        String tableName = null;
        Long definitionId = null;
        // 药嘱：锚定药品定义
        if (ReadModelOrderTypeConstants.MED_REQUEST.equals(order.getOrderType())) {
            tableName = TableNameConstants.MED_MEDICATION_DEFINITION;
            definitionId = order.getMedicationId();
        }
        // 诊嘱：锚定诊疗活动定义（与药嘱类型互斥）
        if (ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(order.getOrderType())) {
            tableName = TableNameConstants.WKF_ACTIVITY_DEFINITION;
            definitionId = order.getActivityId();
        }
        // 材嘱：锚定器材定义（与药嘱、诊嘱类型互斥）
        if (ReadModelOrderTypeConstants.DEVICE_REQUEST.equals(order.getOrderType())) {
            tableName = TableNameConstants.ADM_DEVICE_DEFINITION;
            definitionId = order.getDeviceDefId();
        }
        // 类型未知或缺定义主键无法定位目录
        if (tableName == null || definitionId == null) {
            return null;
        }
        ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
        lookup.setProductTableName(tableName);
        lookup.setProductDefinitionId(definitionId);
        return lookup;
    }

    /**
     * 解析医嘱的费用性质合同主键：目录自费等级优先强制自费合同；否则药/诊取 contract_id，材嘱按 contract_code 反查。
     *
     * @param order               医嘱骨架；可空
     * @param contractIdByBusNo   合同业务号 → 合同主键（材嘱反查用）
     * @param chrgitmLvByProductKey 目录复合键 → 医保等级码
     * @param selfPayContractId   自费合同主键；本批无自费等级目录时 null
     * @return 合同主键；医嘱未带合同且目录非自费时 null
     */
    private Long resolveOrderContractId(
        InpatientOrderListSkeleton order,
        Map<String, Long> contractIdByBusNo,
        Map<String, Integer> chrgitmLvByProductKey,
        Long selfPayContractId) {
        // 骨架缺失无合同可言
        if (order == null) {
            return null;
        }
        ProductDefinitionBatchLookup catalogLookup = this.resolveOrderCatalogLookup(order);
        // 目录医保等级=自费：全程自费，不看医生所选合同（不得挂医保户）
        if (catalogLookup != null && selfPayContractId != null) {
            Integer chrgitmLv = chrgitmLvByProductKey.get(ProductDefinitionKeyUtil.buildCompositeKey(
                catalogLookup.getProductTableName(), catalogLookup.getProductDefinitionId()));
            // 命中自费等级：直接返回自费合同，医生所选合同被忽略
            if (selfPayCatalogChargePolicy.isSelfPayLevel(chrgitmLv)) {
                return selfPayContractId;
            }
        }
        // 药嘱/诊嘱已带合同主键，直接使用
        if (order.getContractId() != null) {
            return order.getContractId();
        }
        String busNo = trimToNull(order.getContractBusNo());
        // 材嘱无合同业务号则视为未带合同
        if (busNo == null) {
            return null;
        }
        return contractIdByBusNo.get(busNo);
    }

    /**
     * 按医生所开合同解析就诊挂账账户（同门诊医嘱口径）。
     *
     * <p>先按账户 {@code contract_no} 精确命中；合同为医保/工伤等并行性质时未命中回落医保户，
     * 自费合同未命中回落个人现金户，避免自费医嘱被误挂医保户。</p>
     *
     * @param encounterId 就诊主键
     * @param contract    医嘱所选合同
     * @return 挂账账户主键
     */
    private Long resolveAccountIdByOrderContract(Long encounterId, ContractListItemQueryModel contract) {
        boolean preferInsurance = encounterChargeAccountOpener.needsParallelMedicalInsuranceAccount(
            contract.getYbFlag(), contract.getCategoryEnum());
        return encounterChargeAccountOpener.resolveChargeAccountId(encounterId, contract.getBusNo(), preferInsurance);
    }

    /**
     * 护理级别诊疗医嘱禁止护士站执行/不执行写路径（BR-IP-EXE-027）。
     *
     * @param orderCtx 预加载医嘱上下文
     */
    private void assertServiceOrderNotNursingLevel(OrderExecutionContext orderCtx) {
        if (orderCtx == null || orderCtx.svcDetail == null) {
            return;
        }
        inpatientNursingOrderGate.assertNotExecutableAtNurseStation(
            orderCtx.svcDetail.getCategoryEnum(),
            InpatientNurseStationConstants.EX_IP_EXE_306,
            InpatientNurseStationConstants.MSG_NURSING_LEVEL_NOT_EXECUTABLE);
    }

    /**
     * 手术/麻醉执行弹窗：在 complete 前自 SR 横表拷贝医师角色 + 弹窗配合护士写入 performer（BR-IP-SAE-004/005）。
     *
     * <p>须在 {@code IN_PROGRESS} 态调用（create→start 之后、complete 之前）。</p>
     *
     * @param item          写槽位（含弹窗 nurseId）
     * @param orderCtx      预加载诊嘱明细
     * @param procedureId   执行记录主键
     * @param operatorId    操作人
     * @param executionTime 执行时刻（performer startTime）
     */
    private void registerSurgeryAnesthPerformers(
        NurseStationOrderExecuteWriteSlotDto item,
        OrderExecutionContext orderCtx,
        Long procedureId,
        Long operatorId,
        LocalDateTime executionTime) {
        ServiceRequestListModel svc = null;
        // 预加载上下文可空：无 svc 时仅挂弹窗 nurseId
        if (orderCtx != null) {
            svc = orderCtx.svcDetail;
        }
        Long surgeonId = null;
        Long firstAssistantId = null;
        Long secondAssistantId = null;
        Long anesthetistId = null;
        Long nurseId = null;
        // 自申请横表带出拟手术/麻醉人员（空 id 后续跳过）
        if (svc != null) {
            surgeonId = svc.getSurgeonId();
            firstAssistantId = svc.getFirstAssistantId();
            secondAssistantId = svc.getSecondAssistantId();
            anesthetistId = svc.getAnesthetistId();
            nurseId = svc.getNurseId();
        }
        // 弹窗配合护士可覆盖申请 nurse_id（BR-IP-SAE-005）
        if (item != null && item.getNurseId() != null) {
            nurseId = item.getNurseId();
        }
        procedureExecutionPerformerOrchestrator.registerSurgeryAnesthPerformers(
            procedureId,
            operatorId,
            executionTime,
            surgeonId,
            firstAssistantId,
            secondAssistantId,
            anesthetistId,
            nurseId);
    }

    /**
     * 临嘱或嘱托写路径是否整单单槽（须 {@code planTime=actualTime}；BR-IP-EXE-006 / BR-IP-EXE-042）。
     *
     * @param orderCtx 写上下文（长临 + 诊嘱明细）
     * @return true 表示临嘱或嘱托，双轨收敛同值
     */
    private boolean isTemporaryOrEntrustSingleSlotExecute(OrderExecutionContext orderCtx) {
        if (orderCtx == null) {
            return false;
        }
        String therapy = trimToEmpty(orderCtx.therapyEnum);
        // 临时医嘱：无频次多槽身份，预计与执行同值
        if (TherapyType.TEMPORARY.getCode().equals(therapy)) {
            return true;
        }
        ServiceRequestListModel svc = orderCtx.svcDetail;
        if (svc == null) {
            return false;
        }
        // 嘱托（含长期 therapy）：执行侧无视频次，与临嘱同构仅一次
        return inpatientEntrustOrderGateSupport.isEntrustActivity(svc.getCategoryEnum(), null);
    }

    /**
     * 解析 Procedure 执行类目（长临 code），供 create/skip 命令 categoryEnum 字段。
     *
     * @param order    医嘱读模型
     * @param orderCtx 药/诊明细上下文
     * @return TherapyType code；缺省 TEMPORARY
     */
    private String resolveProcedureCategory(InpatientOrderListSkeleton order, OrderExecutionContext orderCtx) {
        if (ReadModelOrderTypeConstants.MED_REQUEST.equals(order.getOrderType())) {
            if (orderCtx.medDetail != null && StringUtils.isNotEmpty(orderCtx.medDetail.getTherapyEnum())) {
                // 药嘱长临以域明细为准（与发药/计费分轨一致）
                return orderCtx.medDetail.getTherapyEnum();
            }
            if (StringUtils.isNotEmpty(order.getTherapyEnum())) {
                return order.getTherapyEnum();
            }
            // 缺省临时，避免 category 空导致 Procedure 校验失败
            return TherapyType.TEMPORARY.getCode();
        }
        // 诊嘱：优先 ServiceRequest 明细的长临
        if (orderCtx.svcDetail != null && StringUtils.isNotEmpty(orderCtx.svcDetail.getTherapyEnum())) {
            return orderCtx.svcDetail.getTherapyEnum();
        }
        if (StringUtils.isNotEmpty(order.getCategoryEnum())) {
            // OrderInfo.categoryEnum 在诊嘱场景通常承载长临
            return order.getCategoryEnum();
        }
        return TherapyType.TEMPORARY.getCode();
    }

    /**
     * orderType → 领域 Request 表名。
     *
     * @param orderType MED_REQUEST / SERVICE_REQUEST
     * @return 表名字面量
     */
    private String resolveRequestTable(String orderType) {
        if (ReadModelOrderTypeConstants.MED_REQUEST.equals(orderType)) {
            return TableNameConstants.MED_MEDICATION_REQUEST;
        }
        return TableNameConstants.WKF_SERVICE_REQUEST;
    }

    /**
     * 写路径医嘱复合键：orderId + ":" + orderType。
     *
     * @param item 写槽位
     * @return 复合键字符串
     */
    private String buildOrderKey(NurseStationOrderExecuteWriteSlotDto item) {
        return item.getOrderId() + ":" + item.getOrderType();
    }

    /**
     * 就诊主键去重并保持前端勾选顺序。
     *
     * @param encounterIds 原始列表；可 null
     * @return 去重后的就诊主键列表
     */
    private List<Long> distinctEncounterIds(List<Long> encounterIds) {
        LinkedHashSet<Long> set = new LinkedHashSet<>();
        if (encounterIds != null) {
            for (Long id : encounterIds) {
                if (id != null) {
                    set.add(id);
                }
            }
        }
        return new ArrayList<>(set);
    }

    /**
     * 前端勾选就诊与护士可见范围求交，保持请求顺序（BR-IP-EXE-001）。
     *
     * @param requestedEncounterIds 请求就诊主键
     * @param visibleRows           可见性查询结果
     * @return 求交后的 encounterId 列表
     */
    private List<Long> retainRequestedVisibleEncounterIds(
        List<Long> requestedEncounterIds,
        List<InpatientEncounterContextQueryModel> visibleRows) {
        if (requestedEncounterIds == null || requestedEncounterIds.isEmpty()) {
            return new ArrayList<>();
        }
        Set<Long> visibleIdSet = new HashSet<>();
        if (visibleRows != null) {
            for (InpatientEncounterContextQueryModel row : visibleRows) {
                if (row != null && row.getEncounterId() != null) {
                    visibleIdSet.add(row.getEncounterId());
                }
            }
        }
        List<Long> result = new ArrayList<>();
        for (Long encounterId : requestedEncounterIds) {
            if (encounterId != null && visibleIdSet.contains(encounterId)) {
                result.add(encounterId);
            }
        }
        return result;
    }

    /**
     * 从住院信息读模型行提取 encounterId 列表。
     *
     * @param rows 住院信息行；可 null
     * @return encounterId 列表
     */
    private List<Long> extractEncounterIds(List<InpatientEncounterContextQueryModel> rows) {
        List<Long> ids = new ArrayList<>();
        if (rows == null) {
            return ids;
        }
        for (InpatientEncounterContextQueryModel row : rows) {
            if (row != null && row.getEncounterId() != null) {
                ids.add(row.getEncounterId());
            }
        }
        return ids;
    }

    /**
     * 构建 encounterId → organizationId 索引，供 Charge 新建与 bindItems 模板查询。
     *
     * @param rows 住院信息行；可 null
     * @return 就诊到机构的映射
     */
    private Map<Long, Long> indexEncounterOrgIds(List<InpatientEncounterContextQueryModel> rows) {
        Map<Long, Long> map = new HashMap<>();
        if (rows == null) {
            return map;
        }
        for (InpatientEncounterContextQueryModel row : rows) {
            if (row != null && row.getEncounterId() != null) {
                map.put(row.getEncounterId(), row.getOrganizationId());
            }
        }
        return map;
    }

    /**
     * 构建 encounterId → 患者姓名索引，供执行软提示文案（BR-IP-EXE-034）。
     *
     * @param rows 住院信息行；可 null
     * @return 就诊到患者姓名的映射
     */
    private Map<Long, String> indexEncounterPatientNames(List<InpatientEncounterContextQueryModel> rows) {
        Map<Long, String> map = new HashMap<>();
        if (rows == null) {
            return map;
        }
        for (InpatientEncounterContextQueryModel row : rows) {
            if (row == null || row.getEncounterId() == null) {
                continue;
            }
            map.put(row.getEncounterId(), StringUtils.nullToEmpty(row.getPatientName()));
        }
        return map;
    }

    /**
     * BR-IP-EXE-034：长嘱皮试药跨批软提示。
     *
     * <p>仅针对 {@code therapy=LONG_TERM} 且 {@code skinTestFlag=true} 的药嘱槽位；
     * 比较本次 FIFO 段批号与该药<strong>上次皮试登记批号</strong>（companion 皮试检查 SR → AllergyIntolerance
     * 最新 {@code recordedDate} 的 {@code lotNumber}）。无既往皮试批号视为首次使用，不提示；
     * 临嘱跳过。本方法只组装文案，永不抛业务异常。</p>
     *
     * @param items                   本批已成功执行的写槽位
     * @param context                 写上下文（患者姓名、药明细、产品缓存）
     * @param fifoSegmentsBySlotKey   槽位 → FIFO 分段（含批号）
     * @return 软提示文案列表；无跨批时为空列表
     */
    private List<String> collectLongTermSkinTestCrossLotWarnings(
        List<NurseStationOrderExecuteWriteSlotDto> items,
        WriteContextBundle context,
        Map<String, List<NurseStationExecutionInventoryAssembler.MedicationFifoSegment>> fifoSegmentsBySlotKey) {
        List<String> warnings = new ArrayList<>();
        if (items == null || items.isEmpty() || context == null) {
            return warnings;
        }
        // Pre：收集本批长嘱皮试药 requestId（去重），供批量加载 companion SR / Allergy
        LinkedHashSet<Long> longTermSkinTestMedReqIds = new LinkedHashSet<>();
        LinkedHashSet<Long> encounterIds = new LinkedHashSet<>();
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            if (item == null || !ReadModelOrderTypeConstants.MED_REQUEST.equals(item.getOrderType())) {
                continue;
            }
            OrderExecutionContext orderCtx = context.resolveOrderContext(item);
            MedicationRequestListQueryModel med = orderCtx.medDetail;
            // 临嘱或不皮试：跳过（BR-IP-EXE-034 仅长嘱皮试药）
            if (med == null || !Boolean.TRUE.equals(med.getSkinTestFlag())) {
                continue;
            }
            if (!TherapyType.LONG_TERM.getCode().equals(orderCtx.therapyEnum)) {
                continue;
            }
            if (med.getId() != null) {
                longTermSkinTestMedReqIds.add(med.getId());
            }
            InpatientOrderListSkeleton order = context.orderByKey.get(this.buildOrderKey(item));
            if (order != null && order.getEncounterId() != null) {
                encounterIds.add(order.getEncounterId());
            }
        }
        // 本批无长嘱皮试药：无软提示
        if (longTermSkinTestMedReqIds.isEmpty()) {
            return warnings;
        }
        // Pre：批量加载上次皮试批号（medReqId → lotNumber）；失败则整批不加提示（软路径）
        Map<Long, String> lastSkinTestLotByMedReqId =
            this.loadLastSkinTestLotByMedicationRequestId(longTermSkinTestMedReqIds, encounterIds);
        // 同药多槽位只提示一次
        Set<Long> warnedMedReqIds = new HashSet<>();
        for (NurseStationOrderExecuteWriteSlotDto item : items) {
            if (item == null || !ReadModelOrderTypeConstants.MED_REQUEST.equals(item.getOrderType())) {
                continue;
            }
            OrderExecutionContext orderCtx = context.resolveOrderContext(item);
            MedicationRequestListQueryModel med = orderCtx.medDetail;
            if (med == null || med.getId() == null) {
                continue;
            }
            if (!Boolean.TRUE.equals(med.getSkinTestFlag())) {
                continue;
            }
            if (!TherapyType.LONG_TERM.getCode().equals(orderCtx.therapyEnum)) {
                continue;
            }
            if (warnedMedReqIds.contains(med.getId())) {
                continue;
            }
            String lastSkinTestLot = lastSkinTestLotByMedReqId.get(med.getId());
            // 无既往皮试批号：首次使用，不提示
            if (StringUtils.isEmpty(lastSkinTestLot)) {
                continue;
            }
            List<NurseStationExecutionInventoryAssembler.MedicationFifoSegment> fifoSegments =
                fifoSegmentsBySlotKey.get(this.buildMedicationGateSlotKey(item));
            // 本次 FIFO 任一段批号非空且与上次皮试批号不等 → 跨批软提示
            if (!this.hasFifoLotDifferentFrom(fifoSegments, lastSkinTestLot)) {
                continue;
            }
            InpatientOrderListSkeleton order = context.orderByKey.get(this.buildOrderKey(item));
            String patientName = "";
            if (order != null && order.getEncounterId() != null
                && context.encounterPatientNames != null) {
                patientName = StringUtils.nullToEmpty(context.encounterPatientNames.get(order.getEncounterId()));
            }
            String medicationName = this.resolveMedicationDisplayName(context, med.getMedicationId());
            String message = InpatientNurseStationConstants.MSG_EXE_LONG_TERM_SKIN_TEST_CROSS_LOT
                .replace("{patientName}", patientName)
                .replace("{medicationName}", medicationName)
                .replace("{lastSkinTestLot}", lastSkinTestLot);
            warnings.add(message);
            warnedMedReqIds.add(med.getId());
        }
        return warnings;
    }

    /**
     * 批量解析皮试药 → 上次皮试登记批号（companion SR 全部索引，Allergy 取最新 recordedDate）。
     *
     * <p>与医生站「最新覆盖」同口径：同一皮试药可挂多条 companion 皮试检查 SR，取 Allergy
     * {@code recordedDate} 最新一条的 {@code lotNumber}；无记录则不入表。</p>
     *
     * @param medicationRequestIds 长嘱皮试药 requestId 集合
     * @param encounterIds         本批涉及就诊（按就诊批量拉 Allergy，避免 N+1）
     * @return medReqId → 上次皮试批号；无则缺键
     */
    private Map<Long, String> loadLastSkinTestLotByMedicationRequestId(
        Set<Long> medicationRequestIds,
        Set<Long> encounterIds) {
        Map<Long, String> lastLotByMedReqId = new HashMap<>();
        if (medicationRequestIds == null || medicationRequestIds.isEmpty()) {
            return lastLotByMedReqId;
        }
        List<ServiceRequest> companionServiceRequests =
            serviceRequestQueryService.listServiceRequestsByBasedOnAnchors(
                TableNameConstants.MED_MEDICATION_REQUEST, medicationRequestIds);
        // 皮试药 id → 全部 companion SR id（不绑诊疗项；换批可多条，禁止 putIfAbsent 只留首条）
        Map<Long, Set<Long>> companionSrIdsByMedReqId = new HashMap<>();
        String doctorPrescriptionSource = GenerateSource.DOCTOR_PRESCRIPTION.getCode();
        for (ServiceRequest companion : companionServiceRequests) {
            if (companion == null || Boolean.TRUE.equals(companion.getIsDeleted())) {
                continue;
            }
            if (!doctorPrescriptionSource.equals(companion.getGenerateSourceEnum())) {
                continue;
            }
            if (companion.getBasedOnId() == null || companion.getId() == null) {
                continue;
            }
            Set<Long> companionIds = companionSrIdsByMedReqId.get(companion.getBasedOnId());
            if (companionIds == null) {
                companionIds = new LinkedHashSet<>();
                companionSrIdsByMedReqId.put(companion.getBasedOnId(), companionIds);
            }
            companionIds.add(companion.getId());
        }
        if (companionSrIdsByMedReqId.isEmpty()) {
            return lastLotByMedReqId;
        }
        // 按就诊批量拉 Allergy，再按 companion requestId 归并取最新
        List<AllergyIntoleranceRecordQueryModel> allergyRecords = new ArrayList<>();
        if (encounterIds != null) {
            for (Long encounterId : encounterIds) {
                List<AllergyIntoleranceRecordQueryModel> rows =
                    allergyIntoleranceQueryService.getRecordInfo(encounterId);
                if (rows == null || rows.isEmpty()) {
                    continue;
                }
                allergyRecords.addAll(rows);
            }
        }
        for (Map.Entry<Long, Set<Long>> entry : companionSrIdsByMedReqId.entrySet()) {
            AllergyIntoleranceRecordQueryModel latest = null;
            for (AllergyIntoleranceRecordQueryModel allergy : allergyRecords) {
                if (allergy == null || allergy.getRequestId() == null) {
                    continue;
                }
                if (!entry.getValue().contains(allergy.getRequestId())) {
                    continue;
                }
                if (this.isLaterAllergyRecord(allergy, latest)) {
                    latest = allergy;
                }
            }
            if (latest == null) {
                continue;
            }
            if (StringUtils.isEmpty(latest.getLotNumber())) {
                continue;
            }
            lastLotByMedReqId.put(entry.getKey(), latest.getLotNumber());
        }
        return lastLotByMedReqId;
    }

    /**
     * 判断 candidate 是否比 baseline 更新（recordedDate 优先，空排后；同刻取更大 id）。
     *
     * @param candidate 候选 Allergy 记录
     * @param baseline  当前最新；可空表示尚无基准
     * @return true 表示 candidate 应覆盖 baseline
     */
    private boolean isLaterAllergyRecord(
        AllergyIntoleranceRecordQueryModel candidate,
        AllergyIntoleranceRecordQueryModel baseline) {
        if (candidate == null) {
            return false;
        }
        if (baseline == null) {
            return true;
        }
        LocalDateTime candidateDate = candidate.getRecordedDate();
        LocalDateTime baselineDate = baseline.getRecordedDate();
        // recordedDate 非空优先于空（nulls last）
        if (candidateDate != null && baselineDate == null) {
            return true;
        }
        if (candidateDate == null && baselineDate != null) {
            return false;
        }
        if (candidateDate != null && baselineDate != null) {
            int cmp = candidateDate.compareTo(baselineDate);
            if (cmp > 0) {
                return true;
            }
            if (cmp < 0) {
                return false;
            }
        }
        // 同刻或均空：更大 id 优先
        Long candidateId = candidate.getId();
        Long baselineId = baseline.getId();
        if (candidateId == null) {
            return false;
        }
        if (baselineId == null) {
            return true;
        }
        return candidateId.compareTo(baselineId) > 0;
    }

    /**
     * 本次 FIFO 段是否存在非空批号且与上次皮试批号不等。
     *
     * @param fifoSegments     本槽位 FIFO 分段
     * @param lastSkinTestLot  上次皮试批号（调用方保证非空）
     * @return true 表示出现跨批
     */
    private boolean hasFifoLotDifferentFrom(
        List<NurseStationExecutionInventoryAssembler.MedicationFifoSegment> fifoSegments,
        String lastSkinTestLot) {
        if (fifoSegments == null || fifoSegments.isEmpty()) {
            return false;
        }
        for (NurseStationExecutionInventoryAssembler.MedicationFifoSegment segment : fifoSegments) {
            if (segment == null) {
                continue;
            }
            String segmentLot = segment.getLotNumber();
            // 段批号空：忽略该段
            if (StringUtils.isEmpty(segmentLot)) {
                continue;
            }
            // 段批号与上次皮试批号不等 → 跨批
            if (!segmentLot.equals(lastSkinTestLot)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 解析药品展示名（优先写上下文已预热的产品读模型）。
     *
     * @param context      写上下文
     * @param medicationId 药品定义主键
     * @return 展示名；未命中时空串
     */
    private String resolveMedicationDisplayName(WriteContextBundle context, Long medicationId) {
        ProductDefinitionDisplayDto product =
            this.loadMedicationProductDefinition(context, medicationId);
        if (product == null) {
            return "";
        }
        if (StringUtils.isNotEmpty(product.getProductName())) {
            return product.getProductName();
        }
        return StringUtils.nullToEmpty(product.getMerchandiseName());
    }

    /**
     * 校验 executeTab 是否为 AS 约定的合法 Tab code。
     *
     * @param tab pending/executed/skipped/cancelled
     * @return true 表示合法
     */
    private boolean isAllowedExecuteTab(String tab) {
        if (InpatientNurseStationConstants.EXECUTE_TAB_PENDING.equals(tab)) {
            return true;
        }
        if (InpatientNurseStationConstants.EXECUTE_TAB_EXECUTED.equals(tab)) {
            return true;
        }
        if (InpatientNurseStationConstants.EXECUTE_TAB_SKIPPED.equals(tab)) {
            return true;
        }
        if (InpatientNurseStationConstants.EXECUTE_TAB_CANCELLED.equals(tab)) {
            return true;
        }
        return false;
    }

    /**
     * 校验 therapyType 筛选是否为 AS 约定的合法值。
     *
     * @param therapy all/long/temp
     * @return true 表示合法
     */
    private boolean isAllowedTherapyFilter(String therapy) {
        if (InpatientNurseStationConstants.THERAPY_FILTER_ALL.equals(therapy)) {
            return true;
        }
        if (InpatientNurseStationConstants.THERAPY_FILTER_LONG.equals(therapy)) {
            return true;
        }
        if (InpatientNurseStationConstants.THERAPY_FILTER_TEMP.equals(therapy)) {
            return true;
        }
        return false;
    }

    /**
     * 本次执行是否走长嘱不可拆一盒一点整包装写量（开关关闭 + 长期 + 包装≠拆零 + 口服类）。
     *
     * @param context 写上下文（含开关与用法术语）
     * @param med     药品申请
     * @param product 目录
     * @return true=数量 1 包装单位
     */
    private boolean isStandingOrderPackageBatchExecution(
        WriteContextBundle context,
        MedicationRequestListQueryModel med,
        ProductDefinitionDisplayDto product) {
        if (context == null || !context.standingOrderPackageBatchEnabled) {
            return false;
        }
        if (med == null) {
            return false;
        }
        return StandingOrderPackageBatchEligibilitySupport.isEligibleWithoutSplittableSwitch(
            med.getTherapyEnum(),
            med.getMethodCode(),
            context.methodLabelByCode,
            product);
    }

    /**
     * 写路径预加载上下文容器。
     *
     * <p>Charge/产品/定价按 encounterId、产品键缓存，避免同一批次重复查库。</p>
     */
    private static class WriteContextBundle {
        /** orderId:orderType → OrderInfo 读模型。 */
        private final Map<String, InpatientOrderListSkeleton> orderByKey = new HashMap<>();
        /** medReqId → 药品域明细。 */
        private final Map<Long, MedicationRequestListQueryModel> medDetailById = new HashMap<>();
        /** serviceReqId → 诊疗域明细。 */
        private final Map<Long, ServiceRequestListModel> svcDetailById = new HashMap<>();
        /** orderKey → Procedure 历史列表。 */
        private final Map<String, List<ProcedureRecordQueryModel>> proceduresByOrderKey = new HashMap<>();
        /** encounterId → 费用行列表（执行写路径定价模板复用）。 */
        private final Map<Long, List<ChargeItem>> chargesByEncounterId = new HashMap<>();
        /** 产品复合键 → 产品读模型。 */
        private final Map<String, ProductDefinitionDisplayDto> productDefinitionByKey = new HashMap<>();
        /** definitionId → 定价行。 */
        private final Map<Long, ChargeItemDefinition> chargeDefinitionById = new HashMap<>();
        /** instanceTable → instanceId → 定价行列表。 */
        private final Map<String, Map<Long, List<ChargeItemDefinition>>> priceLinesByInstanceTable = new HashMap<>();
        /** 护士可见 encounterId 集合。 */
        private Set<Long> visibleEncounterIds = new HashSet<>();
        /** encounterId → organizationId。 */
        private Map<Long, Long> encounterOrgIds = new HashMap<>();
        /** 登录工作科室（Procedure.org_id）。 */
        private Long loginWorkOrgId;
        /** encounterId → 患者姓名（BR-IP-EXE-034 软提示；EX-IP-EXE-302 缺货患者汇总）。 */
        private Map<Long, String> encounterPatientNames = new HashMap<>();
        /** 绑定耗材自动扣库时按 inventoryItemId 累计待扣数量（批次末合并扣减）。 */
        private final Map<Long, BigDecimal> deviceInventoryDecreaseAccumulator = new HashMap<>();
        /** 用法 code → 展示名（一盒一点口服类判定）；prepare 时预热。 */
        private Map<String, String> methodLabelByCode = new HashMap<>();
        /** 全局不可拆时为 true（与设置开关取反）。 */
        private boolean standingOrderPackageBatchEnabled;

        /**
         * @return 绑定耗材自动扣库累计器（可空映射，调用方判空后合并扣减）
         */
        private Map<Long, BigDecimal> getDeviceInventoryDecreaseAccumulator() {
            return this.deviceInventoryDecreaseAccumulator;
        }

        /**
         * 写入产品读模型缓存。
         */
        private void putProductDefinition(String cacheKey, ProductDefinitionDisplayDto product) {
            if (cacheKey != null && product != null) {
                this.productDefinitionByKey.put(cacheKey, product);
            }
        }

        /**
         * 读取产品读模型缓存。
         */
        private ProductDefinitionDisplayDto getProductDefinition(String cacheKey) {
            return this.productDefinitionByKey.get(cacheKey);
        }

        /**
         * 写入定价行主键缓存。
         */
        private void putChargeDefinition(ChargeItemDefinition definition) {
            if (definition != null && definition.getId() != null) {
                this.chargeDefinitionById.put(definition.getId(), definition);
            }
        }

        /**
         * 按定价主键读取缓存。
         */
        private ChargeItemDefinition getChargeDefinitionById(Long definitionId) {
            if (definitionId == null) {
                return null;
            }
            return this.chargeDefinitionById.get(definitionId);
        }

        /**
         * 按实例维度索引批量查价结果。
         */
        private void indexPriceLinesByInstance(String instanceTable, List<ChargeItemDefinition> priceLines) {
            if (instanceTable == null || priceLines == null || priceLines.isEmpty()) {
                return;
            }
            Map<Long, List<ChargeItemDefinition>> byInstanceId =
                this.priceLinesByInstanceTable.computeIfAbsent(instanceTable, key -> new HashMap<>());
            for (ChargeItemDefinition priceLine : priceLines) {
                if (priceLine == null || priceLine.getInstanceId() == null) {
                    continue;
                }
                List<ChargeItemDefinition> bucket = byInstanceId.get(priceLine.getInstanceId());
                if (bucket == null) {
                    bucket = new ArrayList<>();
                    byInstanceId.put(priceLine.getInstanceId(), bucket);
                }
                bucket.add(priceLine);
            }
        }

        /**
         * 写入单实例定价行列表缓存。
         */
        private void putPriceLinesForInstance(
            String instanceTable,
            Long instanceId,
            List<ChargeItemDefinition> priceLines) {
            if (instanceTable == null || instanceId == null) {
                return;
            }
            Map<Long, List<ChargeItemDefinition>> byInstanceId =
                this.priceLinesByInstanceTable.computeIfAbsent(instanceTable, key -> new HashMap<>());
            List<ChargeItemDefinition> cachedPriceLines = List.of();
            if (priceLines != null) {
                cachedPriceLines = priceLines;
            }
            byInstanceId.put(instanceId, cachedPriceLines);
        }

        /**
         * 读取单实例定价行列表缓存。
         */
        private List<ChargeItemDefinition> getPriceLinesForInstance(String instanceTable, Long instanceId) {
            if (instanceTable == null || instanceId == null) {
                return null;
            }
            Map<Long, List<ChargeItemDefinition>> byInstanceId = this.priceLinesByInstanceTable.get(instanceTable);
            if (byInstanceId == null) {
                return null;
            }
            return byInstanceId.get(instanceId);
        }

        /**
         * 解析单槽位药/诊明细与长临 code。
         *
         * @param item 写槽位
         * @return 执行上下文；therapyEnum 优先域明细，回落 OrderInfo
         */
        private OrderExecutionContext resolveOrderContext(NurseStationOrderExecuteWriteSlotDto item) {
            OrderExecutionContext ctx = new OrderExecutionContext();
            if (ReadModelOrderTypeConstants.MED_REQUEST.equals(item.getOrderType())) {
                ctx.medDetail = medDetailById.get(item.getOrderId());
                if (ctx.medDetail != null) {
                    ctx.therapyEnum = ctx.medDetail.getTherapyEnum();
                }
            } else {
                ctx.svcDetail = svcDetailById.get(item.getOrderId());
                if (ctx.svcDetail != null) {
                    ctx.therapyEnum = ctx.svcDetail.getTherapyEnum();
                }
            }
            InpatientOrderListSkeleton order = orderByKey.get(item.getOrderId() + ":" + item.getOrderType());
            if (StringUtils.isEmpty(ctx.therapyEnum) && order != null) {
                // 域明细缺长临时回落 OrderInfo 骨架
                ctx.therapyEnum = order.getTherapyEnum();
            }
            return ctx;
        }
    }

    /**
     * 单医嘱执行上下文：药/诊明细 + 长临 code。
     */
    private static class OrderExecutionContext {
        /** 药品明细；药嘱时有值。 */
        private MedicationRequestListQueryModel medDetail;
        /** 诊疗明细；诊嘱时有值。 */
        private ServiceRequestListModel svcDetail;
        /** 长临 code（TherapyType.getCode()）。 */
        private String therapyEnum;
    }
}

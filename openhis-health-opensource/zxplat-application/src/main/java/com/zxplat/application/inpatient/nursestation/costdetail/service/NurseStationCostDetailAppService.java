/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.costdetail.service;

import com.zxplat.application.shared.report.ChargeItemActivityOperatorResolver;
import com.zxplat.application.shared.validator.CurrentManagedWardLocationIdsResolver;
import com.zxplat.application.shared.validator.PatientEncounterConsistencyGate;
import com.zxplat.application.inpatient.nursestation.costdetail.assembler.NurseStationCostDetailAssembler;
import com.zxplat.application.inpatient.nursestation.costdetail.support.NurseStationCostDetailAnesthesiaStatisticsSupport;
import com.zxplat.application.inpatient.nursestation.costdetail.support.NurseStationCostDetailSurgeryStatisticsSupport;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationCostDetailLineDto;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationCostDetailTotalsDto;
import com.zxplat.application.inpatient.nursestation.costdetail.dto.NurseStationCostSummaryLineDto;
import com.zxplat.application.inpatient.nursestation.costdetail.mapper.NurseStationCostDetailMapper;
import com.zxplat.application.inpatient.nursestation.costdetail.request.LoadNurseStationCostDetailPageInitRequest;
import com.zxplat.application.inpatient.nursestation.costdetail.request.QueryNurseStationInpatientCostDetailRequest;
import com.zxplat.application.inpatient.nursestation.costdetail.response.LoadNurseStationCostDetailPageInitResponse;
import com.zxplat.application.inpatient.nursestation.costdetail.response.QueryNurseStationInpatientCostDetailResponse;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.query.InpatientNurseStationCostDetailChargeRow;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.support.InpatientNurseStationCostDetailLoader;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.financial.paymentreconciliation.service.PaymentReconciliationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.application.shared.encounter.EncounterContextReader;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.encounter.queries.InpatientEncounterPageQuery;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 住院护士站费用明细应用编排。
 *
 * <p>页初始化：默认当日日期区间与明细/汇总展示选项。</p>
 * <p>费用查询：单就诊按日期区间拉取收费项，装配明细行或汇总行及净额合计。</p>
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class NurseStationCostDetailAppService {

    private final CurrentManagedWardLocationIdsResolver managedWardLocationIdsResolver;
    private final EncounterQueryService encounterQueryService;
    private final EncounterContextReader EncounterContextReader;
    private final ChargeItemQueryService chargeItemQueryService;
    private final InpatientNurseStationCostDetailLoader inpatientNurseStationCostDetailLoader;
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;
    private final NurseStationCostDetailMapper nurseStationCostDetailMapper;
    private final NurseStationCostDetailAssembler nurseStationCostDetailAssembler;
    private final PatientEncounterConsistencyGate patientEncounterConsistencyGate;
    private final PractitionerQueryService practitionerQueryService;
    private final ServiceRequestQueryService serviceRequestQueryService;
    private final ChargeItemActivityOperatorResolver chargeItemActivityOperatorResolver;
    private final NurseStationCostDetailAnesthesiaStatisticsSupport anesthesiaStatisticsSupport;
    private final NurseStationCostDetailSurgeryStatisticsSupport surgeryStatisticsSupport;
    private final PaymentReconciliationQueryService paymentReconciliationQueryService;
    private final TerminologyOptionLoader terminologyOptionLoader;

    /**
     * 费用明细页初始化：默认当日日期区间与明细/汇总展示选项，以及类型/病案结算项筛选项。
     *
     * @param request 可空；无业务字段
     * @return 页初始化响应（含默认日期、展示模式与筛选下拉）
     */
    public LoadNurseStationCostDetailPageInitResponse loadNurseStationCostDetailPageInit(
        LoadNurseStationCostDetailPageInitRequest request) {
        // Gate：只读页初始化，不写库
        // Pre：以本地日历日作为默认闭区间（BR-IP-CDT-002）
        LocalDate today = LocalDate.now();
        // Asm：映射页初始化响应 + 术语筛选项
        LoadNurseStationCostDetailPageInitResponse response =
            nurseStationCostDetailMapper.buildPageInitResponse(today);
        response.setCategoryOptions(this.buildCategoryFilterOptions());
        response.setMrSettlementTypeOptions(
            terminologyOptionLoader.loadOptions(TerminologyCodeSystemNameConstants.MR_SETTLEMENT_TYPE_CODE));
        return response;
    }

    /**
     * 按就诊与日期区间查询住院费用明细或汇总。
     *
     * <p>可选 {@code keyword}：按展示产品名称、院内编码模糊过滤后再装配行与合计（BR-IP-CDT-019）。</p>
     * <p>可选 {@code categoryCodes}：按产品实际分类（类型，如西药/治疗/检验）多选过滤（BR-IP-CDT-025）。</p>
     * <p>可选 {@code mrSettlementTypeCodes}：按病案结算类型多选过滤（BR-IP-CDT-026）；打印不输出病案结算项列。</p>
     * <p>可选 {@code excludeOffsetPairs=true}：成对剔除冲销留痕（原行+冲销负向行；
     * 冲销可在日期窗外仍剔除窗内原行；反结再生正向行保留）。页面 Tab 不传；
     * 护士站费用清单/明细单打印**禁止传**（所见即所打，**BR-IP-CDT-021**）。</p>
     * <p>可选 {@code printExpandPackageChildren=true}：有诊疗子账单时只出子账单、隐藏父账单
     * （检验/检查/治疗等同；父子不同时出，金额不双计）。落账物理子账单原样出；SUMMARY 按类目分流
     * （**BR-IP-CDT-006**）：<strong>仅检查</strong>按父产品+子产品+槽位拆行；检验/治疗等按父产品+子产品同品归并，
     * 数量单位一致时样本+{@code packageRepeatCount}「(×N)」，不一致时数量列合计。
     * 组套等其它 {@code parent_id} 仍不展示。
     * 页面 Tab 不传；国基住院费用清单/明细单打印可传（院点 L2，见国基 print README）；
     * 产品默认打印入口仍与页同参不传（**BR-IP-CDT-021**）。</p>
     * <p>可选 {@code anesthesiaStatisticsOnly=true}：仅麻醉申请已执行费用 + 手麻计费中
     * based_on 父亲属于麻醉申请的划价费用；明细/汇总/合计同一口径。</p>
     * <p>可选 {@code surgeryStatisticsOnly=true}：仅手术申请相关费用 + 手麻计费中
     * based_on 父亲属于手术申请的划价费用；明细/汇总/{@code totals} 同一口径；
     * 同时回填 {@code encounterTotals}（未做手术域过滤的住院合计，供总费用与预结算对照）。</p>
     * <p>可选 {@code anesthesiaStatisticsOnly=true}：同理麻醉域过滤 + 回填 {@code encounterTotals}。</p>
     *
     * @param request 就诊、患者、日期区间、展示模式与可选项目关键字
     * @return 明细行或汇总行 + 域合计块；手麻统计时另含住院合计块
     * @throws BusinessException EX-IP-CDT-101～203
     */
    public QueryNurseStationInpatientCostDetailResponse queryNurseStationInpatientCostDetail(
        QueryNurseStationInpatientCostDetailRequest request) {
        try {
            // Gate：查询参数、日期区间与展示模式合法
            this.validateQueryRequest(request);
            // Gate：就诊存在且 patientId 一致；已出院/病案场景不限护士站在科队列
            this.requireVisibleEncounter(request.getEncounterId(), request.getPatientId());
            // Pre：批量拉取收费行与父行、产品目录
            ChargeItemQueryCommand chargeQuery = nurseStationCostDetailMapper.toChargeItemQueryCommand(request);
            List<InpatientNurseStationCostDetailChargeRow> chargeRows =
                this.inpatientNurseStationCostDetailLoader.listInpatientNurseStationCostDetailChargeRows(chargeQuery);
            // Pre：已结算 Tab 只认最近一次出院结算支付快照（病案首页/反结再结防两代混计）
            chargeRows = this.retainLatestInpatientSettleSnapshotRows(request, chargeRows);
            if (!Boolean.TRUE.equals(request.getPrintExpandPackageChildren())) {
                // Pre：子项账单不入院内费用回显/合计（父行展示；子行仅结算/医保）
                chargeRows = nurseStationCostDetailAssembler.filterOutPackageChildChargeRows(chargeRows);
            }
            Map<Long, ChargeItem> parentChargeById = this.loadParentChargeItemsById(chargeRows);
            List<ProductDefinitionBatchLookup> productLookups =
                nurseStationCostDetailMapper.toProductBatchLookups(chargeRows, parentChargeById);
            Map<String, ProductDefinitionDisplayDto> productByKey =
                productDefinitionDisplayTerminologyAssembler.loadAsMap(productLookups);
            nurseStationCostDetailAssembler.validateChargeRowsForAssembly(
                chargeRows, productByKey, parentChargeById);
            if (Boolean.TRUE.equals(request.getPrintExpandPackageChildren())) {
                // Pre：有诊疗子账单只出子项、隐藏父项（检验/检查/治疗；禁止父子同出双计）
                chargeRows = nurseStationCostDetailAssembler.filterChargeRowsForActivityDefinitionChildrenPrint(
                    chargeRows, productByKey, parentChargeById);
            }
            // Pre：排除嘱托账单（BR-IP-CDT-020）；筛选项在关键字/类型/病案结算项过滤前取，保证下拉齐全
            List<InpatientNurseStationCostDetailChargeRow> nonEntrustRows =
                nurseStationCostDetailAssembler.filterOutEntrustChargeRows(
                    chargeRows, productByKey, parentChargeById);
            NurseStationCostDetailAssembler.CatalogFilterOptions catalogFilterOptions =
                nurseStationCostDetailAssembler.buildCatalogFilterOptionsFromRows(
                    nonEntrustRows, productByKey, parentChargeById);
            List<InpatientNurseStationCostDetailChargeRow> displayRows =
                nurseStationCostDetailAssembler.filterChargeRowsByKeywordAndCatalog(
                    nonEntrustRows,
                    productByKey,
                    parentChargeById,
                    request.getKeyword(),
                    request.getCategoryCodes(),
                    request.getMrSettlementTypeCodes());
            // Pre：手麻统计场景先按「未做域过滤」装载住院合计（关键字后、手术/麻醉过滤前）
            NurseStationCostDetailTotalsDto encounterTotals =
                this.buildEncounterTotalsWhenStatisticsDomain(
                    request, displayRows, productByKey, parentChargeById);
            // Pre：麻醉统计——麻醉申请执行费用 + 挂麻醉申请父项的手麻计费
            displayRows = anesthesiaStatisticsSupport.filterChargeRowsByAnesthesiaStatistics(
                displayRows, request.getEncounterId(), request.getAnesthesiaStatisticsOnly());
            // Pre：手术统计——手术相关费用 + 挂手术父项的手麻计费
            displayRows = surgeryStatisticsSupport.filterChargeRowsBySurgeryStatistics(
                displayRows, request.getEncounterId(), request.getSurgeryStatisticsOnly());
            // Pre：费用清单打印成对剔除冲销留痕（仅冲销负向；反结再生正向保留；冲销可在日期窗外）
            if (Boolean.TRUE.equals(request.getExcludeOffsetPairs())) {
                displayRows = this.filterDisplayRowsForOffsetPairs(displayRows);
            }
            NurseStationCostDetailTotalsDto totals =
                nurseStationCostDetailAssembler.buildTotals(displayRows, productByKey, parentChargeById);
            // Asm：预交金合计=本就诊原交预交金（SUCCESS 正向 HOSPITAL_DEPOSIT；不含退款；不参与 grandTotal）
            totals.setPrepayNetBalance(
                paymentReconciliationQueryService.sumSuccessfulHospitalDepositCollected(
                    request.getEncounterId()));
            // Pre：识别床位自动计费 SR（auto-roll-fees），供明细来源/汇总操作类型覆盖展示
            Set<Long> autoRollServiceRequestIds = this.resolveAutoRollServiceRequestIds(displayRows);
            List<NurseStationCostDetailLineDto> detailLines = new ArrayList<>();
            List<NurseStationCostSummaryLineDto> summaryLines = new ArrayList<>();
            String presentationMode = request.getPresentationMode().trim();
            // Branch：按展示模式装配明细行或汇总行
            if (InpatientNurseStationConstants.COST_DETAIL_PRESENTATION_MODE_DETAIL.equals(presentationMode)) {
                // Asm：明细行按收费行原样装配（多条物理子账单即多行，不虚拟拆）
                detailLines = nurseStationCostDetailAssembler.buildDetailLines(
                    displayRows, productByKey, parentChargeById, autoRollServiceRequestIds);
            } else {
                // Pre：操作人跟 Procedure / DeviceDispense，再批量查姓名
                List<ChargeItem> chargesForOperator = this.collectChargeItemsFromRows(displayRows);
                Map<Long, Long> operatorByChargeItemId =
                    chargeItemActivityOperatorResolver.mapOperatorPractitionerIdByChargeItemId(chargesForOperator);
                Map<Long, String> practitionerNameById =
                    this.loadPractitionerNamesByIds(
                        nurseStationCostDetailAssembler.collectOperatorIdsFromResolvedMap(operatorByChargeItemId));
                // Asm：汇总行装配（检查按槽位拆；检验/治疗同品 (×N)；数量一致才 packageRepeatCount）
                summaryLines = nurseStationCostDetailAssembler.buildSummaryLines(
                    displayRows,
                    productByKey,
                    parentChargeById,
                    practitionerNameById,
                    operatorByChargeItemId,
                    autoRollServiceRequestIds);
            }
            // Asm：映射查询响应（含本窗派生筛选项，避免术语空表下拉无项）
            return nurseStationCostDetailMapper.toQueryResponse(
                presentationMode,
                detailLines,
                summaryLines,
                totals,
                encounterTotals,
                catalogFilterOptions.categoryOptions(),
                catalogFilterOptions.mrSettlementTypeOptions());
        } catch (BusinessException businessException) {
            // 业务门禁/校验原文上抛，禁止吞成泛化「加载失败」
            throw businessException;
        } catch (IllegalArgumentException illegalArgumentException) {
            log.warn("nurse station cost detail data incomplete: {}", illegalArgumentException.getMessage());
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CDT_203,
                "费用数据不完整，请联系管理员核对收费项目配置");
        } catch (Exception exception) {
            log.error("nurse station cost detail query failed", exception);
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CDT_101,
                "费用明细加载失败，请稍后重试");
        }
    }

    /**
     * 合并药品/诊疗/耗材类目术语为「类型」筛选下拉；同一 value 首次出现优先保留。
     *
     * @return 类型选项（value=categoryCode，label=展示名）
     */
    private List<OptionDto> buildCategoryFilterOptions() {
        List<OptionDto> merged = new ArrayList<>();
        Map<String, OptionDto> byValue = new LinkedHashMap<>();
        this.appendCategoryOptions(
            byValue, terminologyOptionLoader.loadOptions(TerminologyCodeSystemNameConstants.MEDICATION_CATEGORY_CODE));
        this.appendCategoryOptions(
            byValue, terminologyOptionLoader.loadOptions(TerminologyCodeSystemNameConstants.ACTIVITY_CATEGORY_CODE));
        this.appendCategoryOptions(
            byValue, terminologyOptionLoader.loadOptions(TerminologyCodeSystemNameConstants.DEVICE_CATEGORY_CODE));
        // 部分院点耗材类目落在 adm_device_category_code
        this.appendCategoryOptions(
            byValue, terminologyOptionLoader.loadOptions(TerminologyCodeSystemNameConstants.ADM_DEVICE_CATEGORY_CODE));
        merged.addAll(byValue.values());
        return merged;
    }

    /**
     * 将术语选项并入类型下拉；空白 value 跳过；已存在 value 不覆盖。
     *
     * @param byValue 累加索引（保持插入序）
     * @param options 单一编码体系选项
     */
    private void appendCategoryOptions(Map<String, OptionDto> byValue, List<OptionDto> options) {
        if (options == null || options.isEmpty()) {
            return;
        }
        for (OptionDto option : options) {
            if (option == null || StringUtils.isEmpty(option.getValue())) {
                continue;
            }
            String value = option.getValue().trim();
            // 跨体系同码首次优先，避免后写覆盖西药/检验等同屏语义
            if (byValue.containsKey(value)) {
                continue;
            }
            byValue.put(value, option);
        }
    }

    /**
     * 查询请求必填与日期、展示模式合法（BR-IP-CDT-002/201）。
     *
     * @param request 查询请求
     */
    private void validateQueryRequest(QueryNurseStationInpatientCostDetailRequest request) {
        if (request == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CDT_202,
                "请选择有效的查询日期");
        }
        if (request.getEncounterId() == null || request.getPatientId() == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CDT_102,
                "当前患者不可用，请刷新左侧列表");
        }
        if (request.getDateFrom() == null || request.getDateTo() == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CDT_202,
                "请选择有效的查询日期");
        }
        if (request.getDateFrom().isAfter(request.getDateTo())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CDT_202,
                "请选择有效的查询日期");
        }
        if (StringUtils.isEmpty(request.getPresentationMode())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CDT_201,
                "查询参数错误，请刷新页面");
        }
        String mode = request.getPresentationMode().trim();
        if (!InpatientNurseStationConstants.COST_DETAIL_PRESENTATION_MODE_DETAIL.equals(mode)
            && !InpatientNurseStationConstants.COST_DETAIL_PRESENTATION_MODE_SUMMARY.equals(mode)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CDT_201,
                "查询参数错误，请刷新页面");
        }
        if (StringUtils.isEmpty(request.getStatusEnum())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CDT_201,
                "查询参数错误，请刷新页面");
        }
        String statusEnum = request.getStatusEnum().trim();
        if (!InpatientNurseStationConstants.COST_DETAIL_STATUS_FILTER_PENDING_SETTLEMENT.equals(statusEnum)
            && !InpatientNurseStationConstants.COST_DETAIL_STATUS_FILTER_SETTLED.equals(statusEnum)) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CDT_201,
                "查询参数错误，请刷新页面");
        }
    }

    /**
     * 手麻统计场景：在手术/麻醉域过滤前装配住院就诊合计，供费用清单并列展示总费用。
     *
     * <p>口径与域过滤后 {@code totals} 同日期/状态/关键字/类型/病案结算项；仅去掉手术或麻醉统计收窄。
     * 护士站普通查询（两开关均非 true）返回 null，避免多余合计块。</p>
     *
     * @param request         查询请求（读统计开关与就诊）
     * @param rowsBeforeDomain 关键字/类型/病案结算项过滤后、域过滤前的收费行
     * @param productByKey    产品展示索引
     * @param parentChargeById 组套父项索引
     * @return 住院合计块；非手麻统计返回 null
     */
    private NurseStationCostDetailTotalsDto buildEncounterTotalsWhenStatisticsDomain(
        QueryNurseStationInpatientCostDetailRequest request,
        List<InpatientNurseStationCostDetailChargeRow> rowsBeforeDomain,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById) {
        // 护士站普通查询不附带住院合计块
        if (!Boolean.TRUE.equals(request.getSurgeryStatisticsOnly())
            && !Boolean.TRUE.equals(request.getAnesthesiaStatisticsOnly())) {
            return null;
        }
        // Pre：按域过滤前候选行装载药/诊/材与总合计
        NurseStationCostDetailTotalsDto encounterTotals =
            nurseStationCostDetailAssembler.buildTotals(rowsBeforeDomain, productByKey, parentChargeById);
        // Asm：预交金与域 totals 同源（本就诊原交预交金）
        encounterTotals.setPrepayNetBalance(
            paymentReconciliationQueryService.sumSuccessfulHospitalDepositCollected(
                request.getEncounterId()));
        return encounterTotals;
    }

    /**
     * 校验就诊可查费用：优先护士站在科可见；若已出院/病案等不在在科队列，则按就诊主键回落读取。
     *
     * <p>patientId 须与住院读模型一致（BR-IP-CDT-001）。病案首页费用清单依赖回落分支。</p>
     *
     * @param encounterId 目标就诊
     * @param patientId   请求患者 id
     */
    private void requireVisibleEncounter(Long encounterId, Long patientId) {
        List<Long> wardIds = managedWardLocationIdsResolver.listManagedWardLocationIdsOrEmpty();
        InpatientEncounterPageQuery query = nurseStationCostDetailMapper.toInpatientEncounterPageQuery(
            Collections.singletonList(encounterId), wardIds);
        List<InpatientEncounterContextQueryModel> visibleRows =
            EncounterContextReader.listInpatientEncounterContexts(query);
        InpatientEncounterContextQueryModel encounterSnapshot = null;
        for (InpatientEncounterContextQueryModel row : visibleRows) {
            if (row != null && encounterId.equals(row.getEncounterId())) {
                encounterSnapshot = row;
                break;
            }
        }
        // 不在护士站在科队列：按就诊主键回落（已出院/已结算/病案场景）
        if (encounterSnapshot == null) {
            encounterSnapshot =
                EncounterContextReader.getInpatientContextByEncounterId(encounterId).orElse(null);
        }
        // 就诊不存在或不可读，拒绝查询
        if (encounterSnapshot == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_CDT_102,
                "当前患者不可用，请刷新左侧列表");
        }
        // 卡片 patientId 须与读模型一致（B.6.1 PatientEncounterConsistencyGate）
        patientEncounterConsistencyGate.requireRequestPatientMatchesEncounter(
            patientId,
            encounterSnapshot.getPatientId(),
            InpatientNurseStationConstants.EX_IP_CDT_102,
            "当前患者不可用，请刷新左侧列表");
    }

    /**
     * 已结算费用清单：收口为最近一次正向出院结算支付快照本批。
     *
     * <p>反结待重结时不做快照收口（旧 SUCCESS 快照会把再生 PENDING 滤空；BR-IP-RVS-011 去链已够）。
     * 再结成功后只保留最新支付 {@code charge_item_ids}（含组套子项），避免两代 SETTLED 混在清单里。</p>
     *
     * @param request    查询请求（读 statusEnum / encounterId）
     * @param chargeRows 装载后的候选行
     * @return 收口后的行；非已结算或无快照时原样返回
     */
    private List<InpatientNurseStationCostDetailChargeRow> retainLatestInpatientSettleSnapshotRows(
        QueryNurseStationInpatientCostDetailRequest request,
        List<InpatientNurseStationCostDetailChargeRow> chargeRows) {
        // Gate：无请求或无候选行则无需收口
        if (request == null || chargeRows == null || chargeRows.isEmpty()) {
            return chargeRows;
        }
        String statusEnum = request.getStatusEnum();
        if (statusEnum != null) {
            statusEnum = statusEnum.trim();
        }
        // Gate：仅已结算 Tab 收口；待结算仍看当前有效占用
        if (!InpatientNurseStationConstants.COST_DETAIL_STATUS_FILTER_SETTLED.equals(statusEnum)) {
            return chargeRows;
        }
        Long encounterId = request.getEncounterId();
        // Gate：缺就诊无法解析支付快照
        if (encounterId == null) {
            return chargeRows;
        }
        // Gate：反结后尚未再结 → 保留去链后的已结算读侧，不用旧支付快照
        Set<Long> reversedPending =
            paymentReconciliationQueryService.filterReversedPendingResettleEncounterIds(List.of(encounterId));
        if (reversedPending.contains(encounterId)) {
            return chargeRows;
        }
        List<Long> latestSettleChargeIds =
            paymentReconciliationQueryService.findLatestForwardInpatientClinicSuccessChargeItemIds(encounterId);
        // 无出院成功结算快照：保持去链后的已结算全集
        if (latestSettleChargeIds == null || latestSettleChargeIds.isEmpty()) {
            return chargeRows;
        }
        Set<Long> snapshotIdSet = new HashSet<>(latestSettleChargeIds);
        List<InpatientNurseStationCostDetailChargeRow> scoped = new ArrayList<>();
        for (InpatientNurseStationCostDetailChargeRow row : chargeRows) {
            // 空行跳过，避免 NPE
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            // 支付快照本批父行/明细
            if (charge.getId() != null && snapshotIdSet.contains(charge.getId())) {
                scoped.add(row);
                continue;
            }
            // 组套子项：父行在最近一次结算快照内
            if (charge.getParentId() != null && snapshotIdSet.contains(charge.getParentId())) {
                scoped.add(row);
            }
        }
        return scoped;
    }

    /**
     * 费用清单打印：按冲销负向行成对剔除留痕（含窗外冲销反查原行）。
     *
     * <p>{@code refund_id} 双义：仅 {@link ChargeItem#isPricingOffsetLine()} 计入冲销；
     * 反结再生正向行不得当作冲销留痕剔除。</p>
     *
     * @param displayRows 关键字过滤后的候选行
     * @return 剔除成对冲销后的行
     */
    private List<InpatientNurseStationCostDetailChargeRow> filterDisplayRowsForOffsetPairs(
        List<InpatientNurseStationCostDetailChargeRow> displayRows) {
        if (displayRows == null || displayRows.isEmpty()) {
            return List.of();
        }
        // Pre：收集窗内收费主键，反查窗外冲销负向行（可跨日期）指向这些原行
        Set<Long> chargeIdsInWindow = new LinkedHashSet<>();
        for (InpatientNurseStationCostDetailChargeRow row : displayRows) {
            if (row == null || row.getChargeItem() == null || row.getChargeItem().getId() == null) {
                continue;
            }
            chargeIdsInWindow.add(row.getChargeItem().getId());
        }
        Set<Long> offsetSourceIdsOutsideWin = new LinkedHashSet<>();
        if (!chargeIdsInWindow.isEmpty()) {
            List<ChargeItem> refundLinkedRows =
                chargeItemQueryService.listChargeItemsByRefundIds(chargeIdsInWindow);
            for (ChargeItem refundLinkedRow : refundLinkedRows) {
                // 仅冲销负向留痕；反结再生正向的 refund_id 不把源行标成「已冲销」
                if (refundLinkedRow == null || !refundLinkedRow.isPricingOffsetLine()) {
                    continue;
                }
                offsetSourceIdsOutsideWin.add(refundLinkedRow.getRefundId());
            }
        }
        return nurseStationCostDetailAssembler.filterOutOffsetPairedChargeRows(
            displayRows, offsetSourceIdsOutsideWin);
    }

    /**
     *
     * @param chargeRows 域查询候选行
     * @return 父行 id → 实体
     */
    private Map<Long, ChargeItem> loadParentChargeItemsById(List<InpatientNurseStationCostDetailChargeRow> chargeRows) {
        Map<Long, ChargeItem> parentById = new HashMap<>();
        if (chargeRows == null || chargeRows.isEmpty()) {
            return parentById;
        }
        Set<Long> parentIds = new LinkedHashSet<>();
        for (InpatientNurseStationCostDetailChargeRow row : chargeRows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            Long parentId = row.getChargeItem().getParentId();
            if (parentId != null) {
                parentIds.add(parentId);
            }
        }
        if (parentIds.isEmpty()) {
            return parentById;
        }
        ChargeItemQueryCommand loadCmd = new ChargeItemQueryCommand();
        loadCmd.setIds(new ArrayList<>(parentIds));
        List<ChargeItem> parents = chargeItemQueryService.loadChargeItemsByIds(loadCmd);
        for (ChargeItem parent : parents) {
            if (parent != null && parent.getId() != null) {
                parentById.put(parent.getId(), parent);
            }
        }
        return parentById;
    }

    /**
     * 从费用候选行抽出收费实体列表（供操作人解析）。
     *
     * @param chargeRows 域查询候选行
     * @return 非空 ChargeItem 列表
     */
    private List<ChargeItem> collectChargeItemsFromRows(List<InpatientNurseStationCostDetailChargeRow> chargeRows) {
        List<ChargeItem> charges = new ArrayList<>();
        if (chargeRows == null || chargeRows.isEmpty()) {
            return charges;
        }
        for (InpatientNurseStationCostDetailChargeRow row : chargeRows) {
            if (row != null && row.getChargeItem() != null) {
                charges.add(row.getChargeItem());
            }
        }
        return charges;
    }

    /**
     * 按操作人主键批量加载展示名。
     *
     * @param operatorIds 操作人 practitioner 主键
     * @return 操作人 id → 姓名；无命中时空 Map
     */
    private Map<Long, String> loadPractitionerNamesByIds(Set<Long> operatorIds) {
        Map<Long, String> practitionerNameById = new HashMap<>();
        if (operatorIds == null || operatorIds.isEmpty()) {
            return practitionerNameById;
        }
        List<Practitioner> practitioners = practitionerQueryService.findAllByIds(operatorIds);
        for (Practitioner practitioner : practitioners) {
            if (practitioner != null && practitioner.getId() != null
                && StringUtils.isNotEmpty(practitioner.getName())) {
                practitionerNameById.put(practitioner.getId(), practitioner.getName().trim());
            }
        }
        return practitionerNameById;
    }

    /**
     * 从费用候选行解析床位自动计费 SR 主键（generate_source=auto-roll-fees）。
     *
     * @param chargeRows 域查询候选行
     * @return auto-roll-fees 诊疗申请主键集合
     */
    private Set<Long> resolveAutoRollServiceRequestIds(List<InpatientNurseStationCostDetailChargeRow> chargeRows) {
        Set<Long> serviceRequestIds = new LinkedHashSet<>();
        if (chargeRows == null || chargeRows.isEmpty()) {
            return serviceRequestIds;
        }
        String orderExecute = GenerateSource.ORDER_EXECUTE.getCode();
        String serviceTable = TableNameConstants.WKF_SERVICE_REQUEST;
        for (InpatientNurseStationCostDetailChargeRow row : chargeRows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            // 仅 order-execute + 诊疗申请锚点才可能是床位滚费
            if (!orderExecute.equals(charge.getGenerateSourceEnum())) {
                continue;
            }
            if (charge.getServiceId() == null || StringUtils.isEmpty(charge.getServiceTable())) {
                continue;
            }
            if (!serviceTable.equalsIgnoreCase(charge.getServiceTable().trim())) {
                continue;
            }
            serviceRequestIds.add(charge.getServiceId());
        }
        if (serviceRequestIds.isEmpty()) {
            return serviceRequestIds;
        }
        Map<Long, ServiceRequestListModel> modelById =
            serviceRequestQueryService.mapListModelsByIds(serviceRequestIds);
        Set<Long> autoRollIds = new LinkedHashSet<>();
        String autoRollSource = GenerateSource.AUTO_ROLL_FEES.getCode();
        for (Map.Entry<Long, ServiceRequestListModel> entry : modelById.entrySet()) {
            ServiceRequestListModel model = entry.getValue();
            if (model == null) {
                continue;
            }
            // 床位配置 ensure 的长期 SR 带 auto-roll-fees
            if (autoRollSource.equals(model.getGenerateSourceEnum())) {
                autoRollIds.add(entry.getKey());
            }
        }
        return autoRollIds;
    }

}

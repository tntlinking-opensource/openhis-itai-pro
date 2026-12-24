/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.upload.medcas.mapper;

import com.zxplat.application.mrms.upload.medcas.support.InsuranceEncounterContext;
import com.zxplat.application.mrms.upload.medcas.support.MedcasOrderDictOutboundSupport;
import com.zxplat.application.mrms.upload.medcas.support.OrderDispenseAggregateSupport;
import com.zxplat.application.shared.encounter.EncounterContextReader;
import com.zxplat.application.shared.mrms.MedcasOrgCatyOutboundSupport;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.location.entity.Location;
import com.zxplat.domain.administration.location.service.LocationQueryService;
import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.dto.MedcasOrderPayload;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.dto.MedcasOrderRow;
import com.zxplat.domain.medication.medicationdefinition.entity.MedicationDefinition;
import com.zxplat.domain.medication.medicationdefinition.service.MedicationDefinitionQueryService;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.domain.medication.medicationrequest.service.MedicationRequestQueryService;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecord;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecordHomepage;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordHomepageDomainService;
import com.zxplat.domain.share.constants.DailySettlementSharedConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.ServiceRequestCategoryConstants;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.domain.share.enums.TherapyType;
import com.zxplat.domain.workflow.activitydefinition.entity.ActivityDefinition;
import com.zxplat.domain.workflow.activitydefinition.service.ActivityDefinitionQueryService;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 病案住院医嘱 → 医保 4402 {@link MedcasOrderPayload} 映射（药品 + 诊疗 + 嘱托）。
 */
@Component
@RequiredArgsConstructor
public class CaseRecord4402Mapper {

    private final CaseRecordHomepageDomainService homepageDomainService;
    private final MedicationRequestQueryService medicationRequestQueryService;
    private final ServiceRequestQueryService serviceRequestQueryService;
    private final MedicationDefinitionQueryService medicationDefinitionQueryService;
    private final ActivityDefinitionQueryService activityDefinitionQueryService;
    private final OrganizationQueryService organizationQueryService;
    private final PractitionerQueryService practitionerQueryService;
    private final EncounterContextReader encounterContextReader;
    private final MedcasOrgCatyOutboundSupport medcasOrgCatyOutboundSupport;
    private final MedcasOrderDictOutboundSupport medcasOrderDictOutboundSupport;
    private final OrderDispenseAggregateSupport orderDispenseAggregateSupport;
    private final LocationQueryService locationQueryService;

    /**
     * 组装 4402 上传载荷。
     *
     * @param record 病案主档
     * @param insCtx 医保就诊上下文（上传时非空）
     * @return 4402 载荷
     */
    public MedcasOrderPayload assemble(CaseRecord record, InsuranceEncounterContext insCtx) {
        CaseRecordHomepage homepage = homepageDomainService.requireExistingByCaseRecordId(record.getId());
        InpatientEncounterContextQueryModel encounterCtx =
                encounterContextReader.mustGetInpatientContextByEncounterId(record.getEncounterId());

        String fixmedinsCode = "";
        String mdtrtId = "";
        String psnNo = "";
        if (insCtx != null) {
            String code = trimToNull(insCtx.getFixmedinsCode());
            if (code != null) {
                fixmedinsCode = code;
            }
            String mid = trimToNull(insCtx.getMdtrtId());
            if (mid != null) {
                mdtrtId = mid;
            }
            String pno = trimToNull(insCtx.getPsnNo());
            if (pno != null) {
                psnNo = pno;
            }
        }
        String mdtrtSn = resolveMdtrtSn(insCtx, fixmedinsCode, homepage.getIptNo());
        String iptBedno = emptyIfNull(encounterCtx.getBedName());
        String iptDeptCode = resolveOrgYbCode(encounterCtx.getOrganizationId());

        List<MedicationRequestListQueryModel> medOrders =
                medicationRequestQueryService.listInpatientDoctorStationOrders(record.getEncounterId(), null);
        List<ServiceRequestListModel> serviceOrders = new ArrayList<>();
        for (ServiceRequestListModel row : serviceRequestQueryService.listServiceRequestsByEncounter(record.getEncounterId())) {
            if (row == null) {
                continue;
            }
            // 非医生开立来源：床位滚费等不进 4402
            if (!GenerateSource.DOCTOR_PRESCRIPTION.getCode().equals(trimToNull(row.getGenerateSourceEnum()))) {
                continue;
            }
            serviceOrders.add(row);
        }

        Set<Long> medIds = new HashSet<>();
        Set<Long> activityIds = new HashSet<>();
        Set<Long> orgIds = new HashSet<>();
        Set<Long> locationIds = new HashSet<>();
        Set<Long> practitionerIds = new HashSet<>();
        List<Long> medReqIds = new ArrayList<>();

        for (MedicationRequestListQueryModel req : medOrders) {
            if (shouldSkipMedication(req)) {
                continue;
            }
            if (req.getMedicationId() != null) {
                medIds.add(req.getMedicationId());
            }
            if (req.getOrgId() != null) {
                orgIds.add(req.getOrgId());
            }
            if (req.getPerformLocation() != null) {
                locationIds.add(req.getPerformLocation());
            }
            if (req.getPerformerCheckId() != null) {
                practitionerIds.add(req.getPerformerCheckId());
            }
            if (req.getId() != null) {
                medReqIds.add(req.getId());
            }
        }
        for (ServiceRequestListModel req : serviceOrders) {
            if (shouldSkipService(req)) {
                continue;
            }
            if (req.getActivityId() != null) {
                activityIds.add(req.getActivityId());
            }
            // orgId=执行科室组织；locationId=位置，须经库位反查组织，禁止当组织主键
            if (req.getOrgId() != null) {
                orgIds.add(req.getOrgId());
            }
            if (req.getLocationId() != null) {
                locationIds.add(req.getLocationId());
            }
            if (req.getPerformerCheckId() != null) {
                practitionerIds.add(req.getPerformerCheckId());
            }
        }
        orgIds.add(encounterCtx.getOrganizationId());

        Map<Long, MedicationDefinition> medById = mapMedications(medIds);
        Map<Long, ActivityDefinition> actById = mapActivities(activityIds);
        Map<Long, Location> locById = locationQueryService.loadLocationEntityMapByIds(locationIds);
        // 库位所属组织补入 org 缓存，供诊疗执行科室解析
        for (Location loc : locById.values()) {
            if (loc != null && loc.getOrganizationId() != null) {
                orgIds.add(loc.getOrganizationId());
            }
        }
        Map<Long, Organization> orgById = organizationQueryService.mapByIds(orgIds);
        Map<Long, String> practitionerNameById = mapPractitionerNames(practitionerIds);
        Map<Long, OrderDispenseAggregateSupport.Aggregate> dispenseByMedReq =
                orderDispenseAggregateSupport.aggregate(medReqIds);
        // Pre：频次/途径/剂型术语对照一次装载（剂型仅药典，不查国家目录）
        MedcasOrderDictOutboundSupport.DictSnapshot dictSnapshot = medcasOrderDictOutboundSupport.loadSnapshot();

        List<MedcasOrderRow> rows = new ArrayList<>();
        for (MedicationRequestListQueryModel req : medOrders) {
            if (shouldSkipMedication(req)) {
                continue;
            }
            MedcasOrderRow row = mapMedicationRow(
                    req,
                    mdtrtSn,
                    mdtrtId,
                    psnNo,
                    iptBedno,
                    iptDeptCode,
                    fixmedinsCode,
                    medById,
                    orgById,
                    locById,
                    practitionerNameById,
                    dispenseByMedReq,
                    dictSnapshot);
            rows.add(row);
        }
        for (ServiceRequestListModel req : serviceOrders) {
            if (shouldSkipService(req)) {
                continue;
            }
            MedcasOrderRow row = mapServiceRow(
                    req,
                    mdtrtSn,
                    mdtrtId,
                    psnNo,
                    iptBedno,
                    iptDeptCode,
                    fixmedinsCode,
                    actById,
                    orgById,
                    locById,
                    practitionerNameById);
            rows.add(row);
        }

        MedcasOrderPayload payload = new MedcasOrderPayload();
        payload.setData(rows);
        return payload;
    }

    /**
     * 药品行：草稿与逆向退药行不上送。
     *
     * @param req 药品申请
     * @return true 跳过
     */
    private boolean shouldSkipMedication(MedicationRequestListQueryModel req) {
        if (req == null) {
            return true;
        }
        // 草稿未签发不传
        if (RequestStatus.DRAFT.getCode().equals(trimToNull(req.getStatusEnum()))) {
            return true;
        }
        // 退药逆向行非独立医嘱
        if (req.getRefundMedicineId() != null) {
            return true;
        }
        return false;
    }

    /**
     * 诊疗行：草稿、逆向退单、已被改错替换的旧行不上送。
     *
     * @param req 服务申请
     * @return true 跳过
     */
    private boolean shouldSkipService(ServiceRequestListModel req) {
        if (req == null) {
            return true;
        }
        // 草稿未签发不传
        if (RequestStatus.DRAFT.getCode().equals(trimToNull(req.getStatusEnum()))) {
            return true;
        }
        // 退费逆向行非独立医嘱
        if (req.getRefundServiceId() != null) {
            return true;
        }
        // 已被改错替换：旧行不传（新行另有主键）
        if (req.getCorrectionOfId() != null) {
            return true;
        }
        return false;
    }

    /**
     * 映射药品医嘱行（发药汇总、基药/集采、校对人=执行人）。
     *
     * @param req                  药品申请
     * @param mdtrtSn              就医流水号
     * @param mdtrtId              医保就诊 ID
     * @param psnNo                人员编号
     * @param iptBedno             床号
     * @param iptDeptCode          住院科室医保码
     * @param fixmedinsCode        定点机构号
     * @param medById              药典缓存
     * @param orgById              组织缓存
     * @param locById              库位缓存
     * @param practitionerNameById 医护姓名缓存
     * @param dispenseByMedReq     发药汇总
     * @param dictSnapshot         频次/途径/剂型对照快照
     * @return 4402 行
     */
    private MedcasOrderRow mapMedicationRow(
            MedicationRequestListQueryModel req,
            String mdtrtSn,
            String mdtrtId,
            String psnNo,
            String iptBedno,
            String iptDeptCode,
            String fixmedinsCode,
            Map<Long, MedicationDefinition> medById,
            Map<Long, Organization> orgById,
            Map<Long, Location> locById,
            Map<Long, String> practitionerNameById,
            Map<Long, OrderDispenseAggregateSupport.Aggregate> dispenseByMedReq,
            MedcasOrderDictOutboundSupport.DictSnapshot dictSnapshot) {
        MedcasOrderRow row = newBaseRow(mdtrtSn, mdtrtId, psnNo, iptBedno, iptDeptCode, fixmedinsCode, req.getId());

        String drordNo = trimToNull(req.getPrescriptionNo());
        if (drordNo == null) {
            drordNo = emptyIfNull(req.getBusNo());
        }
        row.setDrordNo(drordNo);
        row.setIsuDeptCode(resolveOrgYbCode(req.getOrgId(), orgById));
        row.setDrordIsuNo(formatDateTime(req.getReqOpenedTime()));

        Long performOrgId = resolvePerformOrgIdForMedication(req.getPerformLocation(), locById, orgById);
        row.setExeDeptCode(resolveOrgYbCode(performOrgId, orgById));
        row.setExedeptName(resolveOrgOrLocationName(performOrgId, req.getPerformLocation(), orgById, locById));

        String checkerName = emptyIfNull(practitionerNameById.get(req.getPerformerCheckId()));
        row.setDrordChkerName(checkerName);
        row.setDrordPtrName(checkerName);

        if (req.getGroupId() != null) {
            row.setDrordGrpno(String.valueOf(req.getGroupId()));
        } else {
            row.setDrordGrpno("");
        }

        row.setDrordType(mapDrordType(req.getTherapyEnum()));

        MedicationDefinition def = medById.get(req.getMedicationId());
        ItemTypePair itemType = mapMedicationItemType(def, req.getTcmFlag());
        row.setDrordItemType(itemType.code);
        row.setDrordItemName(itemType.name);

        if (def != null) {
            row.setDrordDetlCode(emptyIfNull(def.getBusNo()));
            row.setDrordDetlName(emptyIfNull(def.getName()));
            // 剂型：药典 dose_form_code → drug_dosform；禁止 doseFrom；不查国家目录
            MedcasOrderDictOutboundSupport.CodeNamePair dosform =
                    medcasOrderDictOutboundSupport.resolveDrugDosform(def.getDoseFormCode(), dictSnapshot);
            row.setDrugDosform(dosform.getCode());
            row.setDrugDosformName(dosform.getName());
            row.setDrugSpec(emptyIfNull(def.getTotalVolume()));
            row.setDrugPurcCode(emptyIfNull(def.getNationalDrugCode()));
            row.setUnifPurcDrugFlag(toZeroOneFlag(def.getCentralPurchaseFlag()));
            row.setBasMednFlag(toBasMednFlag(def.getBasicFlag()));
        } else {
            row.setDrordDetlCode("");
            row.setDrordDetlName("");
            row.setDrugDosform("");
            row.setDrugDosformName("");
            row.setDrugSpec("");
            row.setDrugPurcCode("");
            row.setUnifPurcDrugFlag("0");
            row.setBasMednFlag("2");
        }
        row.setMednTypeCode("");
        row.setMednTypeName("");

        OrderDispenseAggregateSupport.Aggregate agg = dispenseByMedReq.get(req.getId());
        if (agg != null && agg.getQuantity() != null) {
            row.setDismedCnt(agg.getQuantity());
            row.setDismedCntUnt(emptyIfNull(agg.getUnitCode()));
            if (agg.getQuantity().compareTo(BigDecimal.ZERO) > 0) {
                row.setDrugUsedIdose(agg.getQuantity());
            } else {
                row.setDrugUsedIdose(BigDecimal.ZERO);
            }
        } else {
            row.setDismedCnt(BigDecimal.ZERO);
            row.setDismedCntUnt("");
            row.setDrugUsedIdose(BigDecimal.ZERO);
        }

        // 频次：院内 rate_code → elep_rate_code（优先）/ used_frqu；未对照空串，禁止透传
        row.setMednUseFrqu(medcasOrderDictOutboundSupport.resolveMednUseFrqu(req.getRateCode(), dictSnapshot));
        row.setMednUsedDosunt(emptyIfNull(req.getDoseUnitCode()));
        if (req.getDose() != null) {
            row.setDrugUsedSdose(req.getDose());
        } else {
            row.setDrugUsedSdose(BigDecimal.ZERO);
        }
        // 途径：method_code 与国标给药途径同码，补术语名
        MedcasOrderDictOutboundSupport.CodeNamePair way =
                medcasOrderDictOutboundSupport.resolveDrugUsedWay(req.getMethodCode(), dictSnapshot);
        row.setDrugUsedWayCode(way.getCode());
        row.setDrugUsedWay(way.getName());

        if (req.getDispensePerDuration() != null) {
            row.setMedcDays(BigDecimal.valueOf(req.getDispensePerDuration()));
        } else {
            row.setMedcDays(BigDecimal.ZERO);
        }
        row.setMedcBegntime(formatDateTime(req.getReqOpenedTime()));
        row.setMedcEndtime(formatDateTime(req.getStopTime()));
        row.setDrordEndtime(formatDateTime(req.getStopTime()));
        row.setSkintstDicm(toZeroOneFlag(req.getSkinTestFlag()));
        String footnote = "";
        if (Boolean.TRUE.equals(req.getTcmFlag())) {
            footnote = emptyIfNull(req.getRemark());
        }
        row.setTcmherbFoote(footnote);
        row.setDrugMgtPlafCode("");
        row.setValiFlag(mapValiFlag(req.getStatusEnum()));
        return row;
    }

    /**
     * 映射诊疗/嘱托医嘱行（非药字段空串/0；嘱托名称优先正文）。
     *
     * @param req                  服务申请
     * @param mdtrtSn              就医流水号
     * @param mdtrtId              医保就诊 ID
     * @param psnNo                人员编号
     * @param iptBedno             床号
     * @param iptDeptCode          住院科室医保码
     * @param fixmedinsCode        定点机构号
     * @param actById              活动定义缓存
     * @param orgById              组织缓存
     * @param locById              位置缓存
     * @param practitionerNameById 医护姓名缓存
     * @return 4402 行
     */
    private MedcasOrderRow mapServiceRow(
            ServiceRequestListModel req,
            String mdtrtSn,
            String mdtrtId,
            String psnNo,
            String iptBedno,
            String iptDeptCode,
            String fixmedinsCode,
            Map<Long, ActivityDefinition> actById,
            Map<Long, Organization> orgById,
            Map<Long, Location> locById,
            Map<Long, String> practitionerNameById) {
        MedcasOrderRow row = newBaseRow(mdtrtSn, mdtrtId, psnNo, iptBedno, iptDeptCode, fixmedinsCode, req.getId());

        String drordNo = trimToNull(req.getBusNo());
        if (drordNo == null) {
            drordNo = "";
        }
        row.setDrordNo(drordNo);
        row.setIsuDeptCode(resolveOrgYbCode(req.getOrgId(), orgById));
        row.setDrordIsuNo(formatDateTime(req.getReqOpenedTime()));

        // 执行科室：优先 orgId；否则由执行位置反查所属组织
        Long performOrgId = req.getOrgId();
        if (performOrgId == null && req.getLocationId() != null) {
            Location loc = locById.get(req.getLocationId());
            if (loc != null) {
                performOrgId = loc.getOrganizationId();
            }
        }
        row.setExeDeptCode(resolveOrgYbCode(performOrgId, orgById));
        row.setExedeptName(resolveOrgOrLocationName(performOrgId, req.getLocationId(), orgById, locById));

        String checkerName = emptyIfNull(practitionerNameById.get(req.getPerformerCheckId()));
        row.setDrordChkerName(checkerName);
        row.setDrordPtrName(checkerName);
        row.setDrordGrpno("");

        row.setDrordType(mapDrordType(req.getTherapyEnum()));

        ItemTypePair itemType = mapServiceItemType(req.getCategoryEnum());
        row.setDrordItemType(itemType.code);
        row.setDrordItemName(itemType.name);

        ActivityDefinition act = actById.get(req.getActivityId());
        String detlCode = "";
        String detlName = "";
        if (act != null) {
            detlCode = emptyIfNull(act.getBusNo());
            detlName = emptyIfNull(act.getName());
        }
        // 嘱托：明细名称优先嘱托正文
        if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_ENTRUST.equals(trimToNull(req.getCategoryEnum()))) {
            String entrust = trimToNull(req.getEntrustContent());
            if (entrust != null) {
                detlName = entrust;
            }
        }
        row.setDrordDetlCode(detlCode);
        row.setDrordDetlName(detlName);

        row.setMednTypeCode("");
        row.setMednTypeName("");
        row.setDrugDosform("");
        row.setDrugDosformName("");
        row.setDrugSpec("");
        row.setDismedCnt(BigDecimal.ZERO);
        row.setDismedCntUnt("");
        row.setMednUseFrqu("");
        row.setMednUsedDosunt("");
        row.setDrugUsedSdose(BigDecimal.ZERO);
        row.setDrugUsedIdose(BigDecimal.ZERO);
        row.setDrugUsedWayCode("");
        row.setDrugUsedWay("");
        row.setMedcDays(BigDecimal.ZERO);
        row.setMedcBegntime(formatDateTime(req.getReqOpenedTime()));
        LocalDateTime end = req.getStopTime();
        if (end == null) {
            end = req.getOccurrenceEndTime();
        }
        row.setMedcEndtime(formatDateTime(end));
        row.setDrordEndtime(formatDateTime(end));
        row.setSkintstDicm("0");
        row.setTcmherbFoote("");
        row.setUnifPurcDrugFlag("0");
        row.setDrugMgtPlafCode("");
        row.setDrugPurcCode("");
        row.setBasMednFlag("2");
        row.setValiFlag(mapValiFlag(req.getStatusEnum()));
        return row;
    }

    /**
     * 组装行公共头（就医/床号/科室/定点）与明细主键。
     *
     * @param mdtrtSn       就医流水号
     * @param mdtrtId       就诊 ID
     * @param psnNo         人员编号
     * @param iptBedno      床号
     * @param iptDeptCode   住院科室码
     * @param fixmedinsCode 定点机构号
     * @param reqId         医嘱 req 主键
     * @return 已填公共字段的行
     */
    private MedcasOrderRow newBaseRow(
            String mdtrtSn,
            String mdtrtId,
            String psnNo,
            String iptBedno,
            String iptDeptCode,
            String fixmedinsCode,
            Long reqId) {
        MedcasOrderRow row = new MedcasOrderRow();
        row.setMdtrtSn(mdtrtSn);
        row.setMdtrtId(mdtrtId);
        row.setPsnNo(psnNo);
        row.setIptBedno(iptBedno);
        row.setIptDeptCode(iptDeptCode);
        row.setMedinsOrgcode(fixmedinsCode);
        if (reqId != null) {
            row.setMedcasDrordDetlId(String.valueOf(reqId));
        } else {
            row.setMedcasDrordDetlId("");
        }
        return row;
    }

    /**
     * 就医流水号（与 4401 同口径）。
     */
    private String resolveMdtrtSn(InsuranceEncounterContext insCtx, String fixmedinsCode, String iptNo) {
        if (insCtx != null && trimToNull(insCtx.getMdtrtSn()) != null) {
            return insCtx.getMdtrtSn();
        }
        if (trimToNull(fixmedinsCode) != null && trimToNull(iptNo) != null) {
            return fixmedinsCode + iptNo;
        }
        String code = trimToNull(fixmedinsCode);
        if (code != null) {
            return code;
        }
        return "";
    }

    /**
     * 医嘱类别：长嘱 2，临嘱/出院带药 1。
     */
    private String mapDrordType(String therapyEnum) {
        String code = trimToNull(therapyEnum);
        if (TherapyType.LONG_TERM.getCode().equals(code)) {
            return "2";
        }
        return "1";
    }

    /**
     * 有效标志：作废 0，其余 1。
     */
    private String mapValiFlag(String statusEnum) {
        if (RequestStatus.CANCELLED.getCode().equals(trimToNull(statusEnum))) {
            return "0";
        }
        return "1";
    }

    /**
     * 药品项目分类 11/12/13（院内 medication_category_code：1 中成药、2 西药、4 饮片）。
     *
     * @param def     药典定义，可为 null
     * @param tcmFlag 医嘱中药旗；true 时强制 13 饮片
     * @return 医保分类码与名称
     */
    private ItemTypePair mapMedicationItemType(MedicationDefinition def, Boolean tcmFlag) {
        // 医嘱已标中药：按饮片上传，避免目录码缺失误落西药
        if (Boolean.TRUE.equals(tcmFlag)) {
            return new ItemTypePair("13", "中药饮片");
        }
        if (def == null) {
            return new ItemTypePair("11", "西药");
        }
        String cat = trimToNull(def.getCategoryCode());
        // 1=中成药 → 12
        if (DailySettlementSharedConstants.MEDICATION_CATEGORY_PATENT_CHINESE_CODE.equals(cat)) {
            return new ItemTypePair("12", "中成药");
        }
        // 4=中药饮片（3=外购药并入饮片口径）
        if (DailySettlementSharedConstants.MEDICATION_CATEGORY_HERBAL_CODE.equals(cat)
                || DailySettlementSharedConstants.MEDICATION_CATEGORY_PURCHASED_CODE.equals(cat)) {
            return new ItemTypePair("13", "中药饮片");
        }
        // 2=西药及未知默认西药
        return new ItemTypePair("11", "西药");
    }

    /**
     * 诊疗项目分类（医保 21–34、31 其他）。
     */
    private ItemTypePair mapServiceItemType(String categoryEnum) {
        String cat = trimToNull(categoryEnum);
        if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_TREATMENT.equals(cat)) {
            return new ItemTypePair("21", "治疗");
        }
        if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_PROOF.equals(cat)) {
            return new ItemTypePair("22", "检验");
        }
        if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_TEST.equals(cat)) {
            return new ItemTypePair("23", "检查");
        }
        if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_PROCEDURE.equals(cat)) {
            return new ItemTypePair("24", "手术");
        }
        if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_ANESTHESIA.equals(cat)) {
            return new ItemTypePair("25", "麻醉");
        }
        if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_NURSING.equals(cat)) {
            return new ItemTypePair("26", "护理");
        }
        if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_DISCHARGE.equals(cat)) {
            return new ItemTypePair("34", "出院");
        }
        return new ItemTypePair("31", "其他");
    }

    /**
     * 按药典主键批量装载定义（供明细码/剂型/基药旗映射）。
     *
     * @param medIds 药典主键集合
     * @return id → 定义
     */
    private Map<Long, MedicationDefinition> mapMedications(Set<Long> medIds) {
        Map<Long, MedicationDefinition> result = new HashMap<>();
        if (medIds.isEmpty()) {
            return result;
        }
        for (MedicationDefinition row : medicationDefinitionQueryService.findAllByIds(medIds)) {
            if (row != null && row.getId() != null) {
                result.put(row.getId(), row);
            }
        }
        return result;
    }

    /**
     * 按活动定义主键批量装载（诊疗明细码/名称）。
     *
     * @param activityIds 活动定义主键集合
     * @return id → 活动定义
     */
    private Map<Long, ActivityDefinition> mapActivities(Set<Long> activityIds) {
        Map<Long, ActivityDefinition> result = new HashMap<>();
        if (activityIds.isEmpty()) {
            return result;
        }
        for (ActivityDefinition row : activityDefinitionQueryService.findAllByIds(activityIds)) {
            if (row != null && row.getId() != null) {
                result.put(row.getId(), row);
            }
        }
        return result;
    }

    /**
     * 按医护主键批量解析展示姓名（校对人/执行人同名口径）。
     *
     * @param practitionerIds 医护主键集合
     * @return id → 姓名；缺省空串
     */
    private Map<Long, String> mapPractitionerNames(Set<Long> practitionerIds) {
        Map<Long, String> result = new HashMap<>();
        if (practitionerIds.isEmpty()) {
            return result;
        }
        for (Practitioner row : practitionerQueryService.findAllByIds(practitionerIds)) {
            if (row != null && row.getId() != null) {
                result.put(row.getId(), emptyIfNull(row.getName()));
            }
        }
        return result;
    }

    /**
     * 药品执行科室：优先药房库位所属组织，否则把 performLocation 当组织主键试解析。
     *
     * @param performLocationId 执行位置/组织主键
     * @param locById           库位缓存
     * @param orgById           组织缓存
     * @return 组织主键，解析不到则 null
     */
    private Long resolvePerformOrgIdForMedication(
            Long performLocationId,
            Map<Long, Location> locById,
            Map<Long, Organization> orgById) {
        if (performLocationId == null) {
            return null;
        }
        Location loc = locById.get(performLocationId);
        if (loc != null && loc.getOrganizationId() != null) {
            return loc.getOrganizationId();
        }
        // 执行科室 id 可能直接存组织主键
        if (orgById.containsKey(performLocationId)) {
            return performLocationId;
        }
        return null;
    }

    /**
     * 单组织医保科室码（无缓存时现查）。
     *
     * @param orgId 组织主键
     * @return yb_no 或科别出站码；无则空串
     */
    private String resolveOrgYbCode(Long orgId) {
        if (orgId == null) {
            return "";
        }
        Map<Long, Organization> map = organizationQueryService.mapByIds(List.of(orgId));
        return resolveOrgYbCode(orgId, map);
    }

    /**
     * 从组织缓存取医保科室码；无 yb_no 时回退科别出站支持。
     *
     * @param orgId   组织主键
     * @param orgById 组织缓存
     * @return 医保科室码或空串
     */
    private String resolveOrgYbCode(Long orgId, Map<Long, Organization> orgById) {
        if (orgId == null) {
            return "";
        }
        Organization org = orgById.get(orgId);
        if (org == null) {
            return "";
        }
        String yb = trimToNull(org.getYbNo());
        if (yb != null) {
            return yb;
        }
        return medcasOrgCatyOutboundSupport.resolveOutboundCaty(org.getBusNo(), "dept");
    }

    /**
     * 组织展示名。
     *
     * @param orgId   组织主键
     * @param orgById 组织缓存
     * @return 名称或空串
     */
    private String resolveOrgName(Long orgId, Map<Long, Organization> orgById) {
        if (orgId == null) {
            return "";
        }
        Organization org = orgById.get(orgId);
        if (org == null || org.getName() == null) {
            return "";
        }
        return org.getName();
    }

    /**
     * 执行科室名称：组织优先，否则库位名。
     *
     * @param orgId      组织主键
     * @param locationId 库位主键
     * @param orgById    组织缓存
     * @param locById    库位缓存
     * @return 展示名或空串
     */
    private String resolveOrgOrLocationName(
            Long orgId,
            Long locationId,
            Map<Long, Organization> orgById,
            Map<Long, Location> locById) {
        String orgName = resolveOrgName(orgId, orgById);
        if (!orgName.isEmpty()) {
            return orgName;
        }
        if (locationId == null) {
            return "";
        }
        Location loc = locById.get(locationId);
        if (loc == null || loc.getName() == null) {
            return "";
        }
        return loc.getName();
    }

    /**
     * 格式化为医保时间串；空则空串。
     *
     * @param dateTime 时间
     * @return yyyy-MM-dd HH:mm:ss 或 ""
     */
    private String formatDateTime(LocalDateTime dateTime) {
        if (dateTime == null) {
            return "";
        }
        return dateTime.format(GeneralSharedConstants.DATE_TIME_FORMATTER);
    }

    /**
     * 字符空值规范：null/空白 → ""。
     *
     * @param value 原值
     * @return 非空串或 ""
     */
    private String emptyIfNull(String value) {
        String v = trimToNull(value);
        if (v == null) {
            return "";
        }
        return v;
    }

    /**
     * 布尔 → 0/1（皮试、集采等）。
     *
     * @param flag 布尔旗
     * @return "1" 或 "0"
     */
    private String toZeroOneFlag(Boolean flag) {
        if (Boolean.TRUE.equals(flag)) {
            return "1";
        }
        return "0";
    }

    /**
     * 基药旗 → 1/2（规范禁止 0/1）。
     *
     * @param basicFlag 药典基药旗
     * @return "1" 是 / "2" 否
     */
    private String toBasMednFlag(Boolean basicFlag) {
        if (Boolean.TRUE.equals(basicFlag)) {
            return "1";
        }
        return "2";
    }

    /**
     * 项目分类码与名称对。
     */
    private static final class ItemTypePair {
        /** 医保分类代码。 */
        private final String code;
        /** 医保分类名称。 */
        private final String name;

        /**
         * @param code 分类码
         * @param name 分类名
         */
        private ItemTypePair(String code, String name) {
            this.code = code;
            this.name = name;
        }
    }
}
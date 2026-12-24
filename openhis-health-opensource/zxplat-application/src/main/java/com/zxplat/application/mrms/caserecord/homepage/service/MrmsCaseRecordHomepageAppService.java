/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.mrms.caserecord.homepage.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zxplat.application.mrms.caserecord.homepage.dto.CaseRecordDetailDto;
import com.zxplat.application.mrms.caserecord.homepage.dto.CaseRecordListItemDto;
import com.zxplat.application.mrms.caserecord.homepage.dto.HomepageDto;
import com.zxplat.application.mrms.caserecord.homepage.dto.HomepagePageDto;
import com.zxplat.application.mrms.caserecord.homepage.dto.ProcedureLineDto;
import com.zxplat.application.mrms.caserecord.homepage.mapper.CaseRecordDetailMapper;
import com.zxplat.application.mrms.caserecord.homepage.mapper.CaseRecordListMapper;
import com.zxplat.application.mrms.caserecord.homepage.mapper.HomepageMapper;
import com.zxplat.application.mrms.caserecord.homepage.request.CreateHomepageEditApplicationRequest;
import com.zxplat.application.mrms.caserecord.homepage.request.GetByEncounterIdRequest;
import com.zxplat.application.mrms.caserecord.homepage.request.LoadPageRequest;
import com.zxplat.application.mrms.caserecord.homepage.request.QueryCaseRecordListRequest;
import com.zxplat.application.mrms.caserecord.homepage.request.ReceiveHomepageRequest;
import com.zxplat.application.mrms.caserecord.homepage.request.RefreshAutoFillRequest;
import com.zxplat.application.mrms.caserecord.homepage.request.ReturnToDoctorRequest;
import com.zxplat.application.mrms.caserecord.homepage.request.SaveHomepageRequest;
import com.zxplat.application.mrms.caserecord.homepage.request.SubmitHomepageArchiveRequest;
import com.zxplat.application.mrms.caserecord.homepage.request.SubmitHomepageRequest;
import com.zxplat.application.mrms.caserecord.homepage.support.HomepagePatientDemographicsSyncSupport;
import com.zxplat.application.mrms.caserecord.homepage.support.HospitalTcmInfoEnabledResolver;
import com.zxplat.application.mrms.upload.medcas.support.InsuranceEncounterContext;
import com.zxplat.application.mrms.upload.medcas.support.InsuranceEncounterLoader;
import com.zxplat.application.shared.encounter.EncounterContextReader;
import com.zxplat.application.shared.financial.EncounterContractDisplayAssembler;
import com.zxplat.application.shared.financial.EncounterInsutypeDisplayAssembler;
import com.zxplat.application.shared.inpatient.BusinessDischargeTimeResolver;
import com.zxplat.application.shared.mrms.InpatientCaseAutoSubmitArchiveSettingResolver;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.application.shared.validator.MrmsOperatorResolver;
import com.zxplat.framework.core.application.paging.PageWindowGate;
import com.zxplat.domain.administration.account.entity.Account;
import com.zxplat.domain.administration.account.service.AccountQueryService;
import com.zxplat.domain.administration.encounter.queries.InpatientEncounterPageQuery;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.patient.entity.Patient;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.mrms.caserecord.command.RefreshAutoFillCommand;
import com.zxplat.domain.mrms.caserecord.command.SubmitCaseRecordCommand;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecord;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecordHomepage;
import com.zxplat.domain.mrms.caserecord.entity.HomepageDiagnosis;
import com.zxplat.domain.mrms.caserecord.entity.HomepageProcedure;
import com.zxplat.domain.mrms.caserecord.queries.CaseRecordPageQuery;
import com.zxplat.domain.mrms.caserecord.queries.model.CaseRecordListItemQueryModel;
import com.zxplat.domain.mrms.caserecord.queries.model.HomepageAdmissionDischargeDiagnosisQueryModel;
import com.zxplat.domain.infrastructure.integration.insurance.medcas.MedcasInfCodes;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordDomainService;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordHomepageDomainService;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordQueryService;
import com.zxplat.domain.mrms.upload.service.UploadLogDomainService;
import com.zxplat.domain.mrms.homepageedit.command.CreateHomepageEditApplicationCommand;
import com.zxplat.domain.mrms.homepageedit.entity.HomepageEditApplication;
import com.zxplat.domain.mrms.homepageedit.service.HomepageEditApplicationDomainService;
import com.zxplat.domain.mrms.caserecord.vo.FeeSummarySnapshot;
import com.zxplat.domain.share.constants.EntrustTypeConstants;
import com.zxplat.domain.share.constants.InpatientRegistrationConstants;
import com.zxplat.domain.share.constants.MrmsConstants;
import com.zxplat.domain.share.constants.MrmsErrorCodes;
import com.zxplat.domain.share.constants.ServiceRequestCategoryConstants;
import com.zxplat.domain.share.enums.CaseRecordStatus;
import com.zxplat.domain.share.enums.EncounterStatus;
import com.zxplat.domain.share.enums.RequestStatus;
import com.zxplat.domain.share.utils.EncounterStayTimeBoundsUtil;
import com.zxplat.domain.share.utils.InpatientStayDaysCalculator;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.framework.core.application.dto.PagedResult;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.exception.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 病案首页应用服务（列表 / 编辑 / 医生站查档）。
 *
 * <p>住院登记提交 IF-IP-REG-03 即 {@code bootstrapIfAbsent} 并发病案号（与住院号同时机）；
 * 款台补录 / 打开首页 / 分床为幂等兜底。取消入院（登记侧门禁通过后）一律回收病案号尖端。
 * 路由前缀 {@code POST /api/app/mrmsCaseRecordHomepage/*}。</p>
 *
 * <p>「住院病例查询」菜单独立走 {@code MrmsInpatientEmrQueryAppService}（包 {@code mrms.inpatientemr}），
 * 不经本服务；本服务 {@link #queryPage} 仅服务病案首页工作台与质控等带状态过滤的列表。</p>
 *
 * <p>首页提交归档与 {@code inpatientCaseAutoSubmitArchiveSwitch} 配合：手工提交始终允许；
 * 开关开启时 Job 在结算满 72 小时自动将草稿主档提交待归档审批。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MrmsCaseRecordHomepageAppService {

    private final CaseRecordDomainService caseRecordDomainService;
    private final CaseRecordHomepageDomainService caseRecordHomepageDomainService;
    private final CaseRecordQueryService caseRecordQueryService;
    private final CaseRecordDetailMapper caseRecordDetailMapper;
    private final CaseRecordListMapper caseRecordListMapper;
    private final HomepageMapper homepageMapper;
    /** 医生保存首页人口学 → 回写患者主档（与款员登记双向同步）。 */
    private final HomepagePatientDemographicsSyncSupport homepagePatientDemographicsSyncSupport;
    /** 医院 medins_type → 中医信息段开关。 */
    private final HospitalTcmInfoEnabledResolver hospitalTcmInfoEnabledResolver;
    private final MrmsOperatorResolver operatorResolver;
    private final PageWindowGate pageWindowGate;
    private final EncounterContextReader encounterContextReader;
    private final PatientQueryService patientQueryService;
    private final EncounterContractDisplayAssembler encounterContractDisplayAssembler;
    private final EncounterInsutypeDisplayAssembler encounterInsutypeDisplayAssembler;
    /** 业务出院时间（出院医嘱计划时间优先）。 */
    private final BusinessDischargeTimeResolver businessDischargeTimeResolver;
    /** 医保结算上下文（列表回填 psn_no）。 */
    private final InsuranceEncounterLoader insuranceEncounterLoader;
    private final AccountQueryService accountQueryService;
    /** 上传日志：列表按 infno 派生 4402 等态，禁止再扩主档列。 */
    private final UploadLogDomainService uploadLogDomainService;

    /** 首页编辑申请写侧（增量：创建编辑申请）。 */
    private final HomepageEditApplicationDomainService homepageEditApplicationDomainService;

    /** JSON 序列化（编辑快照）。 */
    private final ObjectMapper objectMapper;

    /** 住院病例/病案自动提交归档开关（与 Job 同口径；手工提交不因关闭而拒绝）。 */
    private final InpatientCaseAutoSubmitArchiveSettingResolver inpatientCaseAutoSubmitArchiveSettingResolver;

    /** 就诊下服务申请（手术嘱托提交门禁）。 */
    private final ServiceRequestQueryService serviceRequestQueryService;

    /**
     * 分页检索病案列表（首页工作台 / 质控等工作台共用）。
     *
     * <p>有病案状态（质控）或首页/结算上传筛选时：主档路径条件下推后再分页；
     * 否则以住院就诊为行（首页工作台），已建档则 left join 回填病案号/上传状态。
     * 禁止「先分页就诊再内存滤上传态」（会导致已提交筛出空页、total 虚高）。</p>
     *
     * @param request 检索条件
     * @return 分页结果
     */
    public PagedResult<CaseRecordListItemDto> queryPage(QueryCaseRecordListRequest request) {
        // Gate：分页窗口合法，防止大页拖垮列表
        pageWindowGate.requirePositivePageWindow(request, MrmsErrorCodes.CASE_RECORD_INVALID_STATUS, "分页参数非法");
        int pageSize = request.getPageSize();
        // 硬上限：异常大页拖垮主档/就诊分页
        if (pageSize > 200) {
            throw new ValidationException("每页条数不能超过 200");
        }
        // 质控台（病案状态）或上传态筛选：主档路径下推后再分页；其余首页工作台走就诊路径
        if (this.hasCaseRecordStatusFilter(request) || this.hasUploadStatusFilter(request)) {
            return this.queryPageByCaseRecord(request);
        }
        return this.queryPageByInpatientEncounter(request);
    }

    /**
     * 是否按病案工作流状态过滤（质控台传 statusCodes；首页工作台不传）。
     *
     * @param request 列表请求
     * @return true 表示走主档分页
     */
    private boolean hasCaseRecordStatusFilter(QueryCaseRecordListRequest request) {
        if (trimToNull(request.getStatusCode()) != null) {
            return true;
        }
        List<String> codes = request.getStatusCodes();
        return codes != null && !codes.isEmpty();
    }

    /**
     * 是否带首页/结算上传状态筛选（须主档条件下推，禁止就诊分页后再内存滤）。
     *
     * @param request 列表请求
     * @return true 表示走主档分页
     */
    private boolean hasUploadStatusFilter(QueryCaseRecordListRequest request) {
        if (trimToNull(request.getSettleUploadStatus()) != null) {
            return true;
        }
        if (trimToNull(request.getChsUploadStatusCode()) != null) {
            return true;
        }
        return trimToNull(request.getHomepageUploadStatus()) != null;
    }

    /**
     * 已建档主档分页（质控等工作台）。
     *
     * @param request 检索条件（含病案状态）
     * @return 分页结果
     */
    private PagedResult<CaseRecordListItemDto> queryPageByCaseRecord(QueryCaseRecordListRequest request) {
        int pageNo = request.getPageNo();
        int pageSize = request.getPageSize();
        // Pre：组装领域分页查询（入院/出院日按主档 adm_time、dscg_time 闭区间）
        CaseRecordPageQuery query = new CaseRecordPageQuery();
        query.setTenantId(operatorResolver.requireTenantId());
        query.setKeyword(request.getKeyword());
        query.setStatusCode(request.getStatusCode());
        query.setStatusCodes(request.getStatusCodes());
        query.setAdmCatyName(request.getAdmCatyName());
        query.setAttendingPractitionerId(request.getAttendingPractitionerId());
        query.setDischargedCode(request.getDischargedCode());
        String uploadStatus = trimToNull(request.getChsUploadStatusCode());
        // 兼容前端 homepageUploadStatus 别名
        if (uploadStatus == null) {
            uploadStatus = trimToNull(request.getHomepageUploadStatus());
        }
        query.setChsUploadStatusCode(uploadStatus);
        query.setSettleUploadStatus(request.getSettleUploadStatus());
        query.setSettledCode(request.getSettledCode());
        // Pre：是否结算 → 就诊 status_enum IN（与就诊路径 settle 口径一致，先筛再分页）
        List<String> settledRegistrationStatuses =
                this.resolveSettledRegistrationStatuses(request.getSettledCode());
        if (settledRegistrationStatuses != null) {
            query.setEncounterStatusEnumIn(this.toEncounterStatusCodes(settledRegistrationStatuses));
        }
        // 入院日闭区间 → 主档 adm_time
        if (request.getAdmFrom() != null) {
            query.setAdmFrom(request.getAdmFrom().atStartOfDay());
        }
        if (request.getAdmTo() != null) {
            query.setAdmTo(request.getAdmTo().atTime(LocalTime.MAX));
        }
        // 出院日闭区间 → 主档 dscg_time
        if (request.getDscgFrom() != null) {
            query.setDscgFrom(request.getDscgFrom().atStartOfDay());
        }
        if (request.getDscgTo() != null) {
            query.setDscgTo(request.getDscgTo().atTime(LocalTime.MAX));
        }
        Page<CaseRecordListItemQueryModel> page = caseRecordQueryService.queryPage(
                query,
                PageRequest.of(pageNo - 1, pageSize, Sort.by(Sort.Direction.DESC, "dscgTime", "id")));
        // Pre：本页业务出院时间（出院医嘱计划时间优先，覆盖主档脏 dscg_time）
        List<Long> encounterIds = new ArrayList<>();
        Map<Long, LocalDateTime> endTimeByEncounter = new HashMap<>();
        for (CaseRecordListItemQueryModel row : page.getContent()) {
            if (row == null || row.getEncounterId() == null) {
                continue;
            }
            encounterIds.add(row.getEncounterId());
            endTimeByEncounter.put(row.getEncounterId(), row.getDscgTime());
        }
        Map<Long, LocalDateTime> businessDscgByEncounter =
                businessDischargeTimeResolver.mapByEncounterIds(encounterIds, endTimeByEncounter);
        // Pre：本页就诊上下文（结算态）+ 合同/险种展示（与就诊路径同口径）
        Map<Long, InpatientEncounterContextQueryModel> encounterCtxById = new HashMap<>();
        for (InpatientEncounterContextQueryModel ctx :
                encounterContextReader.listInpatientContextsByEncounterIdsOrdered(encounterIds)) {
            if (ctx != null && ctx.getEncounterId() != null) {
                encounterCtxById.put(ctx.getEncounterId(), ctx);
            }
        }
        Map<Long, String> contractDisplayByEncounterId =
                encounterContractDisplayAssembler.mapContractDisplayByEncounterIds(encounterIds);
        Map<Long, String> insutypeByEncounterId =
                encounterInsutypeDisplayAssembler.mapInsutypeByEncounterIds(encounterIds);
        // Pre：本页病案首页入/出院主诊（列表两列真源；禁止互抄）
        Map<Long, HomepageAdmissionDischargeDiagnosisQueryModel> homepageDxByEncounter =
                caseRecordQueryService.mapHomepageAdmissionDischargeDiagnosisByEncounterIds(encounterIds);
        // Asm：映射列表 DTO，并覆盖业务出院时间 / 结算态 / 费用性质 / 入出院主诊
        List<CaseRecordListItemDto> items = new ArrayList<>();
        for (CaseRecordListItemQueryModel row : page.getContent()) {
            CaseRecordListItemDto item = caseRecordListMapper.toListItem(row);
            if (row.getEncounterId() != null && businessDscgByEncounter.containsKey(row.getEncounterId())) {
                item.setDscgTime(businessDscgByEncounter.get(row.getEncounterId()));
            }
            InpatientEncounterContextQueryModel encounterCtx = null;
            if (row.getEncounterId() != null) {
                encounterCtx = encounterCtxById.get(row.getEncounterId());
            }
            if (encounterCtx != null) {
                item.setSettledCode(this.resolveSettledCodeFromEncounterStatus(encounterCtx.getStatusEnum()));
                // Asm：主档分页补齐临床入口字段（与就诊路径 fromInpatientContext 同口径）
                this.fillClinicalFieldsFromEncounterContext(item, encounterCtx);
            }
            if (row.getEncounterId() != null) {
                item.setInsuranceTypeText(composeInsuranceTypeText(
                        contractDisplayByEncounterId.get(row.getEncounterId()),
                        insutypeByEncounterId.get(row.getEncounterId())));
                // Asm：入院诊断列 = 首页 admission_main（无则空，禁止抄出院）
                item.setAdmissionDiagName(this.resolveHomepageAdmissionMainDiagName(
                        homepageDxByEncounter, row.getEncounterId()));
                // Asm：出院诊断列优先首页 discharge_main（无则保留主档冗余 main_diag_name）
                String homepageDischarge = this.resolveHomepageDischargeMainDiagName(
                        homepageDxByEncounter, row.getEncounterId());
                if (homepageDischarge != null) {
                    item.setMainDiagName(homepageDischarge);
                }
            }
            this.fillListPsnNo(item);
            items.add(item);
        }
        // Asm：4402 上传态按 upload_log(infno) 批量回填
        this.fillOrderUploadStatusFromLogs(items);
        return PagedResultBuilder.build(new PagedResult<>(), items, page);
    }

    /**
     * 住院就诊分页（首页工作台）：未建档也可列出；打开/保存时再 bootstrap。
     *
     * <p>Asm 阶段写入 {@code insuranceTypeText}（合同名·险种类别，如市医保·职工医保）。</p>
     *
     * @param request 检索条件（关键字、出院标记、入院日、科室等）
     * @return 分页结果
     */
    private PagedResult<CaseRecordListItemDto> queryPageByInpatientEncounter(QueryCaseRecordListRequest request) {
        Long tenantId = operatorResolver.requireTenantId();
        // Pre：组装住院就诊分页（勿开 doctorStationQueue，否则可能只剩在科可见范围）
        InpatientEncounterPageQuery encounterQuery = this.buildInpatientListQuery(request);
        Page<InpatientEncounterContextQueryModel> page =
                encounterContextReader.pageInpatientEncounterContexts(encounterQuery);
        List<InpatientEncounterContextQueryModel> contexts = page.getContent();
        List<Long> encounterIds = new ArrayList<>(contexts.size());
        List<Long> patientIds = new ArrayList<>(contexts.size());
        for (InpatientEncounterContextQueryModel ctx : contexts) {
            if (ctx.getEncounterId() != null) {
                encounterIds.add(ctx.getEncounterId());
            }
            if (ctx.getPatientId() != null) {
                patientIds.add(ctx.getPatientId());
            }
        }
        // Pre：本页就诊批量映射主档 + 患者证件号 + 合同展示名 + 险种
        Map<Long, CaseRecord> caseRecordByEncounter =
                caseRecordQueryService.mapByEncounterIds(tenantId, encounterIds);
        Map<Long, Patient> patientById = patientQueryService.loadPatientEntityMapByIds(patientIds);
        Map<Long, String> contractDisplayByEncounterId =
                encounterContractDisplayAssembler.mapContractDisplayByEncounterIds(encounterIds);
        Map<Long, String> insutypeByEncounterId =
                encounterInsutypeDisplayAssembler.mapInsutypeByEncounterIds(encounterIds);
        // Pre：本页业务出院时间（出院医嘱计划时间优先，覆盖脏 end_time）
        Map<Long, LocalDateTime> endTimeByEncounter = new HashMap<>();
        for (InpatientEncounterContextQueryModel ctx : contexts) {
            if (ctx.getEncounterId() != null) {
                endTimeByEncounter.put(ctx.getEncounterId(), ctx.getEndTime());
            }
        }
        Map<Long, LocalDateTime> businessDscgByEncounter =
                businessDischargeTimeResolver.mapByEncounterIds(encounterIds, endTimeByEncounter);
        // Pre：本页病案首页入/出院主诊（列表两列真源；禁止互抄）
        Map<Long, HomepageAdmissionDischargeDiagnosisQueryModel> homepageDxByEncounter =
                caseRecordQueryService.mapHomepageAdmissionDischargeDiagnosisByEncounterIds(encounterIds);
        String deptFilter = trimToNull(request.getAdmCatyName());
        Long attendingFilter = request.getAttendingPractitionerId();
        // Asm：就诊行 → 列表 DTO；科室/主治仍本页过滤（就诊查询无科室名下推）；上传态已改主档路径下推
        List<CaseRecordListItemDto> items = new ArrayList<>();
        for (InpatientEncounterContextQueryModel ctx : contexts) {
            if (!this.matchesDeptAndAttending(ctx, deptFilter, attendingFilter)) {
                continue;
            }
            CaseRecord caseRecord = null;
            if (ctx.getEncounterId() != null) {
                caseRecord = caseRecordByEncounter.get(ctx.getEncounterId());
            }
            Patient patient = null;
            if (ctx.getPatientId() != null) {
                patient = patientById.get(ctx.getPatientId());
            }
            // Asm：入院诊断 = 首页 admission_main；出院诊断 = discharge_main（无则 Mapper 回落主档）
            String admissionMainDiagName = this.resolveHomepageAdmissionMainDiagName(
                    homepageDxByEncounter, ctx.getEncounterId());
            String dischargeMainDiagName = this.resolveHomepageDischargeMainDiagName(
                    homepageDxByEncounter, ctx.getEncounterId());
            CaseRecordListItemDto item = caseRecordListMapper.fromInpatientContext(
                    ctx, caseRecord, patient, admissionMainDiagName, dischargeMainDiagName);
            // 列表出院时间：业务真源覆盖（禁止展示清床/结算时刻）
            if (ctx.getEncounterId() != null && businessDscgByEncounter.containsKey(ctx.getEncounterId())) {
                item.setDscgTime(businessDscgByEncounter.get(ctx.getEncounterId()));
            }
            // 费用性质：省市合同名 + 职工/居民（如「市医保·职工」）
            if (ctx.getEncounterId() != null) {
                item.setInsuranceTypeText(composeInsuranceTypeText(
                        contractDisplayByEncounterId.get(ctx.getEncounterId()),
                        insutypeByEncounterId.get(ctx.getEncounterId())));
            }
            this.fillListPsnNo(item);
            items.add(item);
        }
        // Asm：4402 上传态按 upload_log(infno) 批量回填
        this.fillOrderUploadStatusFromLogs(items);
        return PagedResultBuilder.build(new PagedResult<>(), items, page);
    }

    /**
     * 按就诊查病案主档（住院医生站查档；不自动建档）。
     *
     * @param request 含就诊主键
     * @return 主档详情；不存在时 null
     */
    public CaseRecordDetailDto getByEncounterId(GetByEncounterIdRequest request) {
        // Gate：就诊主键必填
        if (request.getEncounterId() == null) {
            throw new ValidationException("就诊主键不能为空");
        }
        // Pre：按租户+就诊查主档
        Long tenantId = operatorResolver.requireTenantId();
        CaseRecord record = caseRecordDomainService.findByEncounterId(tenantId, request.getEncounterId()).orElse(null);
        // 就诊尚未建档，查档返回空而非抛错
        if (record == null) {
            return null;
        }
        // Asm：映射详情 DTO
        return caseRecordDetailMapper.toDetail(record);
    }

    /**
     * 加载首页编辑页（主档 + 首页 + 诊断/手术子表）。
     *
     * <p>仅有 {@code encounterId} 时幂等建档（入院登记主路径已建则直接返回；含新建 autoFill）；
     * 已有 {@code caseRecordId} 时加载已有档。草稿/退回且未冻结时打开页软刷
     * {@code all}（人口学/住院/医护/诊断/手术，尊重 manual；等同「全部导入」但 force=false）；
     * 人口学 basic 进页<strong>不再 force</strong>（款员与医生均可改；空位从主档补、manual 保留；
     * 款员登记补录后由登记侧 force 刷首页；医生保存首页回写主档，见 {@link #saveHomepage}）；
     * 费用：每次进入未冻结首页均按当前账单覆盖费用快照（与页内「重新统计」同口径）；
     * 冻结首页只读已落库快照。</p>
     *
     * @param request 病案主键与/或就诊主键
     * @return 页面聚合 DTO
     */
    @Transactional(rollbackFor = Exception.class)
    public HomepagePageDto loadPage(LoadPageRequest request) {
        // Gate：caseRecordId 与 encounterId 至少一个，否则无法定位编辑对象
        if (request.getCaseRecordId() == null && request.getEncounterId() == null) {
            throw new ValidationException("病案主档主键与就诊主键不能同时为空");
        }
        Long caseRecordId = request.getCaseRecordId();
        // Cmd：仅有就诊时幂等建档（新建含 autoFill），得到主档主键后再加载
        if (caseRecordId == null) {
            caseRecordId = this.bootstrapByEncounterId(request.getEncounterId());
        }
        // Pre：加载主档；首页不存在则懒创建空壳
        CaseRecord record = caseRecordDomainService.requireById(caseRecordId);
        Long operatorId = operatorResolver.resolveOperatorIdOrNull();
        // 打开页软刷无登录态时用系统占位操作人写审计
        if (operatorId == null) {
            operatorId = MrmsConstants.SYSTEM_OPERATOR_ID;
        }
        CaseRecordHomepage homepage = caseRecordHomepageDomainService.ensureHomepage(
                record.getId(), record.getTenantId(), operatorId);
        // Cmd：打开即带出 HIS 已填信息，避免住院侧已登记内容在首页再填一遍
        // all 含 basic/inpatient/staff/diagnosis/procedure；不含 fee（费用由下方每次进入覆盖）
        if (this.shouldSoftRefreshHisOnOpen(record, homepage)) {
            homepage = caseRecordHomepageDomainService.mergeAutoFillFromHis(
                    record, List.of("all"), false, operatorId);
            // 诊断行在但编码全空：强制回填，避免空壳挡住 HIS 诊断
            if (this.shouldSoftRefreshDiagnosisOnOpen(record.getId())) {
                homepage = caseRecordHomepageDomainService.mergeAutoFillFromHis(
                        record, List.of("diagnosis"), true, operatorId);
            }
            // 手术子表空或无有效术式：强制回填，执行完成后打开即带入（无需点导入本章）
            if (this.shouldSoftRefreshProcedureOnOpen(record.getId())) {
                homepage = caseRecordHomepageDomainService.mergeAutoFillFromHis(
                        record, List.of("procedure"), true, operatorId);
            }
            // basic 已含在上方 all（force=false）；款员补录后由登记侧 force 刷首页，进页不再强刷
        } else if (homepage != null && !Boolean.TRUE.equals(homepage.getFrozen())) {
            // 非草稿：软刷住院/医护；basic 同样尊重 manual（与草稿同口径，禁止空主档冲掉人工户口/现址）
            homepage = caseRecordHomepageDomainService.mergeAutoFillFromHis(
                    record, List.of("inpatient", "staff"), false, operatorId);
            homepage = caseRecordHomepageDomainService.mergeAutoFillFromHis(
                    record, List.of("basic"), false, operatorId);
        }
        // Cmd：每次进入未冻结首页按当前账单覆盖费用快照（页内「重新统计」同口径；冻结只读）
        if (homepage != null && !Boolean.TRUE.equals(homepage.getFrozen())) {
            homepage = caseRecordHomepageDomainService.refreshFeeSnapshot(record, homepage, operatorId);
        }
        // Asm：映射主档详情与首页 DTO；入院科室/就诊态供前端诊断医生下拉与保存预检
        HomepagePageDto page = new HomepagePageDto();
        CaseRecordDetailDto detail = caseRecordDetailMapper.toDetail(record);
        this.fillOrganizationIdFromEncounter(detail, record.getEncounterId());
        this.fillEncounterStatusFromEncounter(detail, record.getEncounterId());
        page.setCaseRecord(detail);
        page.setHomepage(homepageMapper.toDto(
                homepage,
                caseRecordHomepageDomainService.listDiagnoses(record.getId()),
                caseRecordHomepageDomainService.listProcedures(record.getId()),
                caseRecordHomepageDomainService.listIcus(record.getId()),
                caseRecordHomepageDomainService.listBlds(record.getId()),
                record.getEncounterId()));
        // Asm：首页 DTO 附带主档病案号（建档后非空；与 caseRecord.medcasno 同值）
        if (page.getHomepage() != null) {
            page.getHomepage().setMedcasno(record.getMedcasno());
        }
        // Asm：打开页展示侧校正出院时间/住院天数（计划出院优先；脏快照不误导）
        this.overlayBusinessDischargeOnHomepageDto(page.getHomepage(), record.getEncounterId());
        // Asm：费用快照叠加到 fees
        this.overlayFeesOnHomepageDto(page.getHomepage(), homepage);
        // Asm：中医信息显隐由医院机构类型决定（非院点 override）
        this.overlayTcmInfoEnabled(page);
        return page;
    }

    /**
     * 写入 {@link HomepagePageDto#tcmInfoEnabled} 与首页 DTO 同名字段。
     *
     * @param page loadPage 聚合出参；可空
     */
    private void overlayTcmInfoEnabled(HomepagePageDto page) {
        if (page == null) {
            return;
        }
        boolean enabled = hospitalTcmInfoEnabledResolver.resolveTcmInfoEnabled();
        page.setTcmInfoEnabled(enabled);
        HomepageDto homepageDto = page.getHomepage();
        if (homepageDto != null) {
            homepageDto.setTcmInfoEnabled(enabled);
        }
    }

    /**
     * 仅回填首页 DTO 上的中医信息开关（save / refresh 等单 DTO 出参）。
     *
     * @param homepageDto 首页 DTO；可空
     */
    private void overlayTcmInfoEnabledOnHomepageDto(HomepageDto homepageDto) {
        if (homepageDto == null) {
            return;
        }
        homepageDto.setTcmInfoEnabled(hospitalTcmInfoEnabledResolver.resolveTcmInfoEnabled());
    }

    /**
     * 从住院就诊上下文回填入院科室主键（诊断医生下拉 / 同科室临床门禁）。
     *
     * <p>主档实体无科室列；与列表行 {@code CaseRecordListItemDto.organizationId} 同口径。</p>
     *
     * @param detail      主档详情 DTO；可空
     * @param encounterId 就诊主键；可空则跳过
     */
    private void fillOrganizationIdFromEncounter(CaseRecordDetailDto detail, Long encounterId) {
        // 无详情或无就诊：无法解析入院科室
        if (detail == null || encounterId == null) {
            return;
        }
        // Pre：读住院上下文取 organizationId（与列表装配同源）
        InpatientEncounterContextQueryModel context =
                encounterContextReader.getInpatientContextByEncounterId(encounterId).orElse(null);
        // 就诊不可见时保持 organizationId 为空，前端下拉回退全院医师
        if (context == null) {
            return;
        }
        detail.setOrganizationId(context.getOrganizationId());
    }

    /**
     * 从住院就诊上下文回填就诊状态（前端保存预检：待出院/已出院须出院主诊）。
     *
     * @param detail      主档详情 DTO；可空
     * @param encounterId 就诊主键；可空则跳过
     */
    private void fillEncounterStatusFromEncounter(CaseRecordDetailDto detail, Long encounterId) {
        if (detail == null || encounterId == null) {
            return;
        }
        InpatientEncounterContextQueryModel context =
                encounterContextReader.getInpatientContextByEncounterId(encounterId).orElse(null);
        if (context == null) {
            return;
        }
        detail.setEncounterStatusCode(trimToNull(context.getStatusEnum()));
    }

    /**
     * 首页 DTO 展示侧覆盖业务出院时间与住院天数（不改库；写库仍走 softRefresh/导入）。
     *
     * @param homepageDto 首页 DTO；可空
     * @param encounterId 就诊主键；可空
     */
    private void overlayBusinessDischargeOnHomepageDto(HomepageDto homepageDto, Long encounterId) {
        if (homepageDto == null || encounterId == null) {
            return;
        }
        // 回落优先首页已存 dscg（与 Encounter.endTime 同源冗余）；有出院嘱计划时间则覆盖
        LocalDateTime businessDscg =
                businessDischargeTimeResolver.resolve(encounterId, homepageDto.getDscgTime());
        if (businessDscg != null) {
            homepageDto.setDscgTime(businessDscg);
        }
        Integer iptDays = InpatientStayDaysCalculator.calcDischargedStayDays(
                homepageDto.getAdmTime(), homepageDto.getDscgTime());
        if (iptDays == null) {
            iptDays = InpatientStayDaysCalculator.calcDisplayStayDays(
                    homepageDto.getAdmTime(), homepageDto.getDscgTime());
        }
        if (iptDays != null) {
            homepageDto.setIptDays(iptDays);
        }
    }

    /**
     * 首页 DTO 费用快照叠加：总额/自付/分项写入 {@code fees}。
     *
     * <p>只读首页实体已落库快照；调用关系：loadPage / saveHomepage / refreshAutoFill / PDF 预览。
     * 目录病案结算类型变更后须点「重新统计」才会变。</p>
     *
     * @param homepageDto 首页 DTO；可空
     * @param homepage    首页实体（含费用快照列）；可空则跳过
     */
    private void overlayFeesOnHomepageDto(HomepageDto homepageDto, CaseRecordHomepage homepage) {
        // 无 DTO：无法回填
        if (homepageDto == null) {
            return;
        }
        FeeSummarySnapshot fee = caseRecordHomepageDomainService.readFeeSnapshot(homepage);
        Map<String, BigDecimal> fees = new LinkedHashMap<>();
        // 有快照时写入 fees Map
        if (fee != null) {
            if (fee.getMedfeeSumamt() != null) {
                fees.put(MrmsConstants.EXT_MEDFEE_SUMAMT, fee.getMedfeeSumamt());
            }
            if (fee.getSelfpayAmt() != null) {
                fees.put(MrmsConstants.EXT_SELFPAY_AMT, fee.getSelfpayAmt());
            }
            Map<String, BigDecimal> items = fee.getFeeItems();
            if (items != null) {
                for (Map.Entry<String, BigDecimal> entry : items.entrySet()) {
                    if (entry.getKey() == null || entry.getValue() == null) {
                        continue;
                    }
                    fees.put(entry.getKey(), entry.getValue());
                }
            }
        }
        homepageDto.setFees(fees);
    }

    /**
     * 打开页是否软刷 HIS 分区：医生可编辑态（DRAFT）且首页未冻结。
     *
     * @param record   病案主档
     * @param homepage 首页快照
     * @return true 表示应合并 all 分区（费用由 loadPage 末尾 refreshFeeSnapshot 单独覆盖）
     */
    private boolean shouldSoftRefreshHisOnOpen(CaseRecord record, CaseRecordHomepage homepage) {
        // 无首页或已冻结：只读库内快照
        if (homepage == null || Boolean.TRUE.equals(homepage.getFrozen())) {
            return false;
        }
        CaseRecordStatus status = record.getStatusEnum();
        // 仅草稿允许打开时写回自动取值字段
        return status == CaseRecordStatus.DRAFT;
    }

    /**
     * 打开页是否强制软刷诊断分区：无行，或有行但诊断编码全空时回填。
     *
     * <p>无行时也要 force：上方 {@code all}+force=false 对 {@code diagnoses=manual} 空壳会跳过子表，
     * 须再 force 一次才能带入 HIS。已有有效编码则 false，禁止打开页再整表替换叠行。</p>
     *
     * @param caseRecordId 病案主键
     * @return true 表示应合并 diagnosis 分区（force）
     */
    private boolean shouldSoftRefreshDiagnosisOnOpen(Long caseRecordId) {
        List<HomepageDiagnosis> diagnoses =
                caseRecordHomepageDomainService.listDiagnoses(caseRecordId);
        if (diagnoses == null || diagnoses.isEmpty()) {
            return true;
        }
        for (HomepageDiagnosis diagnosis : diagnoses) {
            if (diagnosis == null) {
                continue;
            }
            String code = diagnosis.getDiagCode();
            // 任一有效编码：打开页禁止再 force 整表替换
            if (code != null && !code.isBlank()) {
                return false;
            }
        }
        return true;
    }

    /**
     * 打开页是否强制软刷手术分区：无行或编码/名称皆空时回填。
     *
     * <p>与诊断空壳同口径；避免空 {@code procedures} 误标 manual 后挡住护士执行完成术式带入。</p>
     *
     * @param caseRecordId 病案主键
     * @return true 表示应合并 procedure 分区（force）
     */
    private boolean shouldSoftRefreshProcedureOnOpen(Long caseRecordId) {
        List<HomepageProcedure> procedures =
                caseRecordHomepageDomainService.listProcedures(caseRecordId);
        // 无行：打开即强制带入净态已完成术式（含关联 AA 抬头）
        if (procedures == null || procedures.isEmpty()) {
            return true;
        }
        for (HomepageProcedure procedure : procedures) {
            // 空行忽略，继续看是否全是空壳
            if (procedure == null) {
                continue;
            }
            // 有手术编码或名称即视为已有内容，不强制覆盖（人工录入或历史带入）
            String code = procedure.getOprnOprtCode();
            String name = procedure.getOprnOprtName();
            if ((code != null && !code.isBlank()) || (name != null && !name.isBlank())) {
                return false;
            }
        }
        // 有行但编码/名称皆空：与诊断空壳同口径，强制回填
        return true;
    }

    /**
     * 保存首页标量与诊断/手术子表（AS-MRMS-HP-001 IF-MRMS-HP-PR-04）。
     *
     * <p>无 {@code caseRecordId} 时须有 {@code encounterId}，先 bootstrap 再保存。
     * 仍整页落库；{@code saveSection} 仅分流保存期校验（诊断/手术/住院信息按章）。
     * 人口学回写主档<strong>仅</strong>住院信息章/顶栏 all（BR-MRMS-HP-DEMO-002）；诊断/手术等章不回写人口学。</p>
     *
     * @param request 保存请求
     * @return 保存后的首页 DTO
     */
    @Transactional(rollbackFor = Exception.class)
    public HomepageDto saveHomepage(SaveHomepageRequest request) {
        // Gate：无主档主键时必须带就诊主键以便建档
        if (request.getCaseRecordId() == null) {
            // 业务分支：缺就诊主键则无法幂等建档
            if (request.getEncounterId() == null) {
                throw new ValidationException("病案主档主键为空时就诊主键不能为空");
            }
            // Cmd：首次保存前幂等建档，把得到的 id 写入请求再走保存
            Long bootstrappedId = this.bootstrapByEncounterId(request.getEncounterId());
            request.setCaseRecordId(bootstrappedId);
        }
        // Pre：分章保存只开对应校验；顶栏保存/空章=诊断+手术+住院信息
        boolean checkDiagnosis = this.isHomepageSaveCheckDiagnosis(request.getSaveSection());
        boolean checkProcedure = this.isHomepageSaveCheckProcedure(request.getSaveSection());
        boolean checkInpatient = this.isHomepageSaveCheckInpatient(request.getSaveSection());
        // Gate：质控日期不得早于出院日（两侧皆填才校；住院信息章另含完整 INP-001）
        this.assertQltctrlDateNotBeforeDischargeForSave(request);
        // Gate：住院信息章/全量：Wave1+4101A 首页同源必填（BR-MRMS-HP-INP-001）
        if (checkInpatient) {
            this.assertInpatientFillForSave(request);
        }
        // Gate：手术章/全量：主手术标志至多一条，避免 4401 main_oprn_flag 歧义
        if (checkProcedure) {
            this.assertAtMostOneMainProcedure(request.getProcedures());
            // Gate：手术/麻醉时间须落在入院～出院，且麻醉起止有序（BR-MRMS-HP-PR-007/008）
            this.assertProcedureTimesWithinStay(request);
        }
        // Gate：按章业务必填诊断/手术；附页等章两侧均关
        this.assertHomepageBusinessFillForSave(request, checkDiagnosis, checkProcedure);
        Long operatorId = operatorResolver.requireOperatorId();
        // Pre：HTTP 请求转领域保存命令
        // Cmd：领域校验可编辑态并持久化首页与子表
        CaseRecordHomepage homepage = caseRecordDomainService.saveHomepage(
                homepageMapper.toSaveCommand(request, operatorId));
        // Asm：重新加载子表并映射出参（带就诊诊断来源提示，区分国临/医保同码）
        CaseRecord record = caseRecordDomainService.requireById(request.getCaseRecordId());
        // Cmd：仅住院信息章/顶栏 all 回写人口学；其它章保存不得挤主档
        if (checkInpatient) {
            homepagePatientDemographicsSyncSupport.syncFromSavedHomepage(
                    record.getPatientId(), homepage, request.getDirtyFields());
        }
        HomepageDto dto = homepageMapper.toDto(
                homepage,
                caseRecordHomepageDomainService.listDiagnoses(request.getCaseRecordId()),
                caseRecordHomepageDomainService.listProcedures(request.getCaseRecordId()),
                caseRecordHomepageDomainService.listIcus(request.getCaseRecordId()),
                caseRecordHomepageDomainService.listBlds(request.getCaseRecordId()),
                record.getEncounterId());
        // Asm：回传主档病案号（建档已发号，顶栏展示）
        dto.setMedcasno(record.getMedcasno());
        // Asm：保存不重统费用；无快照则补种，保证 fees 与落库一致（全量覆盖留给 loadPage / 重新统计）
        homepage = caseRecordHomepageDomainService.ensureFeeSnapshotSeeded(
                record, homepage, operatorId);
        this.overlayFeesOnHomepageDto(dto, homepage);
        // Asm：回填中医信息开关（与 loadPage 同口径）
        this.overlayTcmInfoEnabledOnHomepageDto(dto);
        return dto;
    }

    /**
     * 保存期：质控日期不得早于出院日期（**BR-MRMS-HP-QLT-001**）。
     *
     * <p>权威规则在 {@link CaseRecordHomepage#assertQltctrlDateNotBeforeDischarge}；
     * 用请求标量构造探针，避免未落库实体缺字段。
     * 任意章保存均校（两侧皆填才触发）；住院信息章完整 INP-001 另走
     * {@link #assertInpatientFillForSave}。</p>
     *
     * @param request 保存请求
     */
    private void assertQltctrlDateNotBeforeDischargeForSave(SaveHomepageRequest request) {
        // Gate：无请求体则跳过
        if (request == null) {
            return;
        }
        CaseRecordHomepage probe = new CaseRecordHomepage();
        probe.setQltctrlDate(request.getQltctrlDate());
        probe.setDscgTime(request.getDscgTime());
        probe.assertQltctrlDateNotBeforeDischarge();
    }

    /**
     * 保存期：住院信息章必填（**BR-MRMS-HP-INP-001**）。
     *
     * <p>权威规则在 {@link CaseRecordHomepage#assertInpatientFillForSave}；
     * 用请求标量构造探针（页面回显值应由前端原样传入）。含 Wave1 身份/入出院/离院/医师，
     * 以及 4101A 会拒的国籍/职业/<strong>婚姻</strong>/护理四天/联系人条件必填。
     * 出院时间/离院方式仅当出院医嘱已校对（或办理出院后轨）才强制；开立未校对不拦。
     * 探针须逐字段拷贝请求（含 {@code mrgStasCode}），漏拷会导致前端已选婚姻仍报「婚姻不能为空」。</p>
     *
     * @param request 保存请求；null 时跳过
     */
    private void assertInpatientFillForSave(SaveHomepageRequest request) {
        // Gate：无请求体则跳过（调用方已保证有体；防御空指针）
        if (request == null) {
            return;
        }
        Long encounterId = request.getEncounterId();
        // Pre：已有主档时用主档就诊主键判定出院嘱校对态
        if (request.getCaseRecordId() != null) {
            CaseRecord existing = caseRecordDomainService.requireById(request.getCaseRecordId());
            encounterId = existing.getEncounterId();
        }
        // Gate：是否强制出院时间/离院方式（已校对出院嘱或办理出院后轨）
        boolean requireDischargeProcessFields = this.resolveRequireDischargeProcessFields(encounterId);
        CaseRecordHomepage probe = new CaseRecordHomepage();
        // Pre：身份（Wave1）
        probe.setPsnName(request.getPsnName());
        probe.setGendCode(request.getGendCode());
        probe.setBrdy(request.getBrdy());
        probe.setCertno(request.getCertno());
        // Pre：入出院过程（含入院途径，与上传 adm_way 同拦）
        probe.setIptNo(request.getIptNo());
        probe.setAdmWayCode(request.getAdmWayCode());
        probe.setAdmCatyCode(request.getAdmCatyCode());
        probe.setAdmCatyName(request.getAdmCatyName());
        probe.setAdmTime(request.getAdmTime());
        probe.setDscgCatyCode(request.getDscgCatyCode());
        probe.setDscgCatyName(request.getDscgCatyName());
        probe.setDscgTime(request.getDscgTime());
        probe.setIptDays(request.getIptDays());
        probe.setDscgWayCode(request.getDscgWayCode());
        // Pre：医护签名栏
        probe.setChfdrName(request.getChfdrName());
        probe.setAtddrName(request.getAtddrName());
        probe.setIptDrName(request.getIptDrName());
        // Pre：4101A 首页同源——国籍/职业/婚姻/护理四天/联系人条件（婚姻不可漏拷）
        probe.setNtlyCode(request.getNtlyCode());
        probe.setPrfsCode(request.getPrfsCode());
        probe.setMrgStasCode(request.getMrgStasCode());
        probe.setSpgaNurscareDays(request.getSpgaNurscareDays());
        probe.setLv1NurscareDays(request.getLv1NurscareDays());
        probe.setScdNurscareDays(request.getScdNurscareDays());
        probe.setLv3NurscareDays(request.getLv3NurscareDays());
        probe.setConerName(request.getConerName());
        probe.setConerRltsCode(request.getConerRltsCode());
        probe.setConerAddr(request.getConerAddr());
        probe.setConerTel(request.getConerTel());
        // Pre：质控日（INP 内嵌 QLT-001）
        probe.setQltctrlDate(request.getQltctrlDate());
        // Gate：领域汇总抛业务异常（文案与前端 homepage-validate 对齐）
        probe.assertInpatientFillForSave(requireDischargeProcessFields);
    }

    /**
     * 保存期是否强制出院时间/离院方式。
     *
     * <p>已校对（{@code VERIFIED}/{@code COMPLETED}）出院嘱才拦；开立签发 {@code ACTIVE} 未校对不拦。
     * 办理出院后轨（{@code PENDING}/{@code COMPLETED}/{@code DISCHARGED}）兜底仍拦，防嘱态异常漏检。</p>
     *
     * @param encounterId 就诊主键；可空则不强制
     * @return 须校出院过程字段时为 true
     */
    private boolean resolveRequireDischargeProcessFields(Long encounterId) {
        // Gate：无就诊无法判定校对态，不拦出院过程字段（避免误伤建档前）
        if (encounterId == null) {
            return false;
        }
        // 权威：护士已校对出院医嘱（不含 ACTIVE 开立未校对）
        if (serviceRequestQueryService.hasVerifiedDischargeAdvice(encounterId)) {
            return true;
        }
        // 兜底：已办理出院及之后轨仍须有出院时间/离院方式
        String encounterStatus = this.resolveEncounterStatusCode(encounterId);
        if (encounterStatus == null) {
            return false;
        }
        if (EncounterStatus.PENDING.getCode().equals(encounterStatus)) {
            return true;
        }
        if (EncounterStatus.COMPLETED.getCode().equals(encounterStatus)) {
            return true;
        }
        if (EncounterStatus.DISCHARGED.getCode().equals(encounterStatus)) {
            return true;
        }
        return false;
    }

    /**
     * 保存期业务必填：按章开关诊断/手术（不含住院信息/附页标量）。
     *
     * <p>权威规则在 {@link CaseRecordHomepage#assertBusinessFillForSave}；就诊态取住院上下文
     * {@code statusEnum}，命中 {@link MrmsConstants#ENCOUNTER_STATUSES_REQUIRE_DISCHARGE_DIAG} 时强制出院主诊。
     * 提交归档全量必填见领域 {@code assertReadyToSubmit}。</p>
     *
     * @param request         保存请求
     * @param checkDiagnosis  是否校诊断章
     * @param checkProcedure  是否校手术章
     */
    private void assertHomepageBusinessFillForSave(
            SaveHomepageRequest request, boolean checkDiagnosis, boolean checkProcedure) {
        // 住院信息等章：不跑诊断/手术必填
        if (!checkDiagnosis && !checkProcedure) {
            return;
        }
        Long caseRecordId = request.getCaseRecordId();
        Long encounterId = request.getEncounterId();
        // Pre：已有主档时用主档就诊主键解析出院轨；新建档用请求就诊主键
        if (caseRecordId != null) {
            CaseRecord existing = caseRecordDomainService.requireById(caseRecordId);
            encounterId = existing.getEncounterId();
        }
        String encounterStatus = this.resolveEncounterStatusCode(encounterId);
        boolean requireDischargeMain =
                encounterStatus != null
                        && MrmsConstants.ENCOUNTER_STATUSES_REQUIRE_DISCHARGE_DIAG.contains(
                                encounterStatus);
        List<HomepageDiagnosis> diagnoses = homepageMapper.toDiagnosisEntities(request.getDiagnoses());
        List<HomepageProcedure> procedures = homepageMapper.toProcedureEntities(request.getProcedures());
        // 用请求门急诊标量构造临时首页实体跑规则（不落库）
        CaseRecordHomepage probe = new CaseRecordHomepage();
        probe.setOtpWmDise(request.getOtpWmDise());
        probe.setWmDiseCode(request.getWmDiseCode());
        probe.setOtpTcmDise(request.getOtpTcmDise());
        probe.setTcmDiseCode(request.getTcmDiseCode());
        probe.assertBusinessFillForSave(
                diagnoses, procedures, requireDischargeMain, checkDiagnosis, checkProcedure);
    }

    /**
     * 是否校诊断章：空/all/diagnosis 为 true。
     *
     * @param saveSection 保存章；可空
     * @return 是否校诊断
     */
    private boolean isHomepageSaveCheckDiagnosis(String saveSection) {
        String section = trimToNull(saveSection);
        // 顶栏保存或未传章：诊断+手术全校
        if (section == null || "all".equals(section)) {
            return true;
        }
        return "diagnosis".equals(section);
    }

    /**
     * 是否校手术章：空/all/procedure 为 true。
     *
     * @param saveSection 保存章；可空
     * @return 是否校手术
     */
    private boolean isHomepageSaveCheckProcedure(String saveSection) {
        String section = trimToNull(saveSection);
        if (section == null || "all".equals(section)) {
            return true;
        }
        return "procedure".equals(section);
    }

    /**
     * 是否校住院信息章：空/all/inpatient 为 true。
     *
     * @param saveSection 保存章；可空
     * @return 是否校住院信息 Wave1+4101A 同源必填
     */
    private boolean isHomepageSaveCheckInpatient(String saveSection) {
        String section = trimToNull(saveSection);
        // 顶栏保存或未传章：与诊断手术一并校住院信息，避免顶栏保存仍拖到上传才爆
        if (section == null || "all".equals(section)) {
            return true;
        }
        return "inpatient".equals(section);
    }

    /**
     * 解析住院就诊状态 code；无就诊或上下文不可见时返回 null（不强制出院主诊）。
     *
     * @param encounterId 就诊主键；可空
     * @return {@code EncounterStatus} code 或 null
     */
    private String resolveEncounterStatusCode(Long encounterId) {
        if (encounterId == null) {
            return null;
        }
        InpatientEncounterContextQueryModel context =
                encounterContextReader.getInpatientContextByEncounterId(encounterId).orElse(null);
        if (context == null) {
            return null;
        }
        return trimToNull(context.getStatusEnum());
    }

    /**
     * 校验手术行主手术标志至多一条（AS-MRMS-HP-001 EX-MRMS-HP-PR-203）。
     *
     * @param procedures 手术行；可空
     */
    private void assertAtMostOneMainProcedure(List<ProcedureLineDto> procedures) {
        // 无手术行无需校验主手术个数
        if (procedures == null || procedures.isEmpty()) {
            return;
        }
        int mainCount = 0;
        for (ProcedureLineDto line : procedures) {
            // 跳过空槽，避免 NPE
            if (line == null) {
                continue;
            }
            // 业务分支：main_oprn_flag=1 计为主手术
            if ("1".equals(trimToNull(line.getMainOprnFlag()))) {
                mainCount++;
            }
        }
        // 超过一条主手术则拒绝保存
        if (mainCount > 1) {
            throw new BusinessException(
                    MrmsErrorCodes.HOMEPAGE_PROCEDURE_MAIN_DUPLICATE, "请保留一条主手术");
        }
    }

    /**
     * 校验首页手术/麻醉业务时间相对入院～出院及起止有序（BR-MRMS-HP-PR-007/008）。
     *
     * <p>边界取本次保存请求的 {@code admTime}/{@code dscgTime}（与表单同批，避免旧库窗误拦）。
     * 手术时间优先 {@code oprnTime}，空则用 {@code oprnDate} 当日 00:00；麻醉起止两端皆填时结束不得早于开始。</p>
     *
     * @param request 保存请求（含手术行与入出院）
     */
    private void assertProcedureTimesWithinStay(SaveHomepageRequest request) {
        List<ProcedureLineDto> procedures = request.getProcedures();
        // 无手术子表本次不改则跳过
        if (procedures == null || procedures.isEmpty()) {
            return;
        }
        LocalDateTime admissionTime = request.getAdmTime();
        LocalDateTime dischargeTime = request.getDscgTime();
        for (ProcedureLineDto line : procedures) {
            // 跳过空槽
            if (line == null) {
                continue;
            }
            LocalDateTime surgeryTime = line.getOprnTime();
            // 仅有手术日期无时分时，按当日零点参与入院～出院日窗校验
            if (surgeryTime == null && line.getOprnDate() != null) {
                surgeryTime = line.getOprnDate().atStartOfDay();
            }
            String surgeryOutside = EncounterStayTimeBoundsUtil.messageIfOutsideStay(
                surgeryTime, admissionTime, dischargeTime, "手术时间");
            // 手术时间越窗拒绝保存
            if (surgeryOutside != null) {
                throw new BusinessException(
                    MrmsErrorCodes.HOMEPAGE_PROCEDURE_TIME_OUTSIDE_STAY, surgeryOutside);
            }
            String anstStartOutside = EncounterStayTimeBoundsUtil.messageIfOutsideStay(
                line.getAnstStartTime(), admissionTime, dischargeTime, "麻醉开始时间");
            // 麻醉开始越窗拒绝
            if (anstStartOutside != null) {
                throw new BusinessException(
                    MrmsErrorCodes.HOMEPAGE_PROCEDURE_TIME_OUTSIDE_STAY, anstStartOutside);
            }
            String anstEndOutside = EncounterStayTimeBoundsUtil.messageIfOutsideStay(
                line.getAnstEndTime(), admissionTime, dischargeTime, "麻醉结束时间");
            // 麻醉结束越窗拒绝
            if (anstEndOutside != null) {
                throw new BusinessException(
                    MrmsErrorCodes.HOMEPAGE_PROCEDURE_TIME_OUTSIDE_STAY, anstEndOutside);
            }
            String inverted = EncounterStayTimeBoundsUtil.messageIfRangeInverted(
                line.getAnstStartTime(),
                line.getAnstEndTime(),
                "麻醉开始时间",
                "麻醉结束时间");
            // 麻醉结束早于开始拒绝
            if (inverted != null) {
                throw new BusinessException(MrmsErrorCodes.HOMEPAGE_ANESTHESIA_TIME_RANGE, inverted);
            }
        }
    }

    /**
     * 按选定段从 HIS 刷新自动取值字段。
     *
     * @param request 刷新段列表与是否强制覆盖
     * @return 刷新后的首页 DTO
     */
    @Transactional(rollbackFor = Exception.class)
    public HomepageDto refreshAutoFill(RefreshAutoFillRequest request) {
        // Gate：病案主键与刷新段非空
        if (request.getCaseRecordId() == null) {
            throw new ValidationException("病案主档主键不能为空");
        }
        if (request.getSections() == null || request.getSections().isEmpty()) {
            // 未指定刷新段则无法合并 HIS 快照
            throw new ValidationException("刷新段不能为空");
        }
        CaseRecord record = caseRecordDomainService.requireById(request.getCaseRecordId());
        // 仅「重新统计费用」：按当前目录结算类型重算并落库快照
        if (this.isFeeOnlySections(request.getSections())) {
            Long operatorId = operatorResolver.requireOperatorId();
            CaseRecordHomepage homepage = caseRecordHomepageDomainService.ensureHomepage(
                    record.getId(),
                    record.getTenantId(),
                    operatorId);
            // Cmd：覆盖费用快照列
            homepage = caseRecordHomepageDomainService.refreshFeeSnapshot(record, homepage, operatorId);
            HomepageDto feeOnlyDto = homepageMapper.toDto(
                    homepage,
                    caseRecordHomepageDomainService.listDiagnoses(request.getCaseRecordId()),
                    caseRecordHomepageDomainService.listProcedures(request.getCaseRecordId()),
                    caseRecordHomepageDomainService.listIcus(request.getCaseRecordId()),
                    caseRecordHomepageDomainService.listBlds(request.getCaseRecordId()),
                    record.getEncounterId());
            this.overlayFeesOnHomepageDto(feeOnlyDto, homepage);
            this.overlayTcmInfoEnabledOnHomepageDto(feeOnlyDto);
            return feeOnlyDto;
        }
        // Pre：组装刷新命令
        RefreshAutoFillCommand command = new RefreshAutoFillCommand();
        command.setCaseRecordId(request.getCaseRecordId());
        command.setSections(request.getSections());
        command.setForceOverwrite(request.isForceOverwrite());
        command.setOperatorId(operatorResolver.requireOperatorId());
        // Cmd：领域合并 HIS 快照写回首页（含 fee 分区时落库费用快照）
        CaseRecordHomepage homepage = caseRecordDomainService.refreshAutoFill(command);
        // Asm：映射出参（带就诊诊断来源提示）
        HomepageDto dto = homepageMapper.toDto(
                homepage,
                caseRecordHomepageDomainService.listDiagnoses(request.getCaseRecordId()),
                caseRecordHomepageDomainService.listProcedures(request.getCaseRecordId()),
                caseRecordHomepageDomainService.listIcus(request.getCaseRecordId()),
                caseRecordHomepageDomainService.listBlds(request.getCaseRecordId()),
                record.getEncounterId());
        // Asm：叠加费用快照（本节未含 fee 时也不现查覆盖）
        this.overlayFeesOnHomepageDto(dto, homepage);
        this.overlayTcmInfoEnabledOnHomepageDto(dto);
        return dto;
    }

    /**
     * 是否仅为费用重新统计（sections 仅含 fee，不含 all/其它写库分区）。
     *
     * @param sections 刷新段
     * @return true 表示只重算费用快照并落库
     */
    private boolean isFeeOnlySections(List<String> sections) {
        if (sections == null || sections.isEmpty()) {
            return false;
        }
        boolean sawFee = false;
        for (String section : sections) {
            if (section == null) {
                continue;
            }
            String code = section.trim();
            if (code.isEmpty()) {
                continue;
            }
            // all 会带其它写库分区，不能走纯费用短路
            if ("all".equals(code)) {
                return false;
            }
            if ("fee".equals(code)) {
                sawFee = true;
                continue;
            }
            // 出现任意非 fee 段则需走领域合并
            return false;
        }
        return sawFee;
    }

    /**
     * 住院医师提交首页至病案室（DRAFT → PENDING_ARCHIVE；历史口径曾称 submitted）。
     *
     * @param request 提交请求
     * @return 提交后主档详情
     */
    @Transactional(rollbackFor = Exception.class)
    public CaseRecordDetailDto submit(SubmitHomepageRequest request) {
        // Gate：病案主键必填
        if (request.getCaseRecordId() == null) {
            throw new ValidationException("病案主档主键不能为空");
        }
        // Gate：开过手术嘱托须在手术章有有效行
        this.assertSurgeryEntrustHasHomepageProcedure(request.getCaseRecordId());
        // Pre：组装提交命令
        SubmitCaseRecordCommand command = new SubmitCaseRecordCommand();
        command.setCaseRecordId(request.getCaseRecordId());
        command.setOperatorId(operatorResolver.requireOperatorId());
        // Cmd：领域校验首页完整性并迁移状态
        CaseRecord record = caseRecordDomainService.submit(command);
        // Asm：映射主档详情
        return caseRecordDetailMapper.toDetail(record);
    }

    /**
     * 病案室接收（已拆出：主档不再走收案态）。
     *
     * @param request 接收请求
     * @return 不返回
     */
    @Transactional(rollbackFor = Exception.class)
    public CaseRecordDetailDto receive(ReceiveHomepageRequest request) {
        throw new ValidationException("收案流转已从主档拆出；请使用归档审批（待归档→已归档）");
    }

    /**
     * 病案室退回（已拆出：归档驳回请用 rejectArchive）。
     *
     * @param request 含退回原因
     * @return 不返回
     */
    @Transactional(rollbackFor = Exception.class)
    public CaseRecordDetailDto returnToDoctor(ReturnToDoctorRequest request) {
        throw new ValidationException("退回流转已从主档拆出；归档驳回请走归档审批驳回");
    }

    /**
     * 组装住院就诊列表查询：关键字、诊断快照、出院态/结算态并集、可选入院/出院日闭区间。
     *
     * <p>不设 {@code doctorStationQueue}，避免仅剩在科队列。出院态与结算态经登记状态码
     * 求交集后下推 {@code registrationListStatuses}/{@code statusEnumIn}。
     * 入院日起止 → {@code admissionDateFrom}/{@code admissionDateTo}；
     * 出院日起止 → {@code dischargeDateFrom}/{@code dischargeDateTo}。</p>
     *
     * @param request 列表检索请求
     * @return 住院就诊分页查询
     */
    private InpatientEncounterPageQuery buildInpatientListQuery(QueryCaseRecordListRequest request) {
        InpatientEncounterPageQuery query = new InpatientEncounterPageQuery();
        query.setPageNo(request.getPageNo());
        query.setPageSize(request.getPageSize());
        query.setKeyword(request.getKeyword());
        query.setIncludeDiagnosisSnapshot(Boolean.TRUE);
        List<String> registrationStatuses = this.resolveRegistrationListStatuses(request.getDischargedCode());
        // Pre：与「是否结算」筛选求交，避免已结算患者仍被未结算口径漏掉
        registrationStatuses = this.intersectWithSettledFilter(registrationStatuses, request.getSettledCode());
        query.setRegistrationListStatuses(registrationStatuses);
        query.setStatusEnumIn(this.toEncounterStatusCodes(registrationStatuses));
        // 入院日闭区间 → startTime
        if (request.getAdmFrom() != null) {
            query.setAdmissionDateFrom(request.getAdmFrom());
        }
        if (request.getAdmTo() != null) {
            query.setAdmissionDateTo(request.getAdmTo());
        }
        // 出院日闭区间 → endTime（在院无出院时间不命中）
        if (request.getDscgFrom() != null) {
            query.setDischargeDateFrom(request.getDscgFrom());
        }
        if (request.getDscgTo() != null) {
            query.setDischargeDateTo(request.getDscgTo());
        }
        return query;
    }

    /**
     * 按出院标记解析登记列表状态码并集（映射到就诊 status_enum）。
     *
     * @param dischargedCode {@code "0"}/ {@code "1"}/空
     * @return 登记列表状态码列表
     */
    private List<String> resolveRegistrationListStatuses(String dischargedCode) {
        String code = trimToNull(dischargedCode);
        // 未出院：在科/暂离/待结算
        if (MrmsConstants.LIST_FLAG_NO.equals(code)) {
            return Arrays.asList(
                    InpatientRegistrationConstants.LIST_STATUS_ADMITTED,
                    InpatientRegistrationConstants.LIST_STATUS_ON_HOLD,
                    InpatientRegistrationConstants.LIST_STATUS_PENDING);
        }
        // 已出院：已结算待清床/已出院
        if (MrmsConstants.LIST_FLAG_YES.equals(code)) {
            return Arrays.asList(
                    InpatientRegistrationConstants.LIST_STATUS_COMPLETED,
                    InpatientRegistrationConstants.LIST_STATUS_DISCHARGED);
        }
        // 全部：入院后可见态（含待入科）+ 出院态，排除取消/错误录入
        return Arrays.asList(
                InpatientRegistrationConstants.LIST_STATUS_WAIT_ADMISSION,
                InpatientRegistrationConstants.LIST_STATUS_ADMITTED,
                InpatientRegistrationConstants.LIST_STATUS_ON_HOLD,
                InpatientRegistrationConstants.LIST_STATUS_PENDING,
                InpatientRegistrationConstants.LIST_STATUS_COMPLETED,
                InpatientRegistrationConstants.LIST_STATUS_DISCHARGED);
    }

    /**
     * 将出院态并集与「是否结算」筛选求交；未传结算筛选时原样返回。
     *
     * @param registrationStatuses 出院态解析结果
     * @param settledCode          {@code "0"}/ {@code "1"}/空
     * @return 交集后的登记状态码；矛盾条件时可能为空列表
     */
    private List<String> intersectWithSettledFilter(List<String> registrationStatuses, String settledCode) {
        List<String> settledStatuses = this.resolveSettledRegistrationStatuses(settledCode);
        // 未筛选结算：不收窄出院态并集
        if (settledStatuses == null) {
            return registrationStatuses;
        }
        List<String> intersected = new ArrayList<>();
        // 只保留同时满足出院筛选与结算筛选的状态
        for (String status : registrationStatuses) {
            if (settledStatuses.contains(status)) {
                intersected.add(status);
            }
        }
        return intersected;
    }

    /**
     * 按结算标记解析登记列表状态码（与护士站「已结算」口径一致）。
     *
     * @param settledCode {@code "0"}/ {@code "1"}/空
     * @return 结算相关状态码；空表示不下推结算过滤
     */
    private List<String> resolveSettledRegistrationStatuses(String settledCode) {
        String code = trimToNull(settledCode);
        // 已结算：COMPLETED（待清床）+ DISCHARGED（已离院）
        if (MrmsConstants.LIST_FLAG_YES.equals(code)) {
            return Arrays.asList(
                    InpatientRegistrationConstants.LIST_STATUS_COMPLETED,
                    InpatientRegistrationConstants.LIST_STATUS_DISCHARGED);
        }
        // 未结算：在院轨至待结算（不含已结）
        if (MrmsConstants.LIST_FLAG_NO.equals(code)) {
            return Arrays.asList(
                    InpatientRegistrationConstants.LIST_STATUS_WAIT_ADMISSION,
                    InpatientRegistrationConstants.LIST_STATUS_ADMITTED,
                    InpatientRegistrationConstants.LIST_STATUS_ON_HOLD,
                    InpatientRegistrationConstants.LIST_STATUS_PENDING);
        }
        return null;
    }

    /**
     * 登记列表状态码 → 就诊 {@link com.zxplat.domain.share.enums.EncounterStatus#getCode()} 集合（供 statusEnumIn）。
     *
     * @param registrationStatuses 登记列表状态码
     * @return 就诊状态 code 列表
     */
    private List<String> toEncounterStatusCodes(List<String> registrationStatuses) {
        List<String> codes = new ArrayList<>(registrationStatuses.size());
        for (String listStatus : registrationStatuses) {
            String encounterStatus = InpatientRegistrationConstants.toEncounterStatusCode(listStatus);
            if (encounterStatus != null) {
                codes.add(encounterStatus);
            }
        }
        return codes;
    }

    /**
     * 费用性质展示：合同名（省/市医保等）+ 险种类别（职工医保/居民医保）。
     *
     * <p>示例：{@code 市医保·职工医保}；仅合同或仅险种时返回单段；皆空返回 {@code null}。</p>
     *
     * @param contractDisplay 合同展示名
     * @param insutype        险种码（310/390/340）
     * @return 拼接文案；皆空为 null
     */
    private static String composeInsuranceTypeText(String contractDisplay, String insutype) {
        String contract = trimToNull(contractDisplay);
        String shortType = toInsutypeShortLabel(insutype);
        // 无合同（如自费）时仅展示险种短标；皆空则列表列显示 —
        if (contract == null) {
            return shortType;
        }
        // 有合同无险种：只展示合同名（与护士站卡片同口径）
        if (shortType == null) {
            return contract;
        }
        return contract + "·" + shortType;
    }

    /**
     * 险种类别：与前端 {@code formatInsutypeCashierLabel} 同口径（310→职工医保，390→居民医保，340→离休）。
     *
     * @param insutype 险种码
     * @return 短标；未知码返回 null（不拼原始码）
     */
    private static String toInsutypeShortLabel(String insutype) {
        String code = trimToNull(insutype);
        if (code == null) {
            return null;
        }
        // 职工基本医疗保险
        if ("310".equals(code)) {
            return "职工医保";
        }
        // 城乡居民基本医疗保险
        if ("390".equals(code)) {
            return "居民医保";
        }
        // 离休人员医疗保障
        if ("340".equals(code)) {
            return "离休";
        }
        return null;
    }

    /**
     * 本页内存过滤入院科室名与主治医师（底层 InpatientEncounterPageQuery 无对应字段）。
     *
     * @param ctx             就诊上下文
     * @param deptFilter      入院科室名精确匹配；空不过滤
     * @param attendingFilter 主治医师主键；空不过滤
     * @return true 表示保留本行
     */
    private boolean matchesDeptAndAttending(
            InpatientEncounterContextQueryModel ctx, String deptFilter, Long attendingFilter) {
        if (deptFilter != null) {
            String orgName = ctx.getOrganizationName();
            // 科室名不匹配则剔除本行
            if (orgName == null || !deptFilter.equals(orgName)) {
                return false;
            }
        }
        if (attendingFilter != null) {
            // 主治不匹配则剔除本行
            if (!attendingFilter.equals(ctx.getAttendingDoctorId())) {
                return false;
            }
        }
        return true;
    }

    /**
     * 就诊 status_enum → 列表 settledCode（与 {@link CaseRecordListMapper} 同口径）。
     *
     * @param statusEnum 就诊状态 code
     * @return {@code "1"} 已结算 / {@code "0"} 未结算
     */
    private String resolveSettledCodeFromEncounterStatus(String statusEnum) {
        String code = trimToNull(statusEnum);
        if (code == null) {
            return MrmsConstants.LIST_FLAG_NO;
        }
        // 已结算待清床 / 已离院（结过账）
        if (EncounterStatus.COMPLETED.getCode().equals(code)
                || EncounterStatus.DISCHARGED.getCode().equals(code)) {
            return MrmsConstants.LIST_FLAG_YES;
        }
        return MrmsConstants.LIST_FLAG_NO;
    }

    /**
     * 主档分页列表行补齐临床入口字段（patientId/科室/病区/抬头）。
     *
     * <p>上传态筛选走主档分页时，若不回填则前端「更多」报「缺少患者主键」；
     * 门禁字段与就诊路径 {@code fromInpatientContext} 同口径。</p>
     *
     * @param item         列表行 DTO（已由 QueryModel 映射）
     * @param encounterCtx 本页就诊上下文；不可空
     */
    private void fillClinicalFieldsFromEncounterContext(
            CaseRecordListItemDto item, InpatientEncounterContextQueryModel encounterCtx) {
        // 主档已带 patientId 时不覆盖；上下文有值时兜底，避免历史脏档缺 patient_id
        if (item.getPatientId() == null && encounterCtx.getPatientId() != null) {
            item.setPatientId(encounterCtx.getPatientId());
        }
        item.setOrganizationId(encounterCtx.getOrganizationId());
        item.setWardId(encounterCtx.getWardId());
        item.setAgeText(encounterCtx.getAgeText());
        item.setBedName(encounterCtx.getBedName());
        item.setWardName(encounterCtx.getWardName());
        // 性别：主档 gend 为空时用就诊上下文补
        if (trimToNull(item.getGendCode()) == null && trimToNull(encounterCtx.getGenderEnum()) != null) {
            item.setGendCode(encounterCtx.getGenderEnum());
        }
    }

    /**
     * 从本页首页入出院诊断投影取入院主诊名称。
     *
     * <p>真源为病案首页 {@code admission_main}（无则领域侧可回落 {@code admission_other}）；
     * 无投影或缺入院侧时返回 null——<strong>禁止</strong>用出院诊断顶上。</p>
     *
     * @param homepageDxByEncounter 本页就诊 → 首页入出院主诊投影
     * @param encounterId           住院就诊主键；可空
     * @return 入院主诊断名称；无则 null
     */
    private String resolveHomepageAdmissionMainDiagName(
            Map<Long, HomepageAdmissionDischargeDiagnosisQueryModel> homepageDxByEncounter,
            Long encounterId) {
        // 无就诊键无法取首页诊断
        if (encounterId == null || homepageDxByEncounter == null || homepageDxByEncounter.isEmpty()) {
            return null;
        }
        HomepageAdmissionDischargeDiagnosisQueryModel homepageDx = homepageDxByEncounter.get(encounterId);
        // 本就诊无首页投影（未建档或两侧皆空）
        if (homepageDx == null) {
            return null;
        }
        return trimToNull(homepageDx.getAdmissionDiagnosisText());
    }

    /**
     * 从本页首页入出院诊断投影取出院主诊名称。
     *
     * <p>真源为病案首页 {@code discharge_main}（无则领域侧可回落 {@code discharge_other}）；
     * 无投影或缺出院侧时返回 null，由调用方保留主档冗余或留空——<strong>禁止</strong>用入院诊断顶上。</p>
     *
     * @param homepageDxByEncounter 本页就诊 → 首页入出院主诊投影
     * @param encounterId           住院就诊主键；可空
     * @return 出院主诊断名称；无则 null
     */
    private String resolveHomepageDischargeMainDiagName(
            Map<Long, HomepageAdmissionDischargeDiagnosisQueryModel> homepageDxByEncounter,
            Long encounterId) {
        // 无就诊键无法取首页诊断
        if (encounterId == null || homepageDxByEncounter == null || homepageDxByEncounter.isEmpty()) {
            return null;
        }
        HomepageAdmissionDischargeDiagnosisQueryModel homepageDx = homepageDxByEncounter.get(encounterId);
        // 本就诊无首页投影（未建档或两侧皆空）
        if (homepageDx == null) {
            return null;
        }
        return trimToNull(homepageDx.getDischargeDiagnosisText());
    }

    /**
     * 列表行回填医保人员编号 / 结算 ID / 契约 / 结算年月（未结算/缺契约时跳过，不阻断列表）。
     *
     * <p>结算年月优先取医保上下文结束日；无则回落列表出院日，供行内 3604–07/4104 直查。</p>
     *
     * @param item 列表行
     */
    /**
     * 列表批量回填 4402 上传态：读 {@code mrms_upload_log} 最新一条，不扩主档列。
     *
     * @param items 本页列表行
     */
    private void fillOrderUploadStatusFromLogs(List<CaseRecordListItemDto> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        List<Long> caseRecordIds = new ArrayList<>();
        for (CaseRecordListItemDto item : items) {
            if (item != null && item.getCaseRecordId() != null) {
                caseRecordIds.add(item.getCaseRecordId());
            }
        }
        if (caseRecordIds.isEmpty()) {
            return;
        }
        Map<Long, String> statusByCase = uploadLogDomainService.mapLatestStatusCodeByCaseRecordIds(
                caseRecordIds, MedcasInfCodes.MEDCAS_ORDER);
        for (CaseRecordListItemDto item : items) {
            if (item == null || item.getCaseRecordId() == null) {
                continue;
            }
            item.setOrderUploadStatusCode(statusByCase.get(item.getCaseRecordId()));
        }
    }

    private void fillListPsnNo(CaseRecordListItemDto item) {
        if (item == null || item.getEncounterId() == null) {
            return;
        }
        try {
            Account ybAccount = accountQueryService.getYbAccount(item.getEncounterId());
            if (ybAccount == null) {
                return;
            }
            String busNo = trimToNull(ybAccount.getContractNo());
            if (busNo == null) {
                return;
            }
            // 有医保账户即可带出契约，供前端签到/查询；上下文可空
            item.setContractBusNo(busNo);
            Optional<InsuranceEncounterContext> ctxOpt =
                    insuranceEncounterLoader.findContext(item.getEncounterId(), busNo);
            if (ctxOpt.isEmpty()) {
                // 无结算上下文：仍可用出院日推算结算年月
                fillListSetlYm(item, null);
                return;
            }
            InsuranceEncounterContext ctx = ctxOpt.get();
            item.setPsnNo(trimToNull(ctx.getPsnNo()));
            item.setSetlId(trimToNull(ctx.getSetlId()));
            fillListSetlYm(item, ctx.getSetlEndDate());
        } catch (Exception ex) {
            // 跳过：列表仍返回上传态与证件号
        }
    }

    /**
     * 列表行写结算年月：优先医保结算结束日，否则出院日；皆无则不写。
     *
     * @param item        列表行
     * @param setlEndDate 医保结算结束日（可空）
     */
    private void fillListSetlYm(CaseRecordListItemDto item, LocalDate setlEndDate) {
        DateTimeFormatter ymFmt = DateTimeFormatter.ofPattern("yyyyMM");
        if (setlEndDate != null) {
            item.setSetlYm(setlEndDate.format(ymFmt));
            return;
        }
        if (item.getDscgTime() != null) {
            item.setSetlYm(item.getDscgTime().format(ymFmt));
        }
    }

    /**
     * 按就诊幂等建档：读住院上下文取 patientId，再 {@code bootstrapIfAbsent}。
     *
     * @param encounterId 住院就诊主键
     * @return 病案主档主键
     */
    private Long bootstrapByEncounterId(Long encounterId) {
        // Pre：就诊须存在且能解析患者，否则无法建档
        InpatientEncounterContextQueryModel context =
                encounterContextReader.getInpatientContextByEncounterId(encounterId).orElse(null);
        if (context == null) {
            throw new ValidationException("住院就诊不存在或不可见");
        }
        if (context.getPatientId() == null) {
            throw new ValidationException("就诊缺少患者主键，无法建档");
        }
        Long tenantId = operatorResolver.requireTenantId();
        Long operatorId = operatorResolver.resolveOperatorIdOrNull();
        // Cmd：幂等建档（新建含 autoFill）
        return caseRecordDomainService.bootstrapIfAbsent(
                tenantId, context.getPatientId(), encounterId, operatorId);
    }

    /**
     * 提交病案首页归档审批：DRAFT → PENDING_ARCHIVE（IF-MRMS-HP-ARC-03）。
     *
     * <p><strong>增量方法</strong>：不修改既有 {@link #submit}/{@link #receive}/{@link #returnToDoctor}。
     * 查询 {@code inpatientCaseAutoSubmitArchiveSwitch} 配合自动提交 Job；手工提交不因开关关闭拒绝。</p>
     *
     * @param request 含 caseRecordId
     * @return 提交后主档详情
     */
    public CaseRecordDetailDto submitArchive(SubmitHomepageArchiveRequest request) {
        // Gate：病案主键必填；读取自动提交开关配合 Job 口径
        boolean autoSubmitEnabled = inpatientCaseAutoSubmitArchiveSettingResolver.isEnabled();
        if (autoSubmitEnabled) {
            log.debug("住院自动提交归档已开启；本次为手工首页提交归档");
        }
        if (request == null || request.getCaseRecordId() == null) {
            throw new ValidationException("病案主档主键不能为空");
        }
        // Gate：开过手术嘱托须在手术章有有效行（无术式码不能自动带入）
        this.assertSurgeryEntrustHasHomepageProcedure(request.getCaseRecordId());
        // Pre：组装提交归档命令
        SubmitCaseRecordCommand command = new SubmitCaseRecordCommand();
        command.setCaseRecordId(request.getCaseRecordId());
        command.setOperatorId(operatorResolver.requireOperatorId());
        // Cmd：权威入口 submitArchive（与旧 submit 委托同源，对外新契约）
        CaseRecord record = caseRecordDomainService.submitArchive(command);
        // Asm：映射主档详情
        return caseRecordDetailMapper.toDetail(record);
    }

    /**
     * 提交归档前：若就诊存在有效手术嘱托，手术章须至少一行有编码或名称（BR-MRMS-HP-PR-009）。
     *
     * @param caseRecordId 病案主键
     */
    private void assertSurgeryEntrustHasHomepageProcedure(Long caseRecordId) {
        CaseRecord record = caseRecordDomainService.requireById(caseRecordId);
        Long encounterId = record.getEncounterId();
        // 无就诊无法核对医嘱，放行交由其它 Gate
        if (encounterId == null) {
            return;
        }
        // Pre：是否存在未取消的手术嘱托
        boolean hasSurgeryEntrust = false;
        List<ServiceRequestListModel> rows =
                serviceRequestQueryService.listServiceRequestsByEncounter(encounterId);
        for (ServiceRequestListModel row : rows) {
            if (row == null) {
                continue;
            }
            if (RequestStatus.CANCELLED.getCode().equals(row.getStatusEnum())) {
                continue;
            }
            if (!ServiceRequestCategoryConstants.SERVICE_CATEGORY_ENTRUST.equals(
                    trimToNull(row.getCategoryEnum()))) {
                continue;
            }
            if (EntrustTypeConstants.SURGERY.equals(trimToNull(row.getEntrustTypeEnum()))) {
                hasSurgeryEntrust = true;
                break;
            }
        }
        // 无手术嘱托：不强制手术章
        if (!hasSurgeryEntrust) {
            return;
        }
        // Gate：手术章至少一行有术式编码或名称
        List<HomepageProcedure> procedures =
                caseRecordHomepageDomainService.listProcedures(caseRecordId);
        if (this.hasEffectiveHomepageProcedure(procedures)) {
            return;
        }
        throw new BusinessException(
                MrmsErrorCodes.HOMEPAGE_SURGERY_ENTRUST_REQUIRES_PROCEDURE,
                MrmsConstants.MSG_SURGERY_ENTRUST_REQUIRES_HOMEPAGE_PROCEDURE);
    }

    /**
     * 手术章是否存在有效行（编码或名称非空）。
     *
     * @param procedures 首页手术行
     * @return true=至少一行有效
     */
    private boolean hasEffectiveHomepageProcedure(List<HomepageProcedure> procedures) {
        if (procedures == null || procedures.isEmpty()) {
            return false;
        }
        for (HomepageProcedure procedure : procedures) {
            if (procedure == null) {
                continue;
            }
            String code = trimToNull(procedure.getOprnOprtCode());
            String name = trimToNull(procedure.getOprnOprtName());
            if (code != null || name != null) {
                return true;
            }
        }
        return false;
    }

    /**
     * 对已归档病案创建首页编辑申请（IF-MRMS-HP-ARC-04）。
     *
     * @param request 病案主键 + 申请原因
     * @return 新建申请主键
     */
    public Long createHomepageEditApplication(CreateHomepageEditApplicationRequest request) {
        // Gate：主键与原因
        if (request == null || request.getCaseRecordId() == null) {
            throw new ValidationException("病案主档主键不能为空");
        }
        String reason = trimToNull(request.getApplyReason());
        if (reason == null) {
            throw new ValidationException("申请原因不能为空");
        }
        Long operatorId = operatorResolver.requireOperatorId();
        Long tenantId = operatorResolver.requireTenantId();
        CaseRecord record = caseRecordDomainService.requireById(request.getCaseRecordId());
        // Gate：仅已归档
        if (record.getStatusEnum() != CaseRecordStatus.ARCHIVED) {
            throw new ValidationException("仅已归档病案可申请编辑首页");
        }
        CaseRecordHomepage homepage =
                caseRecordHomepageDomainService.requireExistingByCaseRecordId(record.getId());
        // Pre：序列化首页快照为工作稿 JSON
        String snapshotJson;
        try {
            SaveHomepageRequest snapshot = objectMapper.convertValue(
                    homepageMapper.toDto(
                            homepage,
                            caseRecordHomepageDomainService.listDiagnoses(record.getId()),
                            caseRecordHomepageDomainService.listProcedures(record.getId()),
                            caseRecordHomepageDomainService.listIcus(record.getId()),
                            caseRecordHomepageDomainService.listBlds(record.getId()),
                            record.getEncounterId()),
                    SaveHomepageRequest.class);
            snapshot.setCaseRecordId(record.getId());
            snapshotJson = objectMapper.writeValueAsString(snapshot);
        } catch (Exception ex) {
            throw new BusinessException(MrmsErrorCodes.CASE_RECORD_INVALID_STATUS, "首页编辑快照序列化失败");
        }
        CreateHomepageEditApplicationCommand command = new CreateHomepageEditApplicationCommand();
        command.setTenantId(tenantId);
        command.setCaseRecordId(record.getId());
        command.setEncounterId(record.getEncounterId());
        command.setApplyReason(reason);
        Integer fromVersion = homepage.getVersionNo();
        if (fromVersion == null) {
            fromVersion = 1;
        }
        command.setFromVersion(fromVersion);
        command.setContentJson(snapshotJson);
        command.setApplicantId(operatorId);
        command.setOperatorId(operatorId);
        // Cmd：创建 drafting 申请
        HomepageEditApplication entity = homepageEditApplicationDomainService.create(command);
        // Asm：返回申请主键
        return entity.getId();
    }
}

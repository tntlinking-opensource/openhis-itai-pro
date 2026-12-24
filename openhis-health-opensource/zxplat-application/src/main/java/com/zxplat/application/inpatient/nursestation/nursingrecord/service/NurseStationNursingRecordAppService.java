/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.nursingrecord.service;

import com.zxplat.application.basic.dockind.dto.DocKindOptionDto;
import com.zxplat.application.basic.dockind.mapper.DocKindMapper;
import com.zxplat.application.inpatient.nursestation.nursingrecord.assembler.NursingRecordRowAssembler;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingAssessmentCheckboxGroupDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingAssessmentPayloadDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingDrainagePayloadDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingGlucosePayloadDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingRecordPaperHeaderDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.dto.NursingRecordRowDto;
import com.zxplat.application.inpatient.nursestation.nursingrecord.mapper.NursingRecordMapper;
import com.zxplat.application.inpatient.nursestation.nursingrecord.request.DeleteNurseStationNursingRecordRequest;
import com.zxplat.application.inpatient.nursestation.nursingrecord.request.GetNurseStationNursingRecordPrintDataRequest;
import com.zxplat.application.inpatient.nursestation.nursingrecord.request.ListNurseStationNursingRecordsRequest;
import com.zxplat.application.inpatient.nursestation.nursingrecord.request.LoadNurseStationNursingRecordInitRequest;
import com.zxplat.application.inpatient.nursestation.nursingrecord.request.SaveNurseStationNursingRecordRequest;
import com.zxplat.application.inpatient.nursestation.nursingrecord.request.SaveNurseStationNursingRecordsBatchRequest;
import com.zxplat.application.inpatient.nursestation.nursingrecord.request.SaveNursingRecordItemRequest;
import com.zxplat.application.inpatient.nursestation.nursingrecord.response.GetNurseStationNursingRecordPrintDataResponse;
import com.zxplat.application.inpatient.nursestation.nursingrecord.response.ListNurseStationNursingRecordsResponse;
import com.zxplat.application.inpatient.nursestation.nursingrecord.response.LoadNurseStationNursingRecordInitResponse;
import com.zxplat.application.inpatient.nursestation.nursingrecord.response.SaveNurseStationNursingRecordResponse;
import com.zxplat.application.inpatient.nursestation.nursingrecord.response.SaveNurseStationNursingRecordsBatchResponse;
import com.zxplat.domain.share.utils.BloodPressureParser;
import com.zxplat.domain.share.utils.BloodPressureParser.BloodPressureParseResult;
import com.zxplat.application.inpatient.nursestation.nursingrecord.support.NurseStationEncounterVisibilityResolver;
import com.zxplat.domain.administration.encounter.entity.EncounterLocation;
import com.zxplat.domain.administration.encounter.queries.model.InpatientEncounterContextQueryModel;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.diagnosis.vitalsign.command.DeleteVitalSignByIdCommand;
import com.zxplat.domain.diagnosis.vitalsign.command.SaveVitalSignCommand;
import com.zxplat.domain.diagnosis.vitalsign.enums.NursingDocKindEnum;
import com.zxplat.domain.diagnosis.vitalsign.enums.VitalSignTypeEnum;
import com.zxplat.domain.diagnosis.vitalsign.queries.model.VitalSignDetailRowQueryModel;
import com.zxplat.domain.diagnosis.vitalsign.queries.model.VitalSignHeaderQueryModel;
import com.zxplat.domain.diagnosis.vitalsign.queries.model.VitalSignWithDetailsQueryModel;
import com.zxplat.domain.diagnosis.vitalsign.service.VitalSignDomainService;
import com.zxplat.domain.diagnosis.vitalsign.service.VitalSignQueryService;
import com.zxplat.domain.document.dockind.queries.model.DocKindOptionQueryModel;
import com.zxplat.domain.document.dockind.service.DocKindQueryService;
import com.zxplat.domain.mrms.caserecord.entity.CaseRecord;
import com.zxplat.domain.mrms.caserecord.service.CaseRecordQueryService;
import com.zxplat.domain.share.constants.AggregateTypeConstants;
import com.zxplat.domain.share.constants.BusinessSequenceConstants;
import com.zxplat.domain.share.constants.DocKindConstants;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.share.constants.VitalSignConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.application.shared.inpatient.BusinessDischargeTimeResolver;
import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.application.shared.validator.CurrentManagedOrganizationIdsResolver;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import com.zxplat.framework.core.infrastructure.security.ICurrentUser;
import com.zxplat.framework.core.infrastructure.sequence.BusinessSequenceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 住院护士站护理记录应用编排（IF-IP-NRC-01～06，AS-IP-NUR-014）。
 *
 * <p>职责边界：</p>
 * <ul>
 *   <li>读侧：按就诊+日期范围批量读主表/明细，pivot 为 UI 行；纸质抬头取自 Encounter。</li>
 *   <li>写侧：单条/批量 upsert 护理记录；删除校验类型与归属后逻辑删。</li>
 * </ul>
 *
 * <p>接入说明：由 AppServiceControllerRegistrar 动态注册为
 * {@code POST /api/app/nurseStationNursingRecord/{methodName}}。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NurseStationNursingRecordAppService {

    /** 护理记录 Request/Command/Response 映射。 */
    private final NursingRecordMapper nursingRecordMapper;

    /** 主表+明细 pivot 装配。 */
    private final NursingRecordRowAssembler nursingRecordRowAssembler;

    /** 护士站就诊可见性 Gate。 */
    private final NurseStationEncounterVisibilityResolver nurseStationEncounterVisibilityResolver;

    /** 生命体征读侧。 */
    private final VitalSignQueryService vitalSignQueryService;

    /** 生命体征写侧。 */
    private final VitalSignDomainService vitalSignDomainService;

    /** 就诊读侧（活动床、纸质抬头）。 */
    private final EncounterQueryService encounterQueryService;

    /** 记录人姓名解析。 */
    private final PractitionerQueryService practitionerQueryService;

    /** 术语选项加载。 */
    private final TerminologyOptionLoader terminologyOptionLoader;

    /** 业务单号序列。 */
    private final BusinessSequenceService businessSequenceService;

    /** 写路径操作人解析。 */
    private final CurrentPractitionerResolver currentPractitionerResolver;

    /** 业务出院时间（出院医嘱计划时间优先，供纸质抬头/打印）。 */
    private final BusinessDischargeTimeResolver businessDischargeTimeResolver;

    /** 单据种类读侧（护理 init 内联 options）。 */
    private final DocKindQueryService docKindQueryService;

    /** 单据种类读模型 → DTO。 */
    private final DocKindMapper docKindMapper;

    /** 护士站当前组织上下文。 */
    private final CurrentManagedOrganizationIdsResolver currentManagedOrganizationIdsResolver;

    /** 组织存在性与医院根回落。 */
    private final OrganizationQueryService organizationQueryService;

    /** 病案主档读侧（纸质抬头病案号）。 */
    private final CaseRecordQueryService caseRecordQueryService;

    /** 当前登录会话（优先取已选医院根）。 */
    private final ICurrentUser currentUser;

    /**
     * IF-IP-NRC-01：护理记录 Tab 页初始化。
     *
     * @param request 可空；无业务字段
     * @return 视图模式、常用体征项、周区间说明与单据种类 options
     */
    public LoadNurseStationNursingRecordInitResponse loadNurseStationNursingRecordInit(
        LoadNurseStationNursingRecordInitRequest request) {
        // Pre：加载 vital_signs_code 术语子集供前端下拉
        List<OptionDto> allOptions = terminologyOptionLoader.loadOptions(
            TerminologyCodeSystemNameConstants.VITAL_SIGNS_CODE);
        List<OptionDto> nursingOptions = filterNursingRecordVitalSignOptions(allOptions);
        // Pre：加载意识状态术语供护理记录纸质单下拉
        List<OptionDto> consciousnessOptions = terminologyOptionLoader.loadOptions(
            TerminologyCodeSystemNameConstants.CONSCIOUSNESS_CODE);
        // Asm：静态配置 + 术语选项
        LoadNurseStationNursingRecordInitResponse response =
            nursingRecordMapper.buildInitResponse(nursingOptions);
        // 业务分支：意识术语加载失败时回落空列表，避免前端 NPE
        if (consciousnessOptions != null) {
            response.setConsciousnessOptions(consciousnessOptions);
        } else {
            response.setConsciousnessOptions(new ArrayList<>());
        }
        // Pre+Asm：内联 DocKind options（附加字段）；失败不得打断护理 init 主路径
        try {
            this.fillDocKindInitFields(response);
        } catch (Exception ex) {
            log.warn("fillDocKindInitFields skipped, nursing init continues: {}", ex.toString());
            response.setDocKindSwitchEnabled(Boolean.FALSE);
            response.setDefaultDocKind(DocKindConstants.DEFAULT_FALLBACK_DOC_KIND_CODE);
            response.setDocKindOptions(new ArrayList<>());
        }
        return response;
    }

    /**
     * 为护理 init 回填单据种类切换开关、默认项与 options。
     *
     * <p>无法解析组织时 options 空、default=RECORD、switch=false；有组织时取登录部门所属医院根下启用清单。</p>
     *
     * @param response 已装配的 init 响应
     */
    private void fillDocKindInitFields(LoadNurseStationNursingRecordInitResponse response) {
        Long orgId = currentManagedOrganizationIdsResolver.resolveOrganizationUnitIdForQuery();
        // 业务分支：无组织上下文则不下发配置，默认护理记录单
        if (orgId == null) {
            response.setDocKindSwitchEnabled(Boolean.FALSE);
            response.setDefaultDocKind(DocKindConstants.DEFAULT_FALLBACK_DOC_KIND_CODE);
            response.setDocKindOptions(new ArrayList<>());
            return;
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        // 业务分支：无租户时同样回落空 options + RECORD
        if (tenantId == null) {
            response.setDocKindSwitchEnabled(Boolean.FALSE);
            response.setDefaultDocKind(DocKindConstants.DEFAULT_FALLBACK_DOC_KIND_CODE);
            response.setDocKindOptions(new ArrayList<>());
            return;
        }
        DocKindOptionsResolveResult resolved = this.resolveDocKindOptionsForOrg(tenantId, orgId);
        List<DocKindOptionDto> dtoList = new ArrayList<>();
        for (DocKindOptionQueryModel model : resolved.options()) {
            DocKindOptionDto dto = docKindMapper.toOptionDto(model);
            // 业务分支：映射空结果跳过，避免 options 出现空洞
            if (dto != null) {
                dtoList.add(dto);
            }
        }
        response.setDocKindOptions(dtoList);
        // 业务分支：超过 1 项才展示种类切换
        if (dtoList.size() > 1) {
            response.setDocKindSwitchEnabled(Boolean.TRUE);
        } else {
            response.setDocKindSwitchEnabled(Boolean.FALSE);
        }
        String defaultCode =
            docKindQueryService.resolveDefaultDocKindCode(tenantId, resolved.resolvedOrgId());
        // 业务分支：域侧无默认时回落 RECORD，保证前端有合法初始值
        if (StringUtils.isEmpty(defaultCode)) {
            response.setDefaultDocKind(DocKindConstants.DEFAULT_FALLBACK_DOC_KIND_CODE);
        } else {
            response.setDefaultDocKind(defaultCode);
        }
    }

    /**
     * 按登录部门解析启用 options：查 {@code cus_kind_def_org}，
     * 取登录会话医院（或部门上溯医院根）下已启用种类。
     *
     * @param tenantId 租户
     * @param orgId    当前登录部门/组织
     * @return options + 用于 resolveDefault 的医院根 orgId
     */
    private DocKindOptionsResolveResult resolveDocKindOptionsForOrg(Long tenantId, Long orgId) {
        Long queryOrgId = this.resolveHospitalOrgIdForDocKind(orgId);
        List<DocKindOptionQueryModel> options =
            docKindQueryService.listEnabledOptionsByOrgId(tenantId, queryOrgId);
        return new DocKindOptionsResolveResult(options, queryOrgId);
    }

    /**
     * 解析单据种类所用医院根：优先会话已选医院，否则由登录部门上溯 {@code adm_organization}。
     *
     * @param loginOrgId 当前登录部门
     * @return 医院根 orgId；无法解析时退回登录部门
     */
    private Long resolveHospitalOrgIdForDocKind(Long loginOrgId) {
        Long sessionHospitalId = currentUser.getSessionHospitalId();
        // 业务分支：登录选院优先，与科室管辖同口径
        if (sessionHospitalId != null) {
            Long rooted = organizationQueryService.resolveHospitalRootOrgId(sessionHospitalId);
            if (rooted != null) {
                return rooted;
            }
            return sessionHospitalId;
        }
        Long hospitalOrgId = organizationQueryService.resolveHospitalRootOrgId(loginOrgId);
        // 业务分支：无法上溯时退回当前部门，避免空指针查全库
        if (hospitalOrgId != null) {
            return hospitalOrgId;
        }
        return loginOrgId;
    }

    /**
     * 写侧 Gate（预留）：docKind 须落在当前组织启用集合（BR-IP-NRC-013 / BR-DOC-KIND-009）。
     *
     * <p>过渡期未挂到 {@link #executeSaveNursingRecord}：医院根启用未齐时暂不强制闸门，避免误拦。</p>
     *
     * @param docKindCode 已归一的种类编码
     * @throws BusinessException EX-IP-NRC-206
     */
    @SuppressWarnings("unused")
    private void assertDocKindEnabledForCurrentOrg(String docKindCode) {
        Long orgId = currentManagedOrganizationIdsResolver.resolveOrganizationUnitIdForQuery();
        Long tenantId = TenantUtils.getCurrentTenantId();
        // 业务分支：无组织或租户时无法做启用校验，放行枚举归一结果
        if (orgId == null || tenantId == null) {
            return;
        }
        DocKindOptionsResolveResult resolved = this.resolveDocKindOptionsForOrg(tenantId, orgId);
        // 业务分支：启用清单为空=配置未落地本组织，仅枚举校验
        if (resolved.options().isEmpty()) {
            return;
        }
        // 扫描启用清单：任一 code 命中即放行
        for (DocKindOptionQueryModel option : resolved.options()) {
            // 业务分支：命中启用 code 则通过
            if (option != null && docKindCode.equals(option.getCode())) {
                return;
            }
        }
        throw new BusinessException(
            InpatientNurseStationConstants.EX_IP_NRC_206,
            "当前科室未启用该单据种类");
    }

    /**
     * 单据种类 options 解析结果（含实际生效的 orgId）。
     *
     * @param options       启用清单
     * @param resolvedOrgId 本科或医院根
     */
    private record DocKindOptionsResolveResult(
        List<DocKindOptionQueryModel> options,
        Long resolvedOrgId) {
    }

    /**
     * IF-IP-NRC-02：按就诊与日期范围列表护理记录。
     *
     * @param request 就诊、日期范围与排序
     * @return 行列表与纸质抬头
     * @throws BusinessException 就诊不可见（EX-IP-NRC-102）
     */
    public ListNurseStationNursingRecordsResponse listNurseStationNursingRecords(
        ListNurseStationNursingRecordsRequest request) {
        // Gate：就诊须在护士站可见范围（BR-IP-NRC-001）
        InpatientEncounterContextQueryModel encounterSnapshot =
            nurseStationEncounterVisibilityResolver.assertVisible(
                request.getEncounterId(),
                request.getPatientId(),
                InpatientNurseStationConstants.EX_IP_NRC_102,
                "请先选择患者");
        boolean sortAsc = Boolean.TRUE.equals(request.getSortAsc());
        // Qry：批量读主表+明细并 pivot（docKind 空白默认 RECORD）
        List<NursingRecordRowDto> rows = loadNursingRecordRows(
            request.getEncounterId(),
            request.getRecordedAtFrom(),
            request.getRecordedAtTo(),
            sortAsc,
            NursingDocKindEnum.fromCodeOrDefaultRecord(request.getDocKind()).getCode());
        // Asm：行列表 + 纸质抬头
        ListNurseStationNursingRecordsResponse response = new ListNurseStationNursingRecordsResponse();
        response.setRows(rows);
        response.setPaperHeader(this.toPaperHeaderWithBusinessDischarge(encounterSnapshot));
        return response;
    }

    /**
     * IF-IP-NRC-03：保存/更新单条护理记录。
     *
     * @param request UI 行 + 就诊上下文
     * @return 保存后的行
     * @throws BusinessException EX-IP-NRC-102、201～204
     */
    public SaveNurseStationNursingRecordResponse saveNurseStationNursingRecord(
        SaveNurseStationNursingRecordRequest request) {
        // Cmd+Asm：写路径核心 upsert 后 pivot 回显行
        NursingRecordRowDto savedRow = executeSaveNursingRecord(request, false);
        SaveNurseStationNursingRecordResponse response = new SaveNurseStationNursingRecordResponse();
        response.setRow(savedRow);
        return response;
    }

    /**
     * IF-IP-NRC-04：纸质「保存全部」批量保存。
     *
     * @param request 批量行
     * @return 保存结果
     * @throws BusinessException EX-IP-NRC-205（含 failedIndex）
     */
    public SaveNurseStationNursingRecordsBatchResponse saveNurseStationNursingRecordsBatch(
        SaveNurseStationNursingRecordsBatchRequest request) {
        // Gate：批量写前一次性校验就诊可见（BR-IP-NRC-001；循环内不再重复 Gate，对齐 SDD §3.4）
        nurseStationEncounterVisibilityResolver.assertVisible(
            request.getEncounterId(),
            request.getPatientId(),
            InpatientNurseStationConstants.EX_IP_NRC_102,
            "请先选择患者");
        // Pre：过滤 skeleton 与全空行（BR-IP-NRC-011）
        List<SaveNursingRecordItemRequest> filtered =
            rejectSkeletonAndEmptyNursingRecordRows(request.getRecords());
        List<NursingRecordRowDto> savedRows = new ArrayList<>();
        int index = 0;
        // Loop：逐条执行 IF-03 步骤 2～5（血压解析→Command→校验→写库→Asm）
        for (SaveNursingRecordItemRequest item : filtered) {
            SaveNurseStationNursingRecordRequest singleRequest =
                nursingRecordMapper.toSaveRequest(request.getEncounterId(), request.getPatientId(), item);
            try {
                NursingRecordRowDto savedRow = executeSaveNursingRecord(singleRequest, true);
                savedRows.add(savedRow);
            } catch (BusinessException ex) {
                // Fail：任一行失败携带 1-based 行号（failedIndex）并回滚整批（EX-IP-NRC-205）
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_NRC_205,
                    "第 " + (index + 1) + " 行保存失败：" + ex.getMessage(),
                    ex);
            } catch (Exception ex) {
                log.error("nursing record batch save failed at index={}, encounterId={}",
                    index, request.getEncounterId(), ex);
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_NRC_205,
                    "第 " + (index + 1) + " 行保存失败，请稍后重试");
            }
            index++;
        }
        // Asm：返回成功行数与回显列表
        SaveNurseStationNursingRecordsBatchResponse response = new SaveNurseStationNursingRecordsBatchResponse();
        response.setSavedCount(savedRows.size());
        response.setRows(savedRows);
        return response;
    }

    /**
     * IF-IP-NRC-05：删除一条护理记录。
     *
     * @param request 主表 id 与就诊
     * @throws BusinessException EX-IP-NRC-102、301、302
     */
    public void deleteNurseStationNursingRecord(DeleteNurseStationNursingRecordRequest request) {
        // Gate：可见性（BR-IP-NRC-001）
        nurseStationEncounterVisibilityResolver.assertVisible(
            request.getEncounterId(),
            request.getPatientId(),
            InpatientNurseStationConstants.EX_IP_NRC_102,
            "请先选择患者");
        // Pre：校验记录属当前就诊且类型为护理记录（BR-IP-NRC-008）
        VitalSignWithDetailsQueryModel existing =
            vitalSignQueryService.getWithDetailsById(request.getVitalSignId());
        // 业务分支：主表不存在则视为已删或无效 id
        if (existing == null || existing.getHeader() == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_NRC_301,
                "记录不存在，请刷新");
        }
        VitalSignHeaderQueryModel header = existing.getHeader();
        // 业务分支：记录须属当前就诊，防止跨就诊误删
        if (!request.getEncounterId().equals(header.getEncounterId())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_NRC_301,
                "记录不存在，请刷新");
        }
        // 业务分支：仅护理记录类型允许本接口删除（BR-IP-NRC-008）
        if (!VitalSignTypeEnum.NURSING_RECORD.getCode().equals(header.getTypeEnum())) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_NRC_301,
                "记录不存在，请刷新");
        }
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            InpatientNurseStationConstants.EX_IP_NRC_302,
            "请重新登录后再删除");
        DeleteVitalSignByIdCommand command = new DeleteVitalSignByIdCommand();
        command.setId(request.getVitalSignId());
        command.setOperatorId(operatorId);
        try {
            // Cmd：逻辑删除主表及明细
            vitalSignDomainService.deleteVitalSignById(command);
        } catch (BusinessException ex) {
            // 业务分支：领域 NOT_FOUND 映射为应用 301
            if (ErrorCodeConstants.VITAL_SIGN_NOT_FOUND.equals(ex.getErrorCode())) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_NRC_301,
                    "记录不存在，请刷新");
            }
            throw ex;
        } catch (Exception ex) {
            log.error("nursing record delete failed, vitalSignId={}", request.getVitalSignId(), ex);
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_NRC_302,
                "删除失败，请稍后重试");
        }
    }

    /**
     * IF-IP-NRC-06：护理记录打印读侧。
     *
     * @param request 就诊与日期范围
     * @return 打印数据集
     * @throws BusinessException 就诊不可见（EX-IP-NRC-102）
     */
    public GetNurseStationNursingRecordPrintDataResponse getNurseStationNursingRecordPrintData(
        GetNurseStationNursingRecordPrintDataRequest request) {
        // Gate：打印不改库，但仍须可见性 Gate
        InpatientEncounterContextQueryModel encounterSnapshot =
            nurseStationEncounterVisibilityResolver.assertVisible(
                request.getEncounterId(),
                request.getPatientId(),
                InpatientNurseStationConstants.EX_IP_NRC_102,
                "请先选择患者");
        boolean sortAsc = true;
        // 业务分支：请求显式指定排序时覆盖纸质默认升序
        if (request.getSortAsc() != null) {
            sortAsc = request.getSortAsc();
        }
        // Qry：与 IF-02 同读路径（打印仅护理记录单 RECORD）
        List<NursingRecordRowDto> rows = loadNursingRecordRows(
            request.getEncounterId(),
            request.getRecordedAtFrom(),
            request.getRecordedAtTo(),
            sortAsc,
            NursingDocKindEnum.RECORD.getCode());
        // Asm：附加打印模板 code 与纸质抬头
        GetNurseStationNursingRecordPrintDataResponse response = new GetNurseStationNursingRecordPrintDataResponse();
        response.setTemplateCode(InpatientNurseStationConstants.NURSING_RECORD_PRINT_TEMPLATE_CODE);
        response.setRows(rows);
        response.setPaperHeader(this.toPaperHeaderWithBusinessDischarge(encounterSnapshot));
        return response;
    }

    /**
     * IF-IP-NRC-03 写路径核心（Gate→Pre→Cmd→Asm）。
     *
     * @param request            单条保存请求
     * @param skipVisibilityGate 批量 IF-04 为 true（Gate 已在批入口执行）
     * @return 保存后 UI 行
     * @throws BusinessException EX-IP-NRC-102、201～204、206
     */
    private NursingRecordRowDto executeSaveNursingRecord(
        SaveNurseStationNursingRecordRequest request,
        boolean skipVisibilityGate) {
        // Gate：单条保存须校验可见性；批量循环内跳过（SDD §3.4）
        if (!skipVisibilityGate) {
            nurseStationEncounterVisibilityResolver.assertVisible(
                request.getEncounterId(),
                request.getPatientId(),
                InpatientNurseStationConstants.EX_IP_NRC_102,
                "请先选择患者");
        }
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            InpatientNurseStationConstants.EX_IP_NRC_204,
            "请重新登录后再保存");
        // 业务分支：请求指定记录人则用之，否则回落当前登录医务人员
        Long recorderId = resolveRecorderIdForSave(request.getRecorderId());
        // Pre：合并日期时间为 recordedAt（BR-IP-NRC-003 前置）
        LocalDateTime recordedAt = nursingRecordMapper.toRecordedAt(
            request.getRecordDate(), request.getRecordTime());
        // 业务分支：日期或时间缺失则拒绝落库
        if (recordedAt == null) {
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_NRC_201,
                "请填写记录日期与时间");
        }
        // Pre：血压解析仅用于内容校验（落库为 item_json 内展示串）
        BloodPressureParseResult bloodPressure =
            BloodPressureParser.parse(request.getBloodPressure());
        // Pre：至少一项有效内容（BR-IP-NRC-003 / BR-VS-008）
        validateHasBusinessContent(request, bloodPressure);
        // 过渡期：FE 已改吃 init.docKindOptions（无则回落院点 config）；组织启用未齐时暂不强制闸门，避免误拦。
        // 组织启用齐套后可恢复 assertDocKindEnabledForCurrentOrg（BR-IP-NRC-013）。
        // String docKindForGate = NursingDocKindEnum.fromCodeOrDefaultRecord(request.getDocKind()).getCode();
        // this.assertDocKindEnabledForCurrentOrg(docKindForGate);
        String typeEnum = VitalSignTypeEnum.NURSING_RECORD.getCode();
        Long resolvedVitalSignId = request.getVitalSignId();
        String busNo = resolveBusNoForSave(resolvedVitalSignId);
        Long locationId = resolveActiveBedLocationId(request.getEncounterId());
        // Pre：Request → Command（评估/记录结构化入参序列化为库内 item_json；出参仍结构化）
        SaveVitalSignCommand command = nursingRecordMapper.toSaveCommand(
            request,
            recordedAt,
            resolvedVitalSignId,
            busNo,
            locationId,
            recorderId,
            operatorId,
            typeEnum);
        Long savedId;
        try {
            // Cmd：领域层护理 1:1 item_json 覆盖写
            savedId = vitalSignDomainService.saveVitalSign(command);
        } catch (BusinessException ex) {
            throw mapSaveBusinessException(ex);
        } catch (Exception ex) {
            log.error("nursing record save failed, encounterId={}", request.getEncounterId(), ex);
            throw new BusinessException(
                InpatientNurseStationConstants.EX_IP_NRC_204,
                "保存失败，请稍后重试");
        }
        // Asm：回读最新主表+明细 pivot 为 UI 行
        VitalSignWithDetailsQueryModel saved = vitalSignQueryService.getWithDetailsById(savedId);
        Map<Long, String> recorderNames = buildRecorderNameMap(
            Collections.singletonList(saved.getHeader()));
        return nursingRecordRowAssembler.toRowDto(
            saved.getHeader(),
            saved.getDetails(),
            recorderNames);
    }

    /**
     * 读侧：批量加载并 pivot 护理记录行。
     *
     * @param encounterId    就诊 id
     * @param recordedFrom   日期下界
     * @param recordedTo     日期上界
     * @param sortAsc        是否升序
     * @param docKind        护理子单据种类（RECORD/ASSESSMENT/GLUCOSE/DRAINAGE）
     * @return UI 行列表
     */
    private List<NursingRecordRowDto> loadNursingRecordRows(
        Long encounterId,
        LocalDate recordedFrom,
        LocalDate recordedTo,
        boolean sortAsc,
        String docKind) {
        String typeEnum = VitalSignTypeEnum.NURSING_RECORD.getCode();
        LocalDateTime fromDateTime = null;
        LocalDateTime toDateTime = null;
        // 业务分支：按自然日收窄 recorded_at 查询窗口
        if (recordedFrom != null) {
            fromDateTime = recordedFrom.atStartOfDay();
        }
        if (recordedTo != null) {
            toDateTime = recordedTo.atTime(23, 59, 59);
        }
        // Qry：主表列表（type=NURSING_RECORD + docKind, range）
        List<VitalSignHeaderQueryModel> headers = vitalSignQueryService.listHeadersByEncounterId(
            nursingRecordMapper.toEncounterQuery(encounterId, typeEnum, fromDateTime, toDateTime, docKind));
        // Qry：同 filter 批量明细（禁止 N+1）
        List<VitalSignDetailRowQueryModel> details = vitalSignQueryService.listDetailsByEncounterId(
            nursingRecordMapper.toEncounterQuery(encounterId, typeEnum, fromDateTime, toDateTime, docKind));
        Map<Long, String> recorderNames = buildRecorderNameMap(headers);
        // Asm：pivot 合并血压等明细列
        return nursingRecordRowAssembler.pivot(headers, details, sortAsc, recorderNames);
    }

    /**
     * 保存前内容非空校验（BR-IP-NRC-003）。
     *
     * @param request       保存请求
     * @param bloodPressure 血压解析结果
     */
    private void validateHasBusinessContent(
        SaveNurseStationNursingRecordRequest request,
        BloodPressureParseResult bloodPressure) {
        String docKindRaw = null;
        // 业务分支：request 空时按默认 RECORD 口径继续校验
        if (request != null) {
            docKindRaw = request.getDocKind();
        }
        String docKindCode = NursingDocKindEnum.fromCodeOrDefaultRecord(docKindRaw).getCode();
        // 业务分支：血糖日行只校验时段载荷，避免落到护理记录通用文案
        if (NursingDocKindEnum.GLUCOSE.getCode().equals(docKindCode)) {
            NursingGlucosePayloadDto glucosePayload = null;
            // 业务分支：request 非空时取血糖载荷
            if (request != null) {
                glucosePayload = request.getGlucosePayload();
            }
            // 业务分支：七时段全空则拒绝落库
            if (!hasMeaningfulGlucosePayload(glucosePayload)) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_NRC_202,
                    "请至少填写一个血糖时段");
            }
            return;
        }
        // 业务分支：引流管日行只校验观测载荷
        if (NursingDocKindEnum.DRAINAGE.getCode().equals(docKindCode)) {
            NursingDrainagePayloadDto drainagePayload = null;
            // 业务分支：request 非空时取引流管载荷
            if (request != null) {
                drainagePayload = request.getDrainagePayload();
            }
            // 业务分支：日观测全空则拒绝落库
            if (!hasMeaningfulDrainagePayload(drainagePayload)) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_NRC_202,
                    "请至少填写一项引流管观察内容");
            }
            return;
        }
        // 业务分支：评估单须含至少一项勾选/填写，空对象不可绕过 BR-IP-NRC-003
        if (hasMeaningfulAssessmentPayload(request.getAssessmentPayload())) {
            return;
        }
        // 业务分支：主表体温非空即满足 BR-VS-008
        if (trimToNull(request.getTemperature()) != null) {
            return;
        }
        // 业务分支：仅病情观察（remark）非空亦可保存
        if (trimToNull(request.getConditionMeasure()) != null) {
            return;
        }
        // 业务分支：血压解析结果计为有效明细
        if (bloodPressure != null && bloodPressure.hasAnyValue()) {
            return;
        }
        // 业务分支：任一明细 UI 字段非空即满足
        if (trimToNull(request.getConsciousness()) != null
            || trimToNull(request.getPulse()) != null
            || trimToNull(request.getRespiratory()) != null
            || trimToNull(request.getHeartRate()) != null
            || trimToNull(request.getPupilLeft()) != null
            || trimToNull(request.getPupilRight()) != null
            || trimToNull(request.getOxygenSaturation()) != null
            || trimToNull(request.getOxygenRate()) != null
            || trimToNull(request.getOxygenMode()) != null
            || trimToNull(request.getOxygenFlow()) != null
            || trimToNull(request.getIntakeName()) != null
            || trimToNull(request.getIntakeAmount()) != null
            || trimToNull(request.getIntakeRoute()) != null
            || trimToNull(request.getOutputName()) != null
            || trimToNull(request.getOutputAmount()) != null
            || trimToNull(request.getOutputColorCharacter()) != null
            || trimToNull(request.getSkinStatus()) != null
            || trimToNull(request.getTubeCare()) != null) {
            return;
        }
        throw new BusinessException(
            InpatientNurseStationConstants.EX_IP_NRC_202,
            "请至少填写一项观察内容");
    }

    /**
     * 新单生成 busNo；更新沿用库内单号（BR-IP-NRC-004）。
     *
     * @param vitalSignId 主表 id（可空）
     * @return 业务单号
     */
    private String resolveBusNoForSave(Long vitalSignId) {
        // 业务分支：更新路径沿用库内 busNo
        if (vitalSignId != null) {
            VitalSignWithDetailsQueryModel existing = vitalSignQueryService.getWithDetailsById(vitalSignId);
            if (existing != null && existing.getHeader() != null) {
                return existing.getHeader().getBusNo();
            }
        }
        return businessSequenceService.getSeqByDay(
            AggregateTypeConstants.VITAL_SIGN, BusinessSequenceConstants.BUS_NO_SEQ_LENGTH);
    }

    /**
     * 解析当前活动床 location id；未分床返回 null。
     *
     * @param encounterId 就诊 id
     * @return location id 或 null
     */
    private Long resolveActiveBedLocationId(Long encounterId) {
        List<EncounterLocation> activeLocations = encounterQueryService
            .listActiveEncounterLocationEntitiesByEncounterIds(Collections.singletonList(encounterId));
        // 遍历活动床 location，取首个作为落库 locationId
        for (EncounterLocation location : activeLocations) {
            if (location != null && location.getLocationId() != null) {
                return location.getLocationId();
            }
        }
        return null;
    }

    /**
     * 领域写异常 → 应用 EX-IP-NRC 码。
     *
     * @param ex 领域异常
     * @return 映射后的 BusinessException
     */
    private BusinessException mapSaveBusinessException(BusinessException ex) {
        // 业务分支：术语 code 未启用 → EX-IP-NRC-203
        if (ErrorCodeConstants.VITAL_SIGN_INVALID_CODE.equals(ex.getErrorCode())) {
            return new BusinessException(
                InpatientNurseStationConstants.EX_IP_NRC_203,
                "体征项未启用");
        }
        // 业务分支：领域参数类错误细分为内容为空或时点非法
        if (ErrorCodeConstants.VITAL_SIGN_INVALID_ARGUMENT.equals(ex.getErrorCode())) {
            String message = ex.getMessage();
            // 业务分支：含「有效」文案时映射为无有效内容
            if (StringUtils.isNotEmpty(message) && message.contains("有效")) {
                return new BusinessException(
                    InpatientNurseStationConstants.EX_IP_NRC_202,
                    "请至少填写一项观察内容");
            }
            return new BusinessException(
                InpatientNurseStationConstants.EX_IP_NRC_201,
                "请填写记录日期与时间");
        }
        return ex;
    }

    /**
     * 解析保存用记录人：请求指定则校验存在，否则取当前登录医务人员。
     *
     * @param requestedRecorderId 请求中的记录人 id（可空）
     * @return 非空记录人 id
     */
    private Long resolveRecorderIdForSave(Long requestedRecorderId) {
        // 业务分支：请求指定记录人时校验医务人员仍存在
        if (requestedRecorderId != null) {
            Practitioner practitioner = practitionerQueryService.findById(requestedRecorderId);
            // 业务分支：签名下拉失效或人员已停用则拒绝落库
            if (practitioner == null) {
                throw new BusinessException(
                    InpatientNurseStationConstants.EX_IP_NRC_204,
                    "所选护士签名无效，请重新选择");
            }
            return requestedRecorderId;
        }
        // 业务分支：未指定则回落当前登录医务人员作为记录人
        return currentPractitionerResolver.requirePractitionerId(
            InpatientNurseStationConstants.EX_IP_NRC_204,
            "请重新登录后再保存");
    }

    /**
     * 批量解析记录人展示名。
     *
     * @param headers 主表列表
     * @return recorderId → 姓名
     */
    private Map<Long, String> buildRecorderNameMap(List<VitalSignHeaderQueryModel> headers) {
        Map<Long, String> result = new HashMap<>();
        if (headers == null) {
            return result;
        }
        Set<Long> recorderIds = new HashSet<>();
        // 收集本批主表涉及的 recorderId，避免 N 次重复查 Practitioner
        for (VitalSignHeaderQueryModel header : headers) {
            if (header != null && header.getRecorderId() != null) {
                recorderIds.add(header.getRecorderId());
            }
        }
        for (Long recorderId : recorderIds) {
            Practitioner practitioner = practitionerQueryService.findById(recorderId);
            if (practitioner != null && trimToNull(practitioner.getName()) != null) {
                result.put(recorderId, practitioner.getName());
            }
        }
        return result;
    }

    /**
     * 过滤护理记录页常用体征项术语选项。
     *
     * @param allOptions 全量 vital_signs_code 选项
     * @return 护理记录相关子集
     */
    private List<OptionDto> filterNursingRecordVitalSignOptions(List<OptionDto> allOptions) {
        List<OptionDto> result = new ArrayList<>();
        if (allOptions == null) {
            return result;
        }
        Set<String> nursingCodes = VitalSignConstants.nursingRecordDetailCodes();
        // 仅保留护理记录页相关 vital_signs_code 子集
        for (OptionDto option : allOptions) {
            if (option == null || option.getValue() == null) {
                continue;
            }
            String code = String.valueOf(option.getValue());
            if (nursingCodes.contains(code)) {
                result.add(option);
            }
        }
        return result;
    }

    /**
     * 过滤护理记录保存行：剔除 skeleton 行与无任何业务字段的空行。
     *
     * @param records 请求明细
     * @return 可落库行列表
     */
    private List<SaveNursingRecordItemRequest> rejectSkeletonAndEmptyNursingRecordRows(
        List<SaveNursingRecordItemRequest> records
    ) {
        List<SaveNursingRecordItemRequest> result = new ArrayList<>();
        if (records == null) {
            return result;
        }
        for (SaveNursingRecordItemRequest record : records) {
            // 业务分支：跳过空元素，避免 NPE
            if (record == null) {
                continue;
            }
            // 业务分支：骨架行仅占位，不落库（BR-IP-NRC-011）
            if (InpatientNurseStationConstants.NURSING_RECORD_ROW_TYPE_SKELETON.equals(
                trimToNull(record.getRowType()))) {
                continue;
            }
            // 业务分支：无任何业务字段的空行剔除，禁止整批空写
            if (!hasAnyNursingRecordBusinessValue(record)) {
                continue;
            }
            result.add(record);
        }
        return result;
    }

    /**
     * 护理记录行是否至少填写一项体征/护理措施/出入量等业务字段。
     *
     * @param record 保存行
     * @return 有业务值为 true
     */
    private boolean hasAnyNursingRecordBusinessValue(SaveNursingRecordItemRequest record) {
        // 业务分支：空行无业务值
        if (record == null) {
            return false;
        }
        // 业务分支：评估单须含实质勾选/填写，空对象不算
        if (hasMeaningfulAssessmentPayload(record.getAssessmentPayload())) {
            return true;
        }
        // 业务分支：血糖日行须含至少一个时段值
        if (hasMeaningfulGlucosePayload(record.getGlucosePayload())) {
            return true;
        }
        // 业务分支：引流管日行须含至少一项观测，禁止被批量空行过滤误剔
        if (hasMeaningfulDrainagePayload(record.getDrainagePayload())) {
            return true;
        }
        if (trimToNull(record.getTemperature()) != null) {
            return true;
        }
        if (trimToNull(record.getConditionMeasure()) != null) {
            return true;
        }
        if (trimToNull(record.getConsciousness()) != null
            || trimToNull(record.getPulse()) != null
            || trimToNull(record.getRespiratory()) != null
            || trimToNull(record.getHeartRate()) != null
            || trimToNull(record.getBloodPressure()) != null
            || trimToNull(record.getPupilLeft()) != null
            || trimToNull(record.getPupilRight()) != null
            || trimToNull(record.getOxygenSaturation()) != null
            || trimToNull(record.getOxygenRate()) != null
            || trimToNull(record.getOxygenMode()) != null
            || trimToNull(record.getOxygenFlow()) != null
            || trimToNull(record.getIntakeName()) != null
            || trimToNull(record.getIntakeAmount()) != null
            || trimToNull(record.getIntakeRoute()) != null
            || trimToNull(record.getOutputName()) != null
            || trimToNull(record.getOutputAmount()) != null
            || trimToNull(record.getOutputColorCharacter()) != null
            || trimToNull(record.getSkinStatus()) != null
            || trimToNull(record.getTubeCare()) != null) {
            return true;
        }
        return false;
    }

    /**
     * 评估结构化载荷是否含至少一项纸质勾选/填写（BR-IP-NRC-003）。
     *
     * @param payload 评估载荷
     * @return 有实质内容为 true
     */
    private boolean hasMeaningfulAssessmentPayload(NursingAssessmentPayloadDto payload) {
        // 业务分支：未传评估载荷视为无内容
        if (payload == null) {
            return false;
        }
        // 业务分支：主要护理措施或评估日已填即满足
        if (trimToNull(payload.getNursingMeasures()) != null
            || trimToNull(payload.getAssessDate()) != null) {
            return true;
        }
        // 业务分支：体征/分区勾选文案任一项非空
        if (trimToNull(payload.getTemperature()) != null
            || trimToNull(payload.getPulse()) != null
            || trimToNull(payload.getRespiratory()) != null
            || trimToNull(payload.getBloodPressure()) != null
            || trimToNull(payload.getConsciousness()) != null
            || trimToNull(payload.getFacialExpression()) != null
            || trimToNull(payload.getMentalState()) != null
            || trimToNull(payload.getLanguage()) != null
            || trimToNull(payload.getDiet()) != null
            || trimToNull(payload.getNutrition()) != null
            || trimToNull(payload.getOralMucosa()) != null
            || trimToNull(payload.getAppetite()) != null
            || trimToNull(payload.getSleep()) != null
            || trimToNull(payload.getSelfCare()) != null
            || trimToNull(payload.getPosition()) != null
            || trimToNull(payload.getSkinColor()) != null
            || trimToNull(payload.getUrination()) != null
            || trimToNull(payload.getDefecation()) != null
            || trimToNull(payload.getIllnessAwareness()) != null
            || trimToNull(payload.getCaregiverAwareness()) != null
            || trimToNull(payload.getAdmissionEducation()) != null
            || trimToNull(payload.getAcceptance()) != null
            || trimToNull(payload.getChiefComplaint()) != null
            || trimToNull(payload.getAdmissionMethod()) != null
            || trimToNull(payload.getSecondhandSmoke()) != null) {
            return true;
        }
        // 业务分支：宣教方法/对象多选非空
        if (payload.getEducationMethod() != null && !payload.getEducationMethod().isEmpty()) {
            return true;
        }
        if (payload.getEducationTarget() != null && !payload.getEducationTarget().isEmpty()) {
            return true;
        }
        // 业务分支：带说明的单选组任一项有值/子项
        if (assessmentChoiceHasValue(payload.getPastHistory())
            || assessmentChoiceHasValue(payload.getDrugAllergy())
            || assessmentChoiceHasValue(payload.getAllergen())
            || assessmentChoiceHasValue(payload.getDrinking())
            || assessmentChoiceHasValue(payload.getSmoking())
            || assessmentChoiceHasValue(payload.getPreference())
            || assessmentChoiceHasValue(payload.getSleepAid())
            || assessmentChoiceHasValue(payload.getActivity())
            || assessmentChoiceHasValue(payload.getSkinElasticity())
            || assessmentChoiceHasValue(payload.getSkinIntegrity())) {
            return true;
        }
        return false;
    }

    /**
     * 血糖一日时段载荷是否含至少一个非空值（BR-IP-NRC-003）。
     *
     * @param payload 血糖载荷
     * @return 有实质内容为 true
     */
    private boolean hasMeaningfulGlucosePayload(NursingGlucosePayloadDto payload) {
        // 业务分支：未传血糖载荷视为无内容
        if (payload == null) {
            return false;
        }
        // 业务分支：七个时段任一非空即满足
        if (trimToNull(payload.getFasting()) != null
            || trimToNull(payload.getAfterBreakfast2h()) != null
            || trimToNull(payload.getBeforeLunch()) != null
            || trimToNull(payload.getAfterLunch2h()) != null
            || trimToNull(payload.getBeforeDinner()) != null
            || trimToNull(payload.getAfterDinner2h()) != null
            || trimToNull(payload.getBeforeSleep()) != null) {
            return true;
        }
        return false;
    }

    /**
     * 引流管一日观测载荷是否含至少一个非空值（BR-IP-NRC-003）。
     *
     * @param payload 引流管载荷
     * @return 有实质内容为 true
     */
    private boolean hasMeaningfulDrainagePayload(NursingDrainagePayloadDto payload) {
        // 业务分支：未传引流管载荷视为无内容
        if (payload == null) {
            return false;
        }
        // 业务分支：引流量或任一勾选观测非空即满足
        if (trimToNull(payload.getVolumeMl()) != null
            || trimToNull(payload.getCharacter()) != null
            || trimToNull(payload.getPatency()) != null
            || trimToNull(payload.getFixation()) != null
            || trimToNull(payload.getDressing()) != null) {
            return true;
        }
        // 业务分支：颜色多选中任一非空白文案即满足（忽略空串占位）
        if (payload.getColors() != null) {
            for (String color : payload.getColors()) {
                // 业务分支：命中有效颜色勾选
                if (trimToNull(color) != null) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 评估单选组是否含选中项、补充说明或多选子项。
     *
     * @param choice 单选组
     * @return 有内容为 true
     */
    private boolean assessmentChoiceHasValue(NursingAssessmentCheckboxGroupDto choice) {
        // 业务分支：未传单选组视为空
        if (choice == null) {
            return false;
        }
        // 业务分支：选中项或补充说明非空
        if (trimToNull(choice.getValue()) != null || trimToNull(choice.getDetail()) != null) {
            return true;
        }
        // 业务分支：多选子项非空（如过敏物质）
        if (choice.getItems() != null && !choice.getItems().isEmpty()) {
            return true;
        }
        return false;
    }

    /**
     * 纸质抬头：出院时间覆盖为业务出院时间（出院医嘱计划时间优先，防历史脏 end_time）。
     *
     * @param encounterSnapshot 就诊上下文
     * @return 抬头 DTO；snapshot 空则 null
     */
    private NursingRecordPaperHeaderDto toPaperHeaderWithBusinessDischarge(
        InpatientEncounterContextQueryModel encounterSnapshot) {
        NursingRecordPaperHeaderDto header = nursingRecordMapper.toPaperHeaderDto(encounterSnapshot);
        // 业务分支：无抬头或无就诊快照时直接返回
        if (header == null || encounterSnapshot == null) {
            return header;
        }
        // Asm：打印/纸质抬头出院日须为计划出院时间，不得用清床时刻
        header.setDischargeAt(
            businessDischargeTimeResolver.resolve(
                encounterSnapshot.getEncounterId(), encounterSnapshot.getEndTime()));
        // Asm：回填病案主档号（CR*，可空；评估单「病历号」用 patientBusNo，不用此字段）
        this.fillPaperHeaderMedcasno(header, encounterSnapshot.getEncounterId());
        return header;
    }

    /**
     * 按就诊回填纸质抬头病案号（未建档或无租户时留空）。
     *
     * @param header      已组装抬头
     * @param encounterId 就诊主键
     */
    private void fillPaperHeaderMedcasno(NursingRecordPaperHeaderDto header, Long encounterId) {
        // 业务分支：缺抬头或就诊时无法查主档
        if (header == null || encounterId == null) {
            return;
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        // 业务分支：无租户不查病案，避免跨租户误读
        if (tenantId == null) {
            return;
        }
        Map<Long, CaseRecord> byEncounter =
            caseRecordQueryService.mapByEncounterIds(tenantId, Collections.singletonList(encounterId));
        CaseRecord caseRecord = byEncounter.get(encounterId);
        // 业务分支：未建档或主档无号则纸质抬头病案号为空
        if (caseRecord == null) {
            return;
        }
        header.setMedcasno(trimToNull(caseRecord.getMedcasno()));
    }
}

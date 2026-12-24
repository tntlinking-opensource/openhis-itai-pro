/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.application.template.service;

import com.zxplat.framework.core.application.exception.ValidationException;
import com.zxplat.framework.core.infrastructure.security.ICurrentUser;
import com.zxplat.plugin.emr.application.documentType.response.DocumentTypeDto;
import com.zxplat.plugin.emr.application.documentType.response.DocumentTypeItemDto;
import com.zxplat.plugin.emr.application.template.response.TemplateDto;
import com.zxplat.plugin.emr.application.template.response.TemplatePageResponse;
import com.zxplat.plugin.emr.application.template.request.CopyTemplateRequest;
import com.zxplat.plugin.emr.application.template.request.CreateTemplateRequest;
import com.zxplat.plugin.emr.application.template.request.DeleteTemplateRequest;
import com.zxplat.plugin.emr.application.template.request.GetTemplateContentRequest;
import com.zxplat.plugin.emr.application.template.request.GetTemplateRequest;
import com.zxplat.plugin.emr.application.template.request.ListTemplatesForStationRequest;
import com.zxplat.plugin.emr.application.template.request.QueryTemplateRequest;
import com.zxplat.plugin.emr.application.template.request.SetTemplateEnabledRequest;
import com.zxplat.plugin.emr.application.template.request.UpdateTemplateRequest;
import com.zxplat.plugin.emr.application.documentType.request.QueryDocumentTypeRequest;
import com.zxplat.plugin.emr.application.documentType.service.DocumentTypeAppService;
import com.zxplat.plugin.emr.application.support.EmrQuerySupport;
import com.zxplat.plugin.emr.domain.template.TemplateScopeValidator;
import com.zxplat.plugin.emr.domain.template.command.CopyTemplateCommand;
import com.zxplat.plugin.emr.domain.template.command.CreateTemplateCommand;
import com.zxplat.plugin.emr.domain.template.command.DeleteTemplateCommand;
import com.zxplat.plugin.emr.domain.template.command.SetTemplateEnabledCommand;
import com.zxplat.plugin.emr.domain.template.command.UpdateTemplateCommand;
import com.zxplat.plugin.emr.domain.template.entity.Template;
import com.zxplat.plugin.emr.domain.enums.TemplateScopeLevel;
import com.zxplat.plugin.emr.domain.enums.TemplateStationKind;
import com.zxplat.plugin.emr.domain.template.repository.TemplateRepository;
import com.zxplat.plugin.emr.domain.template.service.TemplateDomainService;
import com.zxplat.plugin.emr.domain.document.service.DocumentManager;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 病历模板管理 → {@code POST /api/app/template/*}。
 * 维护模板内容、使用范围（个人/科室/全院）及医生站可见性。
 */
@Service
@Validated
public class TemplateAppService {

    private static final Map<String, String> ENCOUNTER_CLASS_DISPLAY = Map.of(
            "AMB", "门诊",
            "IMP", "住院",
            "OBSENC", "留观");

    private final TemplateRepository templateRepository;
    private final TemplateDomainService templateDomainService;
    private final DocumentManager documentManager;
    private final DocumentTypeAppService documentTypeAppService;
    private final ICurrentUser currentUser;

    public TemplateAppService(
            TemplateRepository templateRepository,
            TemplateDomainService templateDomainService,
            DocumentManager documentManager,
            DocumentTypeAppService documentTypeAppService,
            @Autowired(required = false) ICurrentUser currentUser) {
        this.templateRepository = templateRepository;
        this.templateDomainService = templateDomainService;
        this.documentManager = documentManager;
        this.documentTypeAppService = documentTypeAppService;
        this.currentUser = currentUser;
    }

    /**
     * 模板分页列表 → {@code POST /api/app/template/getList}
     *
     * @param request 分页与过滤条件
     * @return 模板分页（默认不含 content）
     */
    public TemplatePageResponse getList(@Valid QueryTemplateRequest request) {
        return pageTemplates(request);
    }

    /**
     * 医生站模板树：按门诊/住院场景与当前用户可见范围返回（不含 content）。
     */
    public List<TemplateDto> listForStation(@Valid ListTemplatesForStationRequest request) {
        // Gate：stationKind 须为门诊/住院枚举，否则无法映射就诊类别过滤
        TemplateStationKind stationKind = TemplateStationKind.fromCode(request.getStationKind());
        if (stationKind == null) {
            throw new ValidationException("stationKind 无效，须为 OUTPATIENT 或 INPATIENT");
        }
        // Pre：读取当前用户科室/个人 id，用于可见范围过滤
        Long practitionerId = null;
        Long organizationId = null;
        if (currentUser != null) {
            practitionerId = currentUser.getCurrentPractitionerId();
            organizationId = currentUser.getCurrentOrganizationUnitId();
        }
        // Cmd：按医生站可见性 Specification 查启用模板
        Specification<Template> spec = buildStationSpec(stationKind, practitionerId, organizationId, request);
        List<Template> templates = templateRepository.findAll(spec, Sort.by(Sort.Direction.ASC, "name"));
        // Asm：按 scope 排序并映射 DTO（不含 content）
        return templates.stream()
                .sorted(Comparator.comparingInt(t -> scopeSortOrder(t.getScopeLevel())))
                .map(t -> toTemplateDto(t, false))
                .collect(Collectors.toList());
    }

    /**
     * 模板维护页可选文书类型 → {@code POST /api/app/template/getDocumentTypes}
     *
     * @param request 透传至 documentType/getList
     * @return 精简 code/name 列表
     */
    public List<DocumentTypeItemDto> getDocumentTypes(QueryDocumentTypeRequest request) {
        QueryDocumentTypeRequest req;
        if (request != null) {
            req = request;
        } else {
            req = new QueryDocumentTypeRequest();
        }
        if (req.getEnabled() == null) {
            req.setEnabled(true);
        }
        return documentTypeAppService.getList(req).stream()
                .map(this::toDocumentTypeItemDtoFromDto)
                .collect(Collectors.toList());
    }

    /**
     * 获取模板正文 → {@code POST /api/app/template/getContent}
     *
     * @param request 含 templateId
     * @return 含 content 的模板 DTO，id 无效时返回 null
     */
    public TemplateDto getContent(@Valid GetTemplateContentRequest request) {
        if (request == null || !StringUtils.hasText(request.getTemplateId())) {
            return null;
        }
        GetTemplateRequest req = new GetTemplateRequest();
        req.setId(request.getTemplateId());
        return getTemplate(req);
    }

    /** {@link #createTemplate} 的 API 别名。 */
    public TemplateDto create(@Valid CreateTemplateRequest request) {
        return createTemplate(request);
    }

    /** {@link #updateTemplate} 的 API 别名。 */
    public TemplateDto update(@Valid UpdateTemplateRequest request) {
        return updateTemplate(request);
    }

    /** {@link #deleteTemplate} 的 API 别名。 */
    public void delete(@Valid DeleteTemplateRequest request) {
        deleteTemplate(request);
    }

    /**
     * 启用状态的文书类型精简列表 → {@code POST /api/app/template/getDocumentTypeList}
     *
     * @return code/name 列表
     */
    public List<DocumentTypeItemDto> getDocumentTypeList() {
        QueryDocumentTypeRequest req = new QueryDocumentTypeRequest();
        req.setEnabled(true);
        return getDocumentTypes(req);
    }

    /**
     * 模板分页（含 content）→ 内部及 {@link #getList} 共用。
     *
     * @param request 分页与 scope、文书类型等过滤
     * @return 分页结果
     */
    public TemplatePageResponse pageTemplates(@Valid QueryTemplateRequest request) {
        // Gate：归一化分页窗口
        int pageNo = EmrQuerySupport.resolvePageNo(request.getPageNo(), request.getPageIndex());
        int size = EmrQuerySupport.resolvePageSize(request.getPageSize());
        // Pre：组装过滤 Specification
        Specification<Template> spec = buildTemplateSpec(request);
        // Cmd：分页查模板。按名称+id 固定次序，避免无 Sort 时保存后 updated_at 变化导致列表跳动
        var templatePage = templateRepository.findAll(
                spec, PageRequest.of(pageNo - 1, size, Sort.by(Sort.Direction.ASC, "name", "id")));
        // Asm：映射分页响应（列表不含 content，避免医生站树回退 getList 时拖垮接口）
        TemplatePageResponse response = new TemplatePageResponse();
        response.setContent(templatePage.getContent().stream()
                .map(t -> toTemplateDto(t, false))
                .collect(Collectors.toList()));
        response.setTotalCount(templatePage.getTotalElements());
        return response;
    }

    /**
     * 按 id 查询模板（含 content）→ {@code POST /api/app/template/getTemplate}
     *
     * @param request 含模板 id 字符串
     * @return 模板详情，不存在时返回 null
     */
    public TemplateDto getTemplate(@Valid GetTemplateRequest request) {
        // Gate：id 为空直接返回 null
        if (request == null || !StringUtils.hasText(request.getId())) {
            return null;
        }
        // Pre：解析雪花 id 字符串
        Long templateId = parseTemplateId(request.getId());
        // Cmd + Asm：查未软删模板并映射 DTO
        return templateRepository.findByIdAndIsDeletedFalse(templateId)
                .map(t -> toTemplateDto(t, true))
                .orElse(null);
    }

    /**
     * 新建模板 → {@code POST /api/app/template/createTemplate}
     *
     * @param request 名称、文书类型、范围与 content；code 可空（空则领域层自动生成）
     * @return 持久化后的模板（含 content）
     */
    public TemplateDto createTemplate(@Valid CreateTemplateRequest request) {
        // Gate：请求体由校验注解约束；code 可空，空则领域分配
        // Pre：组装领域命令；医生站范围取当前登录会话（避免前端雪花精度问题）
        CreateTemplateCommand cmd = new CreateTemplateCommand();
        cmd.setName(request.getName());
        cmd.setCode(request.getCode());
        cmd.setDocumentTypeCode(request.getDocumentTypeCode());
        cmd.setEncounterTypeEnum(request.getEncounterTypeEnum());
        cmd.setContent(request.getContent());
        cmd.setEnabled(request.getEnabled());
        cmd.setEncounterClassCode(request.getEncounterClassCode());
        cmd.setFolder(request.getFolder());
        cmd.setParentId(parseOptionalLongId(request.getParentId(), "parentId"));
        if (Boolean.TRUE.equals(request.getFromDoctorStation())) {
            // 医生站另存：所有者/科室取会话，避免前端雪花精度问题（BR-EMR-TPL-005）
            applyDoctorStationScopeOnCreate(cmd, request);
        } else {
            cmd.setScopeLevel(resolveScopeLevelForCreate(request.getScopeLevel()));
            cmd.setOrganizationId(parseOptionalLongId(request.getOrganizationId(), "organizationId"));
            cmd.setOwnerPractitionerId(
                    resolveOwnerForCreate(parseOptionalLongId(request.getOwnerPractitionerId(), "ownerPractitionerId")));
        }
        // Cmd：领域写侧
        Template t = templateDomainService.createTemplate(cmd);
        // Asm：返回含 content 的 DTO
        return toTemplateDto(t, true);
    }

    /**
     * 更新模板 → {@code POST /api/app/template/updateTemplate}
     *
     * @param request 含 id 与待更新字段
     * @return 更新后的模板
     */
    public TemplateDto updateTemplate(@Valid UpdateTemplateRequest request) {
        // Pre：Request → Command（字符串 id 解析在应用层）
        UpdateTemplateCommand cmd = new UpdateTemplateCommand();
        cmd.setId(parseTemplateId(request.getId()));
        cmd.setName(request.getName());
        cmd.setCode(request.getCode());
        cmd.setDocumentTypeCode(request.getDocumentTypeCode());
        cmd.setScopeLevel(request.getScopeLevel());
        cmd.setEncounterClassCode(request.getEncounterClassCode());
        cmd.setEncounterTypeEnum(request.getEncounterTypeEnum());
        cmd.setContent(request.getContent());
        cmd.setEnabled(request.getEnabled());
        if (request.getOrganizationId() != null) {
            cmd.setOrganizationIdSpecified(true);
            cmd.setOrganizationId(parseOptionalLongId(request.getOrganizationId(), "organizationId"));
        }
        if (request.getOwnerPractitionerId() != null) {
            cmd.setOwnerPractitionerIdSpecified(true);
            cmd.setOwnerPractitionerId(parseOptionalLongId(request.getOwnerPractitionerId(), "ownerPractitionerId"));
        }
        if (Boolean.TRUE.equals(request.getParentIdSpecified())) {
            cmd.setParentIdSpecified(true);
            cmd.setParentId(parseOptionalLongId(request.getParentId(), "parentId"));
        }
        // Cmd + Asm
        return toTemplateDto(templateDomainService.updateTemplate(cmd), true);
    }

    /**
     * 软删除模板 → {@code POST /api/app/template/deleteTemplate}
     *
     * @param request 含模板 id
     */
    public void deleteTemplate(@Valid DeleteTemplateRequest request) {
        // Gate：id 为空则 noop
        if (request == null || !StringUtils.hasText(request.getId())) {
            return;
        }
        DeleteTemplateCommand cmd = new DeleteTemplateCommand();
        cmd.setId(parseTemplateId(request.getId()));
        templateDomainService.deleteTemplate(cmd);
    }

    /**
     * 启用/停用模板 → {@code POST /api/app/template/setTemplateEnabled}
     *
     * @param request 含 templateId 与 enabled
     */
    public void setTemplateEnabled(@Valid SetTemplateEnabledRequest request) {
        SetTemplateEnabledCommand cmd = new SetTemplateEnabledCommand();
        cmd.setTemplateId(parseTemplateId(request.getTemplateId()));
        cmd.setEnabled(request.getEnabled());
        templateDomainService.setTemplateEnabled(cmd);
    }

    /**
     * 复制模板 → {@code POST /api/app/template/copyTemplate}
     *
     * @param request 源模板 id；可选新名称与编码
     * @return 副本模板
     */
    public TemplateDto copyTemplate(@Valid CopyTemplateRequest request) {
        // Pre：源 id 与可选新名称/编码转入 Command；新 code 空则领域分配
        CopyTemplateCommand cmd = new CopyTemplateCommand();
        cmd.setSourceTemplateId(parseTemplateId(request.getSourceTemplateId()));
        cmd.setNewName(request.getNewName());
        cmd.setNewCode(request.getNewCode());
        // Cmd + Asm：复制写库后映射含 content 的 DTO
        return toTemplateDto(templateDomainService.copyTemplate(cmd), true);
    }

    /**
     * 创建请求的范围空则回退全院。
     *
     * @param raw 请求范围
     * @return PERSONAL / DEPARTMENT / HOSPITAL
     */
    private String resolveScopeLevelForCreate(String raw) {
        String normalized = TemplateScopeValidator.normalizeScopeLevel(raw);
        if (normalized != null) {
            return normalized;
        }
        return TemplateScopeLevel.HOSPITAL.getCode();
    }

    /**
     * 医生站「存为模版」：仅 PERSONAL / DEPARTMENT；
     * 个人所有者与科室 id <b>一律</b>取当前登录会话，忽略请求体中的雪花 id
     *（避免前端精度丢失或选了非当前登录科室，导致同科医生 listForStation 看不见）。
     */
    private void applyDoctorStationScopeOnCreate(CreateTemplateCommand cmd, CreateTemplateRequest request) {
        String scope = TemplateScopeValidator.normalizeScopeLevel(request.getScopeLevel());
        if (scope == null) {
            scope = TemplateScopeLevel.PERSONAL.getCode();
        }
        if (TemplateScopeLevel.PERSONAL.getCode().equals(scope)) {
            Long ownerId = null;
            if (currentUser != null) {
                ownerId = currentUser.getCurrentPractitionerId();
            }
            if (ownerId == null) {
                throw new ValidationException("当前账号未关联医务人员，无法保存个人模板");
            }
            cmd.setScopeLevel(TemplateScopeLevel.PERSONAL.getCode());
            cmd.setOrganizationId(null);
            cmd.setOwnerPractitionerId(ownerId);
            return;
        }
        if (TemplateScopeLevel.DEPARTMENT.getCode().equals(scope)) {
            Long orgId = null;
            if (currentUser != null) {
                orgId = currentUser.getCurrentOrganizationUnitId();
            }
            if (orgId == null) {
                throw new ValidationException("当前账号未选择登录科室，无法保存科室模板");
            }
            cmd.setScopeLevel(TemplateScopeLevel.DEPARTMENT.getCode());
            cmd.setOrganizationId(orgId);
            cmd.setOwnerPractitionerId(null);
            return;
        }
        throw new ValidationException("医生站仅支持另存为个人模板或科室模板");
    }

    /**
     * 个人模板所有者：请求有值用请求，否则取当前登录医务人员。
     *
     * @param requestedOwner 请求中的 owner
     * @return 所有者 id，均空则 null
     */
    private Long resolveOwnerForCreate(Long requestedOwner) {
        if (requestedOwner != null) {
            return requestedOwner;
        }
        if (currentUser != null && currentUser.getCurrentPractitionerId() != null) {
            return currentUser.getCurrentPractitionerId();
        }
        return null;
    }

    /**
     * 解析必填模板雪花 id 字符串；空或非数字拒绝。
     *
     * @param raw 请求 id
     * @return Long 主键
     */
    private static Long parseTemplateId(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new ValidationException("模板 ID 不能为空");
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ex) {
            throw new ValidationException("模板 ID 格式无效: " + raw);
        }
    }

    /** 可选雪花 ID：空则 null；非法则校验失败 */
    private static Long parseOptionalLongId(String raw, String fieldName) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ex) {
            throw new ValidationException(fieldName + " 格式无效: " + raw);
        }
    }

    /**
     * 医生站树排序：个人 → 科室 → 全院。
     *
     * @param scopeLevel 范围 code
     * @return 越小越靠前
     */
    private static int scopeSortOrder(String scopeLevel) {
        if (TemplateScopeLevel.PERSONAL.getCode().equals(scopeLevel)) {
            return 0;
        }
        if (TemplateScopeLevel.DEPARTMENT.getCode().equals(scopeLevel)) {
            return 1;
        }
        if (TemplateScopeLevel.HOSPITAL.getCode().equals(scopeLevel)) {
            return 2;
        }
        return 3;
    }

    /**
     * 医生站可见性：未删 + 站别就诊类别 + 启用 + 全院/本科室/本人 OR。
     *
     * @param stationKind     站别
     * @param practitionerId  当前医务人员
     * @param organizationId  当前登录科室
     * @param request         可选类型/启用过滤
     * @return Specification
     */
    private Specification<Template> buildStationSpec(
            TemplateStationKind stationKind,
            Long practitionerId,
            Long organizationId,
            ListTemplatesForStationRequest request) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("isDeleted"), false));
            predicates.add(cb.equal(root.get("encounterClassCode"), stationKind.getEncounterClassCode()));

            Boolean enabled = request.getEnabled();
            predicates.add(cb.equal(root.get("enabled"), enabled == null || enabled));

            if (StringUtils.hasText(request.getDocumentTypeCode())) {
                predicates.add(cb.equal(root.get("documentTypeCode"), request.getDocumentTypeCode().trim()));
            }

            List<Predicate> visibility = new ArrayList<>();
            visibility.add(cb.equal(root.get("scopeLevel"), TemplateScopeLevel.HOSPITAL.getCode()));
            if (organizationId != null) {
                visibility.add(cb.and(
                        cb.equal(root.get("scopeLevel"), TemplateScopeLevel.DEPARTMENT.getCode()),
                        cb.equal(root.get("organizationId"), organizationId)));
            }
            if (practitionerId != null) {
                visibility.add(cb.and(
                        cb.equal(root.get("scopeLevel"), TemplateScopeLevel.PERSONAL.getCode()),
                        cb.equal(root.get("ownerPractitionerId"), practitionerId)));
            }
            predicates.add(cb.or(visibility.toArray(new Predicate[0])));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * 维护页分页过滤：软删 + 类型/范围/就诊类别/科室/启用/关键字。
     *
     * @param request 查询条件
     * @return Specification
     */
    private Specification<Template> buildTemplateSpec(QueryTemplateRequest request) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("isDeleted"), false));
            if (request.getDocumentTypeCode() != null && !request.getDocumentTypeCode().isEmpty()) {
                predicates.add(cb.equal(root.get("documentTypeCode"), request.getDocumentTypeCode()));
            }
            if (StringUtils.hasText(request.getScopeLevel())) {
                predicates.add(cb.equal(
                        root.get("scopeLevel"),
                        TemplateScopeValidator.normalizeScopeLevel(request.getScopeLevel())));
            }
            if (StringUtils.hasText(request.getEncounterClassCode())) {
                predicates.add(cb.equal(
                        root.get("encounterClassCode"),
                        TemplateScopeValidator.normalizeEncounterClassCode(request.getEncounterClassCode())));
            }
            if (request.getOrganizationId() != null) {
                predicates.add(cb.equal(root.get("organizationId"), request.getOrganizationId()));
            }
            Boolean enabled = request.getEnabled();
            if (enabled != null) {
                predicates.add(cb.equal(root.get("enabled"), enabled));
            }
            String key = request.getSearchKey();
            if (key == null || key.isEmpty()) {
                key = request.getKeyword();
            }
            if (key != null && !key.isEmpty()) {
                String pattern = "%" + key.trim() + "%";
                predicates.add(cb.or(
                        cb.like(root.get("name"), pattern),
                        cb.like(root.get("code"), pattern)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * 模板实体 → 维护/医生站 DTO；列表路径不带 content。
     *
     * @param t               实体
     * @param includeContent  是否带正文
     * @return DTO
     */
    private TemplateDto toTemplateDto(Template t, boolean includeContent) {
        TemplateDto dto = new TemplateDto();
        dto.setId(t.getId());
        dto.setName(t.getName());
        dto.setCode(t.getCode());
        dto.setDocumentTypeCode(t.getDocumentTypeCode());
        if (StringUtils.hasText(t.getDocumentTypeCode())) {
            try {
                documentManager.getDocumentTypeByCode(t.getDocumentTypeCode())
                        .ifPresent(dt -> dto.setDocumentTypeName(dt.getName()));
            } catch (RuntimeException ignored) {
                // 分类列迁移未落地等场景：列表仍可用，仅缺少类型中文名
            }
        }
        dto.setScopeLevel(t.getScopeLevel());
        TemplateScopeLevel scopeLevel = TemplateScopeLevel.fromCode(t.getScopeLevel());
        if (scopeLevel != null) {
            dto.setScopeLevelName(scopeLevel.getDisplay());
        } else {
            dto.setScopeLevelName(t.getScopeLevel());
        }
        dto.setOrganizationId(t.getOrganizationId());
        dto.setOwnerPractitionerId(t.getOwnerPractitionerId());
        dto.setParentId(t.getParentId());
        dto.setFolder(Boolean.TRUE.equals(t.getFolder()));
        dto.setEncounterClassCode(t.getEncounterClassCode());
        dto.setEncounterClassName(resolveEncounterClassDisplay(t.getEncounterClassCode()));
        dto.setEncounterClassEnum(t.getEncounterClassEnum());
        dto.setEncounterTypeEnum(t.getEncounterTypeEnum());
        if (includeContent) {
            dto.setContent(t.getContent());
        }
        dto.setEnabled(t.getEnabled());
        dto.setIsEnabled(t.getEnabled());
        dto.setCreatedAt(t.getCreatedAt());
        dto.setUpdatedAt(t.getUpdatedAt());
        dto.setCreatedBy(t.getCreatedBy());
        dto.setUpdatedBy(t.getUpdatedBy());
        return dto;
    }

    /**
     * 就诊类别 code → 中文名；未知 code 原样返回。
     *
     * @param code AMB/IMP/OBSENC
     * @return 展示名或原 code
     */
    private static String resolveEncounterClassDisplay(String code) {
        if (!StringUtils.hasText(code)) {
            return null;
        }
        return ENCOUNTER_CLASS_DISPLAY.getOrDefault(code.trim().toUpperCase(), code);
    }

    /**
     * 文书类型维护 DTO → 模板页下拉项（仅 code/name）。
     *
     * @param dto 类型 DTO
     * @return 下拉项
     */
    private DocumentTypeItemDto toDocumentTypeItemDtoFromDto(DocumentTypeDto dto) {
        DocumentTypeItemDto item = new DocumentTypeItemDto();
        item.setCode(dto.getCode());
        item.setName(dto.getName());
        return item;
    }
}

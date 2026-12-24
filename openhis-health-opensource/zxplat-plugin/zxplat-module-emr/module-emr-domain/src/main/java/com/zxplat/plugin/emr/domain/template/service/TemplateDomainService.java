/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.domain.template.service;

import com.zxplat.plugin.emr.domain.enums.TemplateScopeLevel;
import com.zxplat.plugin.emr.domain.share.constants.EmrGeneratedCodeConstants;
import com.zxplat.plugin.emr.domain.template.ProgressNoteTemplateCodes;
import com.zxplat.plugin.emr.domain.template.TemplateScopeValidator;
import com.zxplat.plugin.emr.domain.template.command.CopyTemplateCommand;
import com.zxplat.plugin.emr.domain.template.command.CreateTemplateCommand;
import com.zxplat.plugin.emr.domain.template.command.DeleteTemplateCommand;
import com.zxplat.plugin.emr.domain.template.command.SetTemplateEnabledCommand;
import com.zxplat.plugin.emr.domain.template.command.UpdateTemplateCommand;
import com.zxplat.plugin.emr.domain.template.entity.Template;
import com.zxplat.plugin.emr.domain.template.repository.TemplateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 病历模板写侧领域服务（DM-EMR-002）。
 * 收敛编码唯一、范围字段组合、同表一层文件夹（parent_id）、软删与启用切换。
 */
@Service("emrTemplateDomainService")
@RequiredArgsConstructor
public class TemplateDomainService {

    private final TemplateRepository templateRepository;

    /**
     * 新建模板或同表文件夹。
     *
     * @param cmd 创建命令（范围字段须已由应用层解析会话）
     * @return 持久化后的实体
     */
    @Transactional
    public Template createTemplate(CreateTemplateCommand cmd) {
        // Gate：编码空则分配；非空则校验唯一
        String code = normalizeTemplateCode(cmd.getCode());
        if (code.isEmpty()) {
            // 调用方未填编码：领域分配 TPL+UUID，避免维护页/医生站另存手填
            code = allocateTemplateCode();
        } else if (templateRepository.findByCodeAndIsDeletedFalse(code).isPresent()) {
            throw new IllegalArgumentException("模板编码已存在: " + code);
        }
        // Pre：组装实体并校验范围
        Template t = new Template();
        t.setName(cmd.getName());
        t.setCode(code);
        t.setDocumentTypeCode(cmd.getDocumentTypeCode());
        applyScopeFields(
                t,
                resolveScopeLevelForCreate(cmd.getScopeLevel()),
                cmd.getOrganizationId(),
                cmd.getOwnerPractitionerId(),
                cmd.getEncounterClassCode());
        boolean asFolder = Boolean.TRUE.equals(cmd.getFolder());
        applyFolderAndParentOnCreate(t, asFolder, cmd.getParentId());
        t.setEncounterTypeEnum(cmd.getEncounterTypeEnum());
        if (asFolder) {
            // 文件夹无正文、无文书类型（BR-EMR-TPL-008）
            t.setContent(null);
            t.setDocumentTypeCode(null);
        } else {
            t.setContent(cmd.getContent());
        }
        if (cmd.getEnabled() != null) {
            t.setEnabled(cmd.getEnabled());
        } else {
            t.setEnabled(true);
        }
        // Cmd：持久化
        return templateRepository.save(t);
    }

    /**
     * 增量更新模板（文件夹可改名；模板可改挂载父文件夹）。
     *
     * @param cmd 更新命令
     * @return 更新后的实体
     */
    @Transactional
    public Template updateTemplate(UpdateTemplateCommand cmd) {
        // Pre：加载现有模板
        Template t = templateRepository.findByIdAndIsDeletedFalse(cmd.getId())
                .orElseThrow(() -> new IllegalArgumentException("模板不存在: " + cmd.getId()));
        // Cmd：增量合并字段
        if (cmd.getName() != null) {
            t.setName(cmd.getName());
        }
        if (cmd.getCode() != null) {
            String nextCode = normalizeTemplateCode(cmd.getCode());
            String currentCode = normalizeTemplateCode(t.getCode());
            // 预制病程靠 PN_ 编码关联，改码等于拆掉续写默认项
            if (ProgressNoteTemplateCodes.isPreset(currentCode)
                    && !currentCode.equalsIgnoreCase(nextCode)) {
                throw new IllegalArgumentException("平台预制病程模板不允许修改编码");
            }
            Optional<Template> existing = templateRepository.findByCodeAndIsDeletedFalse(cmd.getCode());
            if (existing.isPresent() && !existing.get().getId().equals(cmd.getId())) {
                throw new IllegalArgumentException("模板编码已存在: " + cmd.getCode());
            }
            t.setCode(cmd.getCode());
        }
        if (cmd.getDocumentTypeCode() != null && !Boolean.TRUE.equals(t.getFolder())) {
            t.setDocumentTypeCode(cmd.getDocumentTypeCode());
        }
        if (cmd.getScopeLevel() != null
                || cmd.getEncounterClassCode() != null
                || cmd.isOrganizationIdSpecified()
                || cmd.isOwnerPractitionerIdSpecified()) {
            String scope;
            if (cmd.getScopeLevel() != null) {
                scope = cmd.getScopeLevel();
            } else {
                scope = t.getScopeLevel();
            }
            Long orgId;
            if (cmd.isOrganizationIdSpecified()) {
                orgId = cmd.getOrganizationId();
            } else {
                orgId = t.getOrganizationId();
            }
            Long ownerId;
            if (cmd.isOwnerPractitionerIdSpecified()) {
                ownerId = cmd.getOwnerPractitionerId();
            } else {
                ownerId = t.getOwnerPractitionerId();
            }
            String encounterClass;
            if (cmd.getEncounterClassCode() != null) {
                encounterClass = cmd.getEncounterClassCode();
            } else {
                encounterClass = t.getEncounterClassCode();
            }
            applyScopeFields(t, scope, orgId, ownerId, encounterClass);
        }
        if (cmd.getEncounterTypeEnum() != null) {
            t.setEncounterTypeEnum(cmd.getEncounterTypeEnum());
        }
        if (cmd.getContent() != null && !Boolean.TRUE.equals(t.getFolder())) {
            t.setContent(cmd.getContent());
        }
        if (cmd.getEnabled() != null) {
            t.setEnabled(cmd.getEnabled());
        }
        if (cmd.isParentIdSpecified()) {
            applyParentIdOnUpdate(t, cmd.getParentId());
        }
        // Asm：保存
        return templateRepository.save(t);
    }

    /**
     * 软删除模板；若为文件夹则先清空子模板的 parent_id。
     *
     * @param cmd 删除命令
     */
    @Transactional
    public void deleteTemplate(DeleteTemplateCommand cmd) {
        if (cmd == null || cmd.getId() == null) {
            return;
        }
        Template t = templateRepository.findByIdAndIsDeletedFalse(cmd.getId())
                .orElseThrow(() -> new IllegalArgumentException("模板不存在: " + cmd.getId()));
        // 预制病程（PN_FIRST / PN_DAILY / PN_SENIOR 等）只允许改名称和正文
        if (ProgressNoteTemplateCodes.isPreset(t.getCode())) {
            throw new IllegalArgumentException("平台预制病程模板不允许删除，仅可编辑内容和名称");
        }
        if (Boolean.TRUE.equals(t.getFolder())) {
            List<Template> children = templateRepository.findByParentIdAndIsDeletedFalse(t.getId());
            for (Template child : children) {
                child.setParentId(null);
                templateRepository.save(child);
            }
        }
        t.setIsDeleted(true);
        templateRepository.save(t);
    }

    /**
     * 启用/停用模板。
     *
     * @param cmd 启用命令
     */
    @Transactional
    public void setTemplateEnabled(SetTemplateEnabledCommand cmd) {
        Template t = templateRepository.findByIdAndIsDeletedFalse(cmd.getTemplateId())
                .orElseThrow(() -> new IllegalArgumentException("模板不存在: " + cmd.getTemplateId()));
        t.setEnabled(Boolean.TRUE.equals(cmd.getEnabled()));
        templateRepository.save(t);
    }

    /**
     * 复制模板（范围与内容继承源模板；文件夹不可复制）。
     *
     * @param cmd 复制命令
     * @return 新模板实体
     */
    @Transactional
    public Template copyTemplate(CopyTemplateCommand cmd) {
        // 前置校验：源存在且非文件夹（BR-EMR-TPL-008）
        Template source = templateRepository.findByIdAndIsDeletedFalse(cmd.getSourceTemplateId())
                .orElseThrow(() -> new IllegalArgumentException("源模板不存在: " + cmd.getSourceTemplateId()));
        if (Boolean.TRUE.equals(source.getFolder())) {
            throw new IllegalArgumentException("文件夹不支持复制");
        }
        String newCode = normalizeTemplateCode(cmd.getNewCode());
        if (newCode.isEmpty()) {
            // 未指定新编码：重新分配，禁止沿用源模板 code 或简单加 _copy
            newCode = allocateTemplateCode();
        } else if (templateRepository.findByCodeAndIsDeletedFalse(newCode).isPresent()) {
            throw new IllegalArgumentException("新模板编码已存在: " + newCode);
        }
        Template t = new Template();
        if (cmd.getNewName() != null) {
            t.setName(cmd.getNewName());
        } else {
            // 未指定新名称：在源名称后加「（副本）」便于列表辨认
            t.setName(source.getName() + "（副本）");
        }
        t.setCode(newCode);
        t.setDocumentTypeCode(source.getDocumentTypeCode());
        applyScopeFields(
                t,
                source.getScopeLevel(),
                source.getOrganizationId(),
                source.getOwnerPractitionerId(),
                source.getEncounterClassCode());
        t.setEncounterTypeEnum(source.getEncounterTypeEnum());
        t.setContent(source.getContent());
        t.setEnabled(source.getEnabled());
        t.setFolder(Boolean.FALSE);
        // 副本继承源模板挂载的父文件夹（全院无 parent）
        if (TemplateScopeLevel.HOSPITAL.getCode().equals(t.getScopeLevel())) {
            t.setParentId(null);
        } else {
            t.setParentId(source.getParentId());
        }
        // 持久化：insert 新行
        return templateRepository.save(t);
    }

    /**
     * 创建时写入 is_folder / parent_id；全院不允许文件夹与挂载。
     *
     * @param t        待写入实体
     * @param asFolder 是否文件夹
     * @param parentId 父文件夹 id
     */
    private void applyFolderAndParentOnCreate(Template t, boolean asFolder, Long parentId) {
        if (TemplateScopeLevel.HOSPITAL.getCode().equals(t.getScopeLevel())) {
            if (asFolder) {
                throw new IllegalArgumentException("全院模板不支持文件夹");
            }
            t.setFolder(Boolean.FALSE);
            t.setParentId(null);
            return;
        }
        if (asFolder) {
            if (parentId != null) {
                throw new IllegalArgumentException("文件夹仅支持一层，不能再挂父文件夹");
            }
            t.setFolder(Boolean.TRUE);
            t.setParentId(null);
            return;
        }
        t.setFolder(Boolean.FALSE);
        t.setParentId(resolveValidParentId(t, parentId));
    }

    /**
     * 更新时覆盖 parent_id；文件夹自身不允许挂父。
     *
     * @param t        已有实体
     * @param parentId 新父 id（null=取消分组）
     */
    private void applyParentIdOnUpdate(Template t, Long parentId) {
        if (Boolean.TRUE.equals(t.getFolder())) {
            if (parentId != null) {
                throw new IllegalArgumentException("文件夹仅支持一层，不能再挂父文件夹");
            }
            t.setParentId(null);
            return;
        }
        if (TemplateScopeLevel.HOSPITAL.getCode().equals(t.getScopeLevel())) {
            t.setParentId(null);
            return;
        }
        t.setParentId(resolveValidParentId(t, parentId));
    }

    /**
     * 校验父节点存在、为文件夹、且与子模板同 scope/归属。
     *
     * @param child    子模板（已写好 scope 字段）
     * @param parentId 父 id；null 表示未分组
     * @return 规范化后的 parentId
     */
    private Long resolveValidParentId(Template child, Long parentId) {
        if (parentId == null) {
            return null;
        }
        Template parent = templateRepository.findByIdAndIsDeletedFalse(parentId)
                .orElseThrow(() -> new IllegalArgumentException("父文件夹不存在: " + parentId));
        if (!Boolean.TRUE.equals(parent.getFolder())) {
            throw new IllegalArgumentException("父节点必须是文件夹");
        }
        if (!sameScopeOwner(child, parent)) {
            throw new IllegalArgumentException("父文件夹与模板使用范围不一致");
        }
        return parent.getId();
    }

    /**
     * 子模板与文件夹是否同 scope 且同个人/科室归属。
     *
     * @param child  子模板
     * @param parent 文件夹
     * @return 是否一致
     */
    private static boolean sameScopeOwner(Template child, Template parent) {
        if (child.getScopeLevel() == null || !child.getScopeLevel().equals(parent.getScopeLevel())) {
            return false;
        }
        if (TemplateScopeLevel.PERSONAL.getCode().equals(child.getScopeLevel())) {
            if (child.getOwnerPractitionerId() == null || parent.getOwnerPractitionerId() == null) {
                return false;
            }
            return child.getOwnerPractitionerId().equals(parent.getOwnerPractitionerId());
        }
        if (TemplateScopeLevel.DEPARTMENT.getCode().equals(child.getScopeLevel())) {
            if (child.getOrganizationId() == null || parent.getOrganizationId() == null) {
                return false;
            }
            return child.getOrganizationId().equals(parent.getOrganizationId());
        }
        return false;
    }

    /**
     * 创建时范围空则回退全院，避免未填 scope 写出非法组合。
     *
     * @param raw 请求范围
     * @return 规范化后的 PERSONAL / DEPARTMENT / HOSPITAL
     */
    private String resolveScopeLevelForCreate(String raw) {
        String normalized = TemplateScopeValidator.normalizeScopeLevel(raw);
        if (normalized != null) {
            return normalized;
        }
        return TemplateScopeLevel.HOSPITAL.getCode();
    }

    /**
     * 按范围归一化并写入模板；PERSONAL 时 owner 须已由调用方解析。
     *
     * @param t                    待写入实体
     * @param scopeLevelRaw        原始范围
     * @param organizationId       科室 id（DEPARTMENT 用）
     * @param ownerPractitionerId  个人所有者（PERSONAL 用）
     * @param encounterClassCode   就诊类别
     */
    private void applyScopeFields(
            Template t,
            String scopeLevelRaw,
            Long organizationId,
            Long ownerPractitionerId,
            String encounterClassCode) {
        String scope = TemplateScopeValidator.normalizeScopeLevel(scopeLevelRaw);
        if (scope == null) {
            scope = TemplateScopeLevel.HOSPITAL.getCode();
        }
        Long orgId = organizationId;
        Long ownerId = ownerPractitionerId;
        if (TemplateScopeLevel.HOSPITAL.getCode().equals(scope)) {
            orgId = null;
            ownerId = null;
        } else if (TemplateScopeLevel.DEPARTMENT.getCode().equals(scope)) {
            ownerId = null;
        } else if (TemplateScopeLevel.PERSONAL.getCode().equals(scope)) {
            orgId = null;
        }
        String encounterCode = TemplateScopeValidator.normalizeEncounterClassCode(encounterClassCode);
        TemplateScopeValidator.validateForSave(scope, orgId, ownerId, encounterCode);
        t.setScopeLevel(scope);
        t.setOrganizationId(orgId);
        t.setOwnerPractitionerId(ownerId);
        t.setEncounterClassCode(encounterCode);
    }

    /**
     * 模板编码 trim；null 视为空串，交给后续空则分配 / 非空则唯一校验。
     *
     * @param code 原始编码
     * @return trim 后编码，null 时为空串
     */
    private static String normalizeTemplateCode(String code) {
        if (code == null) {
            return "";
        }
        return code.trim();
    }

    /**
     * 分配唯一模板编码：{@code TPL} + UUID 去横线前 16 位大写（总长 19 ≤ 64）。
     * 与未软删编码冲突时有限次重试。
     *
     * @return 未占用的编码
     */
    private String allocateTemplateCode() {
        int attempt = 0;
        while (attempt < EmrGeneratedCodeConstants.ALLOCATE_MAX_ATTEMPTS) {
            attempt++;
            String uuidPart = UUID.randomUUID().toString().replace("-", "");
            String code = EmrGeneratedCodeConstants.TEMPLATE_CODE_PREFIX
                    + uuidPart.substring(0, EmrGeneratedCodeConstants.UUID_HEX_PREFIX_LEN).toUpperCase();
            if (templateRepository.findByCodeAndIsDeletedFalse(code).isEmpty()) {
                return code;
            }
        }
        throw new IllegalArgumentException("无法生成唯一的模板编码，请重试");
    }
}

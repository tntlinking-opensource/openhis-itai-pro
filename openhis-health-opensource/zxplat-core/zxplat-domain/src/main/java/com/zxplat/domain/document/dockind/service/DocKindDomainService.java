/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.document.dockind.service;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.domain.diagnosis.vitalsign.enums.NursingDocKindEnum;
import com.zxplat.domain.document.dockind.command.SetDocKindOrgEnabledCommand;
import com.zxplat.domain.document.dockind.command.UpsertDocKindOrgCommand;
import com.zxplat.domain.document.dockind.entity.DocKindOrgEntity;
import com.zxplat.domain.document.dockind.repository.DocKindOrgRepository;
import com.zxplat.domain.share.constants.DocKindConstants;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 单据种类配置写侧领域服务（DM-CUS-016）。
 *
 * <p>聚合边界：单表 {@code cus_kind_def_org}；不解析组织树。首期不发领域事件。
 * 不变量：组织×code 唯一、表单名称必填、isDefault 同组织至多一条、新建 code∈NursingDocKindEnum；
 * 配置页更新锁定 code。</p>
 */
@Service
@RequiredArgsConstructor
public class DocKindDomainService {

    private final DocKindOrgRepository orgRepository;

    /**
     * 新增或更新组织配置行；{@code isDefault=true} 时先清同组织其它默认。
     *
     * <p>新建留给表单生成；配置页仅带 id 更新（种类编码只读）。</p>
     *
     * @param cmd 组织配置命令
     * @return 行主键
     * @throws BusinessException 唯一冲突 / 枚举白名单失败 / 行不存在 / 表单名称空
     */
    public Long upsertOrgEnablement(UpsertDocKindOrgCommand cmd) {
        // 前置校验
        if (cmd == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "保存单据种类配置失败：命令不能为空");
        }
        // 业务分支：组织主键缺失则无法落行
        if (cmd.getOrgId() == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "组织标识不能为空");
        }
        Long tenantId = this.requireTenantId();
        String formName = trimToNull(cmd.getLabel());
        // 业务分支：表单名称必填（下拉展示）
        if (StringUtils.isEmpty(formName)) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "表单名称不能为空");
        }

        DocKindOrgEntity entity;
        boolean creatingNew = cmd.getId() == null;
        // 加载/组装：配置页仅编辑既有行；新建留给表单生成链路
        if (!creatingNew) {
            entity = this.requireOrgEnablement(cmd.getId());
            // 业务分支：种类编码配置页只读，更新时忽略入参改码
            String lockedCode = entity.getDocKindCode();
            this.assertOrgCodeUnique(tenantId, cmd.getOrgId(), lockedCode, entity.getId());
            entity.setOrgId(cmd.getOrgId());
            entity.setDocKindCode(lockedCode);
        } else {
            String docKindCode = trimToNull(cmd.getDocKindCode());
            // 业务分支：生成表单写入须带种类编码
            if (StringUtils.isEmpty(docKindCode)) {
                throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "单据种类编码不能为空");
            }
            this.assertNursingDocKindCode(docKindCode);
            entity = new DocKindOrgEntity();
            entity.setTenantId(tenantId);
            this.assertOrgCodeUnique(tenantId, cmd.getOrgId(), docKindCode, null);
            entity.setOrgId(cmd.getOrgId());
            entity.setDocKindCode(docKindCode);
        }
        entity.setLabel(formName);
        entity.setUiKey(trimToNull(cmd.getUiKey()));
        // 业务分支：uiKey 禁止路径形态
        entity.assertUiKeyShape();
        // 业务分支：入参带排序则覆盖；否则新建或缺省行用 100
        if (cmd.getSortNo() != null) {
            entity.setSortNo(cmd.getSortNo());
        } else if (entity.getSortNo() == null) {
            entity.setSortNo(DocKindConstants.DEFAULT_SORT_NO);
        }
        Boolean isDefault = cmd.getIsDefault();
        // 业务分支：未传 isDefault 时：新建 false，更新保留原值
        if (isDefault == null) {
            // 业务分支：新建无默认旗则落 false，避免误占默认位
            if (creatingNew) {
                isDefault = Boolean.FALSE;
            } else {
                isDefault = entity.getIsDefault();
            }
        }
        // 业务分支：原行默认旗亦空时兜底 false，满足非空列
        if (isDefault == null) {
            isDefault = Boolean.FALSE;
        }
        entity.setIsDefault(isDefault);
        // 业务分支：入参带启用则覆盖；否则缺省 true
        if (cmd.getEnabled() != null) {
            entity.setEnabled(cmd.getEnabled());
        } else if (entity.getEnabled() == null) {
            entity.setEnabled(Boolean.TRUE);
        }
        entity.setPrintTemplateCode(trimToNull(cmd.getPrintTemplateCode()));
        entity.setRemark(trimToNull(cmd.getRemark()));

        entity.assertRequiredFields();

        // 业务分支：设为默认时先清同组织其它默认旗
        if (Boolean.TRUE.equals(isDefault)) {
            this.clearOtherDefaults(tenantId, cmd.getOrgId(), entity.getId());
        }

        // 持久化（首期不发领域事件）
        DocKindOrgEntity saved = orgRepository.save(entity);
        return saved.getId();
    }

    /**
     * 启停组织配置行。
     *
     * @param cmd 启停命令
     * @throws BusinessException 行不存在或参数非法
     */
    public void setOrgEnablementEnabled(SetDocKindOrgEnabledCommand cmd) {
        // 前置校验
        if (cmd == null || cmd.getId() == null || cmd.getEnabled() == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "启停失败：id/enabled 不能为空");
        }
        // 加载/组装聚合
        DocKindOrgEntity entity = this.requireOrgEnablement(cmd.getId());
        entity.setEnabled(cmd.getEnabled());
        // 持久化
        orgRepository.save(entity);
    }

    /**
     * 要求当前租户上下文非空。
     *
     * @return 租户主键
     * @throws BusinessException 未绑定租户时
     */
    private Long requireTenantId() {
        Long tenantId = TenantUtils.getCurrentTenantId();
        // 业务分支：无租户则拒绝，避免跨租户误写
        if (tenantId == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "租户上下文缺失");
        }
        return tenantId;
    }

    /**
     * 按主键加载未删组织配置行；不存在则抛 EX-DOC-KIND-301。
     *
     * @param id 行主键
     * @return 配置行实体
     */
    private DocKindOrgEntity requireOrgEnablement(Long id) {
        DocKindOrgEntity entity = orgRepository.findByIdAndIsDeletedFalse(id).orElse(null);
        // 业务分支：行已删或不存在时拒绝，避免对幽灵行更新
        if (entity == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_301, "单据种类配置不存在或已删除，请刷新后重试");
        }
        return entity;
    }

    /**
     * 校验 code 属于 NursingDocKindEnum。
     *
     * @param code 种类编码
     */
    private void assertNursingDocKindCode(String code) {
        // 业务分支：空码直接拒绝，避免脏枚举落库
        if (StringUtils.isEmpty(code)) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_202, "不支持的单据种类");
        }
        // 业务分支：遍历白名单匹配编码
        for (NursingDocKindEnum item : NursingDocKindEnum.values()) {
            // 业务分支：命中枚举白名单则通过
            if (item.getCode().equals(code)) {
                return;
            }
        }
        throw new BusinessException(DocKindConstants.EX_DOC_KIND_202, "不支持的单据种类");
    }

    /**
     * 校验同组织同种类唯一。
     *
     * @param tenantId    租户
     * @param orgId       组织
     * @param docKindCode 种类编码
     * @param excludeId   更新时排除自身；新建传 null
     */
    private void assertOrgCodeUnique(Long tenantId, Long orgId, String docKindCode, Long excludeId) {
        boolean conflict;
        // 业务分支：新建全量冲突检查；更新排除自身
        if (excludeId == null) {
            conflict = orgRepository.existsByTenantIdAndOrgIdAndDocKindCodeAndIsDeletedFalse(
                tenantId, orgId, docKindCode);
        } else {
            conflict = orgRepository.existsByTenantIdAndOrgIdAndDocKindCodeAndIsDeletedFalseAndIdNot(
                tenantId, orgId, docKindCode, excludeId);
        }
        // 业务分支：同组织同码已存在则拒绝，保证 UK 语义
        if (conflict) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_201, "该组织已配置相同单据种类");
        }
    }

    /**
     * 清除同组织其它默认旗，保留 {@code keepId}（可为 null 表示新建行尚未有 id）。
     *
     * @param tenantId 租户
     * @param orgId    组织
     * @param keepId   当前行主键；新建时为 null
     */
    private void clearOtherDefaults(Long tenantId, Long orgId, Long keepId) {
        List<DocKindOrgEntity> defaults =
            orgRepository.findAllByTenantIdAndOrgIdAndIsDefaultTrueAndIsDeletedFalse(tenantId, orgId);
        // 业务分支：逐行清同组织其它默认旗
        for (DocKindOrgEntity row : defaults) {
            // 业务分支：跳过当前行自身，避免清掉即将保存的默认
            if (keepId != null && keepId.equals(row.getId())) {
                continue;
            }
            row.clearDefaultFlag();
            orgRepository.save(row);
        }
    }
}

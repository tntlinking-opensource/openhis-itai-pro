/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.basic.dockind.service;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.application.basic.dockind.dto.DocKindOrgDto;
import com.zxplat.application.basic.dockind.dto.DocKindOptionDto;
import com.zxplat.application.basic.dockind.mapper.DocKindMapper;
import com.zxplat.application.basic.dockind.request.ListDocKindOptionsByOrgRequest;
import com.zxplat.application.basic.dockind.request.PageDocKindOrgsRequest;
import com.zxplat.application.basic.dockind.request.SetDocKindOrgEnabledRequest;
import com.zxplat.application.basic.dockind.request.UpsertDocKindOrgRequest;
import com.zxplat.application.basic.dockind.response.ListDocKindOptionsByOrgResponse;
import com.zxplat.application.basic.dockind.response.UpsertDocKindOrgResponse;
import com.zxplat.application.shared.pagination.PagedResultBuilder;
import com.zxplat.application.shared.validator.CurrentPractitionerResolver;
import com.zxplat.domain.administration.organization.entity.Organization;
import com.zxplat.domain.administration.organization.service.OrganizationQueryService;
import com.zxplat.domain.document.dockind.command.SetDocKindOrgEnabledCommand;
import com.zxplat.domain.document.dockind.queries.model.DocKindOrgPageItemQueryModel;
import com.zxplat.domain.document.dockind.queries.model.DocKindOptionQueryModel;
import com.zxplat.domain.document.dockind.service.DocKindDomainService;
import com.zxplat.domain.document.dockind.service.DocKindQueryService;
import com.zxplat.domain.share.constants.DocKindConstants;
import com.zxplat.framework.core.application.dto.PagedResult;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.paging.PageWindowGate;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 单据种类配置应用服务（AS-BAS-CFG-002）。
 *
 * <p>职责：维护 {@code cus_kind_def_org}（编辑/启停；行由表单生成写入）；按 org 解析护理 init options。
 * 平台定义表已废弃。</p>
 *
 * <p>接入：{@code AppServiceControllerRegistrar → POST /api/app/docKind/{methodName}}；不另写 RestController。</p>
 */
@Service
@RequiredArgsConstructor
public class DocKindAppService {

    /** 单据种类读侧。 */
    private final DocKindQueryService docKindQueryService;

    /** 单据种类写侧。 */
    private final DocKindDomainService docKindDomainService;

    /** Request/读模型与 DTO、命令映射。 */
    private final DocKindMapper docKindMapper;

    /** 组织存在性与医院根解析。 */
    private final OrganizationQueryService organizationQueryService;

    /** 写路径操作人门控（B.6.5）。 */
    private final CurrentPractitionerResolver currentPractitionerResolver;

    /** 分页窗口门控。 */
    private final PageWindowGate pageWindowGate;

    /**
     * IF-DOC-KIND-01：按组织上溯医院根，取最上级下启用 options。
     *
     * @param request 含 orgId（登录部门或所选科室）
     * @return switch / default / options
     * @throws BusinessException 组织无效（EX-DOC-KIND-101）
     */
    public ListDocKindOptionsByOrgResponse listDocKindOptionsByOrg(ListDocKindOptionsByOrgRequest request) {
        // Gate：orgId 非空且组织存在，防止对无效组织查空误导配置
        if (request == null || request.getOrgId() == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_101, "请选择有效科室/机构");
        }
        Organization organization = organizationQueryService.loadOrganizationByIdForDisplay(request.getOrgId());
        // 业务分支：组织不存在或越租户，拒绝解析以免误配
        if (organization == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_101, "请选择有效科室/机构");
        }
        Long tenantId = this.requireTenantId();
        // Pre：登录/所选部门上溯医院根，取最上级下启用清单
        Long hospitalOrgId = organizationQueryService.resolveHospitalRootOrgId(request.getOrgId());
        Long resolvedOrgId;
        // 业务分支：无法上溯时退回当前组织，避免空 org 查库
        if (hospitalOrgId != null) {
            resolvedOrgId = hospitalOrgId;
        } else {
            resolvedOrgId = request.getOrgId();
        }
        // Qry：医院根（或无法上溯时的当前组织）启用清单
        List<DocKindOptionQueryModel> options =
            docKindQueryService.listEnabledOptionsByOrgId(tenantId, resolvedOrgId);
        // Asm：组装 switch / default / options
        return this.buildOptionsResponse(tenantId, resolvedOrgId, options);
    }

    /**
     * IF-DOC-KIND-04：编辑组织配置行（配置页；须带 id；种类编码只读）。
     *
     * @param request 组织配置字段
     * @return 行主键
     */
    public UpsertDocKindOrgResponse upsertDocKindOrg(UpsertDocKindOrgRequest request) {
        // Gate：配置页禁止新增，须带主键
        if (request == null || request.getId() == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "请选择已有配置行进行编辑");
        }
        // Gate：org 存在；写路径操作人
        if (request.getOrgId() == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_101, "请选择有效科室/机构");
        }
        Organization organization = organizationQueryService.loadOrganizationByIdForDisplay(request.getOrgId());
        // 业务分支：组织不存在或越租户，拒绝保存
        if (organization == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_101, "请选择有效科室/机构");
        }
        // 业务分支：表单名称必填
        if (trimToNull(request.getLabel()) == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "表单名称不能为空");
        }
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "请先登录后再保存单据种类配置");
        // Pre：HTTP → 命令
        // Cmd：领域 upsertOrgEnablement（更新时锁定 code）
        Long id = docKindDomainService.upsertOrgEnablement(
            docKindMapper.toUpsertOrgCommand(request, operatorId));
        // Asm：返回主键
        UpsertDocKindOrgResponse response = new UpsertDocKindOrgResponse();
        response.setId(id);
        return response;
    }

    /**
     * IF-DOC-KIND-05：启停组织配置行。
     *
     * @param request id + enabled
     */
    public void setDocKindOrgEnabled(SetDocKindOrgEnabledRequest request) {
        // Gate：入参与操作人
        if (request == null || request.getId() == null || request.getEnabled() == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "启停失败：id/enabled 不能为空");
        }
        Long operatorId = currentPractitionerResolver.requireOperatorId(
            DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "请先登录后再启停单据种类配置");
        // Pre：组装命令
        SetDocKindOrgEnabledCommand command = new SetDocKindOrgEnabledCommand();
        command.setId(request.getId());
        command.setEnabled(request.getEnabled());
        command.setOperatorId(operatorId);
        // Cmd：领域启停
        docKindDomainService.setOrgEnablementEnabled(command);
        // Asm：无出参
    }

    /**
     * 管理端：分页查询组织配置行（科室 / 表单名称 / 状态）。
     *
     * @param request 分页、可选 orgId、关键字
     * @return 分页 DTO
     */
    public PagedResult<DocKindOrgDto> pageDocKindOrgs(PageDocKindOrgsRequest request) {
        // Gate：分页窗口合法
        pageWindowGate.requirePositivePageWindow(
            request,
            DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT,
            "分页查询失败：pageNo/pageSize 须为正整数");
        Long tenantId = this.requireTenantId();
        // Pre：读侧分页
        Page<DocKindOrgPageItemQueryModel> page = docKindQueryService.pageOrgEnablements(
            tenantId,
            request.getOrgId(),
            trimToNull(request.getKeyword()),
            request.springPageIndex(),
            request.getPageSize());
        // Asm：逐行投影；空映射跳过避免空洞行
        List<DocKindOrgDto> rows = new ArrayList<>();
        // Asm：遍历本页读模型投影为维护 DTO
        for (DocKindOrgPageItemQueryModel model : page.getContent()) {
            DocKindOrgDto dto = docKindMapper.toOrgDto(model);
            // 业务分支：映射空跳过，避免列表空洞行
            if (dto != null) {
                rows.add(dto);
            }
        }
        // Asm：批量回填组织显示名，列表禁止只抛 orgId
        this.fillOrgNames(rows);
        return PagedResultBuilder.build(new PagedResult<>(), rows, page);
    }

    /**
     * 为组织配置分页行批量回填 {@code orgName}（一次 mapByIds，避免 N+1）。
     *
     * @param rows 已投影的 DTO 列表；可空
     */
    private void fillOrgNames(List<DocKindOrgDto> rows) {
        // 业务分支：空列表无需查组织
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Set<Long> orgIds = new HashSet<>();
        // Pre：收集本页组织主键，供一次批量点查
        for (DocKindOrgDto row : rows) {
            // 业务分支：跳过空行或缺 orgId 的脏投影
            if (row != null && row.getOrgId() != null) {
                orgIds.add(row.getOrgId());
            }
        }
        // 业务分支：本页无 orgId 则跳过
        if (orgIds.isEmpty()) {
            return;
        }
        Map<Long, Organization> orgById = organizationQueryService.mapByIds(orgIds);
        // Asm：按 orgId 回填显示名
        for (DocKindOrgDto row : rows) {
            // 业务分支：空行或缺 orgId 无法回填
            if (row == null || row.getOrgId() == null) {
                continue;
            }
            Organization organization = orgById.get(row.getOrgId());
            // 业务分支：组织缺失时保留空名，前端可回落展示 id
            if (organization == null) {
                continue;
            }
            row.setOrgName(organization.getName());
        }
    }

    /**
     * 组装 IF-01 / 护理 init 同构 options 响应。
     *
     * @param tenantId 租户
     * @param orgId    实际解析所用组织（本科或医院根）
     * @param options  读模型列表
     * @return 响应
     */
    private ListDocKindOptionsByOrgResponse buildOptionsResponse(
        Long tenantId, Long orgId, List<DocKindOptionQueryModel> options) {
        ListDocKindOptionsByOrgResponse response = new ListDocKindOptionsByOrgResponse();
        List<DocKindOptionDto> dtoList = new ArrayList<>();
        // 业务分支：读模型可空，按空列表组装以免 NPE
        if (options != null) {
            // Asm：逐项投影 options
            for (DocKindOptionQueryModel model : options) {
                DocKindOptionDto dto = docKindMapper.toOptionDto(model);
                // 业务分支：映射空跳过
                if (dto != null) {
                    dtoList.add(dto);
                }
            }
        }
        response.setDocKindOptions(dtoList);
        // 业务分支：超过 1 项才展示种类切换；单项或空则隐藏切换
        if (dtoList.size() > 1) {
            response.setDocKindSwitchEnabled(Boolean.TRUE);
        } else {
            response.setDocKindSwitchEnabled(Boolean.FALSE);
        }
        String defaultCode = docKindQueryService.resolveDefaultDocKindCode(tenantId, orgId);
        // 业务分支：域侧无默认时不强制 RECORD，留给调用方回落
        response.setDefaultDocKind(defaultCode);
        return response;
    }

    /**
     * 要求当前租户上下文。
     *
     * @return 租户主键
     * @throws BusinessException 缺失时
     */
    private Long requireTenantId() {
        Long tenantId = TenantUtils.getCurrentTenantId();
        // 业务分支：无租户则拒绝，避免跨租户误写
        if (tenantId == null) {
            throw new BusinessException(DocKindConstants.EX_DOC_KIND_INVALID_ARGUMENT, "租户上下文缺失");
        }
        return tenantId;
    }
}

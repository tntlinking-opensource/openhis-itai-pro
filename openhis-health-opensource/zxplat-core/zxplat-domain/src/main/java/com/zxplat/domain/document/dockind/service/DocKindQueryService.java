/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.document.dockind.service;

import com.zxplat.domain.document.dockind.entity.DocKindOrgEntity;
import com.zxplat.domain.document.dockind.queries.model.DocKindOrgPageItemQueryModel;
import com.zxplat.domain.document.dockind.queries.model.DocKindOptionQueryModel;
import com.zxplat.domain.document.dockind.repository.DocKindOrgRepository;
import com.zxplat.domain.share.constants.FieldNameConstants;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.utils.SearchCodeUtil;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 单据种类配置读侧查询服务（DM-CUS-016）。
 *
 * <p>聚合边界：单表 {@code cus_kind_def_org}；医院根回落由应用层解析 org 后再调本服务。
 * 读注释锚点：构建条件（软删 + enabled）→ 仓储查询 → 组装 QueryModel（无写库）。</p>
 */
@Service
@RequiredArgsConstructor
public class DocKindQueryService {

    private final DocKindOrgRepository orgRepository;

    /**
     * 列出某组织已启用的单据种类 options（表单名称 = label）。
     *
     * @param tenantId 租户
     * @param orgId    组织
     * @return 按 sortNo、id 升序的 options；参数非法时空列表
     */
    public List<DocKindOptionQueryModel> listEnabledOptionsByOrgId(Long tenantId, Long orgId) {
        // 构建条件：租户/组织非空才查库
        if (tenantId == null || orgId == null) {
            return new ArrayList<>();
        }
        // 仓储：组织配置行（单表 cus_kind_def_org）
        List<DocKindOrgEntity> orgRows =
            orgRepository.findAllByTenantIdAndOrgIdAndEnabledTrueAndIsDeletedFalseOrderBySortNoAscIdAsc(
                tenantId, orgId);
        // 业务分支：无启用行则空 options，调用方再回落默认种类
        if (orgRows.isEmpty()) {
            return new ArrayList<>();
        }
        List<DocKindOptionQueryModel> result = new ArrayList<>();
        // 组装：投影启用行为下拉读模型
        for (DocKindOrgEntity row : orgRows) {
            // 业务分支：缺编码或表单名称则跳过，避免脏行进下拉
            if (row == null || StringUtils.isEmpty(row.getDocKindCode()) || StringUtils.isEmpty(row.getLabel())) {
                continue;
            }
            result.add(this.toOptionModel(row));
        }
        return result;
    }

    /**
     * 解析组织默认种类编码：优先 isDefault；否则 options 首项；仍空返回 null（调用方回落 RECORD）。
     *
     * @param tenantId 租户
     * @param orgId    组织
     * @return 默认 code；无则 null
     */
    public String resolveDefaultDocKindCode(Long tenantId, Long orgId) {
        List<DocKindOptionQueryModel> options = this.listEnabledOptionsByOrgId(tenantId, orgId);
        // 业务分支：无 options 则交给调用方回落 RECORD
        if (options.isEmpty()) {
            return null;
        }
        // 组装：优先扫描 isDefault
        for (DocKindOptionQueryModel option : options) {
            // 业务分支：命中默认项则返回其 code
            if (Boolean.TRUE.equals(option.getIsDefault())) {
                return option.getCode();
            }
        }
        // 业务分支：无默认则取排序首项
        return options.get(0).getCode();
    }

    /**
     * 管理端：按关键字分页查询组织配置行（可按 orgId 收窄；匹配 docKindCode / label / uiKey）。
     *
     * @param tenantId 租户
     * @param orgId    组织；可空表示不按组织过滤
     * @param keyword  关键字；可空
     * @param pageNo   Spring 0-based 页码
     * @param pageSize 页大小
     * @return 分页读模型
     */
    public Page<DocKindOrgPageItemQueryModel> pageOrgEnablements(
        Long tenantId, Long orgId, String keyword, int pageNo, int pageSize) {
        int safePageNo = pageNo;
        // 业务分支：负页码回落到首页，避免非法 Offset
        if (safePageNo < 0) {
            safePageNo = 0;
        }
        int safePageSize = pageSize;
        // 业务分支：非法页大小回落批量上限，防止一次打爆
        if (safePageSize <= 0) {
            safePageSize = GeneralSharedConstants.BATCH_LIMIT;
        }
        Pageable pageable = PageRequest.of(
            safePageNo,
            safePageSize,
            Sort.by(Sort.Direction.ASC, "sortNo").and(Sort.by(Sort.Direction.ASC, FieldNameConstants.ID)));
        Specification<DocKindOrgEntity> spec = this.buildOrgPageSpec(tenantId, orgId, keyword);
        return orgRepository.findAll(spec, pageable).map(this::toOrgPageItem);
    }

    /**
     * 组织配置行 → options 读模型（表单名称 = label）。
     *
     * @param row 组织配置行
     * @return options 项
     */
    private DocKindOptionQueryModel toOptionModel(DocKindOrgEntity row) {
        DocKindOptionQueryModel model = new DocKindOptionQueryModel();
        model.setCode(row.getDocKindCode());
        model.setLabel(row.getLabel());
        model.setUiKey(row.getUiKey());
        model.setSortNo(row.getSortNo());
        model.setIsDefault(row.getIsDefault());
        model.setPrintTemplateCode(row.getPrintTemplateCode());
        return model;
    }

    /**
     * 组织配置实体 → 分页行读模型。
     *
     * @param entity 配置行
     * @return 分页行
     */
    private DocKindOrgPageItemQueryModel toOrgPageItem(DocKindOrgEntity entity) {
        DocKindOrgPageItemQueryModel model = new DocKindOrgPageItemQueryModel();
        model.setId(entity.getId());
        model.setOrgId(entity.getOrgId());
        model.setDocKindCode(entity.getDocKindCode());
        model.setLabel(entity.getLabel());
        model.setUiKey(entity.getUiKey());
        model.setSortNo(entity.getSortNo());
        model.setIsDefault(entity.getIsDefault());
        model.setEnabled(entity.getEnabled());
        model.setPrintTemplateCode(entity.getPrintTemplateCode());
        model.setRemark(entity.getRemark());
        return model;
    }

    /**
     * 构建组织配置分页 Specification（租户 + 未删 + 可选 org + 关键字）。
     *
     * @param tenantId 租户
     * @param orgId    组织；可空
     * @param keyword  关键字
     * @return Specification
     */
    private Specification<DocKindOrgEntity> buildOrgPageSpec(Long tenantId, Long orgId, String keyword) {
        return (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get(FieldNameConstants.IS_DELETED)));
            // 业务分支：有租户则收窄，避免跨租户列表
            if (tenantId != null) {
                predicates.add(cb.equal(root.get(FieldNameConstants.TENANT_ID), tenantId));
            }
            // 业务分支：配置页按科室筛选时收窄 org
            if (orgId != null) {
                predicates.add(cb.equal(root.get(FieldNameConstants.ORG_ID), orgId));
            }
            String trimmed = StringUtils.trimToNull(keyword);
            // 业务分支：有关键字则对 docKindCode/label/uiKey 忽略大小写模糊
            if (trimmed != null) {
                String like = SearchCodeUtil.toCaseInsensitiveLikePattern(trimmed);
                predicates.add(cb.or(
                    cb.like(cb.lower(root.get("docKindCode")), like),
                    cb.like(cb.lower(root.get("label")), like),
                    cb.like(cb.lower(root.get("uiKey")), like)));
            }
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
    }
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.integration.catalog.service;

import com.zxplat.application.integration.catalog.LisPacsExternalCodePort;
import com.zxplat.domain.workflow.activitydefinition.entity.ActivityDefinition;
import com.zxplat.domain.workflow.activitydefinition.queries.ActivityDefinitionPageQuery;
import com.zxplat.domain.workflow.activitydefinition.queries.model.ActivityDefinitionBaseQueryModel;
import com.zxplat.domain.workflow.activitydefinition.queries.model.ActivityDefinitionChildQueryModel;
import com.zxplat.domain.workflow.activitydefinition.service.ActivityDefinitionQueryService;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.Data;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 临床目录只读集成接口（Open Host）：供 LIS / PACS / 体检等外部系统拉取诊疗项目与组套构成。
 *
 * <p>HTTP：{@code POST /api/app/clinicalCatalogIntegration/exportCatalogSnapshot}</p>
 * <p>按 {@code categoryCode} 区分场景：22=检验(LIS)、21=检查(PACS)、体检类目等；不直连库、不写目录。</p>
 * <p>若院点提供 {@link LisPacsExternalCodePort}，活动行附带启用态外发对码 {@code externalCode}。</p>
 */
@Service
public class ClinicalCatalogIntegrationAppService {

    private static final int DEFAULT_MAX_ROWS = 20_000;
    private static final int HARD_MAX_ROWS = 50_000;
    /** 检验（LIS）。 */
    public static final String CATEGORY_LAB = "22";
    /** 检查（PACS）。 */
    public static final String CATEGORY_IMAGING = "21";

    private final ActivityDefinitionQueryService activityDefinitionQueryService;
    private final ObjectProvider<LisPacsExternalCodePort> externalCodePort;

    public ClinicalCatalogIntegrationAppService(
        ActivityDefinitionQueryService activityDefinitionQueryService,
        ObjectProvider<LisPacsExternalCodePort> externalCodePort) {
        this.activityDefinitionQueryService = activityDefinitionQueryService;
        this.externalCodePort = externalCodePort;
    }

    @Data
    public static class ExportCatalogSnapshotRequest {
        /**
         * 诊疗类别编码：22 检验 / 21 检查 / 体检类目等；空则默认 22。
         */
        private String categoryCode;
        /** 发布状态过滤；空表示不限。 */
        private String statusEnum;
        /** 单次最多主目录行数（含类目内项目）；默认 20000，硬上限 50000。 */
        private Integer maxRows;
    }

    @Data
    public static class CatalogActivityDto {
        private Long id;
        private String busNo;
        private String name;
        private String categoryCode;
        private String statusEnum;
        private Long orgId;
        private Boolean childrenFlag;
        /** 院点 LIS/PACS 外发码（有对码且启用时有值）。 */
        private String externalCode;
        /** 院点外发项目名称（可空）。 */
        private String externalName;
        /** 对码是否启用；无对照时为 null。 */
        private Boolean mappingActiveFlag;
    }

    @Data
    public static class CatalogChildDto {
        private Long linkId;
        private Long activityId;
        private Long childrenId;
        private String childrenName;
        private Integer childrenNum;
    }

    /**
     * 导出指定类目下的诊疗项目快照 + 组套子项边（含被引用但不在该类目内的子项定义）。
     */
    public Map<String, Object> exportCatalogSnapshot(ExportCatalogSnapshotRequest request) {
        String categoryCode = resolveCategory(request == null ? null : request.getCategoryCode());
        int maxRows = resolveMaxRows(request == null ? null : request.getMaxRows());

        ActivityDefinitionPageQuery query = new ActivityDefinitionPageQuery();
        query.setCategoryCode(categoryCode);
        query.setIncludeReferencedPackageChildren(Boolean.TRUE);
        if (request != null && StringUtils.hasText(request.getStatusEnum())) {
            query.setStatusEnum(request.getStatusEnum().trim());
        }

        List<ActivityDefinitionBaseQueryModel> mains =
            activityDefinitionQueryService.listServiceCatalogForExport(query, maxRows);

        // 主集：仅请求类目（LIS=检验22）；组套边可指向同/异类目，但异类目定义不塞进 activities
        Map<Long, CatalogActivityDto> activityById = new LinkedHashMap<>();
        for (ActivityDefinitionBaseQueryModel row : mains) {
            if (row == null || row.getId() == null) {
                continue;
            }
            if (!categoryCode.equals(row.getCategoryCode())) {
                continue;
            }
            activityById.put(row.getId(), toActivityDto(row));
        }

        List<CatalogChildDto> childLinks = new ArrayList<>();
        Set<Long> parentIds = new LinkedHashSet<>(activityById.keySet());
        appendChildren(parentIds, childLinks, activityById, categoryCode, true);

        // 再扫一轮：仅对「同类目」且已在主集中的子项继续展开边
        Set<Long> nestedParents = new LinkedHashSet<>();
        for (CatalogChildDto link : childLinks) {
            if (link.getChildrenId() != null && activityById.containsKey(link.getChildrenId())) {
                nestedParents.add(link.getChildrenId());
            }
        }
        nestedParents.removeAll(parentIds);
        if (!nestedParents.isEmpty()) {
            appendChildren(nestedParents, childLinks, activityById, categoryCode, true);
        }

        int mappedCount = enrichExternalCodes(activityById);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("categoryCode", categoryCode);
        out.put("activityCount", activityById.size());
        out.put("childLinkCount", childLinks.size());
        out.put("mappedExternalCodeCount", mappedCount);
        out.put("truncated", mains.size() >= maxRows);
        out.put("activities", new ArrayList<>(activityById.values()));
        out.put("children", childLinks);
        out.put("consumerHint",
            "仅返回 categoryCode 匹配的诊疗项；有院点对码时 activities[].externalCode 为启用外发码。"
                + "LIS→22 检验，PACS→21 检查。");
        return out;
    }

    private int enrichExternalCodes(Map<Long, CatalogActivityDto> activityById) {
        LisPacsExternalCodePort port = externalCodePort.getIfAvailable();
        if (port == null || activityById.isEmpty()) {
            return 0;
        }
        Map<Long, LisPacsExternalCodePort.ExternalCodeView> codes =
            port.findActiveByActivityIds(activityById.keySet());
        if (codes == null || codes.isEmpty()) {
            return 0;
        }
        int mapped = 0;
        for (Map.Entry<Long, LisPacsExternalCodePort.ExternalCodeView> e : codes.entrySet()) {
            CatalogActivityDto dto = activityById.get(e.getKey());
            LisPacsExternalCodePort.ExternalCodeView view = e.getValue();
            if (dto == null || view == null || !StringUtils.hasText(view.externalCode())) {
                continue;
            }
            dto.setExternalCode(view.externalCode().trim());
            dto.setExternalName(view.externalName());
            dto.setMappingActiveFlag(view.activeFlag());
            mapped++;
        }
        return mapped;
    }

    /**
     * @param sameCategoryOnly 为 true 时，仅把同类目子项定义并入 activities；边仍可记录异类目引用
     */
    private void appendChildren(
        Collection<Long> parentIds,
        List<CatalogChildDto> childLinks,
        Map<Long, CatalogActivityDto> activityById,
        String categoryCode,
        boolean sameCategoryOnly) {
        if (parentIds == null || parentIds.isEmpty()) {
            return;
        }
        Map<Long, List<ActivityDefinitionChildQueryModel>> grouped =
            activityDefinitionQueryService.listChildrenByActivityIds(parentIds);
        Set<Long> missingChildIds = new LinkedHashSet<>();
        Set<Long> seenLinkKeys = new LinkedHashSet<>();
        for (CatalogChildDto existing : childLinks) {
            if (existing.getLinkId() != null) {
                seenLinkKeys.add(existing.getLinkId());
            }
        }
        for (Map.Entry<Long, List<ActivityDefinitionChildQueryModel>> e : grouped.entrySet()) {
            for (ActivityDefinitionChildQueryModel child : e.getValue()) {
                if (child == null || child.getChildrenId() == null) {
                    continue;
                }
                if (child.getId() != null && !seenLinkKeys.add(child.getId())) {
                    continue;
                }
                CatalogChildDto dto = new CatalogChildDto();
                dto.setLinkId(child.getId());
                dto.setActivityId(child.getActivityId());
                dto.setChildrenId(child.getChildrenId());
                dto.setChildrenName(child.getChildrenName());
                dto.setChildrenNum(child.getChildrenNum());
                childLinks.add(dto);
                if (!activityById.containsKey(child.getChildrenId())) {
                    missingChildIds.add(child.getChildrenId());
                }
            }
        }
        if (missingChildIds.isEmpty()) {
            return;
        }
        List<ActivityDefinition> defs = activityDefinitionQueryService.findAllByIds(missingChildIds);
        for (ActivityDefinition def : defs) {
            if (def == null || def.getId() == null || Boolean.TRUE.equals(def.getIsDeleted())) {
                continue;
            }
            if (sameCategoryOnly && categoryCode != null && !categoryCode.equals(def.getCategoryCode())) {
                continue;
            }
            activityById.putIfAbsent(def.getId(), toActivityDto(def));
        }
    }

    private static CatalogActivityDto toActivityDto(ActivityDefinitionBaseQueryModel row) {
        CatalogActivityDto dto = new CatalogActivityDto();
        dto.setId(row.getId());
        dto.setBusNo(row.getBusNo());
        dto.setName(row.getName());
        dto.setCategoryCode(row.getCategoryCode());
        dto.setStatusEnum(row.getStatusEnum());
        dto.setOrgId(row.getOrgId());
        dto.setChildrenFlag(row.getChildrenFlag());
        return dto;
    }

    private static CatalogActivityDto toActivityDto(ActivityDefinition def) {
        CatalogActivityDto dto = new CatalogActivityDto();
        dto.setId(def.getId());
        dto.setBusNo(def.getBusNo());
        dto.setName(def.getName());
        dto.setCategoryCode(def.getCategoryCode());
        dto.setStatusEnum(def.getStatusEnum());
        dto.setOrgId(def.getOrgId());
        dto.setChildrenFlag(def.getChildrenFlag());
        return dto;
    }

    private static String resolveCategory(String raw) {
        if (!StringUtils.hasText(raw)) {
            return CATEGORY_LAB;
        }
        return raw.trim();
    }

    private static int resolveMaxRows(Integer raw) {
        int v = raw == null ? DEFAULT_MAX_ROWS : raw;
        if (v < 1) {
            throw new BusinessException("maxRows 必须大于 0");
        }
        return Math.min(v, HARD_MAX_ROWS);
    }
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.advice;

import com.zxplat.application.shared.option.TerminologyOptionLoader;
import com.zxplat.application.shared.product.ProductDefinitionCatalogUnitBandsAssembler;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.custom.specimentubemerge.queries.model.SpecimenTubeMergeDerivedBindQueryModel;
import com.zxplat.domain.custom.specimentubemerge.queries.model.SpecimenTubeMergeGroupQueryModel;
import com.zxplat.domain.custom.specimentubemerge.queries.model.SpecimenTubeMergeLineQueryModel;
import com.zxplat.domain.custom.specimentubemerge.service.SpecimenTubeMergeQueryService;
import com.zxplat.domain.share.constants.SpecimenTubeMergeConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.constants.TerminologyCodeSystemNameConstants;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.workflow.activitydefinition.service.ActivityDefinitionQueryService;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 标本合管派生绑定解析（Phase 2：开嘱/打印查询）。
 *
 * <p>合管配置优先于 {@code cus_service_device_template}；同一 {@code deviceId + groupNo} 下耗材只解析一份。
 * 采血费由开嘱 IF-DOR-23 同批跨设备/跨组全局去重为 1 份且不挂 based_on。
 * 跨聚合读经 {@link SpecimenTubeMergeQueryService}、{@link ActivityDefinitionQueryService}（B.6.4）。</p>
 */
@Component
@RequiredArgsConstructor
public class SpecimenTubeMergeBindResolveSupport {

    private final SpecimenTubeMergeQueryService specimenTubeMergeQueryService;
    private final ActivityDefinitionQueryService activityDefinitionQueryService;
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;
    private final TerminologyOptionLoader terminologyOptionLoader;

    /**
     * 按检验 activity 反查合管设备主键。
     *
     * <p>采血费 activity 即使只绑一台设备也不作为合管触发源（避免单开采血费再带一遍耗材）。</p>
     *
     * @param activityId 检验 activity 主键
     * @return 合管设备主键；未配置或目标为采血费时 empty
     */
    public Optional<Long> findMergeDeviceIdByActivityId(Long activityId) {
        return this.findMergeGroupRefByActivityId(activityId).map(SpecimenTubeMergeGroupQueryModel::getDeviceId);
    }

    /**
     * 按检验 activity 反查合管分组（设备 + 组序号）。
     *
     * @param activityId 检验 activity 主键
     * @return 合管分组；未配置或目标为采血费时 empty
     */
    public Optional<SpecimenTubeMergeGroupQueryModel> findMergeGroupRefByActivityId(Long activityId) {
        if (activityId == null || this.isBloodCollectionFeeActivityId(activityId)) {
            return Optional.empty();
        }
        return specimenTubeMergeQueryService.findGroupRefByActivityId(activityId);
    }

    /**
     * 批量反查 activity → 合管设备主键。
     *
     * <p>结果中剔除采血费 activity，避免单开/回落路径误触发合管派生耗材。</p>
     *
     * @param activityIds 检验 activity 主键集合
     * @return activityId → deviceId
     */
    public Map<Long, Long> mapMergeDeviceIdByActivityIds(Collection<Long> activityIds) {
        Map<Long, SpecimenTubeMergeGroupQueryModel> mapped = this.mapMergeGroupRefByActivityIds(activityIds);
        Map<Long, Long> result = new HashMap<>();
        for (Map.Entry<Long, SpecimenTubeMergeGroupQueryModel> entry : mapped.entrySet()) {
            if (entry.getValue() != null && entry.getValue().getDeviceId() != null) {
                result.put(entry.getKey(), entry.getValue().getDeviceId());
            }
        }
        return result;
    }

    /**
     * 批量反查 activity → 合管分组（设备 + 组序号）。
     *
     * <p>结果中剔除采血费 activity。</p>
     *
     * @param activityIds 检验 activity 主键集合
     * @return activityId → 合管分组
     */
    public Map<Long, SpecimenTubeMergeGroupQueryModel> mapMergeGroupRefByActivityIds(Collection<Long> activityIds) {
        Map<Long, SpecimenTubeMergeGroupQueryModel> mapped =
            specimenTubeMergeQueryService.mapGroupRefByActivityIds(activityIds);
        Long bloodFeeActivityId = this.resolveBloodCollectionFeeActivityId();
        if (bloodFeeActivityId == null || mapped.isEmpty()) {
            return mapped;
        }
        // 采血费可跨组复用：不得作为合管分组/派生触发键
        Map<Long, SpecimenTubeMergeGroupQueryModel> result = new HashMap<>(mapped);
        result.remove(bloodFeeActivityId);
        return result;
    }

    /**
     * 判断检验 activity 是否已配置合管（归属某合管组）。
     *
     * @param activityId 检验 activity 主键
     * @return 已配置为 true（采血费恒为 false）
     */
    public boolean isActivityConfiguredForMerge(Long activityId) {
        return this.findMergeGroupRefByActivityId(activityId).isPresent();
    }

    /**
     * 是否为合管口径下的「采血费」诊疗项目。
     *
     * <p>采血费类目虽锁定为检验（22），仅计费、不打采血贴；护士站 TECH 检验例外与前端条码打印须排除。</p>
     *
     * @param activityId 诊疗活动主键
     * @return 业务编码匹配采血费保留号且解析成功时为 true
     */
    public boolean isBloodCollectionFeeActivityId(Long activityId) {
        if (activityId == null) {
            return false;
        }
        Long bloodFeeActivityId = this.resolveBloodCollectionFeeActivityId();
        return bloodFeeActivityId != null && bloodFeeActivityId.equals(activityId);
    }

    /**
     * 列出合管组下开嘱应带出的派生绑定（采血费 + 耗材；不含组内检验项目 activity）。
     *
     * @param deviceId 合管设备主键
     * @param groupNo  合管组序号
     * @return 派生绑定行（含展示 enrich）；未配置时返回空列表
     */
    public List<SpecimenTubeMergeDerivedBindQueryModel> listDerivedBindsByDeviceIdAndGroupNo(
        Long deviceId,
        Integer groupNo
    ) {
        if (deviceId == null || groupNo == null) {
            return List.of();
        }
        Long bloodFeeActivityId = this.resolveBloodCollectionFeeActivityId();
        List<SpecimenTubeMergeLineQueryModel> lines =
            specimenTubeMergeQueryService.listByDeviceIdAndGroupNo(deviceId, groupNo);
        List<SpecimenTubeMergeDerivedBindQueryModel> derived = new ArrayList<>();
        for (SpecimenTubeMergeLineQueryModel line : lines) {
            if (line == null || StringUtils.isEmpty(line.getTargetTable()) || line.getTargetId() == null) {
                continue;
            }
            String targetTable = line.getTargetTable().trim();
            if (TableNameConstants.ADM_DEVICE_DEFINITION.equals(targetTable)) {
                derived.add(this.toDerivedModel(line));
                continue;
            }
            if (!TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(targetTable)) {
                continue;
            }
            // 组内检验项目 activity 不作为派生绑定；仅采血费 activity 可带出
            if (bloodFeeActivityId != null && bloodFeeActivityId.equals(line.getTargetId())) {
                derived.add(this.toDerivedModel(line));
            }
        }
        if (derived.isEmpty()) {
            return derived;
        }
        this.enrichDerivedBindRows(derived);
        return derived;
    }

    /**
     * 兼容旧调用：按设备列出派生绑定（设备下多组时会合并各组，可能重复带出采血费）。
     *
     * <p>新路径请改用 {@link #listDerivedBindsByDeviceIdAndGroupNo}。</p>
     *
     * @param deviceId 合管设备主键
     * @return 派生绑定行
     * @deprecated 请按组调用 {@link #listDerivedBindsByDeviceIdAndGroupNo}
     */
    @Deprecated
    public List<SpecimenTubeMergeDerivedBindQueryModel> listDerivedBindsByDeviceId(Long deviceId) {
        if (deviceId == null) {
            return List.of();
        }
        Long bloodFeeActivityId = this.resolveBloodCollectionFeeActivityId();
        List<SpecimenTubeMergeLineQueryModel> lines = specimenTubeMergeQueryService.listByDeviceId(deviceId);
        List<SpecimenTubeMergeDerivedBindQueryModel> derived = new ArrayList<>();
        for (SpecimenTubeMergeLineQueryModel line : lines) {
            if (line == null || StringUtils.isEmpty(line.getTargetTable()) || line.getTargetId() == null) {
                continue;
            }
            String targetTable = line.getTargetTable().trim();
            if (TableNameConstants.ADM_DEVICE_DEFINITION.equals(targetTable)) {
                derived.add(this.toDerivedModel(line));
                continue;
            }
            if (!TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(targetTable)) {
                continue;
            }
            if (bloodFeeActivityId != null && bloodFeeActivityId.equals(line.getTargetId())) {
                derived.add(this.toDerivedModel(line));
            }
        }
        if (derived.isEmpty()) {
            return derived;
        }
        this.enrichDerivedBindRows(derived);
        return derived;
    }

    /**
     * 解析采血费 activity 主键（业务编码精确匹配保留号）。
     *
     * @return 采血费 activity 主键；未配置或编号不唯一时 null
     */
    public Long resolveBloodCollectionFeeActivityId() {
        try {
            return activityDefinitionQueryService.requireIdByExactBusNo(SpecimenTubeMergeConstants.BLOOD_COLLECTION_FEE_ACTIVITY_BUS_NO);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /**
     * 批量 enrich 派生绑定展示名与单位文案。
     *
     * @param rows 派生绑定行
     */
    public void enrichDerivedBindRows(List<SpecimenTubeMergeDerivedBindQueryModel> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        Set<String> dedupe = new LinkedHashSet<>();
        for (SpecimenTubeMergeDerivedBindQueryModel row : rows) {
            if (row == null || row.getTargetId() == null || StringUtils.isEmpty(row.getTargetTable())) {
                continue;
            }
            String table = row.getTargetTable().trim();
            String key = table + ":" + row.getTargetId();
            if (!dedupe.add(key)) {
                continue;
            }
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(table);
            lookup.setProductDefinitionId(row.getTargetId());
            lookups.add(lookup);
        }
        Map<String, ProductDefinitionDisplayDto> productByKey =
            productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
        Map<String, String> unitLabels =
            terminologyOptionLoader.buildLabelMap(TerminologyCodeSystemNameConstants.UNIT_CODE);
        for (SpecimenTubeMergeDerivedBindQueryModel row : rows) {
            if (row == null || row.getTargetId() == null || StringUtils.isEmpty(row.getTargetTable())) {
                continue;
            }
            String table = row.getTargetTable().trim();
            String productKey = ProductDefinitionKeyUtil.buildCompositeKey(table, row.getTargetId());
            ProductDefinitionDisplayDto product = productByKey.get(productKey);
            if (product != null) {
                row.setTargetName(product.getProductName());
                row.setTargetBusNo(product.getProductBusNo());
                if (StringUtils.isNotEmpty(product.getTotalVolume())) {
                    row.setSpecificationText(product.getTotalVolume().trim());
                }
            }
            if (StringUtils.isNotEmpty(row.getUnitCode())) {
                row.setUnitName(ProductDefinitionCatalogUnitBandsAssembler.resolveUnitDisplayName(
                    unitLabels, row.getUnitCode(), product));
            }
        }
    }

    /**
     * 批量解析合管组 → 采血管颜色文案（取组内耗材名中的颜色字，如「紫」）。
     *
     * <p>键格式 {@code deviceId:groupNo}；无耗材或名称不含颜色字时不写入 Map。</p>
     *
     * @param groupRefs 合管分组引用集合（可含重复）
     * @return 合管组键 → 颜色文案
     */
    public Map<String, String> mapTubeColorTextByGroupRefs(
        Collection<SpecimenTubeMergeGroupQueryModel> groupRefs
    ) {
        Map<String, String> result = new HashMap<>();
        if (groupRefs == null || groupRefs.isEmpty()) {
            return result;
        }
        Set<String> seenKeys = new LinkedHashSet<>();
        for (SpecimenTubeMergeGroupQueryModel ref : groupRefs) {
            if (ref == null || ref.getDeviceId() == null || ref.getGroupNo() == null) {
                continue;
            }
            String groupKey = this.buildTubeColorGroupKey(ref.getDeviceId(), ref.getGroupNo());
            if (!seenKeys.add(groupKey)) {
                continue;
            }
            String colorText = this.resolveTubeColorTextByDeviceIdAndGroupNo(
                ref.getDeviceId(), ref.getGroupNo());
            if (StringUtils.isNotEmpty(colorText)) {
                result.put(groupKey, colorText);
            }
        }
        return result;
    }

    /**
     * 解析合管组上的采血管颜色文案（对齐合管配备页：管色在「组」上，不在检验项目上）。
     *
     * <p>合管配备页结构：设备 → 组 →（绑定耗材=采血管，如「采血蓝」）+（绑定检验项目）。
     * 检验项目与采血管无直接外键；采血贴须先用项目反查所在组，再读该组耗材名取色。</p>
     *
     * @param deviceId 合管设备主键
     * @param groupNo  合管组序号
     * @return 颜色文案（如「蓝」）；组内无耗材或无法识别时空串
     */
    public String resolveTubeColorTextByDeviceIdAndGroupNo(Long deviceId, Integer groupNo) {
        if (deviceId == null || groupNo == null) {
            return "";
        }
        // 只读组内耗材行（adm_device_definition）；不含检验项目、不含采血费 activity
        List<SpecimenTubeMergeLineQueryModel> lines =
            specimenTubeMergeQueryService.listByDeviceIdAndGroupNo(deviceId, groupNo);
        List<SpecimenTubeMergeDerivedBindQueryModel> consumables = new ArrayList<>();
        for (SpecimenTubeMergeLineQueryModel line : lines) {
            if (line == null || line.getTargetId() == null || StringUtils.isEmpty(line.getTargetTable())) {
                continue;
            }
            if (!TableNameConstants.ADM_DEVICE_DEFINITION.equals(line.getTargetTable().trim())) {
                continue;
            }
            consumables.add(this.toDerivedModel(line));
        }
        if (consumables.isEmpty()) {
            return "";
        }
        this.enrichDerivedBindRows(consumables);
        return this.resolveTubeColorTextFromDerivedBinds(consumables);
    }

    /**
     * 组装合管组颜色 Map 键。
     *
     * @param deviceId 设备主键
     * @param groupNo  组序号
     * @return {@code deviceId:groupNo}
     */
    public String buildTubeColorGroupKey(Long deviceId, Integer groupNo) {
        return String.valueOf(deviceId) + ":" + String.valueOf(groupNo);
    }

    /**
     * 从组内耗材行提取采血管颜色文案（入参须已是耗材行）。
     *
     * @param consumables 组内耗材（adm_device_definition）
     * @return 颜色文案；无可识别颜色时空串
     */
    private String resolveTubeColorTextFromDerivedBinds(
        List<SpecimenTubeMergeDerivedBindQueryModel> consumables
    ) {
        if (consumables == null || consumables.isEmpty()) {
            return "";
        }
        List<SpecimenTubeMergeDerivedBindQueryModel> sorted = new ArrayList<>(consumables);
        sorted.sort(Comparator
            .comparing(
                SpecimenTubeMergeDerivedBindQueryModel::getDisplayOrder,
                Comparator.nullsLast(Integer::compareTo))
            .thenComparing(
                SpecimenTubeMergeDerivedBindQueryModel::getTargetId,
                Comparator.nullsLast(Long::compareTo)));
        LinkedHashSet<String> colors = new LinkedHashSet<>();
        for (SpecimenTubeMergeDerivedBindQueryModel row : sorted) {
            String color = this.extractTubeColorWord(row.getTargetName());
            if (StringUtils.isEmpty(color)) {
                color = this.extractTubeColorWord(row.getSpecificationText());
            }
            if (StringUtils.isNotEmpty(color)) {
                colors.add(color);
            }
        }
        if (!colors.isEmpty()) {
            return String.join("、", colors);
        }
        // 名称无色字时回落首个耗材简称，贴面至少能看到管型提示
        SpecimenTubeMergeDerivedBindQueryModel first = sorted.get(0);
        return this.shortenConsumableLabel(first == null ? null : first.getTargetName());
    }

    /**
     * 从组内耗材名称/规格提取颜色字（对齐合管配备「采血蓝/采血紫」等命名）。
     *
     * @param text 耗材名或规格
     * @return 单个颜色字；未命中空串
     */
    private String extractTubeColorWord(String text) {
        if (StringUtils.isEmpty(text)) {
            return "";
        }
        String source = text.trim();
        // 合管配备常见命名：采血蓝 / 采血紫 / 采血红…
        if (source.startsWith("采血") && source.length() >= 3) {
            String tail = source.substring(2);
            String fromTail = this.matchColorWord(tail);
            if (StringUtils.isNotEmpty(fromTail)) {
                return fromTail;
            }
        }
        String direct = this.matchColorWord(source);
        if (StringUtils.isNotEmpty(direct)) {
            return direct;
        }
        // 临床别名 → 帽色
        String upper = source.toUpperCase();
        if (upper.contains("EDTA") || source.contains("乙二胺")) {
            return "紫";
        }
        if (source.contains("肝素")) {
            return "绿";
        }
        if (source.contains("分离胶") || upper.contains("SST")) {
            return "黄";
        }
        if (source.contains("枸橼酸") || source.contains("柠檬酸")) {
            return "蓝";
        }
        if (source.contains("氟化钠") || source.contains("草酸钾")) {
            return "灰";
        }
        if (source.contains("血沉") || upper.contains("ESR")) {
            return "黑";
        }
        if (source.contains("促凝") || source.contains("干燥管")) {
            return "红";
        }
        return "";
    }

    /**
     * 在文案中匹配帽色/颜色字。
     *
     * @param source 待匹配文案
     * @return 颜色字；未命中空串
     */
    private String matchColorWord(String source) {
        if (StringUtils.isEmpty(source)) {
            return "";
        }
        String[] colorWords = {
            "紫色", "红色", "黄色", "蓝色", "绿色", "黑色", "灰色", "橙色", "白色", "粉色", "棕色", "青色",
            "紫帽", "红帽", "黄帽", "蓝帽", "绿帽", "黑帽", "灰帽", "橙帽", "白帽", "粉帽", "棕帽",
            "紫", "红", "黄", "蓝", "绿", "黑", "灰", "橙", "白", "粉", "棕", "青"
        };
        for (String word : colorWords) {
            if (source.contains(word)) {
                return word.substring(0, 1);
            }
        }
        return "";
    }

    /**
     * 耗材展示简称（无色字回落用；过长截断以免撑破采血贴）。
     *
     * @param name 耗材名
     * @return 简称；空名则空串
     */
    private String shortenConsumableLabel(String name) {
        if (StringUtils.isEmpty(name)) {
            return "";
        }
        String trimmed = name.trim();
        if (trimmed.length() <= 6) {
            return trimmed;
        }
        return trimmed.substring(0, 6);
    }

    /**
     * 配置行 → 派生绑定读模型（尚未 enrich 展示字段）。
     *
     * @param line 合管配置行
     * @return 派生绑定读模型
     */
    private SpecimenTubeMergeDerivedBindQueryModel toDerivedModel(SpecimenTubeMergeLineQueryModel line) {
        SpecimenTubeMergeDerivedBindQueryModel model = new SpecimenTubeMergeDerivedBindQueryModel();
        model.setMergeConfigLineId(line.getId());
        model.setDeviceId(line.getDeviceId());
        model.setGroupNo(line.getGroupNo());
        model.setTargetTable(line.getTargetTable());
        model.setTargetId(line.getTargetId());
        model.setQuantity(line.getQuantity());
        model.setUnitCode(line.getUnitCode());
        model.setDisplayOrder(line.getDisplayOrder());
        return model;
    }
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.application.metadataField.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zxplat.framework.core.application.dto.PagedResult;
import com.zxplat.framework.core.application.exception.EntityNotFoundException;
import com.zxplat.framework.core.application.exception.ValidationException;
import com.zxplat.framework.core.application.util.SpecificationUtils;
import com.zxplat.plugin.emr.application.metadataField.response.MetadataFieldDto;
import com.zxplat.plugin.emr.application.metadataField.response.MetadataFieldReferenceDto;
import com.zxplat.plugin.emr.application.metadataField.request.CheckMetadataFieldReferenceRequest;
import com.zxplat.plugin.emr.application.metadataField.request.CreateMetadataFieldRequest;
import com.zxplat.plugin.emr.application.metadataField.request.DeleteMetadataFieldRequest;
import com.zxplat.plugin.emr.application.metadataField.request.GetMetadataFieldRequest;
import com.zxplat.plugin.emr.application.metadataField.request.QueryEnabledMetadataFieldRequest;
import com.zxplat.plugin.emr.application.metadataField.request.QueryMetadataFieldRequest;
import com.zxplat.plugin.emr.application.metadataField.request.UpdateMetadataFieldRequest;
import com.zxplat.plugin.emr.domain.metadata.entity.MetadataFieldDef;
import com.zxplat.plugin.emr.domain.metadata.MetadataFieldReferenceChecker;
import com.zxplat.plugin.emr.domain.metadata.command.CreateMetadataFieldDefCommand;
import com.zxplat.plugin.emr.domain.metadata.command.DeleteMetadataFieldDefCommand;
import com.zxplat.plugin.emr.domain.metadata.command.UpdateMetadataFieldDefCommand;
import com.zxplat.plugin.emr.domain.metadata.constants.MetadataFieldDefConstants;
import com.zxplat.plugin.emr.domain.metadata.repository.MetadataFieldDefRepository;
import com.zxplat.plugin.emr.domain.metadata.service.MetadataFieldDefDomainService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 元数据字段定义管理 → {@code POST /api/app/metadataField/*}。
 * 维护编辑器可引用的 fieldKey、纸面控件、chsKeys 与取值来源（AS-EMR-META-001）。
 */
@Service
@Validated
public class MetadataFieldAppService {

    private final MetadataFieldDefRepository metadataFieldDefRepository;
    private final MetadataFieldDefDomainService metadataFieldDefDomainService;
    private final MetadataFieldReferenceChecker referenceChecker;
    private final ObjectMapper objectMapper;

    public MetadataFieldAppService(
            MetadataFieldDefRepository metadataFieldDefRepository,
            MetadataFieldDefDomainService metadataFieldDefDomainService,
            MetadataFieldReferenceChecker referenceChecker,
            ObjectMapper objectMapper) {
        this.metadataFieldDefRepository = metadataFieldDefRepository;
        this.metadataFieldDefDomainService = metadataFieldDefDomainService;
        this.referenceChecker = referenceChecker;
        this.objectMapper = objectMapper;
    }

    /**
     * 分页查询元数据字段定义 → {@code POST /api/app/metadataField/getList}
     *
     * @param request 分页与过滤条件，可为 null（使用默认分页）
     * @return 字段定义分页结果
     */
    public PagedResult<MetadataFieldDto> getList(@Valid QueryMetadataFieldRequest request) {
        // Gate：request 为空时使用默认分页对象
        QueryMetadataFieldRequest req;
        if (request != null) {
            req = request;
        } else {
            req = new QueryMetadataFieldRequest();
        }
        String keyword;
        if (StringUtils.hasText(req.getKeyword())) {
            keyword = req.getKeyword();
        } else {
            keyword = req.getSearchKey();
        }
        // Pre：租户 + 软删 + 过滤条件下推 DB
        Specification<MetadataFieldDef> spec = SpecificationUtils.and(
                SpecificationUtils.<MetadataFieldDef>tenantFilter(),
                SpecificationUtils.notDeleted(),
                SpecificationUtils.equal("enabled", req.getIsEnabled()),
                SpecificationUtils.equal("valueSource", req.getValueSource()),
                SpecificationUtils.keywordLike(keyword, "fieldKey", "label")
        );
        // Cmd：分页查询
        Page<MetadataFieldDef> page = metadataFieldDefRepository.findAll(
                spec,
                PageRequest.of(req.getPageNo(), req.getPageSize(),
                        Sort.by(Sort.Order.asc("sortOrder"), Sort.Order.asc("id"))));
        // Asm：映射分页 DTO（options/chsKeys 拆成结构化列表，禁止 JSON 串出参）
        List<MetadataFieldDto> items = page.getContent().stream().map(this::toDto).collect(Collectors.toList());
        return PagedResult.of(items, page.getTotalElements(), req.getPageNo() + 1, req.getPageSize());
    }

    /**
     * 启用字段下拉列表 → {@code POST /api/app/metadataField/getEnabledList}
     *
     * @param request 可选 keyword 过滤
     * @return 已启用字段，按 sortOrder 排序
     */
    public List<MetadataFieldDto> getEnabledList(QueryEnabledMetadataFieldRequest request) {
        // Pre：keyword 转小写用于内存过滤（启用字段总量可控）
        final String keyword;
        if (request != null && StringUtils.hasText(request.getKeyword())) {
            keyword = request.getKeyword().trim().toLowerCase();
        } else {
            keyword = null;
        }
        // Cmd：查全部启用字段并按 keyword 过滤
        return metadataFieldDefRepository.findByEnabledTrueAndIsDeletedFalseOrderBySortOrderAscIdAsc().stream()
                .filter(def -> matchesEnabledKeyword(def, keyword))
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    /**
     * 按主键查询字段定义 → {@code POST /api/app/metadataField/getById}
     *
     * @param request 含字段 id
     * @return 字段详情
     * @throws ValidationException id 为空
     * @throws EntityNotFoundException 记录不存在或已删除
     */
    public MetadataFieldDto getById(@Valid GetMetadataFieldRequest request) {
        // Gate：主键必填
        if (request == null || request.getId() == null) {
            throw new ValidationException("元数据字段 ID 不能为空");
        }
        // Cmd：按 id 查未软删记录
        MetadataFieldDef entity = metadataFieldDefRepository.findByIdAndIsDeletedFalse(request.getId())
                .orElseThrow(() -> new EntityNotFoundException("元数据字段", request.getId()));
        // Asm：映射 DTO
        return toDto(entity);
    }

    /**
     * 新建元数据字段 → {@code POST /api/app/metadataField/create}（IF-EMR-META-04）。
     *
     * @param request fieldKey、label、valueSource；options/chsKeys 为结构化列表
     * @return 持久化后的字段定义
     * @throws ValidationException fieldKey 重复、chsKeys 撞名或定义不合法
     */
    public MetadataFieldDto create(@Valid CreateMetadataFieldRequest request) {
        // Gate：请求体非空；chsKeys 租户内唯一（BR-EMR-META-006）
        if (request == null) {
            throw new ValidationException("请求不能为空");
        }
        // Pre：Request → Command（options/chsKeys/sourceConfig 在应用层序列化）
        CreateMetadataFieldDefCommand cmd = new CreateMetadataFieldDefCommand();
        cmd.setFieldKey(request.getFieldKey());
        cmd.setLabel(request.getLabel());
        cmd.setDataType(request.getDataType());
        cmd.setEditableDefault(request.getEditableDefault());
        cmd.setRequired(request.getIsRequired());
        cmd.setAllowDelete(request.getAllowDelete());
        cmd.setControlType(request.getControlType());
        cmd.setOptionsJson(writeOptions(request.getOptions()));
        String chsKeysJson = writeChsKeys(request.getChsKeys());
        assertChsKeysUnique(chsKeysJson, null);
        cmd.setChsKeysJson(chsKeysJson);
        cmd.setValueSource(request.getValueSource());
        cmd.setSourcePath(request.getSourcePath());
        cmd.setSourceConfigJson(writeConfig(request.getSourceConfig()));
        cmd.setDefaultValue(request.getDefaultValue());
        cmd.setMaskRule(request.getMaskRule());
        cmd.setFormatPattern(request.getFormatPattern());
        cmd.setSortOrder(request.getSortOrder());
        cmd.setEnabled(request.getIsEnabled());
        cmd.setRemark(request.getRemark());
        // Cmd：领域负责 fieldKey 与取值源不变量
        MetadataFieldDef saved = metadataFieldDefDomainService.create(cmd);
        // Asm：出参拆 options/chsKeys，禁止 JSON 串
        return toDto(saved);
    }

    /**
     * 更新元数据字段（fieldKey 不可改）→ {@code POST /api/app/metadataField/update}（IF-EMR-META-05）。
     *
     * @param request 含 id 与待更新字段；options/chsKeys 传空数组可清空
     * @return 更新后的字段定义
     */
    public MetadataFieldDto update(@Valid UpdateMetadataFieldRequest request) {
        // Gate：主键必填
        if (request == null || request.getId() == null) {
            throw new ValidationException("元数据字段 ID 不能为空");
        }
        // Pre：增量 Command；仅当请求带了 options/chsKeys 才覆盖列
        UpdateMetadataFieldDefCommand cmd = new UpdateMetadataFieldDefCommand();
        cmd.setId(request.getId());
        cmd.setLabel(request.getLabel());
        cmd.setDataType(request.getDataType());
        cmd.setEditableDefault(request.getEditableDefault());
        cmd.setRequired(request.getIsRequired());
        cmd.setAllowDelete(request.getAllowDelete());
        cmd.setControlType(request.getControlType());
        if (request.getOptions() != null) {
            // 传了 options（含空数组）才覆盖列，避免漏传把静态选项清掉
            cmd.setOptionsJsonSpecified(true);
            cmd.setOptionsJson(writeOptions(request.getOptions()));
        }
        if (request.getChsKeys() != null) {
            // 传了 chsKeys（含空数组）才覆盖；改此项不刷病历
            cmd.setChsKeysJsonSpecified(true);
            String chsKeysJson = writeChsKeys(request.getChsKeys());
            assertChsKeysUnique(chsKeysJson, request.getId());
            cmd.setChsKeysJson(chsKeysJson);
        }
        cmd.setValueSource(request.getValueSource());
        if (request.getSourcePath() != null) {
            cmd.setSourcePathSpecified(true);
            cmd.setSourcePath(request.getSourcePath());
        }
        if (request.getSourceConfig() != null) {
            cmd.setSourceConfigSpecified(true);
            cmd.setSourceConfigJson(writeConfig(request.getSourceConfig()));
        }
        if (request.getDefaultValue() != null) {
            cmd.setDefaultValueSpecified(true);
            cmd.setDefaultValue(request.getDefaultValue());
        }
        cmd.setMaskRule(request.getMaskRule());
        cmd.setFormatPattern(request.getFormatPattern());
        cmd.setSortOrder(request.getSortOrder());
        cmd.setEnabled(request.getIsEnabled());
        if (request.getRemark() != null) {
            cmd.setRemarkSpecified(true);
            cmd.setRemark(request.getRemark());
        }
        // Cmd：领域增量合并且禁止改 fieldKey
        MetadataFieldDef saved = metadataFieldDefDomainService.update(cmd);
        // Asm：结构化出参
        return toDto(saved);
    }

    /**
     * 物理删除字段定义 → {@code POST /api/app/metadataField/delete}（IF-EMR-META-06）。
     *
     * @param request 含字段 id
     * @throws ValidationException 字段仍被模板引用
     */
    public void delete(@Valid DeleteMetadataFieldRequest request) {
        // Gate：主键必填
        if (request == null || request.getId() == null) {
            throw new ValidationException("元数据字段 ID 不能为空");
        }
        // Pre：组装删除命令
        DeleteMetadataFieldDefCommand cmd = new DeleteMetadataFieldDefCommand();
        cmd.setId(request.getId());
        // Cmd：领域做引用检查后物理删
        metadataFieldDefDomainService.delete(cmd);
    }

    /**
     * 检查 fieldKey 是否被模板引用 → {@code POST /api/app/metadataField/checkReference}
     *
     * @param request 含 fieldKey
     * @return 是否被引用及引用模板名称列表
     */
    public MetadataFieldReferenceDto checkReference(@Valid CheckMetadataFieldReferenceRequest request) {
        // Gate：fieldKey 必填
        if (request == null || !StringUtils.hasText(request.getFieldKey())) {
            throw new ValidationException("fieldKey 不能为空");
        }
        // Cmd：扫描启用模板 content 是否引用该 fieldKey
        List<String> names = referenceChecker.findReferencingTemplateNames(request.getFieldKey().trim());
        // Asm：组装引用检查结果
        MetadataFieldReferenceDto dto = new MetadataFieldReferenceDto();
        dto.setReferenced(!names.isEmpty());
        dto.setTemplateNames(names);
        return dto;
    }

    /**
     * 启用列表内存过滤：无 keyword 全过；否则匹配 fieldKey 或 label（忽略大小写）。
     *
     * @param def     启用字段
     * @param keyword 已小写的过滤词；null 表示不过滤
     * @return 是否保留
     */
    private boolean matchesEnabledKeyword(MetadataFieldDef def, String keyword) {
        if (keyword == null) {
            return true;
        }
        if (def.getFieldKey() != null && def.getFieldKey().toLowerCase().contains(keyword)) {
            return true;
        }
        if (def.getLabel() != null && def.getLabel().toLowerCase().contains(keyword)) {
            return true;
        }
        return false;
    }

    /**
     * 实体 → 维护 DTO；options/chsKeys 解析为列表，解析失败当空以免拖垮列表。
     *
     * @param entity 未软删定义
     * @return 维护页 DTO
     */
    private MetadataFieldDto toDto(MetadataFieldDef entity) {
        MetadataFieldDto dto = new MetadataFieldDto();
        dto.setId(entity.getId());
        dto.setFieldKey(entity.getFieldKey());
        dto.setLabel(entity.getLabel());
        dto.setDataType(entity.getDataType());
        dto.setEditableDefault(entity.getEditableDefault());
        dto.setIsRequired(entity.getRequired());
        dto.setAllowDelete(entity.getAllowDelete());
        dto.setControlType(entity.getControlType());
        dto.setOptions(readOptions(entity.getOptionsJson()));
        dto.setChsKeys(readChsKeys(entity.getChsKeysJson()));
        dto.setValueSource(entity.getValueSource());
        dto.setSourcePath(entity.getSourcePath());
        dto.setSourceConfig(readConfig(entity.getSourceConfig()));
        dto.setDefaultValue(entity.getDefaultValue());
        dto.setMaskRule(entity.getMaskRule());
        dto.setFormatPattern(entity.getFormatPattern());
        dto.setSortOrder(entity.getSortOrder());
        dto.setIsEnabled(entity.getEnabled());
        dto.setRemark(entity.getRemark());
        return dto;
    }

    /**
     * 校验 chsKeys 项格式，并保证租户内同一 key 只挂一条定义（BR-EMR-META-006）。
     *
     * @param chsKeysJson 待保存 JSON；空则跳过
     * @param excludeId   更新时排除自身主键；新建传 null
     */
    private void assertChsKeysUnique(String chsKeysJson, Long excludeId) {
        List<Map<String, Object>> items = readChsKeys(chsKeysJson);
        if (items == null || items.isEmpty()) {
            return;
        }
        Set<String> incoming = new HashSet<>();
        for (Map<String, Object> item : items) {
            String key = readRequiredChsKey(item);
            if (!incoming.add(key)) {
                throw new ValidationException("同一字段内 chsKeys.key 重复: " + key);
            }
            readRequiredChsFrom(item);
        }
        List<MetadataFieldDef> others =
                metadataFieldDefRepository.findByIsDeletedFalseAndChsKeysJsonIsNotNull();
        for (MetadataFieldDef other : others) {
            if (excludeId != null && excludeId.equals(other.getId())) {
                continue;
            }
            List<Map<String, Object>> otherItems = readChsKeys(other.getChsKeysJson());
            if (otherItems == null) {
                continue;
            }
            for (Map<String, Object> otherItem : otherItems) {
                Object keyObj = otherItem.get(MetadataFieldDefConstants.CHS_ITEM_KEY);
                if (keyObj == null) {
                    continue;
                }
                String otherKey = String.valueOf(keyObj).trim();
                if (incoming.contains(otherKey)) {
                    throw new ValidationException(
                            "chsKeys.key 已被字段占用: " + otherKey + " -> " + other.getFieldKey());
                }
            }
        }
    }

    /**
     * 读取并校验 chsKeys 项的 key（非空 trim）。
     *
     * @param item 结构化项
     * @return 非空 key
     */
    private static String readRequiredChsKey(Map<String, Object> item) {
        Object keyObj = item.get(MetadataFieldDefConstants.CHS_ITEM_KEY);
        if (keyObj == null || !StringUtils.hasText(String.valueOf(keyObj))) {
            throw new ValidationException("chsKeys.key 不能为空");
        }
        return String.valueOf(keyObj).trim();
    }

    /**
     * 读取并校验 chsKeys.from，仅允许 code / label。
     *
     * @param item 结构化项
     * @return 小写 from
     */
    private static String readRequiredChsFrom(Map<String, Object> item) {
        Object fromObj = item.get(MetadataFieldDefConstants.CHS_ITEM_FROM);
        if (fromObj == null || !StringUtils.hasText(String.valueOf(fromObj))) {
            throw new ValidationException("chsKeys.from 不能为空（code 或 label）");
        }
        String from = String.valueOf(fromObj).trim().toLowerCase(Locale.ROOT);
        if (!MetadataFieldDefConstants.CHS_FROM_CODE.equals(from)
                && !MetadataFieldDefConstants.CHS_FROM_LABEL.equals(from)) {
            throw new ValidationException("chsKeys.from 只能是 code 或 label: " + from);
        }
        return from;
    }

    /**
     * 解析 chsKeys JSON；非法或空返回 null，避免脏数据阻断列表。
     *
     * @param json 库列
     * @return 结构化列表或 null
     */
    private List<Map<String, Object>> readChsKeys(String json) {
        return readJsonObjectList(json);
    }

    /**
     * 规范化并序列化 chsKeys；空列表落 null 表示不参与上报。
     *
     * @param chsKeys 请求列表；null 表示未传
     * @return JSON 数组或 null
     */
    private String writeChsKeys(List<Map<String, Object>> chsKeys) {
        if (chsKeys == null) {
            return null;
        }
        if (chsKeys.isEmpty()) {
            return null;
        }
        List<Map<String, Object>> normalized = new ArrayList<>();
        for (Map<String, Object> raw : chsKeys) {
            if (raw == null) {
                continue;
            }
            Object keyObj = raw.get(MetadataFieldDefConstants.CHS_ITEM_KEY);
            if (keyObj == null || !StringUtils.hasText(String.valueOf(keyObj))) {
                continue;
            }
            String from = readRequiredChsFrom(raw);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put(MetadataFieldDefConstants.CHS_ITEM_KEY, String.valueOf(keyObj).trim());
            item.put(MetadataFieldDefConstants.CHS_ITEM_FROM, from);
            normalized.add(item);
        }
        if (normalized.isEmpty()) {
            return null;
        }
        return writeJsonArray(normalized, "chsKeys 不是合法 JSON 数组");
    }

    /**
     * 解析 sourceConfig JSON；失败当空。
     *
     * @param json 库列
     * @return Map 或 null
     */
    private Map<String, Object> readConfig(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    /**
     * 解析静态选项 JSON；失败当空。
     *
     * @param json 库列
     * @return 选项列表或 null
     */
    private List<Map<String, Object>> readOptions(String json) {
        return readJsonObjectList(json);
    }

    /**
     * 序列化静态选项；非空项须同时有 code 与 label（BR-EMR-META-007）。
     *
     * @param options 请求列表；null 表示未传
     * @return JSON 数组或 null
     */
    private String writeOptions(List<Map<String, Object>> options) {
        if (options == null) {
            return null;
        }
        if (options.isEmpty()) {
            return null;
        }
        List<Map<String, Object>> normalized = new ArrayList<>();
        for (Map<String, Object> raw : options) {
            if (raw == null) {
                continue;
            }
            Object codeObj = raw.get(MetadataFieldDefConstants.OPTION_CODE);
            Object labelObj = raw.get(MetadataFieldDefConstants.OPTION_LABEL);
            if (codeObj == null || !StringUtils.hasText(String.valueOf(codeObj))) {
                throw new ValidationException("options.code 不能为空");
            }
            if (labelObj == null || !StringUtils.hasText(String.valueOf(labelObj))) {
                throw new ValidationException("options.label 不能为空");
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put(MetadataFieldDefConstants.OPTION_CODE, String.valueOf(codeObj).trim());
            item.put(MetadataFieldDefConstants.OPTION_LABEL, String.valueOf(labelObj).trim());
            normalized.add(item);
        }
        if (normalized.isEmpty()) {
            return null;
        }
        return writeJsonArray(normalized, "options 不是合法 JSON 数组");
    }

    /**
     * 序列化 sourceConfig Map。
     *
     * @param config 请求配置
     * @return JSON 对象或 null
     */
    private String writeConfig(Map<String, Object> config) {
        if (config == null || config.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(config);
        } catch (JsonProcessingException ex) {
            throw new ValidationException("source_config 不是合法 JSON");
        }
    }

    /**
     * 读取 JSON 对象数组列；空或非法返回 null。
     *
     * @param json 库列
     * @return 列表或 null
     */
    private List<Map<String, Object>> readJsonObjectList(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    /**
     * 写出 JSON 数组；失败转业务异常。
     *
     * @param value        已规范化列表
     * @param errorMessage 失败提示
     * @return JSON 字符串
     */
    private String writeJsonArray(List<Map<String, Object>> value, String errorMessage) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new ValidationException(errorMessage);
        }
    }
}

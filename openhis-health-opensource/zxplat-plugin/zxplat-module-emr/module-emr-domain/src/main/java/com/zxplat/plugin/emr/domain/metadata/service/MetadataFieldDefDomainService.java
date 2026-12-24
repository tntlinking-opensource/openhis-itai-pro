/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.domain.metadata.service;

import com.zxplat.framework.core.application.exception.EntityNotFoundException;
import com.zxplat.framework.core.application.exception.ValidationException;
import com.zxplat.plugin.emr.domain.metadata.MetadataFieldReferenceChecker;
import com.zxplat.plugin.emr.domain.metadata.MetadataValueSource;
import com.zxplat.plugin.emr.domain.metadata.command.CreateMetadataFieldDefCommand;
import com.zxplat.plugin.emr.domain.metadata.command.DeleteMetadataFieldDefCommand;
import com.zxplat.plugin.emr.domain.metadata.command.UpdateMetadataFieldDefCommand;
import com.zxplat.plugin.emr.domain.metadata.constants.MetadataFieldDefConstants;
import com.zxplat.plugin.emr.domain.metadata.entity.MetadataFieldDef;
import com.zxplat.plugin.emr.domain.metadata.repository.MetadataFieldDefRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.zxplat.framework.core.application.util.StringUtils.isNotBlank;
import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * 元数据字段定义写侧领域服务（DM-EMR-003）。
 * 收敛 fieldKey 格式/唯一、纸面控件、取值源定义与删除引用门禁。
 */
@Service
@RequiredArgsConstructor
public class MetadataFieldDefDomainService {

    private final MetadataFieldDefRepository metadataFieldDefRepository;
    private final MetadataFieldReferenceChecker referenceChecker;

    /**
     * 新建字段定义（BR-EMR-META-001 / 002 / 005）。
     *
     * @param cmd 创建命令；fieldKey、label、valueSource 必填
     * @return 持久化实体
     */
    @Transactional
    public MetadataFieldDef create(CreateMetadataFieldDefCommand cmd) {
        // 前置校验：请求体存在；fieldKey 格式与租户内唯一
        if (cmd == null) {
            throw new ValidationException("请求不能为空");
        }
        String fieldKey = normalizeFieldKey(cmd.getFieldKey());
        validateFieldKey(fieldKey);
        if (metadataFieldDefRepository.existsByFieldKeyAndIsDeletedFalse(fieldKey)) {
            throw new ValidationException("fieldKey 已存在: " + fieldKey);
        }
        validateDefinition(cmd.getValueSource(), cmd.getSourcePath(), cmd.getDefaultValue());

        // 加载/组装聚合：默认值与纸面控件归一化后写入实体
        MetadataFieldDef entity = new MetadataFieldDef();
        entity.setFieldKey(fieldKey);
        entity.setLabel(requireLabel(cmd.getLabel()));
        entity.setDataType(normalizeDataType(cmd.getDataType()));
        if (cmd.getEditableDefault() != null) {
            entity.setEditableDefault(cmd.getEditableDefault());
        } else {
            entity.setEditableDefault(Boolean.TRUE);
        }
        if (cmd.getRequired() != null) {
            entity.setRequired(cmd.getRequired());
        } else {
            // 未指定必填：默认非必填，避免种子/旧客户端漏传把全院槽变成必填
            entity.setRequired(Boolean.FALSE);
        }
        if (cmd.getAllowDelete() != null) {
            entity.setAllowDelete(cmd.getAllowDelete());
        } else {
            // 未指定可删：纸面槽默认可删（非删字段定义）
            entity.setAllowDelete(Boolean.TRUE);
        }
        entity.setControlType(normalizeControlType(cmd.getControlType()));
        entity.setOptionsJson(trimToNull(cmd.getOptionsJson()));
        entity.setChsKeysJson(trimToNull(cmd.getChsKeysJson()));
        entity.setValueSource(normalizeValueSource(cmd.getValueSource()));
        entity.setSourcePath(trimToNull(cmd.getSourcePath()));
        entity.setSourceConfig(trimToNull(cmd.getSourceConfigJson()));
        entity.setDefaultValue(trimToNull(cmd.getDefaultValue()));
        entity.setMaskRule(normalizeMaskRule(cmd.getMaskRule()));
        entity.setFormatPattern(trimToNull(cmd.getFormatPattern()));
        if (cmd.getSortOrder() != null) {
            entity.setSortOrder(cmd.getSortOrder());
        } else {
            entity.setSortOrder(0);
        }
        if (cmd.getEnabled() != null) {
            entity.setEnabled(cmd.getEnabled());
        } else {
            entity.setEnabled(Boolean.TRUE);
        }
        entity.setRemark(trimToNull(cmd.getRemark()));
        // 持久化：insert 一行；本期无领域事件
        return metadataFieldDefRepository.save(entity);
    }

    /**
     * 更新字段定义（fieldKey 创建后不可改，BR-EMR-META-001）。
     *
     * @param cmd 更新命令；id 必填
     * @return 更新后实体
     */
    @Transactional
    public MetadataFieldDef update(UpdateMetadataFieldDefCommand cmd) {
        // 前置校验：主键必填且记录未软删
        if (cmd == null || cmd.getId() == null) {
            throw new ValidationException("元数据字段 ID 不能为空");
        }
        // 加载/组装聚合：仅合并调用方显式给出的字段
        MetadataFieldDef entity = metadataFieldDefRepository.findByIdAndIsDeletedFalse(cmd.getId())
                .orElseThrow(() -> new EntityNotFoundException("元数据字段", cmd.getId()));

        if (cmd.getLabel() != null) {
            entity.setLabel(requireLabel(cmd.getLabel()));
        }
        if (cmd.getDataType() != null) {
            entity.setDataType(normalizeDataType(cmd.getDataType()));
        }
        if (cmd.getEditableDefault() != null) {
            entity.setEditableDefault(cmd.getEditableDefault());
        }
        if (cmd.getRequired() != null) {
            entity.setRequired(cmd.getRequired());
        }
        if (cmd.getAllowDelete() != null) {
            entity.setAllowDelete(cmd.getAllowDelete());
        }
        if (cmd.getControlType() != null) {
            // 传了控件类型才归一化覆盖，避免漏传把纸面控件打回 text
            entity.setControlType(normalizeControlType(cmd.getControlType()));
        }
        if (cmd.isOptionsJsonSpecified()) {
            entity.setOptionsJson(trimToNull(cmd.getOptionsJson()));
        }
        if (cmd.isChsKeysJsonSpecified()) {
            // 显式覆盖 chsKeys（含清空）；改此项不刷病历
            entity.setChsKeysJson(trimToNull(cmd.getChsKeysJson()));
        }
        if (cmd.getValueSource() != null) {
            entity.setValueSource(normalizeValueSource(cmd.getValueSource()));
        }
        if (cmd.isSourcePathSpecified()) {
            entity.setSourcePath(trimToNull(cmd.getSourcePath()));
        }
        if (cmd.isSourceConfigSpecified()) {
            entity.setSourceConfig(trimToNull(cmd.getSourceConfigJson()));
        }
        if (cmd.isDefaultValueSpecified()) {
            entity.setDefaultValue(trimToNull(cmd.getDefaultValue()));
        }
        if (cmd.getMaskRule() != null) {
            entity.setMaskRule(normalizeMaskRule(cmd.getMaskRule()));
        }
        if (cmd.getFormatPattern() != null) {
            entity.setFormatPattern(trimToNull(cmd.getFormatPattern()));
        }
        if (cmd.getSortOrder() != null) {
            entity.setSortOrder(cmd.getSortOrder());
        }
        if (cmd.getEnabled() != null) {
            entity.setEnabled(cmd.getEnabled());
        }
        if (cmd.isRemarkSpecified()) {
            entity.setRemark(trimToNull(cmd.getRemark()));
        }
        validateDefinition(entity.getValueSource(), entity.getSourcePath(), entity.getDefaultValue());
        // 持久化：增量 update；本期无领域事件
        return metadataFieldDefRepository.save(entity);
    }

    /**
     * 物理删除字段定义；仍被模板引用时拒绝（BR-EMR-META-003）。
     *
     * @param cmd 删除命令；id 必填
     */
    @Transactional
    public void delete(DeleteMetadataFieldDefCommand cmd) {
        // 前置校验：主键必填且记录存在
        if (cmd == null || cmd.getId() == null) {
            throw new ValidationException("元数据字段 ID 不能为空");
        }
        MetadataFieldDef entity = metadataFieldDefRepository.findByIdAndIsDeletedFalse(cmd.getId())
                .orElseThrow(() -> new EntityNotFoundException("元数据字段", cmd.getId()));
        // 前置校验：纸面仍绑 fieldKey，引用中禁止物理删，应改禁用
        if (referenceChecker.isReferenced(entity.getFieldKey())) {
            throw new ValidationException("该字段已被模板引用，请禁用而非删除");
        }
        // 持久化：无引用时物理删除
        metadataFieldDefRepository.delete(entity);
    }

    /**
     * 校验取值源可识别，且非 CONST/MANUAL/REQUEST 时须有 path 或默认值（BR-EMR-META-002）。
     *
     * @param valueSource 取值源 code
     * @param sourcePath  来源路径
     * @param defaultValue 缺省值
     */
    private void validateDefinition(String valueSource, String sourcePath, String defaultValue) {
        MetadataValueSource source;
        try {
            source = MetadataValueSource.valueOf(normalizeValueSource(valueSource));
        } catch (Exception ex) {
            throw new ValidationException("无效的 value_source: " + valueSource);
        }
        if (source == MetadataValueSource.CONST || source == MetadataValueSource.MANUAL) {
            return;
        }
        if (source == MetadataValueSource.REQUEST) {
            return;
        }
        if (source == MetadataValueSource.FIELD_REF || source == MetadataValueSource.EXPR
                || source == MetadataValueSource.DICT || source == MetadataValueSource.READ_MODEL
                || source == MetadataValueSource.HTTP_API || source == MetadataValueSource.SETTING) {
            return;
        }
        if (!isNotBlank(sourcePath) && !isNotBlank(defaultValue)) {
            throw new ValidationException("非 CONST/MANUAL 来源须配置 source_path 或 default_value");
        }
    }

    /**
     * fieldKey trim；null 视为空串，交给后续格式校验拒绝。
     *
     * @param fieldKey 原始键
     * @return trim 后键，null 时为空串
     */
    private static String normalizeFieldKey(String fieldKey) {
        if (fieldKey == null) {
            return "";
        }
        return fieldKey.trim();
    }

    /**
     * 拒绝空键与非法格式，避免插入后无法作为纸面 conceptId。
     *
     * @param fieldKey 已 trim 的键
     */
    private static void validateFieldKey(String fieldKey) {
        if (!isNotBlank(fieldKey)) {
            throw new ValidationException("fieldKey 不能为空");
        }
        if (!MetadataFieldDefConstants.FIELD_KEY_PATTERN.matcher(fieldKey).matches()) {
            throw new ValidationException("fieldKey 须以字母开头，仅含字母数字下划线，长度 2～64");
        }
    }

    /**
     * 显示名必填且不超过 128，供侧栏与槽占位展示。
     *
     * @param label 原始显示名
     * @return trim 后非空显示名
     */
    private static String requireLabel(String label) {
        String v;
        if (label == null) {
            v = "";
        } else {
            v = label.trim();
        }
        if (!isNotBlank(v)) {
            throw new ValidationException("显示名不能为空");
        }
        if (v.length() > 128) {
            throw new ValidationException("显示名长度不能超过 128");
        }
        return v;
    }

    /**
     * 值类型空则回退 string，与表默认一致。
     *
     * @param dataType 原始类型
     * @return 非空类型字面量
     */
    private static String normalizeDataType(String dataType) {
        if (isNotBlank(dataType)) {
            return dataType.trim();
        }
        return MetadataFieldDefConstants.DATA_TYPE_STRING;
    }

    /**
     * 归一化纸面控件；空回退 text，非法值拒绝以免纸面控件与落盘形态对不上。
     *
     * @param controlType 原始控件
     * @return 小写合法控件 code
     */
    private static String normalizeControlType(String controlType) {
        if (!isNotBlank(controlType)) {
            return MetadataFieldDefConstants.CONTROL_TYPE_TEXT;
        }
        String normalized = controlType.trim().toLowerCase();
        if (MetadataFieldDefConstants.CONTROL_TYPES.contains(normalized)) {
            return normalized;
        }
        throw new ValidationException("无效的 control_type: " + controlType);
    }

    /**
     * 取值源必填并转大写，与 {@link MetadataValueSource} 枚举名对齐。
     *
     * @param valueSource 原始来源
     * @return 大写 code
     */
    private static String normalizeValueSource(String valueSource) {
        if (!isNotBlank(valueSource)) {
            throw new ValidationException("value_source 不能为空");
        }
        return valueSource.trim().toUpperCase();
    }

    /**
     * 脱敏规则空则 NONE，避免解析链路空规则。
     *
     * @param maskRule 原始规则
     * @return 大写规则 code
     */
    private static String normalizeMaskRule(String maskRule) {
        if (isNotBlank(maskRule)) {
            return maskRule.trim().toUpperCase();
        }
        return MetadataFieldDefConstants.MASK_RULE_NONE;
    }
}

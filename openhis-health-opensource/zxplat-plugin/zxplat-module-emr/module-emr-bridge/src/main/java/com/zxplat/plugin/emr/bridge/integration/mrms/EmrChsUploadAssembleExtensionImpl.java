/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.emr.bridge.integration.mrms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zxplat.domain.infrastructure.integration.emr.EmrChsUploadAssembleExtension;
import com.zxplat.domain.infrastructure.integration.emr.ExtensionIn.EmrChsUploadAssembleExtensionIn;
import com.zxplat.domain.infrastructure.integration.emr.ExtensionOut.EmrChsUploadAssembleExtensionOut;
import com.zxplat.plugin.emr.domain.document.entity.Document;
import com.zxplat.plugin.emr.domain.document.repository.DocumentRepository;
import com.zxplat.plugin.emr.domain.metadata.constants.MetadataFieldDefConstants;
import com.zxplat.plugin.emr.domain.metadata.entity.MetadataFieldDef;
import com.zxplat.plugin.emr.domain.metadata.repository.MetadataFieldDefRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

/**
 * {@link EmrChsUploadAssembleExtension} EMR 侧实现：按元数据定义的 {@code chsKeys} 从就诊下文书 Canvas JSON 抽取 4701 节点。
 *
 * <p><b>文书范围</b>：写了就参与——不限归档状态（DRAFT / 待归档 / 已归档均可），只看正文有没有内容；
 * 与「病例提交/归档」无关，不等医生点提交。空正文或非法 JSON 的文书跳过。</p>
 *
 * <p><b>契约</b>：纸面控件以 {@code conceptId}（= {@code fieldKey}）绑定定义；定义上的
 * {@code chs_keys_json} 形如 {@code [{"key":"adminfo_mdtrtsn","from":"label"}]}，{@code key} 的
 * 首个下划线前为 4701 节点名，其后为节点内参数码；{@code from=code} 取控件码，{@code from=label} 取展示文本。</p>
 * <p><b>取值不猜</b>：取不到码或空文本的参数不写入；不做任何字典换算或默认值兜底。</p>
 * <p><b>聚合</b>：文书按更新时间倒序；{@code adminfo} 同参数先出现者生效；多行节点按文书内同参数出现顺序拼行，
 * 各文书的行依次追加。</p>
 * <p>需 EMR classpath 且 {@code zxplat.modules.emr.enabled=true}。</p>
 */
@Slf4j
@Component
@Primary
@RequiredArgsConstructor
@ConditionalOnClass(name = "com.zxplat.plugin.emr.domain.document.entity.Document")
@ConditionalOnProperty(name = "zxplat.modules.emr.enabled", havingValue = "true", matchIfMissing = true)
public class EmrChsUploadAssembleExtensionImpl implements EmrChsUploadAssembleExtension {

    private final DocumentRepository documentRepository;
    private final MetadataFieldDefRepository metadataFieldDefRepository;
    private final ObjectMapper objectMapper;

    /**
     * EMR 模块已启用且本 Bean 已注册。
     *
     * @return 恒为 true
     */
    @Override
    public boolean isEnabled() {
        return true;
    }

    /**
     * 抽取就诊下文书（不限归档状态）中配置了 chsKeys 的控件值，按 4701 节点分组。
     *
     * @param query 患者与就诊主键
     * @return 节点结果；主键缺失或无可用定义时为空结果
     */
    @Override
    public EmrChsUploadAssembleExtensionOut assemble(EmrChsUploadAssembleExtensionIn query) {
        EmrChsUploadAssembleExtensionOut out = new EmrChsUploadAssembleExtensionOut();
        // Gate：主键缺失时不查库，直接返回空结果
        if (query == null || query.getPatientId() == null || query.getEncounterId() == null) {
            return out;
        }
        // Pre：读取配置了 chsKeys 的定义，按 fieldKey（= 纸面 conceptId）建索引
        Map<String, FieldBinding> bindings = loadBindings();
        // 无任何医保键定义时不可能抽到值，省去读文书
        if (bindings.isEmpty()) {
            return out;
        }
        // Cmd：逐份文书解析并聚合到结果（写了就参与，不看归档状态）
        for (Document document : loadDocuments(query.getPatientId(), query.getEncounterId())) {
            JsonNode root = parseContent(document);
            // 正文为空或非法 JSON 的文书无可抽取内容，跳过
            if (root == null) {
                continue;
            }
            out.setSourceDocumentCount(out.getSourceDocumentCount() + 1);
            mergeDocument(out, extractNodeValues(root, bindings));
        }
        return out;
    }

    /**
     * 加载并解析 chsKeys 定义。
     *
     * @return fieldKey → 绑定；无有效别名时空 Map
     */
    private Map<String, FieldBinding> loadBindings() {
        Map<String, FieldBinding> result = new HashMap<>();
        // 遍历已配置 chsKeys 的未删定义（含停用，旧文书仍可能含其控件）
        for (MetadataFieldDef def : metadataFieldDefRepository.findByIsDeletedFalseAndChsKeysJsonIsNotNull()) {
            String fieldKey = trimToNull(def.getFieldKey());
            String chsKeysJson = trimToNull(def.getChsKeysJson());
            // 缺 fieldKey 或别名配置为空白的定义无法匹配纸面控件
            if (fieldKey == null || chsKeysJson == null) {
                continue;
            }
            List<ChsAlias> aliases = parseAliases(chsKeysJson);
            // 别名全部非法（节点名不在 4701 范围）时不建立绑定
            if (!aliases.isEmpty()) {
                result.put(fieldKey, new FieldBinding(def, aliases));
            }
        }
        return result;
    }

    /**
     * 解析 chs_keys_json 为别名列表，丢弃节点名不在 4701 范围内的项。
     *
     * @param chsKeysJson 别名 JSON 数组
     * @return 别名列表；JSON 非法或非数组时为空
     */
    private List<ChsAlias> parseAliases(String chsKeysJson) {
        List<ChsAlias> aliases = new ArrayList<>();
        try {
            JsonNode array = objectMapper.readTree(chsKeysJson);
            // 非数组配置视为无别名
            if (array == null || !array.isArray()) {
                return aliases;
            }
            // 逐项拆出节点名与参数码
            for (JsonNode item : array) {
                String key = trimToNull(item.path(MetadataFieldDefConstants.CHS_ITEM_KEY).asText(null));
                // 缺 key 的项无目标参数
                if (key == null) {
                    continue;
                }
                int sep = key.indexOf('_');
                // 缺少节点前缀或参数码时无法落入 4701 节点
                if (sep <= 0 || sep >= key.length() - 1) {
                    continue;
                }
                String node = key.substring(0, sep);
                String param = key.substring(sep + 1);
                // 节点名不属于 4701 入参时忽略，避免上传多余节点
                if (!MetadataFieldDefConstants.CHS_NODE_ADMINFO.equals(node)
                        && !MetadataFieldDefConstants.CHS_MULTI_ROW_NODES.contains(node)) {
                    continue;
                }
                boolean fromCode = MetadataFieldDefConstants.CHS_FROM_CODE.equalsIgnoreCase(
                        item.path(MetadataFieldDefConstants.CHS_ITEM_FROM)
                                .asText(MetadataFieldDefConstants.CHS_FROM_LABEL));
                aliases.add(new ChsAlias(node, param, fromCode));
            }
        } catch (Exception ex) {
            // 配置脏数据不阻断整次抽取，记录后按无别名处理
            log.warn("chs_keys_json 解析失败 json={}", chsKeysJson, ex);
        }
        return aliases;
    }

    /**
     * 解析文书 Canvas JSON；内容为空或非法时返回 null。
     *
     * @param document 文书实体
     * @return 根节点或 null
     */
    private JsonNode parseContent(Document document) {
        String content = trimToNull(document.getContent());
        // 无正文的文书没有控件可抽取
        if (content == null) {
            return null;
        }
        try {
            return objectMapper.readTree(content);
        } catch (Exception ex) {
            // 单份文书损坏不影响其它文书，记录后跳过
            log.warn("文书正文 JSON 解析失败 documentId={}", document.getId(), ex);
            return null;
        }
    }

    /**
     * 遍历文书 JSON 中所有带 conceptId 的控件，按节点收集参数值（保持出现顺序）。
     *
     * @param root 文书根节点
     * @param bindings fieldKey → 绑定
     * @return 节点 → 参数 → 值列表
     */
    private Map<String, Map<String, List<String>>> extractNodeValues(
            JsonNode root, Map<String, FieldBinding> bindings) {
        List<JsonNode> controls = new ArrayList<>();
        collectControls(root, controls);
        Map<String, Map<String, List<String>>> nodes = new LinkedHashMap<>();
        // 逐个控件按其 conceptId 命中定义，再按别名写入对应节点
        for (JsonNode control : controls) {
            FieldBinding binding = bindings.get(control.path("conceptId").asText(""));
            // 未配置医保键的控件不参与上传
            if (binding == null) {
                continue;
            }
            String text = readControlText(control);
            for (ChsAlias alias : binding.aliases()) {
                String value = text;
                // from=code 取控件码；from=label 取展示文本
                if (alias.fromCode()) {
                    value = resolveCode(control, binding.def(), text);
                }
                // 取不到值时不写入，不做兜底
                if (value == null) {
                    continue;
                }
                nodes.computeIfAbsent(alias.node(), k -> new LinkedHashMap<>())
                        .computeIfAbsent(alias.param(), k -> new ArrayList<>())
                        .add(value);
            }
        }
        return nodes;
    }

    /**
     * 递归收集带 conceptId 的 control 对象（含表格 trList/tdList 内嵌套）。
     *
     * @param node 当前 JSON 节点
     * @param out 收集结果
     */
    private void collectControls(JsonNode node, List<JsonNode> out) {
        // 空节点无需遍历
        if (node == null) {
            return;
        }
        if (node.isObject()) {
            JsonNode control = node.get("control");
            // 仅收集绑定了概念的控件元素
            if (control != null && control.isObject() && trimToNull(control.path("conceptId").asText(null)) != null) {
                out.add(control);
            }
            node.fields().forEachRemaining(entry -> collectControls(entry.getValue(), out));
        } else if (node.isArray()) {
            // 数组（正文元素列表、表格行列）逐项下钻
            for (JsonNode child : node) {
                collectControls(child, out);
            }
        }
    }

    /**
     * 读取控件展示文本（control.value 为元素数组或字符串）。
     *
     * @param control control 对象
     * @return 去首尾空白与零宽字符后的文本；空则 null
     */
    private String readControlText(JsonNode control) {
        JsonNode value = control.get("value");
        // 控件尚未填写
        if (value == null || value.isNull()) {
            return null;
        }
        StringBuilder text = new StringBuilder();
        if (value.isArray()) {
            // 控件值由多个文本元素拼成
            for (JsonNode element : value) {
                text.append(element.path("value").asText(""));
            }
        } else {
            text.append(value.asText(""));
        }
        return trimToNull(text.toString().replace("\u200B", ""));
    }

    /**
     * 解析 from=code 的取值：优先控件已落盘的 code，其次 valueSets / 静态选项按展示文本反查。
     *
     * @param control control 对象
     * @param def 字段定义
     * @param text 控件展示文本
     * @return 码；取不到时 null
     */
    private String resolveCode(JsonNode control, MetadataFieldDef def, String text) {
        String code = trimToNull(control.path("code").asText(null));
        // 控件已落盘码，最权威
        if (code != null) {
            return code;
        }
        // 无展示文本时无法反查
        if (text == null) {
            return null;
        }
        JsonNode valueSets = control.get("valueSets");
        if (valueSets != null && valueSets.isArray()) {
            // 控件自带选项集：按展示文本找码
            for (JsonNode option : valueSets) {
                if (text.equals(trimToNull(option.path("value").asText(null)))) {
                    return trimToNull(option.path("code").asText(null));
                }
            }
        }
        String optionsJson = trimToNull(def.getOptionsJson());
        // 定义未配静态选项时无从反查
        if (optionsJson == null) {
            return null;
        }
        try {
            JsonNode options = objectMapper.readTree(optionsJson);
            if (options != null && options.isArray()) {
                // 定义静态选项：按展示名找码
                for (JsonNode option : options) {
                    if (text.equals(trimToNull(option.path(MetadataFieldDefConstants.OPTION_LABEL).asText(null)))) {
                        return trimToNull(option.path(MetadataFieldDefConstants.OPTION_CODE).asText(null));
                    }
                }
            }
        } catch (Exception ex) {
            // 选项配置损坏时按取不到码处理
            log.warn("options_json 解析失败 fieldKey={}", def.getFieldKey(), ex);
        }
        return null;
    }

    /**
     * 将单份文书抽取结果并入总结果。
     *
     * @param out 总结果
     * @param nodeValues 节点 → 参数 → 值列表
     */
    private void mergeDocument(EmrChsUploadAssembleExtensionOut out,
            Map<String, Map<String, List<String>>> nodeValues) {
        // 逐节点并入：单行节点取先出现者，多行节点按序拼行
        for (Map.Entry<String, Map<String, List<String>>> nodeEntry : nodeValues.entrySet()) {
            String node = nodeEntry.getKey();
            Map<String, List<String>> params = nodeEntry.getValue();
            if (MetadataFieldDefConstants.CHS_NODE_ADMINFO.equals(node)) {
                // 单行：先出现（更新时间更新）者生效，后文书不覆盖
                for (Map.Entry<String, List<String>> param : params.entrySet()) {
                    out.getAdminfo().putIfAbsent(param.getKey(), param.getValue().get(0));
                }
                continue;
            }
            List<Map<String, Object>> target = multiRowTarget(out, node);
            // 未知节点已在别名解析时过滤，此处仅防御
            if (target == null) {
                continue;
            }
            int rowCount = 0;
            for (List<String> values : params.values()) {
                rowCount = Math.max(rowCount, values.size());
            }
            // 同参数第 i 次出现落第 i 行
            for (int i = 0; i < rowCount; i++) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (Map.Entry<String, List<String>> param : params.entrySet()) {
                    // 该参数出现次数不足 i+1 时本行缺该键
                    if (i < param.getValue().size()) {
                        row.put(param.getKey(), param.getValue().get(i));
                    }
                }
                target.add(row);
            }
        }
    }

    /**
     * 按节点名取多行结果列表。
     *
     * @param out 总结果
     * @param node 节点名
     * @return 对应列表；未知节点 null
     */
    private List<Map<String, Object>> multiRowTarget(EmrChsUploadAssembleExtensionOut out, String node) {
        // 节点名与 Out 字段一一对应
        return switch (node) {
            case "diseinfo" -> out.getDiseinfo();
            case "coursrinfo" -> out.getCoursrinfo();
            case "oprninfo" -> out.getOprninfo();
            case "rescinfo" -> out.getRescinfo();
            case "dieinfo" -> out.getDieinfo();
            case "dscginfo" -> out.getDscginfo();
            default -> null;
        };
    }

    /**
     * 按 patientId+encounterId 加载文书（更新时间倒序）；patient 维度无结果时降级仅按 encounterId 查。
     *
     * @param patientId 患者主键
     * @param encounterId 就诊主键
     * @return 文书实体列表
     */
    private List<Document> loadDocuments(Long patientId, Long encounterId) {
        String patientKey = String.valueOf(patientId);
        String encounterKey = String.valueOf(encounterId);
        List<Document> documents = documentRepository.findByPatientIdAndEncounterIdAndIsDeletedFalseOrderByUpdatedAtDesc(
                patientKey, encounterKey);
        // patient 维度已命中则直接使用
        if (!documents.isEmpty()) {
            return documents;
        }
        // 降级：历史文书可能 patientId 口径不一致，仅按就诊兜底
        Specification<Document> spec = (root, q, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("encounterId"), encounterKey));
            predicates.add(cb.equal(root.get("isDeleted"), false));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return documentRepository.findAll(spec);
    }

    /**
     * 单个 chsKeys 别名。
     *
     * @param node 4701 节点名
     * @param param 节点内参数码
     * @param fromCode true 取控件码，false 取展示文本
     */
    private record ChsAlias(String node, String param, boolean fromCode) {
    }

    /**
     * 字段定义与其别名集合。
     *
     * @param def 元数据字段定义
     * @param aliases 该定义的有效别名
     */
    private record FieldBinding(MetadataFieldDef def, List<ChsAlias> aliases) {
    }
}

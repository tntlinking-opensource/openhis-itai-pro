/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.advice;

import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import com.zxplat.framework.core.application.util.StringUtils;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 手术医嘱列表展示名拼装（住院医生站医嘱 Tab / 护士校对·执行共用）。
 *
 * <p>主内容固定句式：{@code 拟于{拟手术时间}在{麻醉方式}下行{术式}}（医生站/护士站相同）。
 * 护士站可在主句后附加详情段：主刀｜一助｜二助｜配合护士｜手术级别｜切口｜麻醉医生。
 * 不含麻醉明细收费项目；麻醉方式优先手术横表，再回落嵌套 AA。</p>
 */
public final class SurgeryAdviceDisplayNameSupport {

    private static final DateTimeFormatter SENTENCE_TIME_FORMATTER = DateTimeFormatter.ofPattern(
        InpatientNurseStationConstants.SURGERY_ADVICE_SENTENCE_TIME_PATTERN);

    private SurgeryAdviceDisplayNameSupport() {
    }

    /**
     * 拼装手术医嘱内容（护士站：固定主句 + 详情段）。
     *
     * @param baseName                         术式/活动基础名
     * @param surgeryDetail                    手术申请明细；可空（空则仅回落 baseName）
     * @param practitionerNameById             人员 id → 姓名
     * @param procedureLevelLabelByCode        手术级别 code → 展示名
     * @param incisionTypeLabelByCode          切口类别 code → 展示名
     * @param anesthesiaMethodLabelByCode      麻醉方法 code → 展示名
     * @param anesthesiaApplyByPrescriptionNo  AA 单号 → 麻醉申请代表行
     * @return 拼接后的展示文案；baseName 空则原样返回
     */
    public static String build(
        String baseName,
        ServiceRequestListModel surgeryDetail,
        Map<Long, String> practitionerNameById,
        Map<String, String> procedureLevelLabelByCode,
        Map<String, String> incisionTypeLabelByCode,
        Map<String, String> anesthesiaMethodLabelByCode,
        Map<String, ServiceRequestListModel> anesthesiaApplyByPrescriptionNo
    ) {
        return build(
            baseName,
            surgeryDetail,
            practitionerNameById,
            procedureLevelLabelByCode,
            incisionTypeLabelByCode,
            anesthesiaMethodLabelByCode,
            anesthesiaApplyByPrescriptionNo,
            true);
    }

    /**
     * 拼装手术医嘱内容展示文案。
     *
     * @param baseName                         术式/活动基础名
     * @param surgeryDetail                    手术申请明细；可空（空则仅回落 baseName）
     * @param practitionerNameById             人员 id → 姓名
     * @param procedureLevelLabelByCode        手术级别 code → 展示名
     * @param incisionTypeLabelByCode          切口类别 code → 展示名
     * @param anesthesiaMethodLabelByCode      麻醉方法 code → 展示名
     * @param anesthesiaApplyByPrescriptionNo  AA 单号 → 麻醉申请代表行
     * @param includeDetailMeta                true=护士站附加主刀/级别/切口/麻醉医生；false=医生站仅主句
     * @return 拼接后的展示文案；baseName 空则原样返回
     */
    public static String build(
        String baseName,
        ServiceRequestListModel surgeryDetail,
        Map<Long, String> practitionerNameById,
        Map<String, String> procedureLevelLabelByCode,
        Map<String, String> incisionTypeLabelByCode,
        Map<String, String> anesthesiaMethodLabelByCode,
        Map<String, ServiceRequestListModel> anesthesiaApplyByPrescriptionNo,
        boolean includeDetailMeta
    ) {
        if (StringUtils.isEmpty(baseName)) {
            return baseName;
        }
        String procedureName = baseName.trim();
        if (surgeryDetail == null) {
            return procedureName;
        }
        String methodLabel = resolveAnesthesiaMethodLabel(
            surgeryDetail, anesthesiaMethodLabelByCode, anesthesiaApplyByPrescriptionNo);
        String procedureTimeText = null;
        if (surgeryDetail.getProcedureTime() != null) {
            procedureTimeText = SENTENCE_TIME_FORMATTER.format(surgeryDetail.getProcedureTime());
        }
        // 主内容：拟于{时间}在{麻醉方式}下行{术式}
        String mainSentence = buildMainSentence(procedureName, procedureTimeText, methodLabel);
        if (!includeDetailMeta) {
            return mainSentence;
        }
        List<String> segments = new ArrayList<>();
        segments.add(mainSentence);
        appendPersonSegment(
            segments,
            InpatientNurseStationConstants.SURGERY_ADVICE_DISPLAY_SURGEON_PREFIX,
            surgeryDetail.getSurgeonId(),
            practitionerNameById);
        appendPersonSegment(
            segments,
            InpatientNurseStationConstants.SURGERY_ADVICE_DISPLAY_FIRST_ASSISTANT_PREFIX,
            surgeryDetail.getFirstAssistantId(),
            practitionerNameById);
        appendPersonSegment(
            segments,
            InpatientNurseStationConstants.SURGERY_ADVICE_DISPLAY_SECOND_ASSISTANT_PREFIX,
            surgeryDetail.getSecondAssistantId(),
            practitionerNameById);
        appendPersonSegment(
            segments,
            InpatientNurseStationConstants.SURGERY_ADVICE_DISPLAY_NURSE_PREFIX,
            surgeryDetail.getNurseId(),
            practitionerNameById);
        appendLabelSegment(
            segments,
            InpatientNurseStationConstants.SURGERY_ADVICE_DISPLAY_LEVEL_PREFIX,
            resolveTerminologyLabel(procedureLevelLabelByCode, surgeryDetail.getProcedureLevelCode()));
        appendLabelSegment(
            segments,
            InpatientNurseStationConstants.SURGERY_ADVICE_DISPLAY_INCISION_PREFIX,
            resolveTerminologyLabel(incisionTypeLabelByCode, surgeryDetail.getIncisionTypeCode()));
        Long anesthetistId = resolveAnesthetistId(surgeryDetail, anesthesiaApplyByPrescriptionNo);
        appendPersonSegment(
            segments,
            InpatientNurseStationConstants.SURGERY_ADVICE_DISPLAY_ANESTHETIST_PREFIX,
            anesthetistId,
            practitionerNameById);
        return String.join(
            InpatientNurseStationConstants.SURGERY_ADVICE_DISPLAY_SEGMENT_SEPARATOR, segments);
    }

    /**
     * 固定主句：拟于{时间}在{麻醉方式}下行{术式}；缺项时降级拼装。
     *
     * <p>若 base 已是固定主句/开立原文（含「下行」且以「拟于/在」起头），原样返回，禁止再套一层。</p>
     *
     * @param procedureName     术式名
     * @param procedureTimeText 拟手术时间文案；可空
     * @param methodLabel       麻醉方式展示名；可空
     * @return 主句文案
     */
    private static String buildMainSentence(
        String procedureName,
        String procedureTimeText,
        String methodLabel
    ) {
        // Gate：已是主句原文则不再拼装，避免「在…下行拟于…下行…」重复
        if (looksLikeSurgeryMainSentence(procedureName)) {
            return procedureName.trim();
        }
        boolean hasTime = StringUtils.isNotEmpty(procedureTimeText);
        boolean hasMethod = StringUtils.isNotEmpty(methodLabel);
        if (hasTime && hasMethod) {
            return InpatientNurseStationConstants.SURGERY_ADVICE_SENTENCE_PLANNED_PREFIX
                + procedureTimeText.trim()
                + InpatientNurseStationConstants.SURGERY_ADVICE_SENTENCE_METHOD_INFIX
                + methodLabel.trim()
                + InpatientNurseStationConstants.SURGERY_ADVICE_SENTENCE_UNDERGO
                + procedureName;
        }
        if (hasTime) {
            return InpatientNurseStationConstants.SURGERY_ADVICE_SENTENCE_PLANNED_PREFIX
                + procedureTimeText.trim()
                + InpatientNurseStationConstants.SURGERY_ADVICE_SENTENCE_UNDERGO
                + procedureName;
        }
        if (hasMethod) {
            return InpatientNurseStationConstants.SURGERY_ADVICE_SENTENCE_METHOD_INFIX
                + methodLabel.trim()
                + InpatientNurseStationConstants.SURGERY_ADVICE_SENTENCE_UNDERGO
                + procedureName;
        }
        return procedureName;
    }

    /**
     * 是否已是手术固定主句或等价开立原文（含「下行」，且以「拟于」或「在」起头）。
     *
     * @param text 术式基础名 / 已拼主句
     * @return true=禁止再套一层
     */
    private static boolean looksLikeSurgeryMainSentence(String text) {
        String trimmed = StringUtils.trimToEmpty(text);
        if (StringUtils.isEmpty(trimmed)) {
            return false;
        }
        if (!trimmed.contains(InpatientNurseStationConstants.SURGERY_ADVICE_SENTENCE_UNDERGO)) {
            return false;
        }
        return trimmed.startsWith(InpatientNurseStationConstants.SURGERY_ADVICE_SENTENCE_PLANNED_PREFIX)
            || trimmed.startsWith(InpatientNurseStationConstants.SURGERY_ADVICE_SENTENCE_METHOD_INFIX);
    }

    /**
     * 解析麻醉方式展示名（横表优先，回落嵌套 AA）。
     *
     * @param surgeryDetail                    手术申请
     * @param anesthesiaMethodLabelByCode      麻醉方法码表
     * @param anesthesiaApplyByPrescriptionNo  嵌套麻醉申请索引
     * @return 展示名；无则 null
     */
    private static String resolveAnesthesiaMethodLabel(
        ServiceRequestListModel surgeryDetail,
        Map<String, String> anesthesiaMethodLabelByCode,
        Map<String, ServiceRequestListModel> anesthesiaApplyByPrescriptionNo
    ) {
        if (surgeryDetail == null) {
            return null;
        }
        String methodCode = surgeryDetail.getAnesthesiaMethodCode();
        if (StringUtils.isEmpty(methodCode)) {
            String nestedNo = StringUtils.trimToNull(surgeryDetail.getNestedAnesthesiaPrescriptionNo());
            if (nestedNo != null && anesthesiaApplyByPrescriptionNo != null) {
                ServiceRequestListModel anesth = anesthesiaApplyByPrescriptionNo.get(nestedNo);
                if (anesth != null) {
                    methodCode = anesth.getAnesthesiaMethodCode();
                }
            }
        }
        return resolveTerminologyLabel(anesthesiaMethodLabelByCode, methodCode);
    }

    /**
     * 解析麻醉医师 id（横表优先，回落嵌套 AA）。
     *
     * @param surgeryDetail                    手术申请
     * @param anesthesiaApplyByPrescriptionNo  嵌套麻醉申请索引
     * @return 麻醉医师 id；无则 null
     */
    private static Long resolveAnesthetistId(
        ServiceRequestListModel surgeryDetail,
        Map<String, ServiceRequestListModel> anesthesiaApplyByPrescriptionNo
    ) {
        if (surgeryDetail == null) {
            return null;
        }
        if (surgeryDetail.getAnesthetistId() != null) {
            return surgeryDetail.getAnesthetistId();
        }
        String nestedNo = StringUtils.trimToNull(surgeryDetail.getNestedAnesthesiaPrescriptionNo());
        if (nestedNo == null || anesthesiaApplyByPrescriptionNo == null) {
            return null;
        }
        ServiceRequestListModel anesth = anesthesiaApplyByPrescriptionNo.get(nestedNo);
        if (anesth == null) {
            return null;
        }
        return anesth.getAnesthetistId();
    }

    /**
     * 收集手术横表人员主键（主刀/助/护士/麻醉医生），供姓名预热。
     *
     * @param row             诊疗明细
     * @param practitionerIds 待预热人员集合（就地追加）
     */
    public static void collectSurgeryPerformerIds(ServiceRequestListModel row, Set<Long> practitionerIds) {
        if (row == null || practitionerIds == null) {
            return;
        }
        if (row.getSurgeonId() != null) {
            practitionerIds.add(row.getSurgeonId());
        }
        if (row.getFirstAssistantId() != null) {
            practitionerIds.add(row.getFirstAssistantId());
        }
        if (row.getSecondAssistantId() != null) {
            practitionerIds.add(row.getSecondAssistantId());
        }
        if (row.getNurseId() != null) {
            practitionerIds.add(row.getNurseId());
        }
        if (row.getAnesthetistId() != null) {
            practitionerIds.add(row.getAnesthetistId());
        }
    }

    /**
     * 索引麻醉申请单号 → 代表行（同单首条；供手术麻醉方式/医师展示回落）。
     *
     * @param svcDetailById 诊疗明细
     * @return 方号 → 代表 SR
     */
    public static Map<String, ServiceRequestListModel> indexAnesthesiaApplyByPrescriptionNo(
        Map<Long, ServiceRequestListModel> svcDetailById
    ) {
        Map<String, ServiceRequestListModel> byNo = new HashMap<>();
        if (svcDetailById == null || svcDetailById.isEmpty()) {
            return byNo;
        }
        for (ServiceRequestListModel row : svcDetailById.values()) {
            if (row == null) {
                continue;
            }
            String prescriptionNo = StringUtils.trimToNull(row.getPrescriptionNo());
            if (prescriptionNo == null) {
                continue;
            }
            // 仅 AA 前缀麻醉申请进入索引
            if (!ServiceApplyFormOrchestrationSupport.isAnesthesiaApplicationPrescriptionNo(prescriptionNo)) {
                continue;
            }
            // 同单保留首条，足够取方法/医师
            if (!byNo.containsKey(prescriptionNo)) {
                byNo.put(prescriptionNo, row);
            }
        }
        return byNo;
    }

    private static void appendPersonSegment(
        List<String> segments,
        String prefix,
        Long personId,
        Map<Long, String> practitionerNameById
    ) {
        if (segments == null || personId == null || practitionerNameById == null) {
            return;
        }
        String name = practitionerNameById.get(personId);
        if (StringUtils.isEmpty(name)) {
            return;
        }
        segments.add(prefix + name.trim());
    }

    private static void appendLabelSegment(List<String> segments, String prefix, String label) {
        if (segments == null || StringUtils.isEmpty(label)) {
            return;
        }
        segments.add(prefix + label.trim());
    }

    /**
     * 术语 code → 展示名；码表未命中时回落原码。
     *
     * @param labelByCode 码表
     * @param code        字典码
     * @return 展示名；空码返回 null
     */
    private static String resolveTerminologyLabel(Map<String, String> labelByCode, String code) {
        String trimmed = StringUtils.trimToNull(code);
        if (trimmed == null) {
            return null;
        }
        if (labelByCode == null) {
            return trimmed;
        }
        String label = labelByCode.get(trimmed);
        if (StringUtils.isNotEmpty(label)) {
            return label;
        }
        return trimmed;
    }
}

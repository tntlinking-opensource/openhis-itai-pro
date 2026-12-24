-- 朝阳住院/手术/告知增量：元数据 150–236、类型 120–124、模板终态（单院徽）
-- 出院小结默认模板 IP_DISCHARGE_RECORD(221)
-- 已并入原 V10：IP_SURGERY_HANDOVER 可点选 emrCheckboxField

INSERT INTO emr_metadata_field_def (
    id, field_key, label, data_type, editable_default, value_source, source_path,
    mask_rule, sort_order, is_enabled, default_value, created_at, is_deleted, tenant_id, created_by
) VALUES
(323100000000000150, 'wardName', '病房', 'string', TRUE, 'ENCOUNTER', 'encounter.houseName', 'NONE', 150, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000151, 'admissionDiagnosisText', '入院诊断', 'string', TRUE, 'DIAGNOSIS', 'diagnosis.primaryDisplay', 'NONE', 151, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000152, 'treatmentResult', '治疗结果', 'string', TRUE, 'MANUAL', NULL, 'NONE', 152, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000153, 'admissionCondition', '入院情况', 'string', TRUE, 'MANUAL', NULL, 'NONE', 153, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000154, 'treatmentCourse', '诊疗经过', 'string', TRUE, 'MANUAL', NULL, 'NONE', 154, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000155, 'dischargeCondition', '出院情况', 'string', TRUE, 'MANUAL', NULL, 'NONE', 155, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000156, 'dischargeOrders', '出院医嘱', 'string', TRUE, 'MANUAL', NULL, 'NONE', 156, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000157, 'handSign', '手签名', 'string', TRUE, 'MANUAL', NULL, 'NONE', 157, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000158, 'caseFeatures', '病例特点', 'string', TRUE, 'MANUAL', NULL, 'NONE', 158, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000159, 'preliminaryDiagnosis', '初步诊断', 'string', TRUE, 'MANUAL', NULL, 'NONE', 159, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000160, 'diagnosisBasis', '诊断依据', 'string', TRUE, 'MANUAL', NULL, 'NONE', 160, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000161, 'differentialDiagnosis', '鉴别诊断', 'string', TRUE, 'MANUAL', NULL, 'NONE', 161, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000162, 'treatmentPlan', '诊疗计划', 'string', TRUE, 'MANUAL', NULL, 'NONE', 162, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000163, 'dischargeReason', '出院原因', 'string', TRUE, 'MANUAL', NULL, 'NONE', 163, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000164, 'admissionTreatmentDischarge', '入院情况诊疗经过及出院情况', 'string', TRUE, 'MANUAL', NULL, 'NONE', 164, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000165, 'dischargePrecautions', '出院注意事项', 'string', TRUE, 'MANUAL', NULL, 'NONE', 165, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000166, 'careTeamList', '经治医师名单', 'string', TRUE, 'MANUAL', NULL, 'NONE', 166, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000167, 'conditionStatus', '病情状况', 'string', TRUE, 'MANUAL', NULL, 'NONE', 167, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000168, 'proposedTreatment', '拟行治疗方案', 'string', TRUE, 'MANUAL', NULL, 'NONE', 168, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000169, 'furtherExam', '进一步提检', 'string', TRUE, 'MANUAL', NULL, 'NONE', 169, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000170, 'familyOpinion', '患者或家属意见', 'string', TRUE, 'MANUAL', NULL, 'NONE', 170, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000171, 'clinicalDiagnosis', '临床诊断', 'string', TRUE, 'DIAGNOSIS', 'diagnosis.summary', 'NONE', 171, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000172, 'hemoglobin', '血红蛋白', 'string', TRUE, 'MANUAL', NULL, 'NONE', 172, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000173, 'rbcCount', '红细胞计数', 'string', TRUE, 'MANUAL', NULL, 'NONE', 173, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000174, 'pltCount', '血小板计数', 'string', TRUE, 'MANUAL', NULL, 'NONE', 174, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000175, 'estimatedBloodLoss', '预计出血量', 'string', TRUE, 'MANUAL', NULL, 'NONE', 175, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000176, 'otherTransfusionIndication', '其他输血指征', 'string', TRUE, 'MANUAL', NULL, 'NONE', 176, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000177, 'currentConditionDesc', '当前病情描述', 'string', TRUE, 'MANUAL', NULL, 'NONE', 177, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000178, 'bloodProduct', '血液品种', 'string', TRUE, 'MANUAL', NULL, 'NONE', 178, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000179, 'bloodVolume', '用血量', 'string', TRUE, 'MANUAL', NULL, 'NONE', 179, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000180, 'bloodBankOpinion', '输血科审核意见', 'string', TRUE, 'MANUAL', NULL, 'NONE', 180, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000181, 'medicalAffairsOpinion', '医务处审核意见', 'string', TRUE, 'MANUAL', NULL, 'NONE', 181, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000182, 'preopDiagnosis', '术前诊断', 'string', TRUE, 'MANUAL', NULL, 'NONE', 182, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000183, 'surgeryName', '手术名称', 'string', TRUE, 'MANUAL', NULL, 'NONE', 183, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000184, 'caseSummary', '病历摘要', 'string', TRUE, 'MANUAL', NULL, 'NONE', 184, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000185, 'surgeryIndication', '手术指征', 'string', TRUE, 'MANUAL', NULL, 'NONE', 185, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000186, 'proposedSurgery', '拟施手术', 'string', TRUE, 'MANUAL', NULL, 'NONE', 186, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000187, 'proposedAnesthesia', '拟施麻醉方式', 'string', TRUE, 'MANUAL', NULL, 'NONE', 187, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000188, 'surgeonVisit', '术前术者看病人', 'string', TRUE, 'MANUAL', NULL, 'NONE', 188, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000189, 'preopPreparation', '术前准备情况', 'string', TRUE, 'MANUAL', NULL, 'NONE', 189, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000190, 'seniorPhysician', '上级医师', 'string', TRUE, 'MANUAL', NULL, 'NONE', 190, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000191, 'trusteeName', '受委托人姓名', 'string', TRUE, 'MANUAL', NULL, 'NONE', 191, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000192, 'trusteeGender', '受委托人性别', 'string', TRUE, 'MANUAL', NULL, 'NONE', 192, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000193, 'trusteeWorkUnit', '受委托人工作单位', 'string', TRUE, 'MANUAL', NULL, 'NONE', 193, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000194, 'trusteePhone', '受委托人电话', 'string', TRUE, 'MANUAL', NULL, 'NONE', 194, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000195, 'trusteeAddress', '受委托人住址', 'string', TRUE, 'MANUAL', NULL, 'NONE', 195, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000196, 'trusteeIdCard', '受委托人身份证号', 'string', TRUE, 'MANUAL', NULL, 'NONE', 196, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000197, 'patientOpinion', '患者意见', 'string', TRUE, 'MANUAL', NULL, 'NONE', 197, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000198, 'trusteeOpinion', '受委托人意见', 'string', TRUE, 'MANUAL', NULL, 'NONE', 198, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000199, 'trusteeSign', '受委托人签名', 'string', TRUE, 'MANUAL', NULL, 'NONE', 199, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000200, 'discussPlace', '讨论地点', 'string', TRUE, 'MANUAL', NULL, 'NONE', 200, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000201, 'participants', '参加人员', 'string', TRUE, 'MANUAL', NULL, 'NONE', 201, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000202, 'moderator', '主持人', 'string', TRUE, 'MANUAL', NULL, 'NONE', 202, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000203, 'reportPhysician', '报告医师', 'string', TRUE, 'MANUAL', NULL, 'NONE', 203, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000204, 'caseReport', '病历报告', 'string', TRUE, 'MANUAL', NULL, 'NONE', 204, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000205, 'surgeryPlan', '手术方案', 'string', TRUE, 'MANUAL', NULL, 'NONE', 205, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000206, 'riskAndPrevention', '意外及防范措施', 'string', TRUE, 'MANUAL', NULL, 'NONE', 206, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000207, 'discussOpinion', '讨论意见', 'string', TRUE, 'MANUAL', NULL, 'NONE', 207, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000208, 'summaryOpinion', '总结意见', 'string', TRUE, 'MANUAL', NULL, 'NONE', 208, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000209, 'talkTime', '谈话时间', 'datetime', TRUE, 'SYSTEM', 'system.now', 'NONE', 209, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000210, 'talkPlace', '谈话地点', 'string', TRUE, 'MANUAL', NULL, 'NONE', 210, TRUE, '医生办公室', TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000211, 'patientSide', '患方', 'string', TRUE, 'MANUAL', NULL, 'NONE', 211, TRUE, '患者及家属', TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000212, 'treatmentPlanText', '治疗方案', 'string', TRUE, 'MANUAL', NULL, 'NONE', 212, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000213, 'familySuggestion', '家属建议', 'string', TRUE, 'MANUAL', NULL, 'NONE', 213, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000214, 'otherIssues', '其他说明', 'string', TRUE, 'MANUAL', NULL, 'NONE', 214, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000215, 'currentDiagnosis', '目前诊断', 'string', TRUE, 'DIAGNOSIS', 'diagnosis.summary', 'NONE', 215, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000216, 'preliminaryPlan', '初步诊疗方案', 'string', TRUE, 'MANUAL', NULL, 'NONE', 216, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000217, 'suddenCondition', '突发疾病', 'string', TRUE, 'MANUAL', NULL, 'NONE', 217, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000218, 'otherCritical', '其他危重', 'string', TRUE, 'MANUAL', NULL, 'NONE', 218, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000219, 'conditionBrief', '病情简介', 'string', TRUE, 'MANUAL', NULL, 'NONE', 219, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000220, 'adversePrognosis', '不良后果及预后', 'string', TRUE, 'MANUAL', NULL, 'NONE', 220, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000221, 'assessLevel', '评估等级', 'string', TRUE, 'MANUAL', NULL, 'NONE', 221, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000222, 'nursingLevel', '护理等级', 'string', TRUE, 'MANUAL', NULL, 'NONE', 222, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000223, 'addressee', '称呼', 'string', TRUE, 'MANUAL', NULL, 'NONE', 223, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000224, 'skinSitePre', '皮肤部位', 'string', TRUE, 'MANUAL', NULL, 'NONE', 224, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000225, 'allergyOther', '过敏其他', 'string', TRUE, 'MANUAL', NULL, 'NONE', 225, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000226, 'wardNurse1', '病房护士', 'string', TRUE, 'MANUAL', NULL, 'NONE', 226, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000227, 'orNurse1', '手术护士', 'string', TRUE, 'MANUAL', NULL, 'NONE', 227, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000228, 'handoverTime1', '交班时间1', 'string', TRUE, 'MANUAL', NULL, 'NONE', 228, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000229, 'skinSitePost', '术后皮肤部位', 'string', TRUE, 'MANUAL', NULL, 'NONE', 229, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000230, 'carryOther', '携带其他', 'string', TRUE, 'MANUAL', NULL, 'NONE', 230, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000231, 'orNurse2', '手术室护士', 'string', TRUE, 'MANUAL', NULL, 'NONE', 231, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000232, 'icuNurse1', 'ICU护士', 'string', TRUE, 'MANUAL', NULL, 'NONE', 232, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000233, 'handoverTime2', '交班时间2', 'string', TRUE, 'MANUAL', NULL, 'NONE', 233, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000234, 'icuNurse2', 'ICU护士2', 'string', TRUE, 'MANUAL', NULL, 'NONE', 234, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000235, 'wardNurse2', '病房护士2', 'string', TRUE, 'MANUAL', NULL, 'NONE', 235, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000236, 'handoverTime3', '交班时间3', 'string', TRUE, 'MANUAL', NULL, 'NONE', 236, TRUE, NULL, TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1)
ON CONFLICT (id) DO UPDATE SET
    field_key = EXCLUDED.field_key,
    label = EXCLUDED.label,
    data_type = EXCLUDED.data_type,
    editable_default = EXCLUDED.editable_default,
    value_source = EXCLUDED.value_source,
    source_path = EXCLUDED.source_path,
    sort_order = EXCLUDED.sort_order,
    is_enabled = TRUE,
    default_value = EXCLUDED.default_value,
    is_deleted = FALSE,
    updated_at = TIMESTAMP '2026-07-24 12:00:00+00',
    updated_by = 1;

INSERT INTO emr_document_type (
    id, code, name, default_template_id, is_enabled, sort_order, category_code,
    created_at, is_deleted, tenant_id, created_by
) VALUES
(323100000000000120, 'TWENTY_FOUR_HOUR_RECORD', '24小时内出入院记录', 323100000000000220, TRUE, 6, 'INPATIENT', TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000121, 'SURGERY_HANDOVER', '手术患者交接记录单', 323100000000000226, TRUE, 7, 'SURGERY', TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000122, 'PREOP_SUMMARY', '手术术前小结', 323100000000000227, TRUE, 8, 'SURGERY', TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000123, 'PREOP_DISCUSSION', '术前讨论记录', 323100000000000229, TRUE, 9, 'SURGERY', TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1),
(323100000000000124, 'PASTE_SHEET', '粘贴单', 323100000000000231, TRUE, 10, 'OTHER', TIMESTAMP '2026-07-24 12:00:00+00', FALSE, 1, 1)
ON CONFLICT (id) DO UPDATE SET
    code = EXCLUDED.code,
    name = EXCLUDED.name,
    default_template_id = EXCLUDED.default_template_id,
    sort_order = EXCLUDED.sort_order,
    category_code = EXCLUDED.category_code,
    is_enabled = TRUE,
    is_deleted = FALSE,
    updated_at = TIMESTAMP '2026-07-24 12:00:00+00',
    updated_by = 1;

-- 历史 Tiptap 住院模板种子已删除；模板以库内 canvas 正文为准。

-- 终态回填：值类型为 date 的定义，纸面控件用 date（V1 列默认 text；chs_keys/options 本期种子不发明 4701 对照）
UPDATE emr_metadata_field_def
SET control_type = 'date'
WHERE data_type = 'date'
  AND COALESCE(is_deleted, FALSE) = FALSE
  AND control_type IS DISTINCT FROM 'date';


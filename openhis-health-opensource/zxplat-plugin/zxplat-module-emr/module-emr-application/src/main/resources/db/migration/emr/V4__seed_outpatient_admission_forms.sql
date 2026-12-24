-- 朝阳门诊病历 + 入院记录：元数据（模板正文以库内 canvas 维护，不再种子 Tiptap JSON）

INSERT INTO emr_metadata_field_def (
    id, field_key, label, data_type, editable_default, value_source, source_path,
    mask_rule, sort_order, is_enabled, default_value, created_at, is_deleted, tenant_id, created_by
) VALUES
(323100000000000052, 'insuranceName', '医保', 'string', FALSE, 'INSURANCE', 'insurance.payorName', 'NONE', 16, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000053, 'doctorName', '接诊医生', 'string', FALSE, 'PRACTITIONER', 'practitioner.name', 'NONE', 17, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000054, 'visitTime', '就诊日期', 'date', FALSE, 'SYSTEM', 'system.today', 'NONE', 18, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000055, 'chiefComplaint', '主诉', 'string', TRUE, 'MANUAL', NULL, 'NONE', 70, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000056, 'presentIllness', '现病史', 'string', TRUE, 'MANUAL', NULL, 'NONE', 71, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000057, 'pastHistory', '既往史', 'string', TRUE, 'MANUAL', NULL, 'NONE', 72, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000058, 'allergyHistory', '过敏史', 'string', TRUE, 'MANUAL', NULL, 'NONE', 73, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000059, 'familyHistory', '家族史', 'string', TRUE, 'MANUAL', NULL, 'NONE', 74, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000060, 'personalHistory', '个人史', 'string', TRUE, 'MANUAL', NULL, 'NONE', 75, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000061, 'temperature', '体温', 'string', TRUE, 'MANUAL', NULL, 'NONE', 76, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000062, 'pulse', '脉搏', 'string', TRUE, 'MANUAL', NULL, 'NONE', 77, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000063, 'respiration', '呼吸', 'string', TRUE, 'MANUAL', NULL, 'NONE', 78, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000064, 'bloodPressure', '血压', 'string', TRUE, 'MANUAL', NULL, 'NONE', 79, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000065, 'auxiliaryExam', '辅助检查', 'string', TRUE, 'MANUAL', NULL, 'NONE', 80, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000066, 'diagnosisText', '诊断', 'string', TRUE, 'DIAGNOSIS', 'diagnosis.summary', 'NONE', 81, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000067, 'disposal', '处置', 'string', TRUE, 'MANUAL', NULL, 'NONE', 82, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000068, 'patientSignDate', '患者签字日期', 'date', TRUE, 'SYSTEM', 'system.today', 'NONE', 83, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000069, 'doctorSignDate', '医生签字日期', 'date', TRUE, 'SYSTEM', 'system.today', 'NONE', 84, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000070, 'smokeFreeFooter', '戒烟页脚', 'string', FALSE, 'CONST', NULL, 'NONE', 200, TRUE, '为了您和家人的健康，请勿吸烟！如需戒烟帮助，请咨询戒烟医生。', TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1)
ON CONFLICT (id) DO UPDATE SET
    field_key = EXCLUDED.field_key,
    label = EXCLUDED.label,
    data_type = EXCLUDED.data_type,
    editable_default = EXCLUDED.editable_default,
    value_source = EXCLUDED.value_source,
    source_path = EXCLUDED.source_path,
    mask_rule = EXCLUDED.mask_rule,
    sort_order = EXCLUDED.sort_order,
    is_enabled = TRUE,
    default_value = EXCLUDED.default_value,
    is_deleted = FALSE,
    updated_at = TIMESTAMP '2026-07-23 00:00:00+00',
    updated_by = 1;

INSERT INTO emr_metadata_field_def (
    id, field_key, label, data_type, editable_default, value_source, source_path,
    mask_rule, sort_order, is_enabled, default_value, created_at, is_deleted, tenant_id, created_by
) VALUES
(323100000000000071, 'occupation', '职业', 'string', TRUE, 'PATIENT', 'patient.occupation', 'NONE', 90, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000072, 'ethnicity', '民族', 'string', TRUE, 'PATIENT', 'patient.nationality', 'NONE', 91, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000073, 'maritalStatus', '婚姻', 'string', TRUE, 'PATIENT', 'patient.maritalStatus', 'NONE', 92, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000074, 'birthPlace', '出生地', 'string', TRUE, 'PATIENT', 'patient.nativePlace', 'NONE', 93, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000075, 'admissionDateTime', '入院时间', 'datetime', FALSE, 'ENCOUNTER', 'encounter.admissionDateTime', 'NONE', 94, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000076, 'recordTime', '记录时间', 'datetime', TRUE, 'SYSTEM', 'system.now', 'NONE', 95, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000077, 'solarTerm', '节气', 'string', TRUE, 'MANUAL', NULL, 'NONE', 96, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000078, 'historyProvider', '病史陈述者', 'string', TRUE, 'MANUAL', NULL, 'NONE', 97, TRUE, '患者本人', TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000079, 'reliability', '可靠程度', 'string', TRUE, 'MANUAL', NULL, 'NONE', 98, TRUE, '可靠', TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000080, 'marriageChildHistory', '婚育史', 'string', TRUE, 'MANUAL', NULL, 'NONE', 99, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000081, 'menstrualHistory', '月经史', 'string', TRUE, 'MANUAL', NULL, 'NONE', 100, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000082, 'tcmFourExams', '中医望闻问切', 'string', TRUE, 'MANUAL', NULL, 'NONE', 101, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000083, 'verifierSign', '核实人签名', 'string', TRUE, 'MANUAL', NULL, 'NONE', 102, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000084, 'generalCondition', '一般情况', 'string', TRUE, 'MANUAL', NULL, 'NONE', 110, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000085, 'skinMucosa', '皮肤粘膜', 'string', TRUE, 'MANUAL', NULL, 'NONE', 111, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000086, 'lymphNodes', '浅表淋巴结', 'string', TRUE, 'MANUAL', NULL, 'NONE', 112, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000087, 'headSensory', '头部五官', 'string', TRUE, 'MANUAL', NULL, 'NONE', 113, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000088, 'neckExam', '颈部', 'string', TRUE, 'MANUAL', NULL, 'NONE', 114, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000089, 'chestExam', '胸部', 'string', TRUE, 'MANUAL', NULL, 'NONE', 115, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000090, 'heartExam', '心', 'string', TRUE, 'MANUAL', NULL, 'NONE', 116, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000091, 'midclavicularDistance', '前正中线距左锁骨中线距离', 'string', TRUE, 'MANUAL', NULL, 'NONE', 117, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000092, 'peripheralVessel', '周围血管征', 'string', TRUE, 'MANUAL', NULL, 'NONE', 118, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000093, 'abdomenExam', '腹部', 'string', TRUE, 'MANUAL', NULL, 'NONE', 119, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000094, 'genitaliaAnus', '外阴及肛门', 'string', TRUE, 'MANUAL', NULL, 'NONE', 120, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000095, 'spineExam', '脊柱', 'string', TRUE, 'MANUAL', NULL, 'NONE', 121, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000096, 'limbsJoints', '四肢(关节)', 'string', TRUE, 'MANUAL', NULL, 'NONE', 122, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000097, 'nervousSystem', '神经系统', 'string', TRUE, 'MANUAL', NULL, 'NONE', 123, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000098, 'tcmPreliminaryDiagnosis', '中医初步诊断', 'string', TRUE, 'MANUAL', NULL, 'NONE', 130, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000099, 'westernPreliminaryDiagnosis', '西医初步诊断', 'string', TRUE, 'DIAGNOSIS', 'diagnosis.summary', 'NONE', 131, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000100, 'admissionDiagnosisStructured', '入院诊断结构化', 'string', TRUE, 'MANUAL', NULL, 'NONE', 132, TRUE, '[]', TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000101, 'heartBorderRight2', '心浊音界右II', 'string', TRUE, 'MANUAL', NULL, 'NONE', 140, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000102, 'heartBorderLeft2', '心浊音界左II', 'string', TRUE, 'MANUAL', NULL, 'NONE', 141, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000103, 'heartBorderRight3', '心浊音界右III', 'string', TRUE, 'MANUAL', NULL, 'NONE', 142, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000104, 'heartBorderLeft3', '心浊音界左III', 'string', TRUE, 'MANUAL', NULL, 'NONE', 143, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000105, 'heartBorderRight4', '心浊音界右IV', 'string', TRUE, 'MANUAL', NULL, 'NONE', 144, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000106, 'heartBorderLeft4', '心浊音界左IV', 'string', TRUE, 'MANUAL', NULL, 'NONE', 145, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000107, 'heartBorderRight5', '心浊音界右V', 'string', TRUE, 'MANUAL', NULL, 'NONE', 146, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000108, 'heartBorderLeft5', '心浊音界左V', 'string', TRUE, 'MANUAL', NULL, 'NONE', 147, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000109, 'physicalExam', '体格检查', 'string', TRUE, 'MANUAL', NULL, 'NONE', 80, TRUE, NULL, TIMESTAMP '2026-07-30 00:00:00+00', FALSE, 1, 1),
(323100000000000110, 'tcmDiagnosis', '中医诊断', 'string', TRUE, 'DIAGNOSIS', 'diagnosis.tcmDisplay', 'NONE', 85, TRUE, NULL, TIMESTAMP '2026-07-29 00:00:00+00', FALSE, 1, 1),
(323100000000000111, 'westernDiagnosis', '西医诊断', 'string', TRUE, 'DIAGNOSIS', 'diagnosis.westernDisplay', 'NONE', 86, TRUE, NULL, TIMESTAMP '2026-07-29 00:00:00+00', FALSE, 1, 1)
ON CONFLICT (id) DO UPDATE SET
    field_key = EXCLUDED.field_key,
    label = EXCLUDED.label,
    data_type = EXCLUDED.data_type,
    editable_default = EXCLUDED.editable_default,
    value_source = EXCLUDED.value_source,
    source_path = EXCLUDED.source_path,
    mask_rule = EXCLUDED.mask_rule,
    sort_order = EXCLUDED.sort_order,
    is_enabled = TRUE,
    default_value = EXCLUDED.default_value,
    is_deleted = FALSE,
    updated_at = TIMESTAMP '2026-07-24 00:00:00+00',
    updated_by = 1;

-- 就诊日期默认当天；入院/记录时间为 yyyy-MM-dd HH:mm（终态 upsert，避免独立 UPDATE）
INSERT INTO emr_metadata_field_def (
    id, field_key, label, data_type, editable_default, value_source, source_path,
    format_pattern, mask_rule, sort_order, is_enabled, default_value, created_at, is_deleted, tenant_id, created_by
) VALUES
(323100000000000054, 'visitTime', '就诊日期', 'date', FALSE, 'SYSTEM', 'system.today',
 'yyyy-MM-dd', 'NONE', 18, TRUE, NULL, TIMESTAMP '2026-07-23 00:00:00+00', FALSE, 1, 1),
(323100000000000075, 'admissionDateTime', '入院时间', 'datetime', FALSE, 'ENCOUNTER', 'encounter.admissionDateTime',
 'yyyy-MM-dd HH:mm', 'NONE', 94, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1),
(323100000000000076, 'recordTime', '记录时间', 'datetime', TRUE, 'SYSTEM', 'system.now',
 'yyyy-MM-dd HH:mm', 'NONE', 95, TRUE, NULL, TIMESTAMP '2026-07-24 00:00:00+00', FALSE, 1, 1)
ON CONFLICT (id) DO UPDATE SET
    data_type = EXCLUDED.data_type,
    value_source = EXCLUDED.value_source,
    source_path = EXCLUDED.source_path,
    format_pattern = EXCLUDED.format_pattern,
    is_deleted = FALSE,
    updated_at = TIMESTAMP '2026-07-26 00:00:00+00',
    updated_by = 1;

-- 历史 Tiptap 门诊/入院模板种子已删除；模板以库内 canvas 正文为准。

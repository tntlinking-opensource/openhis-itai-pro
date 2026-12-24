-- 告知书/知情同意：类型 NOTICE + 元数据 013–051（模板正文以库内 canvas 维护）
-- category_code: OUTPATIENT / INPATIENT / NOTICE / SURGERY / OTHER


INSERT INTO emr_document_type (
    id, code, name, default_template_id, is_enabled, sort_order, category_code,
    created_at, is_deleted, tenant_id, created_by
) VALUES
(323100000000000105, 'NOTICE', '告知书', 323100000000000206, TRUE, 5, 'NOTICE',
 TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1)
ON CONFLICT (id) DO UPDATE SET
    code = EXCLUDED.code,
    name = EXCLUDED.name,
    default_template_id = EXCLUDED.default_template_id,
    sort_order = EXCLUDED.sort_order,
    category_code = EXCLUDED.category_code,
    is_enabled = EXCLUDED.is_enabled,
    is_deleted = FALSE;

INSERT INTO emr_metadata_field_def (
    id, field_key, label, data_type, editable_default, value_source, source_path,
    mask_rule, sort_order, is_enabled, created_at, is_deleted, tenant_id, created_by
) VALUES
(323100000000000013, 'inpatientNo', '住院号', 'string', FALSE, 'ENCOUNTER', 'encounter.busNo', 'NONE', 20, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000014, 'admissionDate', '入院日期', 'date', FALSE, 'ENCOUNTER', 'encounter.bedAssignedAt', 'NONE', 21, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000015, 'dischargeDate', '出院日期', 'date', TRUE, 'ENCOUNTER', 'encounter.bedClearedAt', 'NONE', 22, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000016, 'lengthOfStayDays', '住院天数', 'string', TRUE, 'ENCOUNTER', 'encounter.lengthOfStayDays', 'NONE', 23, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000017, 'workUnit', '工作单位', 'string', TRUE, 'PATIENT', 'patient.workCompany', 'NONE', 24, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000018, 'jobTitle', '职务', 'string', TRUE, 'MANUAL', NULL, 'NONE', 25, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000019, 'residentPhysician', '住院医师', 'string', TRUE, 'USER', 'user.displayName', 'NONE', 26, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000020, 'attendingPhysician', '主治医师', 'string', TRUE, 'MANUAL', NULL, 'NONE', 27, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000021, 'signDate', '签署日期', 'date', TRUE, 'SYSTEM', 'system.today', 'NONE', 28, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000022, 'familySigner', '本人或家属签字', 'string', TRUE, 'MANUAL', NULL, 'NONE', 29, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000023, 'dischargeDiagnosis', '出院诊断', 'string', TRUE, 'DIAGNOSIS', 'diagnosis.dischargeDisplay', 'NONE', 30, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000024, 'insistLeaveText', '我坚持', 'string', TRUE, 'MANUAL', NULL, 'NONE', 31, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000025, 'voluntaryRiskText', '自愿承担', 'string', TRUE, 'MANUAL', NULL, 'NONE', 32, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000026, 'guardianSigner', '监护人/代理人签名', 'string', TRUE, 'MANUAL', NULL, 'NONE', 33, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000027, 'patientRelation', '与患者的关系', 'string', TRUE, 'MANUAL', NULL, 'NONE', 34, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000028, 'staffSignAt', '医护签字时间', 'string', TRUE, 'SYSTEM', 'system.now', 'NONE', 35, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000029, 'consultUrgency', '会诊类别(急/普)', 'string', TRUE, 'MANUAL', NULL, 'NONE', 40, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000030, 'consultCaseSummary', '病历摘要', 'string', TRUE, 'MANUAL', NULL, 'NONE', 41, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000031, 'consultPurpose', '申请会诊目的', 'string', TRUE, 'MANUAL', NULL, 'NONE', 42, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000032, 'inviteDept', '邀请科室', 'string', TRUE, 'MANUAL', NULL, 'NONE', 43, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000033, 'inviteDoctor', '邀请医师', 'string', TRUE, 'MANUAL', NULL, 'NONE', 44, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000034, 'applyingPhysician', '申请医师', 'string', TRUE, 'USER', 'user.displayName', 'NONE', 45, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000035, 'deptDirector', '科主任', 'string', TRUE, 'MANUAL', NULL, 'NONE', 46, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000036, 'consultRecord', '会诊记录', 'string', TRUE, 'MANUAL', NULL, 'NONE', 47, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000037, 'consultPhysician', '会诊医师', 'string', TRUE, 'MANUAL', NULL, 'NONE', 48, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000038, 'consultAt', '会诊时间', 'string', TRUE, 'SYSTEM', 'system.now', 'NONE', 49, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000039, 'refusedMeasures', '拒绝的医疗措施', 'string', TRUE, 'MANUAL', NULL, 'NONE', 50, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000040, 'patientSigner', '患者签名', 'string', TRUE, 'MANUAL', NULL, 'NONE', 51, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000041, 'deathCause', '死亡疾病/死因', 'string', TRUE, 'MANUAL', NULL, 'NONE', 52, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000042, 'deathAt', '死亡时间', 'string', TRUE, 'MANUAL', NULL, 'NONE', 53, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000043, 'autopsyDecision', '尸检决定', 'string', TRUE, 'MANUAL', NULL, 'NONE', 54, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000044, 'albuminSource', '药物来源', 'string', TRUE, 'MANUAL', NULL, 'NONE', 55, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000045, 'consentChoice', '知情选择表态', 'string', TRUE, 'MANUAL', NULL, 'NONE', 56, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000046, 'hormoneDrug', '糖皮质激素药品', 'string', TRUE, 'MANUAL', NULL, 'NONE', 57, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000047, 'diseaseCondition', '病情介绍', 'string', TRUE, 'MANUAL', NULL, 'NONE', 58, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000048, 'gastricPurposeOther', '胃管其他目的', 'string', TRUE, 'MANUAL', NULL, 'NONE', 59, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000049, 'disagreeSigner', '不同意签名', 'string', TRUE, 'MANUAL', NULL, 'NONE', 60, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000050, 'dischargeConditionSummary', '出院病情摘要', 'string', TRUE, 'MANUAL', NULL, 'NONE', 61, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1),
(323100000000000051, 'dischargeGuidance', '出院后患者指导', 'string', TRUE, 'MANUAL', NULL, 'NONE', 62, TRUE, TIMESTAMP '2026-07-22 18:00:00+00', FALSE, 1, 1)
ON CONFLICT (id) DO NOTHING;

-- 历史 Tiptap 告知书模板种子已删除；模板以库内 canvas 正文为准。

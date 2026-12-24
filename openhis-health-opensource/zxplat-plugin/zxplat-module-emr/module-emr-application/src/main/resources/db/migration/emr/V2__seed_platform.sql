-- 平台基础种子：文书类型 + 通用元数据（模板正文以库内 canvas 维护，不再种子 Tiptap JSON）

INSERT INTO emr_document_type (
    id, code, name, default_template_id, is_enabled, sort_order, category_code,
    created_at, is_deleted, tenant_id, created_by
) VALUES
(323100000000000101, 'OUTPATIENT_RECORD', '门诊病历', 323100000000000201, TRUE, 1, 'OUTPATIENT', TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000102, 'PROGRESS_NOTE',     '病程记录', 323100000000000203, TRUE, 2, 'INPATIENT',  TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000103, 'ADMISSION_RECORD',  '入院记录', 323100000000000205, TRUE, 3, 'INPATIENT',  TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000104, 'DISCHARGE_SUMMARY', '出院小结', 323100000000000221, TRUE, 4, 'INPATIENT',  TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1);

INSERT INTO emr_metadata_field_def (
    id, field_key, label, data_type, editable_default, value_source, source_path,
    mask_rule, sort_order, is_enabled, created_at, is_deleted, tenant_id, created_by
) VALUES
(323100000000000001, 'patientName',      '患者姓名', 'string', TRUE,  'PATIENT',   'patient.name',             'NONE',    1,  TRUE, TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000002, 'gender',           '性别',     'string', FALSE, 'PATIENT',   'patient.gender',           'NONE',    2,  TRUE, TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000003, 'age',              '年龄',     'string', FALSE, 'PATIENT',   'patient.age',              'NONE',    3,  TRUE, TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000004, 'idCard',           '证件号',   'string', FALSE, 'PATIENT',   'patient.idCard',           'ID_CARD', 4,  TRUE, TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000005, 'medicalRecordNo',  '病历号',   'string', FALSE, 'PATIENT',   'patient.medicalRecordNo',  'NONE',    5,  TRUE, TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000006, 'phone',            '电话',     'string', TRUE,  'PATIENT',   'patient.phone',            'PHONE',   6,  TRUE, TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000007, 'deptName',         '科室',     'string', FALSE, 'ENCOUNTER', 'encounter.deptName',       'NONE',    10, TRUE, TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000008, 'bedNo',            '床号',     'string', FALSE, 'ENCOUNTER', 'encounter.bedNo',          'NONE',    11, TRUE, TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000009, 'orgName',          '机构名称', 'string', FALSE, 'ORG',       'org.name',                 'NONE',    12, TRUE, TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000010, 'recorderName',     '记录人',   'string', FALSE, 'USER',      'user.displayName',         'NONE',    13, TRUE, TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000011, 'printTime',        '打印时间', 'string', FALSE, 'SYSTEM',    'system.printedAt',         'NONE',    14, TRUE, TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1),
(323100000000000012, 'primaryDiagnosis', '主诊断',   'string', FALSE, 'DIAGNOSIS', 'diagnosis.primaryDisplay', 'NONE',    15, TRUE, TIMESTAMP '2026-07-26 00:00:00+00', FALSE, 1, 1);

-- 历史 Tiptap 病程模板种子已删除；模板以库内 canvas 正文为准。

-- from V6__medcasno_and_idcard_unmask.sql
-- 病案号元数据（与病历号 medicalRecordNo / 住院号 inpatientNo 分离）；证件号病历展示不去敏。

INSERT INTO emr_metadata_field_def (
    id, field_key, label, data_type, editable_default, value_source, source_path,
    mask_rule, sort_order, is_enabled, created_at, is_deleted, tenant_id, created_by
) VALUES
(323100000000000040, 'medcasno', '病案号', 'string', FALSE, 'ENCOUNTER', 'encounter.medcasno',
 'NONE', 9, TRUE, TIMESTAMP '2026-10-25 00:00:00+00', FALSE, 1, 1)
ON CONFLICT (id) DO UPDATE SET
    field_key = EXCLUDED.field_key,
    label = EXCLUDED.label,
    value_source = EXCLUDED.value_source,
    source_path = EXCLUDED.source_path,
    mask_rule = EXCLUDED.mask_rule,
    sort_order = EXCLUDED.sort_order,
    is_enabled = EXCLUDED.is_enabled,
    is_deleted = FALSE;

UPDATE emr_metadata_field_def
SET mask_rule = 'NONE',
    updated_at = NOW()
WHERE field_key = 'idCard'
  AND COALESCE(is_deleted, FALSE) = FALSE
  AND mask_rule IS DISTINCT FROM 'NONE';

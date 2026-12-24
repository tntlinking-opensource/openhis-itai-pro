-- =============================================================================
-- 历史纠错：已核发取消执行误软删的执行族待结算账 → 恢复 + 补冲销负向行
-- 路径：docs/领域/专题/ops/纠错-取消执行已核发误软删补冲销.sql
-- 适用：各院 zxplat-pro（先 dry-run 数候选，再开事务执行；可重复跑，已有冲销则不再选中）
-- 口径：AS-IP-NUR-012 BR-IP-CXL-008 v1.20 / DM-ADM-011 §6.1.5a2
--   - 仅：is_deleted=true + PENDING_SETTLEMENT + 执行族 generate_source
--   - 且挂 COMPLETED 非退药发放仍存活
--   - 且同 med_req 已有 REFUND 发放（取消执行退药链）
--   - 且尚无 refund_id=本行 的冲销负向
-- 结算占用：恢复后 + 冲销负向 代数净 0；发放计价须排除冲销负向（代码侧已改）
-- 执行记录：朝阳 pro 2026-11-30 刷过 30 条 / 13 患者；国基及其他院点待执行
-- 2026-12-02：occurrence 改为继承源正向（国基 pro 已把历史错日冲销 2041 待结+119 已结刷回源日）
-- =============================================================================

-- ---------- dry-run：提交前先看候选条数 / 明细 ----------
-- SELECT count(*) AS candidate_cnt
-- FROM adm_charge_item ci
-- JOIN med_medication_dispense d
--   ON d.id = ci.dispense_id
--  AND d.is_deleted = false
--  AND d.status_enum = 'COMPLETED'
--  AND d.dispense_enum <> 'REFUND'
-- WHERE ci.is_deleted = true
--   AND ci.status_enum = 'PENDING_SETTLEMENT'
--   AND ci.generate_source_enum IN ('order-execute', 'anesthesia-execute', 'surgery-execute')
--   AND ci.dispense_table = 'med_medication_dispense'
--   AND ci.quantity_value > 0
--   AND EXISTS (
--     SELECT 1 FROM med_medication_dispense r
--     WHERE r.med_req_id = d.med_req_id AND r.is_deleted = false AND r.dispense_enum = 'REFUND'
--   )
--   AND NOT EXISTS (
--     SELECT 1 FROM adm_charge_item off
--     WHERE off.is_deleted = false AND off.refund_id = ci.id AND off.quantity_value <= 0
--   );

BEGIN;

-- 1) 候选软删账
CREATE TEMP TABLE tmp_cxl_voided_ci ON COMMIT DROP AS
SELECT ci.id AS source_charge_id
FROM adm_charge_item ci
JOIN med_medication_dispense d
  ON d.id = ci.dispense_id
 AND d.is_deleted = false
 AND d.status_enum = 'COMPLETED'
 AND d.dispense_enum <> 'REFUND'
WHERE ci.is_deleted = true
  AND ci.status_enum = 'PENDING_SETTLEMENT'
  AND ci.generate_source_enum IN ('order-execute', 'anesthesia-execute', 'surgery-execute')
  AND ci.dispense_table = 'med_medication_dispense'
  AND ci.quantity_value > 0
  AND EXISTS (
    SELECT 1
    FROM med_medication_dispense r
    WHERE r.med_req_id = d.med_req_id
      AND r.is_deleted = false
      AND r.dispense_enum = 'REFUND'
  )
  AND NOT EXISTS (
    SELECT 1
    FROM adm_charge_item off
    WHERE off.is_deleted = false
      AND off.refund_id = ci.id
      AND off.quantity_value <= 0
  );

-- 预览：SELECT * FROM tmp_cxl_voided_ci;

-- 2) 恢复软删（活账）
UPDATE adm_charge_item ci
SET is_deleted = false,
    deleted_at = NULL,
    deleted_by = NULL,
    updated_at = clock_timestamp()
FROM tmp_cxl_voided_ci t
WHERE ci.id = t.source_charge_id;

-- 3) 补冲销负向行（id 用时间戳左移 + 序号，避免与雪花碰撞；bus_no 带 OFS 后缀）
INSERT INTO adm_charge_item (
    id, tenant_id, created_at, updated_at, created_by, updated_by,
    is_deleted, deleted_at, deleted_by, version,
    generate_source_enum, context_enum, bus_no, parent_id, prescription_no,
    patient_id, encounter_id, service_table, service_id, account_id, definition_id,
    status_enum, total_price, occurrence_time, requesting_org_id, cost_org_id,
    quantity_value, quantity_unit, unit_price, def_detail_id,
    base_amount, discount_amount, surcharge_amount,
    system_discount_price, manual_adjusted_price,
    override_reason_code, override_reason_text,
    enterer_id, entered_date, product_table, product_id, procedure_id,
    dispense_table, dispense_id, claim_state_enum, print_count, org_id, refund_id,
    encounter_diagnosis_ids, tcm_flag, fee_confirmer_id, fee_confirmed_at,
    settle_discount_rate, settle_discount_source_enum, settle_discount_package_bus_no,
    requested_refund_quantity
)
SELECT
    ((EXTRACT(EPOCH FROM clock_timestamp()) * 1000)::bigint << 20)
      + (row_number() OVER (ORDER BY src.id)),
    src.tenant_id,
    clock_timestamp(),
    clock_timestamp(),
    src.updated_by,
    src.updated_by,
    false,
    NULL,
    NULL,
    0,
    src.generate_source_enum,
    src.context_enum,
    left(src.bus_no || '-OFS', 64),
    NULL,
    src.prescription_no,
    src.patient_id,
    src.encounter_id,
    src.service_table,
    src.service_id,
    src.account_id,
    src.definition_id,
    'PENDING_SETTLEMENT',
    -abs(src.total_price),
    -- 执行族冲销 occurrence 继承源正向（禁止 clock_timestamp 拆日窗；对齐 DM-ADM-011 §6.1.5a2 / AS-IP-NUR-012 v1.21）
    src.occurrence_time,
    src.requesting_org_id,
    src.cost_org_id,
    -abs(src.quantity_value),
    src.quantity_unit,
    src.unit_price,
    src.def_detail_id,
    CASE WHEN src.base_amount IS NULL THEN NULL ELSE -abs(src.base_amount) END,
    CASE WHEN src.discount_amount IS NULL THEN NULL ELSE -abs(src.discount_amount) END,
    CASE WHEN src.surcharge_amount IS NULL THEN NULL ELSE -abs(src.surcharge_amount) END,
    CASE WHEN src.system_discount_price IS NULL THEN NULL ELSE -abs(src.system_discount_price) END,
    CASE WHEN src.manual_adjusted_price IS NULL THEN NULL ELSE -abs(src.manual_adjusted_price) END,
    src.override_reason_code,
    src.override_reason_text,
    NULL,
    NULL,
    src.product_table,
    src.product_id,
    src.procedure_id,
    src.dispense_table,
    src.dispense_id,
    src.claim_state_enum,
    src.print_count,
    src.org_id,
    src.id,
    src.encounter_diagnosis_ids,
    src.tcm_flag,
    NULL,
    NULL,
    NULL,
    NULL,
    NULL,
    NULL
FROM adm_charge_item src
JOIN tmp_cxl_voided_ci t ON t.source_charge_id = src.id
WHERE src.parent_id IS NULL;

-- 子账单冲销：挂原 parent 的冲销父（本批刚插入、refund_id=原子父）
INSERT INTO adm_charge_item (
    id, tenant_id, created_at, updated_at, created_by, updated_by,
    is_deleted, deleted_at, deleted_by, version,
    generate_source_enum, context_enum, bus_no, parent_id, prescription_no,
    patient_id, encounter_id, service_table, service_id, account_id, definition_id,
    status_enum, total_price, occurrence_time, requesting_org_id, cost_org_id,
    quantity_value, quantity_unit, unit_price, def_detail_id,
    base_amount, discount_amount, surcharge_amount,
    system_discount_price, manual_adjusted_price,
    override_reason_code, override_reason_text,
    enterer_id, entered_date, product_table, product_id, procedure_id,
    dispense_table, dispense_id, claim_state_enum, print_count, org_id, refund_id,
    encounter_diagnosis_ids, tcm_flag, fee_confirmer_id, fee_confirmed_at,
    settle_discount_rate, settle_discount_source_enum, settle_discount_package_bus_no,
    requested_refund_quantity
)
SELECT
    ((EXTRACT(EPOCH FROM clock_timestamp()) * 1000)::bigint << 20)
      + 500000 + (row_number() OVER (ORDER BY child.id)),
    child.tenant_id,
    clock_timestamp(),
    clock_timestamp(),
    child.updated_by,
    child.updated_by,
    false,
    NULL,
    NULL,
    0,
    child.generate_source_enum,
    child.context_enum,
    left(child.bus_no || '-OFS', 64),
    off_parent.id,
    child.prescription_no,
    child.patient_id,
    child.encounter_id,
    child.service_table,
    child.service_id,
    child.account_id,
    child.definition_id,
    'PENDING_SETTLEMENT',
    -abs(child.total_price),
    -- 子冲销同样继承源 occurrence（与父冲销同口径）
    child.occurrence_time,
    child.requesting_org_id,
    child.cost_org_id,
    -abs(child.quantity_value),
    child.quantity_unit,
    child.unit_price,
    child.def_detail_id,
    CASE WHEN child.base_amount IS NULL THEN NULL ELSE -abs(child.base_amount) END,
    CASE WHEN child.discount_amount IS NULL THEN NULL ELSE -abs(child.discount_amount) END,
    CASE WHEN child.surcharge_amount IS NULL THEN NULL ELSE -abs(child.surcharge_amount) END,
    CASE WHEN child.system_discount_price IS NULL THEN NULL ELSE -abs(child.system_discount_price) END,
    CASE WHEN child.manual_adjusted_price IS NULL THEN NULL ELSE -abs(child.manual_adjusted_price) END,
    child.override_reason_code,
    child.override_reason_text,
    NULL,
    NULL,
    child.product_table,
    child.product_id,
    child.procedure_id,
    child.dispense_table,
    child.dispense_id,
    child.claim_state_enum,
    child.print_count,
    child.org_id,
    child.id,
    child.encounter_diagnosis_ids,
    child.tcm_flag,
    NULL,
    NULL,
    NULL,
    NULL,
    NULL,
    NULL
FROM adm_charge_item child
JOIN tmp_cxl_voided_ci t ON t.source_charge_id = child.id
JOIN adm_charge_item off_parent
  ON off_parent.refund_id = child.parent_id
 AND off_parent.is_deleted = false
 AND off_parent.quantity_value <= 0
WHERE child.parent_id IS NOT NULL;

-- 校验示例（提交前执行）：
-- SELECT ci.id, ci.is_deleted, ci.total_price, off.id AS offset_id, off.total_price AS offset_total
-- FROM tmp_cxl_voided_ci t
-- JOIN adm_charge_item ci ON ci.id = t.source_charge_id
-- LEFT JOIN adm_charge_item off ON off.refund_id = ci.id AND off.quantity_value <= 0 AND off.is_deleted = false;

COMMIT;

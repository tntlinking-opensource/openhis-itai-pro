-- V2：失败可观测 + 便于列表展示的最近错误字段（platform_synced_at 已在 V1）

ALTER TABLE yb_elep_prescription
    ADD COLUMN IF NOT EXISTS last_failed_step VARCHAR(32);

ALTER TABLE yb_elep_prescription
    ADD COLUMN IF NOT EXISTS last_error_message VARCHAR(1024);

COMMENT ON COLUMN yb_elep_prescription.last_failed_step IS '最近失败步骤 REVIEW/A0001/PDF/A0002/A0003/A0004';
COMMENT ON COLUMN yb_elep_prescription.last_error_message IS '最近失败原文（截断）';

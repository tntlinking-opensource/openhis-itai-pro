-- ELEP 选品按 tenant_id 过滤（不按 contract_id），补租户维路径索引 + 厂家 GIN
-- 既有 idx_yb_nat_cat_picker_* 以 contract_id 打头，ELEP 无法利用

CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- 1312 摘要：tenant + list_type 过滤路径
CREATE INDEX IF NOT EXISTS idx_yb_nat_cat_tenant_picker_1312
    ON yb_national_catalog_item (tenant_id, list_type, hilist_code)
    WHERE is_deleted = FALSE
      AND vali_flag = '1'
      AND (source_infno = '1312' OR source_line_no IS NULL);

-- 1301 明细：tenant + list_type 过滤路径
CREATE INDEX IF NOT EXISTS idx_yb_nat_cat_tenant_picker_1301
    ON yb_national_catalog_item (tenant_id, list_type, hilist_code)
    WHERE is_deleted = FALSE
      AND source_infno = '1301'
      AND source_line_no IS NOT NULL;

-- 生产企业名称模糊（独立条件，可走 GIN）
CREATE INDEX IF NOT EXISTS idx_yb_nat_cat_prodentp_name_trgm
    ON yb_national_catalog_item USING gin (prodentp_name gin_trgm_ops)
    WHERE is_deleted = FALSE
      AND prodentp_name IS NOT NULL
      AND prodentp_name <> '';

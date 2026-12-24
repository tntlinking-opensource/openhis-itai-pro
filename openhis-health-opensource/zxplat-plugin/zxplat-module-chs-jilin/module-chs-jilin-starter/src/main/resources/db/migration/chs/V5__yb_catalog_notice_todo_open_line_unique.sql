-- 催办待办：同租户+类型+明细仅允许一条 OPEN（清理历史并发 upsert 重复后建唯一索引）
-- BR-13：line_id 非空的 OPEN 待办去重

UPDATE yb_catalog_notice_todo t
SET status = 'CLOSED',
    close_reason = '重复 OPEN 待办自动关闭，保留最早一条',
    closed_at = COALESCE(closed_at, NOW()),
    updated_at = NOW()
WHERE t.is_deleted = FALSE
  AND t.status = 'OPEN'
  AND t.line_id IS NOT NULL
  AND t.id NOT IN (
      SELECT keep_id
      FROM (
          SELECT MIN(id) AS keep_id
          FROM yb_catalog_notice_todo
          WHERE is_deleted = FALSE
            AND status = 'OPEN'
            AND line_id IS NOT NULL
          GROUP BY tenant_id, todo_type, line_id
      ) k
  );

CREATE UNIQUE INDEX IF NOT EXISTS uk_yb_cat_notice_todo_open_line
    ON yb_catalog_notice_todo (tenant_id, todo_type, line_id)
    WHERE is_deleted = FALSE
      AND status = 'OPEN'
      AND line_id IS NOT NULL;

COMMENT ON INDEX uk_yb_cat_notice_todo_open_line IS 'OPEN 待办按明细唯一，防止合规重算重复插入';

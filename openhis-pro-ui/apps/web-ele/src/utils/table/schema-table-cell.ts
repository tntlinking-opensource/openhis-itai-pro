import type { TableColumn } from '@zxplat-core/table-layout-ui';

/** L2/L3 动态列：formatter 优先，否则空值 `--` */
export function formatSchemaTableCell(
  row: Record<string, unknown>,
  col: TableColumn,
  index: number,
): string {
  const prop = col.prop;
  const raw = prop ? row[prop] : undefined;
  if (col.formatter) {
    return String(col.formatter(row, col, raw, index) ?? '');
  }
  if (raw === null || raw === undefined || String(raw).trim() === '') {
    return '--';
  }
  return String(raw);
}
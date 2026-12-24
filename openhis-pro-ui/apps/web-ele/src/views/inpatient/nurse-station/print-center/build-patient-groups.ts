import type { PrintPendingRow } from './print-center.types';

/** 打印中心按患者分块后的一组待打行 */
export interface PrintCenterPatientGroup {
  /** 分组键（优先 encounterId） */
  key: string;
  bedNo: string;
  patientName: string;
  rows: PrintPendingRow[];
}

/**
 * 按就诊连续分块（保持列表原序；同患者多段不合并跨患者）。
 * 无 encounterId 时每行独立成组。
 */
export function buildPrintCenterPatientGroups(
  rows: PrintPendingRow[],
): PrintCenterPatientGroup[] {
  const groups: PrintCenterPatientGroup[] = [];
  let current: null | PrintCenterPatientGroup = null;

  for (const row of rows) {
    const encounterId = String(row.encounterId ?? '').trim();
    const key = encounterId || `row:${row.id}`;
    if (!current || current.key !== key) {
      current = {
        key,
        bedNo: String(row.bedNo ?? '').trim() || '—',
        patientName: String(row.patientName ?? '').trim() || '—',
        rows: [row],
      };
      groups.push(current);
      continue;
    }
    current.rows.push(row);
  }

  return groups;
}

/**
 * 门诊病案「处方查看」列表行：已签发药品按系统成组合并。
 */
import type { DoctorStationAdviceRowDto } from '#/api/doctor-station/advice.types';
import type { AdviceRowItem } from '#/views/outpatient/doctor-station/advice/services/advice.types';

import { mergeMedicationAdviceRowsForListDisplay } from '#/views/outpatient/doctor-station/advice/services/advice-list';

/** 处方查看列表行（成组多药合并为一行，挂 groupItems） */
export interface OutpatientEmrPrescriptionListRow extends AdviceRowItem {
  prescriptionNo: string;
  /** 同处方号连续行跨度；仅组首 >0，其余 0 供 span-method 隐藏 */
  prescriptionRowSpan: number;
}

/**
 * 连续相同处方号合并单元格：组首写跨度，后续行跨度为 0。
 */
function annotatePrescriptionRowSpans(rows: OutpatientEmrPrescriptionListRow[]): void {
  let index = 0;
  while (index < rows.length) {
    const head = rows[index];
    if (!head) {
      break;
    }
    const rxNo = head.prescriptionNo;
    let span = 1;
    while (index + span < rows.length && rows[index + span]?.prescriptionNo === rxNo) {
      span += 1;
    }
    head.prescriptionRowSpan = span;
    for (let offset = 1; offset < span; offset += 1) {
      const row = rows[index + offset];
      if (row) {
        row.prescriptionRowSpan = 0;
      }
    }
    index += span;
  }
}

/** 从成组成员反查处方号 */
function resolvePrescriptionNo(
  row: AdviceRowItem,
  rxByRequestId: Map<string, string>,
): string {
  const members = row.mergedAdviceRows ?? [row];
  for (const member of members) {
    const id = String(member.requestId ?? '').trim();
    const rxNo = rxByRequestId.get(id);
    if (rxNo) {
      return rxNo;
    }
  }
  return '--';
}

/** 已签发药品医嘱 → 处方查看列表行（成组走医嘱列表合并） */
export function buildOutpatientEmrPrescriptionListRows(
  adviceRows: readonly DoctorStationAdviceRowDto[],
): OutpatientEmrPrescriptionListRow[] {
  const rxByRequestId = new Map<string, string>();
  for (const dto of adviceRows) {
    const id = String(dto.requestId ?? '').trim();
    const rxNo = String(dto.prescriptionNo ?? '').trim();
    if (id && rxNo) {
      rxByRequestId.set(id, rxNo);
    }
  }
  const merged = mergeMedicationAdviceRowsForListDisplay(adviceRows);
  const rows: OutpatientEmrPrescriptionListRow[] = [];
  for (const row of merged) {
    rows.push({
      ...row,
      prescriptionNo: resolvePrescriptionNo(row, rxByRequestId),
      prescriptionRowSpan: 1,
    });
  }
  rows.sort((left, right) => left.prescriptionNo.localeCompare(right.prescriptionNo));
  annotatePrescriptionRowSpans(rows);
  return rows;
}

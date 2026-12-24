import type {
  InpatientReturnMedicineDetailRowDto,
  InpatientReturnPatientRowDto,
} from '#/api/inpatient-pharmacy-return-medicine/inpatient-pharmacy-return-medicine.types';

import type {
  InpatientReturnMedicineDayBlock,
  InpatientReturnMedicineDetailRow,
  InpatientReturnMedicineQueuePatient,
} from '../components/types';

function scalarToTrimmedString(value: null | number | string | undefined): string {
  if (value === null || value === undefined) return '';
  return String(value).trim();
}

/**
 * 金额展示：保留有效小数，空则 —。
 * @param value 单价/总价
 */
function formatMoneyText(value: null | number | string | undefined): string {
  const raw = scalarToTrimmedString(value);
  if (!raw) return '—';
  const num = Number(raw);
  if (Number.isNaN(num)) return raw;
  return num.toFixed(2).replace(/\.?0+$/, '') || '0';
}

/**
 * 申请退药自然日键（YYYY-MM-DD）；无时间返回 empty。
 * @param applyTime 申请退药时间
 */
function resolveApplyDayKey(applyTime: null | string | undefined): string {
  const raw = scalarToTrimmedString(applyTime);
  if (!raw) return 'empty';
  // 兼容 "2026-10-20T12:00:00" / "2026-10-20 12:00:00"
  const day = raw.slice(0, 10);
  if (/^\d{4}-\d{2}-\d{2}$/.test(day)) {
    return day;
  }
  return 'empty';
}

/** 队列行 DTO → 左侧患者卡片模型 */
export function mapInpatientReturnPatientRowToQueuePatient(
  row: InpatientReturnPatientRowDto,
): InpatientReturnMedicineQueuePatient {
  // 费用性质：透传后端合同名；空则卡片组件回落「自费」
  const feeNature = row.contractDisplay?.trim() || undefined;
  return {
    id: String(row.encounterId ?? '').trim(),
    patientName: row.patientName?.trim() || '—',
    genderEnumText: row.genderEnumText?.trim() || '—',
    ageLabel: row.age?.trim() || '—',
    hospitalizationNo: row.encounterNo?.trim() || '—',
    wardName: row.wardName?.trim() || '—',
    bedName: row.bedName?.trim() || '—',
    refundEnum: row.refundEnum?.trim() || '',
    refundEnumText: row.refundEnumText?.trim() || '—',
    feeNatureLabel: feeNature,
    insutype: row.insutype?.trim() || undefined,
  };
}

/**
 * 解析汇总组内发放主键列表；无 dispenseIds 时回落单元素 dispenseId。
 * @param row 明细 DTO
 */
function resolveDetailDispenseIds(row: InpatientReturnMedicineDetailRowDto): string[] {
  const fromList = (row.dispenseIds ?? [])
    .map((id) => String(id ?? '').trim())
    .filter((id) => id !== '');
  if (fromList.length > 0) {
    return fromList;
  }
  const single = String(row.dispenseId ?? '').trim();
  if (single) {
    return [single];
  }
  return [];
}

/** 明细 DTO → 表格行（确认退药展开 dispenseIds；按 applyDayKey 分块） */
export function mapInpatientReturnDetailRowToUi(
  row: InpatientReturnMedicineDetailRowDto,
): InpatientReturnMedicineDetailRow {
  const refundEnum = row.refundEnum?.trim() || '';
  const dispenseIds = resolveDetailDispenseIds(row);
  const dispenseId = dispenseIds[0] || String(row.dispenseId ?? '').trim();
  const applyTime = scalarToTrimmedString(row.applyTime);
  return {
    id: dispenseId,
    dispenseId,
    dispenseIds,
    requestId: String(row.requestId ?? '').trim(),
    itemBusNo: row.itemBusNo?.trim() || '—',
    itemName: row.itemName?.trim() || '—',
    lotNumber: row.lotNumber?.trim() || '—',
    quantity: scalarToTrimmedString(row.quantity) || '—',
    unitText: row.unitCodeText?.trim() || '—',
    unitPriceText: formatMoneyText(row.unitPrice),
    totalPriceText: formatMoneyText(row.totalPrice),
    doctorName: row.doctorName?.trim() || '—',
    applicantName: row.applicantName?.trim() || '—',
    applyTime,
    applyDayKey: resolveApplyDayKey(applyTime),
    refundEnum,
    refundEnumText: row.refundEnumText?.trim() || '—',
    rejectReasonText: row.rejectReasonText?.trim() || '—',
    traceNo: row.traceNo?.trim() || '—',
    busNo: row.busNo?.trim() || '',
    selectable: row.selectable ?? refundEnum === 'PENDING_REFUND',
  };
}

/**
 * 按右侧明细申请退药日区间收窄行；空区间表示在院期间全部。
 * @param rows 全量明细行
 * @param range [开始日, 结束日] YYYY-MM-DD；null/空则不过滤
 */
export function filterInpatientReturnRowsByApplyDayRange(
  rows: InpatientReturnMedicineDetailRow[],
  range: [string, string] | null | undefined,
): InpatientReturnMedicineDetailRow[] {
  if (!range || range.length < 2) {
    return rows;
  }
  const startDay = String(range[0] ?? '').trim();
  const endDay = String(range[1] ?? '').trim();
  if (!startDay || !endDay) {
    return rows;
  }
  return rows.filter((row) => {
    const day = row.applyDayKey;
    // 无申请日的行在有筛选时不展示，避免混入「某一天」打印
    if (!day || day === 'empty') {
      return false;
    }
    return day >= startDay && day <= endDay;
  });
}

/**
 * 将明细行按申请退药自然日分块（新日在前）；同日内保持接口顺序。
 * @param rows 已映射明细行
 */
export function groupInpatientReturnRowsByApplyDay(
  rows: InpatientReturnMedicineDetailRow[],
): InpatientReturnMedicineDayBlock[] {
  const buckets = new Map<string, InpatientReturnMedicineDetailRow[]>();
  for (const row of rows) {
    const key = row.applyDayKey || 'empty';
    const list = buckets.get(key);
    if (list) {
      list.push(row);
    } else {
      buckets.set(key, [row]);
    }
  }
  const keys = [...buckets.keys()].sort((a, b) => {
    // empty 置底；其余按日期倒序（当天优先）
    if (a === 'empty') return 1;
    if (b === 'empty') return -1;
    return b.localeCompare(a);
  });
  return keys.map((dayKey) => ({
    dayKey,
    title: dayKey === 'empty' ? '申请日期未知' : dayKey,
    rows: buckets.get(dayKey) ?? [],
  }));
}

/** 初始化下拉 → 前端选项 */
export function mapApiOptionItems(
  items: { label?: string; value?: number | string }[] | undefined,
): { label: string; value: string }[] {
  return (items ?? [])
    .map((item) => ({
      label: String(item.label ?? '').trim(),
      value: String(item.value ?? '').trim(),
    }))
    .filter((item) => item.label && item.value);
}

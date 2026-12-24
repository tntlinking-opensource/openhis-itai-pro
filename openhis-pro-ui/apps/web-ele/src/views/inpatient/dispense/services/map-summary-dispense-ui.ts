import type {
  InpatientPharmacySummaryDispenseItemDto,
  InpatientPharmacySummarySlipLineDto,
} from '#/api/inpatient-pharmacy-dispense/inpatient-pharmacy-summary-dispense.types';
import type { DispensePrescriptionItemRow } from '#/views/outpatient/dispense/components/types';

import { formatDateTime } from '@zxplat/utils';

import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { formatMoneyDisplay } from '#/utils/format/money-scale';

/** 汇总合并行展示模型：批号由底层发放行聚合（BR-IPS-012 合并 DTO 不含 lotNumber） */
export interface SummaryMergedLineDisplayRow extends InpatientPharmacySummarySlipLineDto {
  lotNumberText: string;
}

/**
 * 解析合并行有效追溯码（会话草稿优先，否则详情已落库码）。
 *
 * @param row 合并展示行
 * @param traceByLineId 扫码会话 supplyRequestId → 码
 */
export function resolveSummaryMergedLineEffectiveTrace(
  row: SummaryMergedLineDisplayRow,
  traceByLineId: Record<string, string>,
): string {
  const lineId = preserveApiIdForRequest(row.supplyRequestId) ?? '';
  const draft = lineId ? String(traceByLineId[lineId] ?? '').trim() : '';
  if (draft) {
    return draft;
  }
  return String(row.traceNo ?? '').trim();
}

/**
 * 合并行是否已扫（有有效追溯码）。
 *
 * @param row 合并展示行
 * @param traceByLineId 扫码会话
 */
export function isSummaryMergedLineTraceScanned(
  row: SummaryMergedLineDisplayRow,
  traceByLineId: Record<string, string>,
): boolean {
  return resolveSummaryMergedLineEffectiveTrace(row, traceByLineId).length > 0;
}

/**
 * 统计合并行未扫条数（漏扫提示用）。
 *
 * @param rows 合并展示行
 * @param traceByLineId 扫码会话
 */
export function countSummaryMergedLinesMissingTrace(
  rows: SummaryMergedLineDisplayRow[],
  traceByLineId: Record<string, string>,
): number {
  let missing = 0;
  for (const row of rows) {
    if (!isSummaryMergedLineTraceScanned(row, traceByLineId)) {
      missing += 1;
    }
  }
  return missing;
}

/**
 * 从已发药详情合并行回填扫码会话（已落库码写入草稿，便于弹窗回显与漏扫对比）。
 *
 * @param rows 合并展示行
 */
export function buildSummaryTraceCodeByLineIdFromMergedLines(
  rows: SummaryMergedLineDisplayRow[],
): Record<string, string> {
  const next: Record<string, string> = {};
  for (const row of rows) {
    const lineId = preserveApiIdForRequest(row.supplyRequestId) ?? '';
    const traceNo = String(row.traceNo ?? '').trim();
    if (!lineId || !traceNo) {
      continue;
    }
    next[lineId] = traceNo;
  }
  return next;
}

/** 按患者折叠分组（发放明细区） */
export interface SummaryDispensePatientGroup {
  groupKey: string;
  bedDisplay: string;
  patientName: string;
  items: InpatientPharmacySummaryDispenseItemDto[];
}

/** 数量 + 单位展示 */
export function formatSummaryQuantityWithUnit(
  quantity?: number | string,
  unitCodeText?: string,
): string {
  const q = quantity == null || quantity === '' ? '' : String(quantity);
  const unit = String(unitCodeText ?? '').trim();
  if (q && unit) return `${q}${unit}`;
  return q || unit || '—';
}

/** 汇总合并行数量展示（优先后端 displayQuantityText：输液拆零；非输液整包装凑整） */
export function formatSummaryMergedLineQuantity(row: {
  displayQuantityText?: string;
  itemQuantity?: number | string;
  unitCodeText?: string;
}): string {
  const displayText = String(row.displayQuantityText ?? '').trim();
  if (displayText) return displayText;
  return formatSummaryQuantityWithUnit(row.itemQuantity, row.unitCodeText);
}

/** 按药品 id 聚合底层发放行批号（去重、顿号连接） */
function aggregateLotNumbersByMedicationId(
  dispenseItems: InpatientPharmacySummaryDispenseItemDto[],
): Map<string, string> {
  const lotsByMedicationId = new Map<string, Set<string>>();
  for (const item of dispenseItems) {
    const medicationId = preserveApiIdForRequest(item.medicationId) ?? '';
    const lotNumber = String(item.lotNumber ?? '').trim();
    if (!medicationId || !lotNumber) {
      continue;
    }
    const bucket = lotsByMedicationId.get(medicationId) ?? new Set<string>();
    bucket.add(lotNumber);
    lotsByMedicationId.set(medicationId, bucket);
  }
  const result = new Map<string, string>();
  for (const [medicationId, lots] of lotsByMedicationId) {
    if (lots.size === 0) {
      continue;
    }
    result.set(medicationId, [...lots].join('、'));
  }
  return result;
}

/** 合并 Supply 行 + 发放行批号聚合 → 界面展示行 */
export function buildSummaryMergedLineDisplayRows(
  mergedLines: InpatientPharmacySummarySlipLineDto[] | undefined,
  dispenseItems: InpatientPharmacySummaryDispenseItemDto[] | undefined,
): SummaryMergedLineDisplayRow[] {
  const lotTextByMedicationId = aggregateLotNumbersByMedicationId(dispenseItems ?? []);
  const rows: SummaryMergedLineDisplayRow[] = [];
  for (const line of mergedLines ?? []) {
    const itemId = preserveApiIdForRequest(line.itemId) ?? '';
    const lotNumberText = (itemId && lotTextByMedicationId.get(itemId)) || '—';
    rows.push({
      ...line,
      lotNumberText,
    });
  }
  return rows;
}

/** 患者展开区单行文案：药名 + 数量 + 批号 */
export function formatSummaryPatientDispenseLineText(
  item: InpatientPharmacySummaryDispenseItemDto,
): string {
  const name = String(item.medicationName ?? '').trim() || '—';
  const quantity = formatSummaryQuantityWithUnit(item.quantity, item.unitCodeText);
  const lotNumber = String(item.lotNumber ?? '').trim();
  if (lotNumber) {
    return `${name} ${quantity}（批号 ${lotNumber}）`;
  }
  return `${name} ${quantity}`;
}

/**
 * 合并 Supply 行 → 追溯码弹窗扁平行（汇总路径不关联患者发放行）。
 * 字段口径与门诊/住院患者发药 slip 映射对齐，供同一 TraceScanDialog 使用。
 *
 * @param lines 合并展示行
 * @param purposeLocationId 汇总单头发放药房（行上无库房时写入 dispenseLocationId）
 */
export function mapSummaryMergedLinesToTraceLines(
  lines: SummaryMergedLineDisplayRow[],
  purposeLocationId?: null | string,
): DispensePrescriptionItemRow[] {
  const locationId = preserveApiIdForRequest(purposeLocationId) ?? '';
  return lines.map((line, index) => {
    const id = preserveApiIdForRequest(line.supplyRequestId) ?? `summary-merged-${index}`;
    const name = String(line.medicationName ?? '').trim();
    const spec = String(line.specificationText ?? '').trim();
    const itemName = name && spec ? `${name}【${spec}】` : name || spec || '—';
    // 代表批号优先；展示批号串取首段作匹配批号
    const lotFromMaster = String(line.representativeLotNumber ?? '').trim();
    const lotFromDisplay = String(line.lotNumberText ?? '')
      .split('、')[0]
      ?.trim();
    const batchNo = lotFromMaster || lotFromDisplay || '—';
    // 待扫操作量/单位与列表 displayQuantityText 同口径（整盒凑整；有余仍拆零）
    const operation = resolveSummaryOperationForTrace(line);
    const supplyUnitCode = String(line.unitCode ?? '').trim();
    return {
      id,
      // 与门诊 map-api 同：string 化药品 id，避免锁定行品项比对失败
      medicationId: preserveApiIdForRequest(line.itemId) || undefined,
      itemName,
      quantity: formatSummaryMergedLineQuantity(line),
      unitCode: operation?.unitCode,
      // 升包装后勿沿用拆零单位文案（Supply.unitCodeText 常为「片」）
      unitText:
        operation?.unitCode && operation.unitCode === supplyUnitCode
          ? String(line.unitCodeText ?? '').trim() || undefined
          : undefined,
      quantityValue: operation?.quantityValue,
      packageUnitCode: String(line.packageUnitCode ?? '').trim() || undefined,
      packageUnitRatio: parseOptionalPositiveNumber(line.packageUnitRatio),
      splitUnitCode: String(line.splitUnitCode ?? '').trim() || undefined,
      // 主档贴码快照：待扫个数换算真源 + 扫码弹窗展示
      traceUnitCode: String(line.traceUnitCode ?? '').trim() || undefined,
      traceUnitCodeText: String(line.traceUnitCodeText ?? '').trim() || undefined,
      traceUnitRatio: parseOptionalPositiveNumber(line.traceUnitRatio),
      lotHasTraceMaster: line.lotHasTraceMaster === true,
      spec,
      traceCode: String(line.traceNo ?? '').trim() || '—',
      batchNo,
      amount:
        line.totalPrice != null && line.totalPrice !== ''
          ? formatMoneyDisplay(line.totalPrice)
          : '—',
      pharmacy: String(line.purposeLocationName ?? '').trim() || '—',
      // 与门诊 dispenseLocationId 同构，供库取/全院回落
      dispenseLocationId: locationId || undefined,
      factory: String(line.manufacturerName ?? '').trim() || '—',
      diagnosis: '—',
      freq: '—',
      rxId: id,
      rxNo: id,
      rxType: 'western',
      deptName: '—',
      doctorName: '—',
      issuedAt: '—',
      status: 'pending',
      rxGroupIndex: 0,
      rxRowSpan: 1,
      isFirstInRx: true,
      isLastInRx: true,
    };
  });
}

/** 可选正数（数量/包装比/主档贴码比） */
function parseOptionalPositiveNumber(raw: null | number | string | undefined): number | undefined {
  if (raw === null || raw === undefined || raw === '') return undefined;
  const n = Number(raw);
  if (!Number.isFinite(n) || n <= 0) return undefined;
  return n;
}

/** 汇总扫码行操作量：与列表数量展示同阶的数量 + 单位码 */
interface SummaryTraceOperationQty {
  quantityValue: number;
  unitCode: string | undefined;
}

/**
 * 汇总供应行 → 扫码弹窗操作量/单位（待扫=ceil(操作量)；盖住再换真拆零）。
 *
 * <p>对齐后端 {@code MedicationPackageSplitQuantityDisplayAssembler#buildSummaryQuantityText} /
 * 列表 {@code displayQuantityText}：非输液整包装凑整时操作量用盒件数、单位用包装码；
 * 有余量或输液拆零直显时仍用拆零量。禁止仅看 Supply.unit_code（常为拆零）导致
 * 「列表 1盒、待扫 14」。</p>
 */
function resolveSummaryOperationForTrace(line: {
  displayQuantityText?: null | string;
  itemQuantity?: null | number | string;
  unitCode?: null | string;
  packageUnitCode?: null | string;
  packageUnitRatio?: null | number | string;
  splitUnitCode?: null | string;
}): SummaryTraceOperationQty | undefined {
  const splitQty = parseOptionalPositiveNumber(line.itemQuantity);
  if (splitQty === undefined) return undefined;

  const unitCode = String(line.unitCode ?? '').trim();
  const packageUnit = String(line.packageUnitCode ?? '').trim();
  const splitUnit = String(line.splitUnitCode ?? '').trim();
  const packageRatio = Number(line.packageUnitRatio);
  // 与后端 Gate 一致：倍数须 > 1 且包装≠拆零才可能升包装
  const canPromotePackage =
    Number.isFinite(packageRatio) &&
    packageRatio > 1 &&
    Boolean(packageUnit) &&
    Boolean(splitUnit) &&
    packageUnit !== splitUnit;

  if (canPromotePackage) {
    const displayText = String(line.displayQuantityText ?? '').trim();
    if (displayText) {
      const matched = displayText.match(/^(\d+(?:\.\d+)?)/);
      const displayQty = matched ? Number(matched[1]) : Number.NaN;
      if (Number.isFinite(displayQty) && displayQty > 0) {
        // 展示量 × 包装比 ≈ 拆零持久量 → 列表已升包装（如 1盒）
        if (Math.abs(displayQty * packageRatio - splitQty) < 1e-6) {
          return { quantityValue: displayQty, unitCode: packageUnit };
        }
        // 有余/输液等：展示量即拆零直显
        return {
          quantityValue: displayQty,
          unitCode: splitUnit || unitCode || undefined,
        };
      }
    }

    // 无展示文案时：恰整包装则升包装（与列表缺文案回落前的凑整口径一致）
    const packageQty = splitQty / packageRatio;
    const isExactPackage =
      Number.isFinite(packageQty) &&
      packageQty > 0 &&
      Math.abs(packageQty - Math.round(packageQty)) < 1e-9;
    if (isExactPackage) {
      return { quantityValue: Math.round(packageQty), unitCode: packageUnit };
    }
  }

  // 操作单位已是拆零（或未标单位）：操作量=拆零持久量
  if (!unitCode || (splitUnit && unitCode === splitUnit)) {
    return { quantityValue: splitQty, unitCode: splitUnit || unitCode || undefined };
  }
  // 操作单位是包装：拆零 ÷ 包装比 → 开立盒数/件数
  if (
    packageUnit &&
    unitCode === packageUnit &&
    Number.isFinite(packageRatio) &&
    packageRatio > 0
  ) {
    return { quantityValue: splitQty / packageRatio, unitCode: packageUnit };
  }
  // 异构操作单位且无可靠换算：回落拆零量（勿臆造倍数）
  return { quantityValue: splitQty, unitCode: unitCode || undefined };
}

/** 摆药扫码行上的患者键：就诊优先，其次患者，再退回床号姓名 */
function resolveSummaryTracePatientKey(item: InpatientPharmacySummaryDispenseItemDto): {
  patientKey: string;
  patientName: string;
} {
  const bed = String(item.bedDisplay ?? '').trim();
  const name = String(item.patientName ?? '').trim();
  const patientName = bed && name ? `${bed}·${name}` : name || bed || '—';
  const patientKey =
    preserveApiIdForRequest(item.encounterId) ||
    preserveApiIdForRequest(item.patientId) ||
    patientName;
  return { patientKey, patientName };
}

/**
 * 摆药扫码：和摆药单查询一样，同一患者、同一医嘱合并成一行。
 * 展示行 id 用首条发放主键；底层多条放在 sourceDispenseIds，提交时再摊回去。
 */
export function mapSummaryDispenseItemsToTraceLines(
  items: InpatientPharmacySummaryDispenseItemDto[],
): DispensePrescriptionItemRow[] {
  const groups = new Map<string, InpatientPharmacySummaryDispenseItemDto[]>();
  const order: string[] = [];
  for (const item of items) {
    const { patientKey } = resolveSummaryTracePatientKey(item);
    const medReqId = preserveApiIdForRequest(item.medReqId);
    const dispenseId = preserveApiIdForRequest(item.dispenseId) ?? '';
    const mergeKey = medReqId
      ? `${patientKey}|req|${medReqId}`
      : `${patientKey}|line|${dispenseId}`;
    const bucket = groups.get(mergeKey);
    if (bucket) {
      bucket.push(item);
    } else {
      groups.set(mergeKey, [item]);
      order.push(mergeKey);
    }
  }

  const rows: DispensePrescriptionItemRow[] = [];
  for (const key of order) {
    const group = groups.get(key);
    if (!group || group.length === 0) {
      continue;
    }
    const head = group[0];
    if (!head) {
      continue;
    }
    const sourceDispenseIds: string[] = [];
    let quantitySum = 0;
    let hasQuantity = false;
    const traceParts: string[] = [];
    for (const item of group) {
      const dispenseId = preserveApiIdForRequest(item.dispenseId);
      if (dispenseId) {
        sourceDispenseIds.push(dispenseId);
      }
      const quantityNumber = Number(item.quantity);
      if (Number.isFinite(quantityNumber)) {
        quantitySum += quantityNumber;
        hasQuantity = true;
      }
      const traceNo = String(item.traceNo ?? '').trim();
      if (traceNo && !traceParts.includes(traceNo)) {
        traceParts.push(traceNo);
      }
    }
    const id = sourceDispenseIds[0] ?? `summary-line-${rows.length}`;
    const name = String(head.medicationName ?? '').trim();
    const spec = String(head.specificationText ?? '').trim();
    const itemName = name && spec ? `${name}【${spec}】` : name || spec || '—';
    const { patientKey, patientName } = resolveSummaryTracePatientKey(head);
    rows.push({
      id,
      sourceDispenseIds,
      patientKey,
      patientName,
      medicationId: preserveApiIdForRequest(head.medicationId) || undefined,
      itemName,
      quantity: formatSummaryQuantityWithUnit(
        hasQuantity ? quantitySum : head.quantity,
        head.unitCodeText,
      ),
      unitCode: String(head.unitCode ?? '').trim() || undefined,
      quantityValue: hasQuantity && quantitySum > 0 ? quantitySum : undefined,
      spec,
      traceCode: traceParts.join(','),
      batchNo: String(head.lotNumber ?? '').trim() || '—',
      amount: '—',
      pharmacy: String(head.locationName ?? '').trim() || '—',
      factory: '—',
      diagnosis: '—',
      freq: '—',
      rxId: id,
      rxNo: id,
      rxType: 'western',
      deptName: '—',
      doctorName: '—',
      issuedAt: '—',
      status: 'pending',
      rxGroupIndex: 0,
      rxRowSpan: 1,
      isFirstInRx: true,
      isLastInRx: true,
    });
  }
  return rows;
}

/** 底层发放行按就诊/患者分组 */
export function groupSummaryDispenseItemsByPatient(
  items: InpatientPharmacySummaryDispenseItemDto[] | undefined,
): SummaryDispensePatientGroup[] {
  const map = new Map<string, SummaryDispensePatientGroup>();
  for (const item of items ?? []) {
    const encounterId = preserveApiIdForRequest(item.encounterId) ?? '';
    const patientId = preserveApiIdForRequest(item.patientId) ?? '';
    const groupKey = encounterId || patientId || String(item.dispenseId ?? '');
    const bucket = map.get(groupKey) ?? {
      groupKey,
      bedDisplay: String(item.bedDisplay ?? '').trim() || '—',
      patientName: String(item.patientName ?? '').trim() || '—',
      items: [],
    };
    bucket.items.push(item);
    map.set(groupKey, bucket);
  }
  return [...map.values()];
}

/** 汇总单头申请时间展示 */
export function formatSummaryApplyTime(value?: string): string {
  const raw = String(value ?? '').trim();
  if (!raw) return '—';
  return formatDateTime(raw) || raw;
}

/** IF-IPS-01 列表查询：日期范围 → startDate/endDate */
export function buildSummarySlipListDateRange(range: [string, string] | null | undefined): {
  endDate?: string;
  startDate?: string;
} {
  if (!range?.[0] || !range?.[1]) {
    return {};
  }
  return {
    startDate: `${range[0]} 00:00:00`,
    endDate: `${range[1]} 23:59:59`,
  };
}

/** 规范化发放行 dispenseId（后端 Long → string） */
export function normalizeSummaryDispenseItems(
  items: InpatientPharmacySummaryDispenseItemDto[] | undefined,
): InpatientPharmacySummaryDispenseItemDto[] {
  const list: InpatientPharmacySummaryDispenseItemDto[] = [];
  for (const item of items ?? []) {
    const dispenseId = preserveApiIdForRequest(item.dispenseId);
    if (!dispenseId) continue;
    list.push({
      ...item,
      dispenseId,
      encounterId: preserveApiIdForRequest(item.encounterId) ?? item.encounterId,
      medReqId: preserveApiIdForRequest(item.medReqId) ?? item.medReqId,
      patientId: preserveApiIdForRequest(item.patientId) ?? item.patientId,
      medicationId: preserveApiIdForRequest(item.medicationId) ?? item.medicationId,
      locationId: preserveApiIdForRequest(item.locationId) ?? item.locationId,
    });
  }
  return list;
}

/** IF-IPS-03：追溯码提交行（锚定供应行 / SupplyDelivery，非 dispenseId） */
export function buildSummaryDispenseTraceLines(
  traceByLineId: Record<string, string>,
): Array<{ supplyRequestId: string; traceNo: string }> {
  const lines: Array<{ supplyRequestId: string; traceNo: string }> = [];
  for (const [supplyRequestIdRaw, traceNoRaw] of Object.entries(traceByLineId)) {
    const supplyRequestId = preserveApiIdForRequest(supplyRequestIdRaw);
    const traceNo = String(traceNoRaw ?? '').trim();
    if (!supplyRequestId || !traceNo) continue;
    lines.push({ supplyRequestId, traceNo });
  }
  return lines;
}

/**
 * 摆药扫码提交：展示行上的码摊回同一医嘱下的每条发放行。
 * 只有一个码时，每条底层发放行都带这个码；多个码按顺序轮流分。
 */
export function buildSummaryPatientTraceLines(
  traceByLineId: Record<string, string>,
  displayLines: Array<{ id: string; sourceDispenseIds?: string[] }> = [],
): Array<{ dispenseId: string; traceNo: string }> {
  const lines: Array<{ dispenseId: string; traceNo: string }> = [];
  const usedDisplayIds = new Set<string>();
  for (const displayLine of displayLines) {
    const displayId = String(displayLine.id ?? '').trim();
    const raw = String(traceByLineId[displayId] ?? '').trim();
    if (!displayId || !raw) {
      continue;
    }
    usedDisplayIds.add(displayId);
    const sourceIds =
      displayLine.sourceDispenseIds && displayLine.sourceDispenseIds.length > 0
        ? displayLine.sourceDispenseIds
        : [displayId];
    const codes = raw
      .split(',')
      .map((part) => part.trim())
      .filter((part) => part !== '');
    sourceIds.forEach((sourceId, index) => {
      const dispenseId = preserveApiIdForRequest(sourceId);
      if (!dispenseId || codes.length === 0) {
        return;
      }
      let traceNo = raw;
      if (codes.length === 1) {
        traceNo = codes[0] ?? '';
      } else {
        traceNo = codes[index % codes.length] ?? '';
      }
      if (!traceNo) {
        return;
      }
      lines.push({ dispenseId, traceNo });
    });
  }
  for (const [dispenseIdRaw, traceNoRaw] of Object.entries(traceByLineId)) {
    if (usedDisplayIds.has(dispenseIdRaw)) {
      continue;
    }
    const dispenseId = preserveApiIdForRequest(dispenseIdRaw);
    const traceNo = String(traceNoRaw ?? '').trim();
    if (!dispenseId || !traceNo) {
      continue;
    }
    lines.push({ dispenseId, traceNo });
  }
  return lines;
}

import type { AdviceRowItem } from '../advice/services/advice.types';
import type { ServiceApplyKind } from './service-apply.types';

import { BUILT_IN_ACTIVITY_BUS_NO_BLOOD_COLLECTION } from '#/constants/domain/built-in-activity-definition';
import { decimalAdd } from '#/utils/format/decimal-util';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  SERVICE_APPLY_BODY_STRUCTURE_TABLE,
  SERVICE_APPLY_SPECIMEN_TABLE,
} from '#/utils/service-apply-display';

import { formatUnitPriceYuan } from '../advice/services/advice-format';
import {
  isAdviceRowBoundActivityFromService,
  isAdviceRowBoundConsumableFromService,
  isIndependentBloodCollectionFeeAdviceRow,
} from '../advice/services/advice-row';
import { SERVICE_APPLY_CATEGORY_BY_KIND } from './service-apply.constants';

/** 同一申请单号下的医嘱行（仅 UI 聚组，不扩展后端字段） */
export interface ServiceApplyDocumentGroup {
  applyFormNo: string;
  lines: AdviceRowItem[];
  /** 诊疗 requestId → 绑定子行（耗材 + 合管采血费等派生） */
  boundConsumablesByRequestId: Map<string, AdviceRowItem[]>;
}

/** 申请单页签展示板：单据卡片 + 单独列出的采血费 */
export interface ServiceApplyDocumentBoard {
  groups: ServiceApplyDocumentGroup[];
  /**
   * 采血费单独展示在页签下方（不挂申请单内），可单独勾选撤回/删除。
   */
  standaloneBloodCollectionFees: AdviceRowItem[];
}

function trimText(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }
  return String(value).trim();
}

/** 医嘱 requestId 归一化（避免 Long 精度导致父子行无法关联） */
function normalizeAdviceRequestId(value: unknown): string {
  const preserved = preserveApiIdForRequest(value);
  if (preserved) {
    return preserved;
  }
  return trimText(value);
}

/** 从列表行推断检验/检查/治疗类型（优先 categoryEnum，明细表仅兜底） */
export function inferServiceApplyKindFromAdviceRow(row: AdviceRowItem): ServiceApplyKind | null {
  const code = trimText(row.catalogCategoryCode).toUpperCase();
  if (code === SERVICE_APPLY_CATEGORY_BY_KIND.lab || code === '22') {
    return 'lab';
  }
  if (code === SERVICE_APPLY_CATEGORY_BY_KIND.exam || code === '23') {
    return 'exam';
  }
  if (code === SERVICE_APPLY_CATEGORY_BY_KIND.treatment || code === '21') {
    return 'treatment';
  }
  const table = trimText(row.serviceRequestDetails?.[0]?.targetTable);
  if (table === SERVICE_APPLY_SPECIMEN_TABLE) {
    return 'lab';
  }
  if (table === SERVICE_APPLY_BODY_STRUCTURE_TABLE) {
    return 'exam';
  }
  return null;
}

/** 解析列表行已格式化的金额文案为数字 */
function parseLineAmountYuan(text: string): number {
  const normalized = trimText(text).replace(/[^\d.-]/g, '');
  const n = Number(normalized);
  return Number.isFinite(n) ? n : 0;
}

/** 是否为诊疗绑定带出的耗材行 */
export function isServiceApplyBoundConsumableRow(row: AdviceRowItem): boolean {
  return isAdviceRowBoundConsumableFromService(row);
}

/** 是否为诊疗绑定带出的采血费等派生诊疗行（含旧 based_on + 新独立采血费） */
export function isServiceApplyBoundActivityRow(row: AdviceRowItem): boolean {
  return isAdviceRowBoundActivityFromService(row) || isIndependentBloodCollectionFeeAdviceRow(row);
}

/** 列表行是否为采血费（按保留 bus_no；含独立 SR 与旧 based_on） */
export function isServiceApplyBloodCollectionFeeRow(row: AdviceRowItem): boolean {
  if (isIndependentBloodCollectionFeeAdviceRow(row)) {
    return true;
  }
  if (!isAdviceRowBoundActivityFromService(row)) {
    return false;
  }
  return trimText(row.productBusNo) === BUILT_IN_ACTIVITY_BUS_NO_BLOOD_COLLECTION;
}

/** 统计检验申请单张数（按申请单号去重） */
export function countLabServiceApplyFormNos(rows: readonly AdviceRowItem[]): number {
  const formNos = new Set<string>();
  for (const row of rows) {
    const formNo = trimText(row.applyFormNo);
    if (!formNo) {
      continue;
    }
    if (inferServiceApplyKindFromAdviceRow(row) !== 'lab') {
      continue;
    }
    formNos.add(formNo);
  }
  return formNos.size;
}

/** 归一化就诊诊断 ids 串，便于采血费与触发检验行对齐 */
function normalizeEncounterDiagnosisKey(value: unknown): string {
  return trimText(value)
    .split(/[,，;；\s]+/)
    .map((part) => part.trim())
    .filter(Boolean)
    .sort()
    .join(',');
}

/**
 * 独立采血费挂到对应检验申请单：优先同诊断，其次同状态，再次签发时间最近，最后取首行。
 * <p>仅「一张检验单」时使用；多张时采血费改走页签下方单独区。</p>
 */
function resolveIndependentBloodFeeAnchorRequestId(
  bloodFee: AdviceRowItem,
  labServiceLines: readonly AdviceRowItem[],
): string {
  if (labServiceLines.length === 0) {
    return '';
  }
  const feeDx = normalizeEncounterDiagnosisKey(bloodFee.encounterDiagnosisIds);
  const feeStatus = trimText(bloodFee.statusEnum).toUpperCase();
  const feeTime = trimText(bloodFee.startTime);
  let bestId = '';
  let bestScore = Number.NEGATIVE_INFINITY;
  for (const line of labServiceLines) {
    const requestId = normalizeAdviceRequestId(line.requestId);
    if (!requestId) {
      continue;
    }
    let score = 0;
    const lineDx = normalizeEncounterDiagnosisKey(line.encounterDiagnosisIds);
    if (feeDx && lineDx && feeDx === lineDx) {
      score += 1000;
    }
    const lineStatus = trimText(line.statusEnum).toUpperCase();
    if (feeStatus && lineStatus && feeStatus === lineStatus) {
      score += 100;
    }
    const lineTime = trimText(line.startTime);
    if (feeTime && lineTime) {
      // 时间越近分越高；差 1 秒扣 1，上限扣到 0
      const deltaMs = Math.abs(Date.parse(feeTime) - Date.parse(lineTime));
      if (Number.isFinite(deltaMs)) {
        score += Math.max(0, 50 - Math.floor(deltaMs / 1000));
      }
    }
    // 同申请单内优先挂首行（sortNumber 更小）
    score -= (line.sortNumber ?? 0) * 0.001;
    if (score > bestScore) {
      bestScore = score;
      bestId = requestId;
    }
  }
  return bestId || normalizeAdviceRequestId(labServiceLines[0]?.requestId);
}

/** 收集就诊内采血费行（独立 SR + 旧 based_on），按 requestId 去重 */
function collectBloodCollectionFeeRows(allRows: readonly AdviceRowItem[]): AdviceRowItem[] {
  const seen = new Set<string>();
  const out: AdviceRowItem[] = [];
  for (const row of allRows) {
    if (!isServiceApplyBloodCollectionFeeRow(row)) {
      continue;
    }
    const key =
      normalizeAdviceRequestId(row.requestId) ||
      `${trimText(row.productDefinitionId)}:${trimText(row.startTime)}`;
    if (!key || seen.has(key)) {
      continue;
    }
    seen.add(key);
    out.push(row);
  }
  out.sort((left, right) => {
    const timeCmp = trimText(right.startTime).localeCompare(trimText(left.startTime));
    if (timeCmp !== 0) {
      return timeCmp;
    }
    return (left.sortNumber ?? 0) - (right.sortNumber ?? 0);
  });
  return out;
}

/**
 * 申请单诊疗行 requestId → 绑定耗材/采血费子行。
 * @param options.detachBloodCollectionFee 为 true 时不把采血费挂进单据（改由页签下方单独区展示）
 */
export function buildServiceApplyBoundConsumablesByRequestId(
  serviceLines: readonly AdviceRowItem[],
  allRows: readonly AdviceRowItem[],
  options?: { detachBloodCollectionFee?: boolean },
): Map<string, AdviceRowItem[]> {
  const detachBloodFee = options?.detachBloodCollectionFee === true;
  const serviceRequestIds = new Set(
    serviceLines.map((row) => normalizeAdviceRequestId(row.requestId)).filter(Boolean),
  );
  const map = new Map<string, AdviceRowItem[]>();
  const pushBound = (anchorId: string, row: AdviceRowItem) => {
    if (!anchorId) {
      return;
    }
    const bucket = map.get(anchorId);
    if (bucket) {
      bucket.push(row);
    } else {
      map.set(anchorId, [row]);
    }
  };
  for (const row of allRows) {
    // 旧口径：耗材 + 挂 based_on 的派生诊疗
    if (!isServiceApplyBoundConsumableRow(row) && !isAdviceRowBoundActivityFromService(row)) {
      continue;
    }
    // 多张检验单：采血费不进单据子行
    if (detachBloodFee && isServiceApplyBloodCollectionFeeRow(row)) {
      continue;
    }
    const anchorId = normalizeAdviceRequestId(row.basedOnServiceRequestId);
    if (!anchorId || !serviceRequestIds.has(anchorId)) {
      continue;
    }
    pushBound(anchorId, row);
  }
  // 一张检验单时：独立采血费挂到该单检验行；多张时改走单独区
  if (!detachBloodFee) {
    const allLabApplyLines = allRows.filter(
      (line) =>
        Boolean(trimText(line.applyFormNo)) && inferServiceApplyKindFromAdviceRow(line) === 'lab',
    );
    if (allLabApplyLines.length > 0) {
      const attachedBloodFeeKeys = new Set<string>();
      for (const row of allRows) {
        if (!isIndependentBloodCollectionFeeAdviceRow(row)) {
          continue;
        }
        const feeKey =
          normalizeAdviceRequestId(row.requestId) ||
          `${trimText(row.productDefinitionId)}:${trimText(row.startTime)}`;
        if (!feeKey || attachedBloodFeeKeys.has(feeKey)) {
          continue;
        }
        attachedBloodFeeKeys.add(feeKey);
        const anchorId = resolveIndependentBloodFeeAnchorRequestId(row, allLabApplyLines);
        if (!anchorId || !serviceRequestIds.has(anchorId)) {
          continue;
        }
        pushBound(anchorId, row);
      }
    }
  }
  for (const [anchorId, boundRows] of map) {
    map.set(
      anchorId,
      [...boundRows].sort((left, right) => (left.sortNumber ?? 0) - (right.sortNumber ?? 0)),
    );
  }
  return map;
}

/** 汇总同一申请单各明细行及绑定耗材金额 */
export function sumServiceApplyDocumentTotalAmount(
  lines: readonly AdviceRowItem[],
  boundConsumablesByRequestId?: ReadonlyMap<string, AdviceRowItem[]>,
): string {
  let sum = 0;
  for (const line of lines) {
    sum = decimalAdd(sum, parseLineAmountYuan(line.lineTotalAmount));
    const bound = boundConsumablesByRequestId?.get(normalizeAdviceRequestId(line.requestId)) ?? [];
    for (const deviceRow of bound) {
      sum = decimalAdd(sum, parseLineAmountYuan(deviceRow.lineTotalAmount));
    }
  }
  return formatUnitPriceYuan(sum);
}

/** 按申请单号聚组，并按签发时间降序排列 */
export function groupServiceApplyRowsByFormNo(
  rows: readonly AdviceRowItem[],
  allRowsForBind?: readonly AdviceRowItem[],
  options?: { detachBloodCollectionFee?: boolean },
): ServiceApplyDocumentGroup[] {
  const detachBloodFee = options?.detachBloodCollectionFee === true;
  const bindSource = allRowsForBind ?? rows;
  const bucketMap = new Map<string, AdviceRowItem[]>();
  for (const row of rows) {
    const formNo = trimText(row.applyFormNo);
    if (!formNo) {
      continue;
    }
    const bucket = bucketMap.get(formNo);
    if (bucket) {
      bucket.push(row);
    } else {
      bucketMap.set(formNo, [row]);
    }
  }

  const groups: ServiceApplyDocumentGroup[] = [];
  for (const [applyFormNo, lines] of bucketMap) {
    const sortedLines = [...lines].sort(
      (left, right) => (left.sortNumber ?? 0) - (right.sortNumber ?? 0),
    );
    const boundConsumablesByRequestId = buildServiceApplyBoundConsumablesByRequestId(
      sortedLines,
      bindSource,
      { detachBloodCollectionFee: detachBloodFee },
    );
    groups.push({ applyFormNo, lines: sortedLines, boundConsumablesByRequestId });
  }

  groups.sort((left, right) => {
    const leftTime = trimText(left.lines[0]?.startTime);
    const rightTime = trimText(right.lines[0]?.startTime);
    if (leftTime !== rightTime) {
      return rightTime.localeCompare(leftTime);
    }
    return right.applyFormNo.localeCompare(left.applyFormNo);
  });
  return groups;
}

/**
 * 申请单页签展示板：聚组单据；采血费一律单独列出，便于单独勾选撤回/删除。
 */
export function buildServiceApplyDocumentBoard(
  rows: readonly AdviceRowItem[],
  allRowsForBind?: readonly AdviceRowItem[],
): ServiceApplyDocumentBoard {
  const bindSource = allRowsForBind ?? rows;
  const groups = groupServiceApplyRowsByFormNo(rows, bindSource, {
    detachBloodCollectionFee: true,
  });
  const standaloneBloodCollectionFees = collectBloodCollectionFeeRows(bindSource);
  return { groups, standaloneBloodCollectionFees };
}

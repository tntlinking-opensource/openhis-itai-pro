import type { AdviceDrugItem, AdviceRowItem } from './advice.types';

import type { DoctorStationAdviceResourceKeyDto } from '#/api/doctor-station/advice.types';

import { BUILT_IN_ACTIVITY_BUS_NO_BLOOD_COLLECTION } from '#/constants/domain/built-in-activity-definition';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { SERVICE_APPLY_SPECIMEN_TABLE } from '#/utils/service-apply-display';

import {
  ACTIVITY_DEFINITION_TABLE,
  ADVICE_ROW_PRODUCT_TABLE_FALLBACK,
  DEVICE_DEFINITION_TABLE,
} from './advice-tab.constants';

/** 复合 selectedId：`{productTableName}:{definitionId}` */

export function parseProductTableNameFromSelectedId(selectedId: string): string | undefined {
  const s = String(selectedId || '').trim();
  const idx = s.indexOf(':');
  if (idx <= 0) return undefined;
  const tbl = s.slice(0, idx).trim();
  return tbl || undefined;
}

export function parseColonDefinitionId(selectedId: string): string | undefined {
  const s = String(selectedId || '').trim();
  const idx = s.indexOf(':');
  if (idx === -1 || idx >= s.length - 1) return undefined;
  const id = s.slice(idx + 1).trim();
  return id || undefined;
}

export type AdviceLineEditorKind = 'DEVICE' | 'MEDICATION' | 'SERVICE';

export function inferAdviceLineEditorKind(
  item: Pick<AdviceDrugItem, 'productTableName' | 'selectedId'>,
): AdviceLineEditorKind {
  const direct = String(item.productTableName ?? '')
    .trim()
    .toLowerCase();
  if (direct === 'adm_device_definition') return 'DEVICE';
  if (direct === 'wkf_activity_definition') return 'SERVICE';
  if (direct === 'med_medication_definition' || direct.includes('medication_definition')) {
    return 'MEDICATION';
  }
  const fromId = String(parseProductTableNameFromSelectedId(item.selectedId) ?? '')
    .trim()
    .toLowerCase();
  if (fromId === 'adm_device_definition') return 'DEVICE';
  if (fromId === 'wkf_activity_definition') return 'SERVICE';
  return 'MEDICATION';
}

/** 表内编辑缺项：与表单字段对齐，便于提示具体未填项 */
export type AdviceEditMissingFieldKey =
  | 'contractId'
  | 'diagnosis'
  | 'frequency'
  | 'performOrgId'
  | 'selectedId'
  | 'serviceQuantity'
  | 'singleDose'
  | 'totalAmount'
  | 'totalAmountUnit'
  | 'usage';

export type AdviceEditMissingField = {
  key: AdviceEditMissingFieldKey;
  label: string;
};

function pushMissing(
  out: AdviceEditMissingField[],
  key: AdviceEditMissingFieldKey,
  label: string,
  ok: boolean,
) {
  if (!ok) {
    out.push({ key, label });
  }
}

/** 解析西药/耗材/诊疗编辑行缺项（按表单展示顺序） */
export function resolveWesternEditLineMissingFields(
  item: AdviceDrugItem,
): AdviceEditMissingField[] {
  const missing: AdviceEditMissingField[] = [];
  pushMissing(missing, 'selectedId', '医嘱项目', Boolean(String(item.selectedId ?? '').trim()));
  if (missing.length > 0) {
    return missing;
  }

  const kind = inferAdviceLineEditorKind(item);
  const hasContract = Boolean(String(item.contractId ?? '').trim());

  if (kind === 'DEVICE') {
    pushMissing(missing, 'contractId', '费用性质', hasContract);
    pushMissing(missing, 'totalAmount', '数量', Number(item.totalAmount) > 0);
    pushMissing(
      missing,
      'totalAmountUnit',
      '单位',
      String(item.totalAmountUnit ?? '').trim() !== '',
    );
    return missing;
  }

  if (kind === 'SERVICE') {
    pushMissing(missing, 'contractId', '费用性质', hasContract);
    pushMissing(missing, 'serviceQuantity', '单次执行数量', Number(item.serviceQuantity) > 0);
    pushMissing(missing, 'totalAmount', '执行次数', Number(item.totalAmount) > 0);
    pushMissing(
      missing,
      'totalAmountUnit',
      '单位',
      String(item.totalAmountUnit ?? '').trim() !== '',
    );
    pushMissing(
      missing,
      'performOrgId',
      '执行科室',
      String(item.performOrgId ?? '').trim() !== '',
    );
    return missing;
  }

  const hasDiagnosis =
    Boolean(String(item.diagnosis ?? '').trim()) || (item.encounterDiagnosisIds?.length ?? 0) > 0;
  pushMissing(missing, 'diagnosis', '诊断', hasDiagnosis);
  pushMissing(missing, 'contractId', '费用性质', hasContract);
  pushMissing(missing, 'usage', '用法', Boolean(String(item.usage ?? '').trim()));
  pushMissing(missing, 'frequency', '频次', Boolean(String(item.frequency ?? '').trim()));
  pushMissing(missing, 'singleDose', '单次用量', Number(item.singleDose) > 0);
  pushMissing(missing, 'totalAmount', '总量', Number(item.totalAmount) > 0);
  pushMissing(
    missing,
    'totalAmountUnit',
    '总量单位',
    String(item.totalAmountUnit ?? '').trim() !== '',
  );
  return missing;
}

export function validateWesternEditLineItem(item: AdviceDrugItem): boolean {
  return resolveWesternEditLineMissingFields(item).length === 0;
}

/** 「第N条医嘱未填写：频次、用法」 */
export function formatWesternEditLineMissingMessage(
  item: AdviceDrugItem,
  rowIndex1Based: number,
): string {
  const labels = resolveWesternEditLineMissingFields(item).map((f) => f.label);
  if (labels.length === 0) {
    return `第${rowIndex1Based}条医嘱必填项未完成`;
  }
  return `第${rowIndex1Based}条医嘱未填写：${labels.join('、')}`;
}

/** 诊疗绑定带出的耗材行（派生 DeviceRequest，basedOnServiceRequestId 锚定父诊疗） */
export function isAdviceRowBoundConsumableFromService(row: AdviceRowItem): boolean {
  const basedOn = String(row.basedOnServiceRequestId ?? '').trim();
  if (!basedOn) {
    return false;
  }
  const rt = String(row.resourceType ?? '')
    .trim()
    .toUpperCase();
  if (rt === 'DEVICE') {
    return true;
  }
  const tbl = String(row.productTableName ?? '')
    .trim()
    .toLowerCase();
  return tbl === DEVICE_DEFINITION_TABLE || tbl.includes('device');
}

/**
 * 诊疗绑定带出的诊疗行（旧口径：basedOnServiceRequestId 锚定父诊疗）。
 * <p>新口径合管采血费为独立 ServiceRequest（无 based_on），不走本判定。</p>
 */
export function isAdviceRowBoundActivityFromService(row: AdviceRowItem): boolean {
  const basedOn = String(row.basedOnServiceRequestId ?? '').trim();
  if (!basedOn) {
    return false;
  }
  // 耗材派生另有判定，互斥
  if (isAdviceRowBoundConsumableFromService(row)) {
    return false;
  }
  const rt = String(row.resourceType ?? '')
    .trim()
    .toUpperCase();
  if (rt === 'SERVICE') {
    return true;
  }
  const tbl = String(row.productTableName ?? '')
    .trim()
    .toLowerCase();
  return tbl === ACTIVITY_DEFINITION_TABLE || tbl.includes('activity_definition');
}

/**
 * 合管采血费独立 ServiceRequest（无 based_on；按保留 bus_no 识别）。
 * <p>归检验申请单子行展示，不进「开立医嘱」列表。</p>
 */
export function isIndependentBloodCollectionFeeAdviceRow(row: AdviceRowItem): boolean {
  if (String(row.basedOnServiceRequestId ?? '').trim()) {
    return false;
  }
  if (isAdviceRowBoundConsumableFromService(row)) {
    return false;
  }
  const busNo = String(row.productBusNo ?? '').trim();
  if (busNo !== BUILT_IN_ACTIVITY_BUS_NO_BLOOD_COLLECTION) {
    return false;
  }
  const rt = String(row.resourceType ?? '')
    .trim()
    .toUpperCase();
  if (rt === 'SERVICE') {
    return true;
  }
  const tbl = String(row.productTableName ?? '')
    .trim()
    .toLowerCase();
  return tbl === ACTIVITY_DEFINITION_TABLE || tbl.includes('activity_definition');
}

function normalizeAdviceRowRequestId(value: unknown): string {
  const preserved = preserveApiIdForRequest(value);
  if (preserved) {
    return preserved;
  }
  return String(value ?? '').trim();
}

/** 列表行是否为检验申请单诊疗（有申请单号 + 检验类目/样本明细） */
function isLabServiceApplyFormAdviceRow(row: AdviceRowItem): boolean {
  if (!String(row.applyFormNo ?? '').trim()) {
    return false;
  }
  const code = String(row.catalogCategoryCode ?? '')
    .trim()
    .toUpperCase();
  if (code === 'PROOF' || code === '22') {
    return true;
  }
  const details = row.serviceRequestDetails ?? [];
  for (const detail of details) {
    if (String(detail.targetTable ?? '').trim() === SERVICE_APPLY_SPECIMEN_TABLE) {
      return true;
    }
  }
  return false;
}

/** 当前就诊列表是否存在检验申请单（用于独立采血费归单判定） */
function hasLabServiceApplyFormRow(allRows: readonly AdviceRowItem[]): boolean {
  for (const row of allRows) {
    if (isLabServiceApplyFormAdviceRow(row)) {
      return true;
    }
  }
  return false;
}

/** 父诊疗是否为申请单行（带 applyFormNo） */
function isServiceApplyFormAnchorRow(
  row: AdviceRowItem,
  allRows: readonly AdviceRowItem[],
): boolean {
  if (String(row.applyFormNo ?? '').trim()) {
    return true;
  }
  const anchorId = normalizeAdviceRowRequestId(row.basedOnServiceRequestId);
  if (!anchorId) {
    return false;
  }
  for (const parent of allRows) {
    const parentId = normalizeAdviceRowRequestId(parent.requestId);
    if (parentId !== anchorId) {
      continue;
    }
    if (String(parent.applyFormNo ?? '').trim()) {
      return true;
    }
  }
  return false;
}

/** 申请单诊疗带出的绑定耗材（父诊疗行带 applyFormNo）；不含正常开立医嘱诊疗耗材 */
export function isAdviceRowServiceApplyFormBoundConsumable(
  row: AdviceRowItem,
  allRows: readonly AdviceRowItem[],
): boolean {
  if (!isAdviceRowBoundConsumableFromService(row)) {
    return false;
  }
  return isServiceApplyFormAnchorRow(row, allRows);
}

/**
 * 申请单诊疗带出的绑定诊疗（合管采血费等）；不含手工开立诊疗。
 * <p>含旧口径 based_on 派生，以及新口径独立采血费（有检验申请单时归申请单）。</p>
 */
export function isAdviceRowServiceApplyFormBoundActivity(
  row: AdviceRowItem,
  allRows: readonly AdviceRowItem[],
): boolean {
  if (isAdviceRowBoundActivityFromService(row)) {
    return isServiceApplyFormAnchorRow(row, allRows);
  }
  // 独立采血费：同批有检验申请单则归申请单展示，不进开立医嘱
  if (isIndependentBloodCollectionFeeAdviceRow(row)) {
    return hasLabServiceApplyFormRow(allRows);
  }
  return false;
}

export function productTableNameForAdviceRow(row: AdviceRowItem): string | undefined {
  const fromList = String(row.productTableName ?? '').trim();
  if (fromList) return fromList;
  const rt = String(row.resourceType ?? '')
    .trim()
    .toUpperCase();
  const fb = ADVICE_ROW_PRODUCT_TABLE_FALLBACK[rt];
  return fb?.trim() || undefined;
}

export function resourceKeyFromRow(row: AdviceRowItem): DoctorStationAdviceResourceKeyDto | null {
  const requestId = String(row.requestId ?? '').trim();
  const productTableName = productTableNameForAdviceRow(row);
  if (!requestId || !productTableName) return null;
  return { requestId, productTableName };
}

export function rowLooksDraftForSign(row: AdviceRowItem): boolean {
  if (row.isEditor) return false;
  if (!resourceKeyFromRow(row)) return false;
  const code = String(row.statusEnum ?? '')
    .trim()
    .toUpperCase();
  if (code === 'DRAFT') return true;
  const blob = `${row.status ?? ''} ${row.statusEnum ?? ''}`.toUpperCase();
  return /\bDRAFT\b/.test(blob);
}

export function rowLooksWithdrawable(
  row: AdviceRowItem,
  isDraftRow: (r: AdviceRowItem) => boolean,
) {
  if (row.isEditor) return false;
  if (!resourceKeyFromRow(row)) return false;
  if (isDraftRow(row)) return false;
  // 已结算/待结算不可撤回
  const chargeCode = String(row.chargeStatusEnum ?? '')
    .trim()
    .toUpperCase();
  if (chargeCode === 'SETTLED' || chargeCode === 'PENDING_SETTLEMENT') {
    return false;
  }
  return true;
}

export function rowLooksDeletable(row: AdviceRowItem, isDraftRow: (r: AdviceRowItem) => boolean) {
  if (row.isEditor) return false;
  if (!isDraftRow(row)) return false;
  return Boolean(resourceKeyFromRow(row));
}

export function rowLooksDraft(row: AdviceRowItem): boolean {
  const text = `${row.status} ${row.statusEnum || ''}`;
  return /待签发|草稿|DRAFT|暂存|新开/i.test(text);
}

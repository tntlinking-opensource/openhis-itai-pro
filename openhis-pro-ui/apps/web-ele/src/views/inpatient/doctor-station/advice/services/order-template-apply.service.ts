import type { AdviceDrugItem, AdviceProductOption, AdviceRowItem } from './advice.types';
import type { InpatientAdviceTherapyType } from './advice.types';

import type { OrderTemplateLineRowItem } from '#/api/basic/order-template';
import type {
  DoctorStationAdviceCatalogRowDto,
  PrepickedProductKeyDto,
  TerminologyOptionDto,
} from '#/api/doctor-station/advice.types';
import type { MedicationLineDraftSlice } from '#/views/basic/ordertemplate/order-template-medication-units';

import { pageFrequencyApi } from '#/api/basic/frequency';
import {
  ORDER_TEMPLATE_KIND_TCM,
  ORDER_TEMPLATE_LINE_KIND_DEVICE,
  ORDER_TEMPLATE_LINE_KIND_MEDICATION,
  ORDER_TEMPLATE_LINE_KIND_SERVICE,
} from '#/api/basic/order-template';
import {
  httpPageInpatientDoctorStationAdviceCatalog,
  httpSaveInpatientDoctorStationAdviceDraftBatch,
} from '#/api/inpatient/doctor-station/inpatient-doctor-station-advice.http';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import {
  convertAdviceCatalogSplitQtyToPackageDisplay,
  formatAdviceCatalogStockCellText,
  isAdviceCatalogZeroStock,
  resolveAdviceCatalogPackageDisplayQty,
  sumAdviceCatalogInventorySplitQty,
} from '#/utils/doctor-station/advice-catalog-stock-display';
import {
  convertInboundQtyBetweenBandKinds,
  normalizeInboundProductUnitBands,
} from '#/utils/inventory/inbound-product-unit-bands';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  applyLineDoseFieldsFromBands,
  hydrateDraftLineDoseFromDosageText,
} from '#/views/basic/ordertemplate/order-template-medication-units';

import {
  buildWesternProductSelectPatch,
  createAdviceDrugItem,
  inferDoseBandConvertK,
} from './advice-edit';
import {
  defaultMedicationRateCode,
  isImmediateMedicationRateCode,
} from './advice-format';
import { mapCatalogRowToOption } from './advice-list';
import { buildAdviceDraftLines } from './advice-medication-draft';
import {
  inferAdviceLineEditorKind,
  isEntrustAdviceDrugItem,
  isInpatientDischargeMedicationTherapy,
  isInpatientLongTermMedicationTherapy,
  validateWesternEditLineItem,
} from './advice-row';
import { ADVICE_CATALOG_EXCLUDE_SERVICE_APPLY_CATEGORY_CODES } from '#/views/outpatient/doctor-station/advice/constants/advice-catalog-exclude-service-apply-categories.config';

import {
  INPATIENT_ADVICE_CATALOG_TABLE_NAMES,
  WESTERN_ADVICE_CATALOG_EXCLUDE_MEDICATION_CATEGORY_CODES,
} from './advice-tab.constants';
import { unitCodeByBandKind } from './medication-unit-bands';

/** 组套套用：药品库存不足明细 */
export interface OrderTemplateMedicationStockIssue {
  productName: string;
  detail: string;
}

/** 组套套用入参 */
export interface ApplyOrderTemplateParams {
  templateKindEnum?: string;
  lines: OrderTemplateLineRowItem[];
  encounterId: string;
  patientId: string;
  organizationUnitId?: string;
  medicationRateOptions: TerminologyOptionDto[];
  medicationRouteOptions: TerminologyOptionDto[];
  feeNatureOptions: TerminologyOptionDto[];
  /** 套用后的长临医嘱类型 */
  therapyTypeCode: InpatientAdviceTherapyType;
  /** 当前就诊主表行，用于药品 sortNumber 追加 */
  existingAdviceRows?: AdviceRowItem[];
}

/** 组套套用结果 */
export interface ApplyOrderTemplateResult {
  appliedLineCount: number;
}

/** 组套套用业务异常（含库存不足明细） */
export class OrderTemplateApplyError extends Error {
  stockIssues: OrderTemplateMedicationStockIssue[];

  constructor(message: string, stockIssues: OrderTemplateMedicationStockIssue[] = []) {
    super(message);
    this.name = 'OrderTemplateApplyError';
    this.stockIssues = stockIssues;
  }
}

/** 组套行 → 目录 prepicked 键 */
function prepickedKeyFromTemplateLine(
  line: OrderTemplateLineRowItem,
): null | PrepickedProductKeyDto {
  const tbl = String(line.productTableName ?? '').trim();
  let defId = '';
  switch (line.lineKindEnum) {
    case ORDER_TEMPLATE_LINE_KIND_DEVICE: {
      defId = String(line.deviceDefinitionId ?? '').trim();

      break;
    }
    case ORDER_TEMPLATE_LINE_KIND_MEDICATION: {
      defId = String(line.medicationDefinitionId ?? '').trim();

      break;
    }
    case ORDER_TEMPLATE_LINE_KIND_SERVICE: {
      defId = String(line.activityDefinitionId ?? '').trim();

      break;
    }
    // No default
  }
  if (!defId || !tbl) {
    return null;
  }
  return { productDefinitionId: defId, productTableName: tbl };
}

/** 成组行补齐组首的用法/天数/频次（与组套维护端一致） */
function normalizeTemplateLinesForApply(
  lines: OrderTemplateLineRowItem[],
): OrderTemplateLineRowItem[] {
  const sorted = [...lines].toSorted((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));
  const leaderByGroup = new Map<string, OrderTemplateLineRowItem>();
  for (const line of sorted) {
    const groupKey = String(line.groupKey ?? '').trim();
    if (groupKey && !leaderByGroup.has(groupKey)) {
      leaderByGroup.set(groupKey, line);
    }
  }
  return sorted.map((line) => {
    const groupKey = String(line.groupKey ?? '').trim();
    if (!groupKey) {
      return line;
    }
    const leader = leaderByGroup.get(groupKey);
    if (!leader || leader === line) {
      return line;
    }
    return {
      ...line,
      routeCode: leader.routeCode ?? line.routeCode,
      defaultDays: leader.defaultDays ?? line.defaultDays,
      frequencyId: leader.frequencyId ?? line.frequencyId,
      frequencyText: leader.frequencyText ?? line.frequencyText,
    };
  });
}

/** 批量解析 frequencyId → rateCode */
async function buildRateCodeMapByFrequencyIds(
  frequencyIds: string[],
): Promise<Map<string, string>> {
  const map = new Map<string, string>();
  const unique = [
    ...new Set(frequencyIds.map((id) => preserveApiIdForRequest(id)).filter(Boolean)),
  ];
  if (unique.length === 0) {
    return map;
  }
  try {
    const res = await pageFrequencyApi({
      pageNo: 1,
      pageSize: Math.max(unique.length, 200),
    });
    const data = (
      res as { data?: { content?: Array<{ id?: number | string; rateCode?: string }> } }
    )?.data;
    const list = data?.content ?? [];
    for (const item of list) {
      const id = preserveApiIdForRequest(item.id);
      const rateCode = String(item.rateCode ?? '').trim();
      if (id && rateCode) {
        map.set(id, rateCode);
      }
    }
  } catch {
    /* 频次主数据不可用时回落 frequencyText 匹配 */
  }
  return map;
}

/** 解析组套行频次为医生站 rateCode */
function resolveTemplateLineRateCode(
  line: OrderTemplateLineRowItem,
  rateCodeMap: Map<string, string>,
  medicationRateOptions: TerminologyOptionDto[],
): string {
  const frequencyId = preserveApiIdForRequest(line.frequencyId);
  if (frequencyId) {
    const fromMap = rateCodeMap.get(frequencyId);
    if (fromMap) {
      return fromMap;
    }
  }
  const text = String(line.frequencyText ?? '').trim();
  if (text) {
    const hit = medicationRateOptions.find((opt) => String(opt.label ?? '').trim() === text);
    if (hit?.value) {
      return String(hit.value).trim();
    }
  }
  return '';
}

/** 单位 code → 计量带 kind */
function findBandKindByUnitCode(
  unitCode: string,
  bands: AdviceProductOption['unitBands'],
): string | undefined {
  const code = String(unitCode ?? '').trim();
  if (!code) {
    return undefined;
  }
  const hit = (bands ?? []).find((band) => String(band.unitCode ?? '').trim() === code);
  const kind = String(hit?.bandKind ?? '').trim();
  return kind ? kind.toUpperCase() : undefined;
}

/** 组套需求量换算为 PACKAGE 展示数量，便于与目录库存对比 */
function convertRequiredQtyToPackageDisplay(
  requiredQty: number,
  requiredUnitCode: string,
  unitBands: AdviceProductOption['unitBands'],
): number | undefined {
  const qty = Number(requiredQty);
  if (!Number.isFinite(qty) || qty <= 0) {
    return undefined;
  }
  const bands = normalizeInboundProductUnitBands(unitBands);
  const unitCode = String(requiredUnitCode ?? '').trim();
  const kind = findBandKindByUnitCode(unitCode, unitBands);
  if (!kind) {
    const packageCode = unitCodeByBandKind(unitBands, 'PACKAGE');
    if (packageCode && packageCode === unitCode) {
      return qty;
    }
    return undefined;
  }
  const splitQty = convertInboundQtyBetweenBandKinds(qty, kind, 'SPLIT', bands);
  if (splitQty === undefined) {
    return undefined;
  }
  return convertAdviceCatalogSplitQtyToPackageDisplay(splitQty, unitBands);
}

/** 组套行展示名（预览 enrich 后的 productName 优先） */
function resolveTemplateLineProductName(line: OrderTemplateLineRowItem, index: number): string {
  const fromLine = String(line.productName ?? '').trim();
  if (fromLine) {
    return fromLine;
  }
  return `第 ${index + 1} 项`;
}

/** 可开立目录未命中：按行类型给出友好原因（停供/停用/无库存） */
function resolveCatalogMissingApplyMessage(line: OrderTemplateLineRowItem, index: number): string {
  const name = resolveTemplateLineProductName(line, index);
  const kind = String(line.lineKindEnum ?? '')
    .trim()
    .toUpperCase();
  if (kind === ORDER_TEMPLATE_LINE_KIND_MEDICATION) {
    return `药品「${name}」暂无库存，无法套用组套`;
  }
  if (kind === ORDER_TEMPLATE_LINE_KIND_SERVICE) {
    return `诊疗项目「${name}」已停用，无法套用组套`;
  }
  if (kind === ORDER_TEMPLATE_LINE_KIND_DEVICE) {
    return `耗材「${name}」暂不可用，无法套用组套`;
  }
  return `「${name}」当前不可开立，无法套用组套`;
}

/** 校验单条药品行库存；不足时返回明细文案 */
function resolveMedicationStockIssue(
  line: OrderTemplateLineRowItem,
  catalog: AdviceProductOption,
): null | OrderTemplateMedicationStockIssue {
  const productName = String(line.productName ?? catalog.name ?? '').trim() || '未命名药品';
  if (isAdviceCatalogZeroStock(catalog)) {
    return {
      productName,
      detail: '暂无库存',
    };
  }

  const requiredQty = Number(line.defaultQuantity ?? 1);
  const requiredUnitCode =
    String(line.defaultUnitCode ?? catalog.defaultUnitCode ?? '').trim() ||
    unitCodeByBandKind(catalog.unitBands, 'PACKAGE') ||
    '';
  const requiredPackageQty = convertRequiredQtyToPackageDisplay(
    requiredQty,
    requiredUnitCode,
    catalog.unitBands,
  );
  const availablePackageQty = resolveAdviceCatalogPackageDisplayQty(catalog);

  if (
    requiredPackageQty !== undefined &&
    availablePackageQty !== undefined &&
    requiredPackageQty > availablePackageQty + 1e-6
  ) {
    const requiredText =
      requiredUnitCode && Number.isFinite(requiredQty)
        ? `${requiredQty} ${line.defaultUnitName ?? requiredUnitCode}`
        : String(requiredQty);
    const availableText = formatAdviceCatalogStockCellText(catalog);
    return {
      productName,
      detail: `库存不足（需要 ${requiredText}，当前 ${availableText}）`,
    };
  }

  if (
    requiredPackageQty !== undefined &&
    availablePackageQty === undefined &&
    sumAdviceCatalogInventorySplitQty(catalog.inventoryList) === undefined
  ) {
    return null;
  }

  return null;
}

/** 批量拉取目录（prepickedProductKeys） */
async function fetchCatalogOptionsByPrepickedKeys(
  keys: PrepickedProductKeyDto[],
  params: Pick<ApplyOrderTemplateParams, 'encounterId' | 'organizationUnitId' | 'patientId'>,
): Promise<AdviceProductOption[]> {
  if (keys.length === 0) {
    return [];
  }
  const encounterId = params.encounterId.trim();
  const patientId = params.patientId.trim();
  if (!encounterId || !patientId) {
    return [];
  }
  const res = await httpPageInpatientDoctorStationAdviceCatalog({
    encounterId,
    patientId,
    organizationUnitId: params.organizationUnitId,
    pageNo: 1,
    pageSize: Math.max(keys.length, 20),
    prepickedProductKeys: keys,
    productTableNames: [...INPATIENT_ADVICE_CATALOG_TABLE_NAMES],
    excludeMedicationCategoryCodes: [...WESTERN_ADVICE_CATALOG_EXCLUDE_MEDICATION_CATEGORY_CODES],
    excludeCategoryCodes: [...ADVICE_CATALOG_EXCLUDE_SERVICE_APPLY_CATEGORY_CODES],
  });
  const { content: rawRows } = parsePagedRowsFromApiData<DoctorStationAdviceCatalogRowDto>(res);
  return rawRows.map((item) => mapCatalogRowToOption(item));
}

/** 诊疗行执行机构回落：组套行 → 目录默认 → 当前登录机构；嘱托跳过目录（常为医院根） */
function applyServicePerformOrgFallback(
  item: AdviceDrugItem,
  catalog: AdviceProductOption,
  organizationUnitId?: string,
): AdviceDrugItem {
  if (inferAdviceLineEditorKind(item) !== 'SERVICE') {
    return item;
  }
  const isEntrust = isEntrustAdviceDrugItem({
    ...item,
    catalogCategoryCode:
      String(item.catalogCategoryCode ?? catalog.categoryCode ?? '').trim() || undefined,
    selectedDrugName: String(item.selectedDrugName ?? catalog.name ?? '').trim() || undefined,
  });
  const orgId = isEntrust
    ? String(item.performOrgId ?? organizationUnitId ?? '').trim()
    : String(item.performOrgId ?? catalog.defaultPerformOrgId ?? organizationUnitId ?? '').trim();
  if (!orgId) {
    return item;
  }
  return {
    ...item,
    performOrgId: orgId,
    performOrgName: isEntrust
      ? String(item.performOrgName ?? '').trim() || undefined
      : String(item.performOrgName ?? catalog.defaultPerformOrgName ?? '').trim() || undefined,
  };
}

/** 组套行未维护 dosageText 时，按目录计量带回落默认单次剂量（对齐维护端选药默认） */
function hydrateMedicationSingleDoseIfMissing(item: AdviceDrugItem): AdviceDrugItem {
  if (Number(item.singleDose) > 0) {
    return item;
  }
  const bands = item.unitBands;
  if (!bands?.length) {
    return item;
  }
  const slice: MedicationLineDraftSlice = { _unitBands: bands };
  applyLineDoseFieldsFromBands(slice, bands, { resetDefault: true });
  return inferDoseBandConvertK({
    ...item,
    singleDose: slice._singleDose,
    doseConvertRatio: slice._doseConvertRatio,
    doseMainUnit: slice._doseMainUnit ?? item.doseMainUnit,
    doseSubUnit: slice._doseSubUnit ?? item.doseSubUnit,
    doseBandConvertK: slice._doseBandConvertK ?? item.doseBandConvertK,
  });
}

/** 套用校验失败时的可读缺口（便于定位维护端缺项） */
function resolveOrderTemplateApplyLineGap(
  item: AdviceDrugItem,
  therapyTypeCode?: InpatientAdviceTherapyType | string,
): string | undefined {
  if (!String(item.selectedId ?? '').trim()) {
    return '未选择项目';
  }
  const therapyCode =
    therapyTypeCode !== undefined && therapyTypeCode !== null && String(therapyTypeCode).trim()
      ? therapyTypeCode
      : item.therapyEnum;
  const longTerm = isInpatientLongTermMedicationTherapy(therapyCode);
  const kind = inferAdviceLineEditorKind(item);
  if (kind === 'DEVICE') {
    if (!(Number(item.totalAmount) > 0)) {
      return '耗材数量须大于 0';
    }
    if (!String(item.totalAmountUnit ?? '').trim()) {
      return '缺少耗材单位';
    }
    if (!String(item.contractId ?? '').trim()) {
      return '缺少费别';
    }
    return undefined;
  }
  if (kind === 'SERVICE') {
    if (isInpatientDischargeMedicationTherapy(therapyCode)) {
      return '出院带药仅允许药品，组套含诊疗行';
    }
    if (!(Number(item.serviceQuantity) > 0)) {
      return '诊疗数量须大于 0';
    }
    if (!String(item.performOrgId ?? '').trim()) {
      return '缺少执行机构';
    }
    if (!String(item.frequency ?? '').trim()) {
      return '缺少频次';
    }
    if (!longTerm && !(Number(item.totalAmount) > 0)) {
      return '诊疗执行次数须大于 0';
    }
    return undefined;
  }
  if (!String(item.contractId ?? '').trim()) {
    return '缺少费别';
  }
  if (!String(item.usage ?? '').trim()) {
    return '缺少用法';
  }
  if (!String(item.frequency ?? '').trim()) {
    return '缺少频次';
  }
  if (!(Number(item.singleDose) > 0)) {
    return '缺少单次剂量';
  }
  if (
    !longTerm &&
    (!(Number(item.totalAmount) > 0) || !String(item.totalAmountUnit ?? '').trim())
  ) {
    return '总量须大于 0 且须选择单位';
  }
  return undefined;
}

function resolveOrderTemplateApplyLineDisplayName(
  line: OrderTemplateLineRowItem | undefined,
  item: AdviceDrugItem | undefined,
  index: number,
): string {
  const fromLine = String(line?.productName ?? '').trim();
  if (fromLine) {
    return fromLine;
  }
  const fromCatalog = String(item?.selectedDrugName ?? '').trim();
  if (fromCatalog) {
    return fromCatalog;
  }
  return `第 ${index + 1} 项`;
}

/** 组套 dosageText → 编辑行单次剂量字段 */
function applyTemplateDosageTextToDrugItem(item: AdviceDrugItem, dosageText: string | undefined) {
  if (!String(dosageText ?? '').trim()) {
    return;
  }
  const slice: MedicationLineDraftSlice = {
    dosageText,
    _unitBands: item.unitBands,
  };
  hydrateDraftLineDoseFromDosageText(slice);
  if (slice._singleDose !== undefined) {
    item.singleDose = slice._singleDose;
  }
  if (slice._doseConvertRatio !== undefined) {
    item.doseConvertRatio = slice._doseConvertRatio;
  }
  if (slice._doseMainUnit) {
    item.doseMainUnit = slice._doseMainUnit;
  }
  if (slice._doseSubUnit) {
    item.doseSubUnit = slice._doseSubUnit;
  }
  if (slice._doseBandConvertK !== undefined) {
    item.doseBandConvertK = slice._doseBandConvertK;
  }
}

/** 组套行 + 目录行 → 医嘱编辑行（组套参数优先） */
function buildAdviceDrugItemFromTemplateLine(
  line: OrderTemplateLineRowItem,
  catalog: AdviceProductOption,
  params: ApplyOrderTemplateParams,
  rateCodeMap: Map<string, string>,
): AdviceDrugItem {
  const ctx = {
    feeNatureOptions: params.feeNatureOptions,
    medicationRateOptions: params.medicationRateOptions,
    medicationRouteOptions: params.medicationRouteOptions,
  };
  const seed = createAdviceDrugItem({ therapyEnum: params.therapyTypeCode }, ctx);
  const tbl = String(catalog.productTableName ?? '')
    .trim()
    .toLowerCase();
  const templateQty = (() => {
    const raw = Number(line.defaultQuantity);
    return Number.isFinite(raw) && raw > 0 ? raw : 1;
  })();
  const templateUnitCode = String(line.defaultUnitCode ?? '').trim();
  const templateUnitName = String(line.defaultUnitName ?? '').trim();
  const rawRateCode = resolveTemplateLineRateCode(line, rateCodeMap, params.medicationRateOptions);
  // 长期组套不得带入「立即」
  const rateCode =
    isInpatientLongTermMedicationTherapy(params.therapyTypeCode) &&
    isImmediateMedicationRateCode(rawRateCode, params.medicationRateOptions)
      ? defaultMedicationRateCode(params.medicationRateOptions, 'LONG_TERM')
      : rawRateCode;
  const routeCode = String(line.routeCode ?? '').trim();
  const daysRaw = Number(line.defaultDays);
  const medicationDays =
    Number.isFinite(daysRaw) && daysRaw > 0 ? Math.trunc(daysRaw) : seed.medicationDays;
  const performOrgId =
    String(line.defaultPerformOrgId ?? catalog.defaultPerformOrgId ?? '').trim() || undefined;
  const performOrgName =
    String(line.defaultPerformOrgName ?? catalog.defaultPerformOrgName ?? '').trim() || undefined;

  if (tbl === 'wkf_activity_definition') {
    const uCode = templateUnitCode || '次';
    const uName = templateUnitName || uCode;
    const orgId =
      performOrgId ||
      (params.organizationUnitId ? String(params.organizationUnitId).trim() : undefined);
    const execRaw = Number(line.defaultDays);
    const executionCount = Number.isFinite(execRaw) && execRaw > 0 ? Math.trunc(execRaw) : 1;
    return applyServicePerformOrgFallback(
      {
        ...seed,
        selectedId: String(catalog.id ?? '').trim(),
        selectedDrugName: catalog.name || '',
        selectedDrugSpec: catalog.spec || '',
        productTableName: catalog.productTableName,
        selectedDrugPrice: catalog.price ?? '',
        diagnosis: '',
        serviceQuantity: templateQty,
        totalAmount: executionCount,
        totalAmountUnit: uCode,
        totalUnitSalesCode: uCode,
        totalUnitSalesName: uName,
        frequency: rateCode || seed.frequency,
        performOrgId: orgId,
        performOrgName:
          performOrgName ||
          (orgId && orgId === params.organizationUnitId ? '当前登录机构' : undefined),
        therapyEnum: params.therapyTypeCode,
        expanded: false,
      },
      catalog,
      params.organizationUnitId,
    );
  }

  if (tbl === 'adm_device_definition') {
    const uCode = templateUnitCode || String(catalog.defaultUnitCode ?? '').trim() || 'U';
    const uName = templateUnitName || String(catalog.defaultUnitName ?? '').trim() || uCode;
    // 执行科室仅诊疗项目使用；耗材不写 performOrg*
    return {
      ...seed,
      selectedId: String(catalog.id ?? '').trim(),
      selectedDrugName: catalog.name || '',
      selectedDrugSpec: catalog.spec || '',
      productTableName: catalog.productTableName,
      selectedDrugPrice: catalog.price ?? '',
      unitBands: catalog.unitBands,
      diagnosis: '',
      totalAmount: templateQty,
      totalAmountUnit: uCode,
      totalUnitSalesCode: uCode,
      totalUnitSalesName: uName,
      performOrgId: undefined,
      performOrgName: undefined,
      expanded: false,
    };
  }

  const catalogPatch = buildWesternProductSelectPatch(seed, catalog);
  const item: AdviceDrugItem = {
    ...seed,
    ...catalogPatch,
    selectedId: String(catalog.id ?? '').trim(),
    selectedDrugName: catalog.name || seed.selectedDrugName,
    selectedDrugSpec: catalog.spec || seed.selectedDrugSpec,
    productTableName: catalog.productTableName,
    diagnosis: '',
    usage: routeCode || catalogPatch.usage || seed.usage,
    frequency: rateCode || catalogPatch.frequency || seed.frequency,
    medicationDays,
    totalAmount: templateQty,
    totalAmountUnit: templateUnitCode || catalogPatch.totalAmountUnit || seed.totalAmountUnit,
    groupId: String(line.groupKey ?? '').trim() || undefined,
    performOrgId,
    performOrgName,
    therapyEnum: params.therapyTypeCode,
    expanded: false,
  };
  applyTemplateDosageTextToDrugItem(item, line.dosageText);
  return hydrateMedicationSingleDoseIfMissing(inferDoseBandConvertK(item));
}

/** 组套套用至当前就诊草稿（静默保存） */
export async function applyOrderTemplateToAdviceDraft(
  params: ApplyOrderTemplateParams,
): Promise<ApplyOrderTemplateResult> {
  const encounterId = params.encounterId.trim();
  const patientId = params.patientId.trim();
  if (!encounterId || !patientId) {
    throw new OrderTemplateApplyError('缺少就诊或患者信息，无法套用组套');
  }

  const templateKind = String(params.templateKindEnum ?? '')
    .trim()
    .toUpperCase();
  if (templateKind === ORDER_TEMPLATE_KIND_TCM) {
    throw new OrderTemplateApplyError('中药组套暂不支持套用，请使用西药通用组套');
  }

  const normalizedLines = normalizeTemplateLinesForApply(params.lines);
  if (normalizedLines.length === 0) {
    throw new OrderTemplateApplyError('组套明细为空，无法套用');
  }

  const prepickedKeys = normalizedLines
    .map((line) => prepickedKeyFromTemplateLine(line))
    .filter((key): key is PrepickedProductKeyDto => key !== null);
  if (prepickedKeys.length !== normalizedLines.length) {
    throw new OrderTemplateApplyError('组套明细存在无效项目，无法套用');
  }

  const [catalogList, rateCodeMap] = await Promise.all([
    fetchCatalogOptionsByPrepickedKeys(prepickedKeys, params),
    buildRateCodeMapByFrequencyIds(
      normalizedLines.map((line) => preserveApiIdForRequest(line.frequencyId) ?? ''),
    ),
  ]);

  const catalogMap = new Map<string, AdviceProductOption>();
  for (const opt of catalogList) {
    const id = String(opt.productDefinitionId ?? '').trim();
    const tbl = String(opt.productTableName ?? '').trim();
    if (id && tbl) {
      catalogMap.set(`${tbl}:${id}`, opt);
    }
  }

  const stockIssues: OrderTemplateMedicationStockIssue[] = [];
  const catalogMissingMessages: string[] = [];
  const drugItems: AdviceDrugItem[] = [];

  for (let index = 0; index < normalizedLines.length; index += 1) {
    const line = normalizedLines[index];
    const key = prepickedKeyFromTemplateLine(line);
    if (!key) {
      continue;
    }
    const catalog = catalogMap.get(`${key.productTableName}:${key.productDefinitionId}`);
    if (!catalog) {
      catalogMissingMessages.push(resolveCatalogMissingApplyMessage(line, index));
      continue;
    }

    if (line.lineKindEnum === ORDER_TEMPLATE_LINE_KIND_MEDICATION) {
      const issue = resolveMedicationStockIssue(line, catalog);
      if (issue) {
        stockIssues.push(issue);
      }
    }

    drugItems.push(buildAdviceDrugItemFromTemplateLine(line, catalog, params, rateCodeMap));
  }

  if (catalogMissingMessages.length > 0) {
    throw new OrderTemplateApplyError(catalogMissingMessages.join('；'));
  }

  if (stockIssues.length > 0) {
    const names = stockIssues.map((item) => `药品「${item.productName}」${item.detail}`).join('；');
    throw new OrderTemplateApplyError(`${names}，无法套用组套`, stockIssues);
  }

  const invalidIndex = drugItems.findIndex(
    (item) => !validateWesternEditLineItem(item, params.therapyTypeCode),
  );
  if (invalidIndex !== -1) {
    const badItem = drugItems[invalidIndex];
    const badLine = normalizedLines[invalidIndex];
    const name = resolveOrderTemplateApplyLineDisplayName(badLine, badItem, invalidIndex);
    const gap = resolveOrderTemplateApplyLineGap(badItem, params.therapyTypeCode);
    throw new OrderTemplateApplyError(
      gap ? `「${name}」${gap}，无法套用组套` : `「${name}」参数不完整，无法套用组套`,
    );
  }

  const draftLines = buildAdviceDraftLines(drugItems);
  const saveRes = await httpSaveInpatientDoctorStationAdviceDraftBatch({
    encounterId,
    patientId,
    lines: draftLines,
  });
  if (saveRes.success === false) {
    throw new OrderTemplateApplyError(String(saveRes.message ?? '').trim() || '保存医嘱草稿失败');
  }

  return { appliedLineCount: draftLines.length };
}

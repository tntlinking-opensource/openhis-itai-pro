import type { TerminologyOptionDto } from '#/api/doctor-station/advice.types';
import type { EncounterDiagnosisRowDto } from '#/api/doctor-station/diagnosis.types';

import {
  mapEncounterRowToDiagnosisItem,
  pickMainDiagnosisDisplayName,
  resolveEncounterDiagnosisIdFromEncounterRows,
} from '#/components/doctor-station/diagnosis/services/encounter-diagnosis-select';

import type { AdviceDrugItem, AdviceProductOption } from './advice.types';
import {
  defaultContractSelection,
  defaultMedicationRateCode,
  firstTerminologyCode,
  terminologyLabel,
} from './advice-format';
import {
  defaultTotalAmountUnitCode,
  doseConvertRatioSplitToDose,
  hydrateAdviceRowDoseFromBackend,
  resolveAdviceLineUnitPrice,
  roundMedicationQty,
  roundMedicationSplitQty,
  totalAmountSplitToSalesFactor,
  unitCodeByBandKind,
  unitNameByBandKind,
} from './medication-unit-bands';
import { preferredTotalUnitBandKindFromOrderCalcRule } from '#/utils/doctor-station/medication-order-total-calc';

/** 目录剂量正数解析（剂量单位）。 */
function parsePositiveCatalogDose(raw: null | number | string | undefined): number | undefined {
  if (raw === null || raw === undefined || String(raw).trim() === '') {
    return undefined;
  }
  const n = Number(raw);
  return Number.isFinite(n) && n > 0 ? n : undefined;
}

/** 编辑卡：新建行、选品回填、诊断映射、表单数值 */

export interface WesternProductSelectPatchOptions {
  /** 总量默认计量带；未传时按拆分属性推导（长期医嘱默认 SALES） */
  totalUnitDefaultKind?: 'PACKAGE' | 'SALES' | 'SPLIT';
}

/** 从目录选项提取医保等级（仅展示；无值时清空，避免沿用上一项目） */
export function pickCatalogChrgitmLvPatch(
  row: Pick<AdviceProductOption, 'chrgitmLv' | 'chrgitmLvText'>,
): Pick<AdviceDrugItem, 'chrgitmLv' | 'chrgitmLvText'> {
  const lvRaw = row.chrgitmLv;
  const hasLv = lvRaw !== null && lvRaw !== undefined && String(lvRaw).trim() !== '';
  const lvText = String(row.chrgitmLvText ?? '').trim();
  return {
    chrgitmLv: hasLv ? lvRaw : undefined,
    chrgitmLvText: lvText || undefined,
  };
}

/** 选品/回填：把目录库存字段落到编辑行，供药品信息行展示。 */
export function pickCatalogStockPatch(
  row: Pick<AdviceProductOption, 'availableQuantity' | 'availableQuantityText' | 'inventoryList'>,
): Pick<AdviceDrugItem, 'availableQuantity' | 'availableQuantityText' | 'inventoryList'> {
  const qtyRaw = row.availableQuantity;
  const hasQty = qtyRaw !== null && qtyRaw !== undefined && String(qtyRaw).trim() !== '';
  const text = String(row.availableQuantityText ?? '').trim();
  const inventoryList = Array.isArray(row.inventoryList) ? row.inventoryList : undefined;
  return {
    availableQuantity: hasQty ? qtyRaw : undefined,
    availableQuantityText: text || undefined,
    inventoryList,
  };
}

export interface CreateAdviceDrugItemContext {
  feeNatureOptions: TerminologyOptionDto[];
  medicationRateOptions: TerminologyOptionDto[];
  medicationRouteOptions: TerminologyOptionDto[];
}

export function createAdviceDrugItem(
  seed: Partial<AdviceDrugItem> | undefined,
  ctx: CreateAdviceDrugItemContext,
): AdviceDrugItem {
  const s = seed as Partial<AdviceDrugItem> | undefined;
  const freqSeed = seed?.frequency;
  const usageSeed = seed?.usage;
  const frequency =
    freqSeed !== undefined && String(freqSeed).trim() !== ''
      ? String(freqSeed)
      : defaultMedicationRateCode(ctx.medicationRateOptions, seed?.therapyEnum);
  const usage =
    usageSeed !== undefined && String(usageSeed).trim() !== ''
      ? String(usageSeed)
      : firstTerminologyCode(ctx.medicationRouteOptions);

  function numFromSeed(key: keyof AdviceDrugItem): number | undefined {
    if (s === undefined || !Object.prototype.hasOwnProperty.call(s, key)) {
      return undefined;
    }
    const v = s[key];
    if (v === undefined || v === null || v === '') return undefined;
    const x = Number(v);
    return Number.isFinite(x) ? x : undefined;
  }

  const contractFromSeed = String(seed?.contractId ?? '').trim();
  const feeFromSeed = String(seed?.feeNature ?? '').trim();
  let contractId = contractFromSeed;
  let feeNature = feeFromSeed;
  if (!contractId) {
    const def = defaultContractSelection(ctx.feeNatureOptions);
    contractId = def.contractId;
    feeNature = def.feeNature;
  } else if (!feeNature) {
    const label = terminologyLabel(ctx.feeNatureOptions, contractId);
    feeNature = label === '—' ? contractId : label;
  }

  return {
    orderType: String(seed?.orderType ?? '').trim(),
    selectedId: seed?.selectedId || '',
    diagnosis: seed?.diagnosis || '',
    contractId: contractId || undefined,
    feeNature,
    skinTest: seed?.skinTest || false,
    pharmacy: String(seed?.pharmacy ?? '').trim(),
    singleDose: numFromSeed('singleDose'),
    frequency,
    usage,
    speedCode: String(s?.speedCode ?? '').trim() || undefined,
    injectFlag: s?.injectFlag === true,
    medicationDays: numFromSeed('medicationDays'),
    totalAmount: numFromSeed('totalAmount'),
    serviceQuantity: numFromSeed('serviceQuantity'),
    selectedDrugName: String(s?.selectedDrugName ?? '').trim(),
    selectedDrugSpec: String(s?.selectedDrugSpec ?? '').trim(),
    selectedDrugPrice: s?.selectedDrugPrice ?? '',
    chrgitmLv: s?.chrgitmLv,
    chrgitmLvText: String(s?.chrgitmLvText ?? '').trim() || undefined,
    doseMainUnit: String(s?.doseMainUnit ?? '').trim(),
    doseSubUnit: String(s?.doseSubUnit ?? '').trim(),
    doseConvertRatio: numFromSeed('doseConvertRatio'),
    doseBandConvertK: (() => {
      const k = Number(s?.doseBandConvertK);
      return Number.isFinite(k) && k > 0 ? k : undefined;
    })(),
    totalAmountSplitToSalesK: (() => {
      const k = Number(s?.totalAmountSplitToSalesK);
      return Number.isFinite(k) && k > 0 ? k : undefined;
    })(),
    totalAmountUnit: String(s?.totalAmountUnit ?? '').trim(),
    expanded: true,
    tcmSpecialDecoction: s?.tcmSpecialDecoction ?? '',
    productTableName: (s?.productTableName ?? '').toString().trim() || undefined,
    sortNumber: (() => {
      const sn = s?.sortNumber;
      if (sn === undefined || sn === null) return undefined;
      const snNum = Number(sn);
      return Number.isFinite(snNum) && snNum > 0 ? Math.trunc(snNum) : undefined;
    })(),
    groupId: (() => {
      const g = String(s?.groupId ?? '').trim();
      return g !== '' ? g : undefined;
    })(),
    performOrgId: (() => {
      const x = String(s?.performOrgId ?? '').trim();
      return x !== '' ? x : undefined;
    })(),
    performOrgName: String(s?.performOrgName ?? '').trim() || undefined,
    therapyEnum: String(s?.therapyEnum ?? '').trim() || undefined,
    remark: String(s?.remark ?? '').trim() || undefined,
  };
}

export function buildTcmProductSelectPatch(row: AdviceProductOption): Partial<AdviceDrugItem> {
  const specMatch = row.spec.match(/(\d+(\.\d+)?)g/i);
  const doseFromSpec = specMatch ? Number(specMatch[1]) : Number.NaN;
  return {
    singleDose: Number.isFinite(doseFromSpec) ? doseFromSpec : 0,
    doseSubUnit: specMatch ? 'g' : '',
    totalAmount: 0,
    tcmSpecialDecoction: '',
  };
}

export function buildWesternProductSelectPatch(
  prevRow: AdviceDrugItem,
  row: AdviceProductOption,
  opts?: WesternProductSelectPatchOptions,
): Partial<AdviceDrugItem> {
  const patch: Partial<AdviceDrugItem> = {};
  const mc = row.methodCode?.trim();
  const rc = row.rateCode?.trim();
  if (mc) patch.usage = mc;
  // 成组行保留已有频次时由调用方覆盖；此处仅在无组内频次时写入目录默认
  if (rc) patch.frequency = rc;
  // 目录注射/输液标志：驱动编辑卡「滴速」显隐
  patch.injectFlag = row.injectFlag === true;
  // 皮试纯医生手选：选品/换品不跟药典预勾，默认不选
  patch.skinTest = false;
  const bands = row.unitBands;
  patch.unitBands = bands;
  const catalogRaw = row.catalogUnitPrice ?? row.price;
  if (catalogRaw !== undefined && catalogRaw !== null && String(catalogRaw).trim() !== '') {
    const cp = Number(catalogRaw);
    if (Number.isFinite(cp)) patch.catalogUnitPrice = cp;
  }
  const splitName = unitNameByBandKind(bands, 'SPLIT');
  const doseName = unitNameByBandKind(bands, 'DOSE');
  if (splitName) patch.doseMainUnit = splitName;
  if (doseName) patch.doseSubUnit = doseName;
  const ratioK = doseConvertRatioSplitToDose(bands);
  const curSdRaw = Number(prevRow.singleDose);
  const curDqRaw = Number(prevRow.doseConvertRatio);
  const curSd = Number.isFinite(curSdRaw) && curSdRaw > 0 ? curSdRaw : Number.NaN;
  const curDq = Number.isFinite(curDqRaw) && curDqRaw > 0 ? curDqRaw : Number.NaN;
  const catalogDose = parsePositiveCatalogDose(row.dose);
  const catalogMinUnit = parsePositiveCatalogDose(row.minUnit);
  const catalogMaxUnit = parsePositiveCatalogDose(row.maxUnit);
  patch.catalogDose = catalogDose;
  patch.catalogMinUnit = catalogMinUnit;
  patch.catalogMaxUnit = catalogMaxUnit;
  const prevSelectedId = String(prevRow.selectedId ?? '').trim();
  const nextSelectedId = String(row.id ?? '').trim();
  const productChanged = !prevSelectedId || prevSelectedId !== nextSelectedId;
  const hasExistingDose =
    (Number.isFinite(curSd) && curSd > 0) || (Number.isFinite(curDq) && curDq > 0);
  // 换品或无剂量时：优先带出目录默认单次剂量（剂量单位 → 双字段换算）
  if (catalogDose !== undefined && (productChanged || !hasExistingDose)) {
    Object.assign(
      patch,
      hydrateAdviceRowDoseFromBackend({
        dose: catalogDose,
        unitBands: bands,
      }),
    );
    patch.dosePresetKind = 'default';
  } else if (ratioK !== undefined && Number.isFinite(ratioK) && ratioK > 0) {
    patch.doseBandConvertK = ratioK;
    // 剂量单位是落库真源：两侧都有时优先保留剂量，再反算 6 位最小单位
    if (Number.isFinite(curDq) && curDq > 0) {
      patch.singleDose = roundMedicationSplitQty(curDq / ratioK);
      patch.doseConvertRatio = roundMedicationQty(curDq);
    } else if (Number.isFinite(curSd) && curSd > 0) {
      patch.doseConvertRatio = roundMedicationQty(curSd * ratioK);
    }
    if (productChanged) {
      patch.dosePresetKind = undefined;
    }
  } else {
    patch.doseBandConvertK = undefined;
    if (productChanged) {
      patch.dosePresetKind = undefined;
    }
  }
  const splitCode = unitCodeByBandKind(bands, 'SPLIT');
  const salesCode = unitCodeByBandKind(bands, 'SALES');
  const salesName = unitNameByBandKind(bands, 'SALES');
  const packageCode = unitCodeByBandKind(bands, 'PACKAGE');
  const packageName = unitNameByBandKind(bands, 'PACKAGE');
  patch.totalUnitSplitCode = splitCode;
  patch.totalUnitSplitName = splitName;
  patch.totalUnitSalesCode = salesCode;
  patch.totalUnitSalesName = salesName;
  patch.totalUnitPackageCode = packageCode;
  patch.totalUnitPackageName = packageName;
  const totalSk = totalAmountSplitToSalesFactor(bands);
  patch.totalAmountSplitToSalesK =
    totalSk !== undefined && Number.isFinite(totalSk) && totalSk > 0 ? totalSk : undefined;
  const partAttr = String(row.partAttributeEnum ?? '').trim();
  if (partAttr) patch.partAttributeEnum = partAttr;
  const defaultKind =
    opts?.totalUnitDefaultKind ?? preferredTotalUnitBandKindFromOrderCalcRule(partAttr);
  const totalUnit = defaultTotalAmountUnitCode(bands, defaultKind);
  patch.totalAmountUnit = totalUnit;
  const linePrice = resolveAdviceLineUnitPrice({
    bands,
    catalogUnitPrice: patch.catalogUnitPrice,
    totalAmountUnit: totalUnit,
  });
  if (linePrice !== undefined) {
    patch.selectedDrugPrice = linePrice;
  }
  Object.assign(patch, pickCatalogChrgitmLvPatch(row));
  Object.assign(patch, pickCatalogStockPatch(row));
  return patch;
}

export function parseOptionalNumberInput(value: unknown): number | undefined {
  if (value === null || value === undefined || value === '') return undefined;
  const v = Number(value);
  return Number.isFinite(v) ? v : undefined;
}

export function inferDoseBandConvertK(row: AdviceDrugItem): AdviceDrugItem {
  if (
    row.doseBandConvertK !== undefined &&
    Number.isFinite(row.doseBandConvertK) &&
    row.doseBandConvertK > 0
  ) {
    return row;
  }
  const sd = Number(row.singleDose);
  const dq = Number(row.doseConvertRatio);
  if (Number.isFinite(sd) && sd > 0 && Number.isFinite(dq) && dq >= 0) {
    const k = dq / sd;
    if (Number.isFinite(k) && k > 0) {
      return { ...row, doseBandConvertK: k };
    }
  }
  return row;
}

export {
  mapEncounterRowToDiagnosisItem,
  pickMainDiagnosisDisplayName,
  resolveEncounterDiagnosisIdFromEncounterRows,
};

export function resolveMedicationEncounterDiagnosisId(
  diagnosisName: string,
  encounterRows: EncounterDiagnosisRowDto[] = [],
): string | undefined {
  const name = String(diagnosisName ?? '').trim();
  if (name) {
    const fromEncounter = resolveEncounterDiagnosisIdFromEncounterRows(name, encounterRows);
    if (fromEncounter) return fromEncounter;
  }

  const mainName = pickMainDiagnosisDisplayName(encounterRows);
  if (mainName) {
    const mainFromEncounter = resolveEncounterDiagnosisIdFromEncounterRows(mainName, encounterRows);
    if (mainFromEncounter) return mainFromEncounter;
  }

  if (encounterRows.length === 1) {
    const only = String(encounterRows[0]?.encounterDiagnosisId ?? '').trim();
    if (only) return only;
  }
  return undefined;
}

/** 从编辑行解析合同主键（落库 contract_id）。 */
export function resolveMedicationContractId(
  item: Pick<AdviceDrugItem, 'contractId'>,
): string | undefined {
  const explicit = String(item.contractId ?? '').trim();
  return explicit || undefined;
}

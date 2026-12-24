import type { DoctorStationMedicationUnitBandDto } from '#/api/doctor-station/advice.types';

import { isPackageBoundOrderCalcRule } from '#/constants/domain/order-calc-rule';
import {
  convertProductUnitPriceBetweenBandKinds,
  PRODUCT_CATALOG_PRICE_SOURCE_BAND_KIND,
} from '#/utils/doctor-station/product-unit-band-price';
import {
  convertQtyBetweenUnitCodes,
  defaultTotalAmountUnitCode,
  findBandByUnitCode,
  resolveBandKindByUnitCode,
  roundMedicationDoseDisplayQty,
  roundMedicationQty,
  roundMedicationSplitQty,
  unitCodeByBandKind,
} from '#/utils/doctor-station/medication-unit-band-query';

/** 解析目录行上的多计量带（数组或 JSON 字符串） */
export function normalizeCatalogUnitBands(
  unitBands?: DoctorStationMedicationUnitBandDto[] | null,
  unitBandsJson?: null | string,
): DoctorStationMedicationUnitBandDto[] {
  if (Array.isArray(unitBands) && unitBands.length > 0) {
    return unitBands;
  }
  if (typeof unitBandsJson === 'string' && unitBandsJson.trim().length > 0) {
    try {
      const v = JSON.parse(unitBandsJson) as unknown;
      if (Array.isArray(v)) {
        return v as DoctorStationMedicationUnitBandDto[];
      }
    } catch {
      /* ignore */
    }
  }
  return [];
}

export function unitNameByBandKind(
  bands: DoctorStationMedicationUnitBandDto[] | undefined,
  kind: string,
): string {
  const k = kind.trim().toUpperCase();
  const hit = (bands ?? []).find(
    (b) =>
      String(b.bandKind ?? '')
        .trim()
        .toUpperCase() === k,
  );
  return String(hit?.unitName ?? '').trim();
}

export {
  convertQtyBetweenUnitCodes,
  defaultTotalAmountUnitCode,
  findBandByUnitCode,
  resolveBandKindByUnitCode,
  roundMedicationDoseDisplayQty,
  roundMedicationQty,
  roundMedicationSplitQty,
  unitCodeByBandKind,
};

export interface TotalUnitSelectOption {
  value: string;
  label: string;
}

function bandKindKeyOf(b: DoctorStationMedicationUnitBandDto): string {
  return String(b.bandKind ?? '')
    .trim()
    .toUpperCase();
}

/** 拆零基准数量 → 当前总量 unitCode 下数量（手工换算回落用）。 */
export function convertSplitQtyToTotalUnitCode(
  splitQty: number,
  targetUnitCode: string,
  bands: DoctorStationMedicationUnitBandDto[] | undefined,
): number {
  const splitCode = unitCodeByBandKind(bands, 'SPLIT');
  if (!splitCode) return roundMedicationQty(splitQty);
  const converted = convertQtyBetweenUnitCodes(splitQty, splitCode, targetUnitCode, bands);
  return converted === undefined ? roundMedicationQty(splitQty) : converted;
}

/**
 * 行单价：优先目标 unitCode 对应带的 unitPrice；否则目录价（默认 SALES 带）换算到该带。
 */
export function resolveAdviceLineUnitPrice(params: {
  bands: DoctorStationMedicationUnitBandDto[] | undefined;
  catalogUnitPrice?: null | number | string;
  totalAmountUnit: string;
}): number | undefined {
  const code = String(params.totalAmountUnit ?? '').trim();
  if (!code) return undefined;
  const bands = params.bands ?? [];
  const band = findBandByUnitCode(bands, code);
  const direct = band?.unitPrice;
  if (direct !== undefined && direct !== null && String(direct).trim() !== '') {
    const n = Number(direct);
    if (Number.isFinite(n)) return n;
  }
  const raw = params.catalogUnitPrice;
  if (raw === null || raw === undefined || String(raw).trim() === '') return undefined;
  const catalogPrice = Number(raw);
  if (!Number.isFinite(catalogPrice)) return undefined;
  if (bands.length === 0) return catalogPrice;
  const kind = band ? bandKindKeyOf(band) : undefined;
  if (!kind) return catalogPrice;
  const fromKind = PRODUCT_CATALOG_PRICE_SOURCE_BAND_KIND;
  if (kind === fromKind) return catalogPrice;
  const converted = convertProductUnitPriceBetweenBandKinds(catalogPrice, fromKind, kind, bands);
  return converted !== undefined && Number.isFinite(converted) ? converted : catalogPrice;
}

/**
 * 总量单位下拉：包装 PACKAGE、售卖 SALES、拆零 SPLIT（同 unitCode 去重）。
 * 包装类拆分属性（整包不拆等）不展示拆零单位；若无任何包装/售卖可选则回落拆零。
 */
export function totalUnitSelectOptions(item: {
  partAttributeEnum?: string;
  totalUnitPackageCode?: string;
  totalUnitPackageName?: string;
  totalUnitSalesCode?: string;
  totalUnitSalesName?: string;
  totalUnitSplitCode?: string;
  totalUnitSplitName?: string;
}): TotalUnitSelectOption[] {
  const seen = new Set<string>();
  const out: TotalUnitSelectOption[] = [];
  const push = (code: string, name: string) => {
    const c = String(code ?? '').trim();
    if (!c || seen.has(c)) return;
    seen.add(c);
    out.push({ value: c, label: String(name ?? '').trim() || c });
  };
  push(String(item.totalUnitPackageCode ?? ''), String(item.totalUnitPackageName ?? ''));
  push(String(item.totalUnitSalesCode ?? ''), String(item.totalUnitSalesName ?? ''));
  const hideSplit = isPackageBoundOrderCalcRule(item.partAttributeEnum) && out.length > 0;
  if (!hideSplit) {
    push(String(item.totalUnitSplitCode ?? ''), String(item.totalUnitSplitName ?? ''));
  }
  return out;
}

/** 总量存 `unitCode` 时，摘要/展示用名称 */
export function totalAmountUnitDisplayLabel(item: {
  totalAmountUnit: string;
  totalUnitPackageCode?: string;
  totalUnitPackageName?: string;
  totalUnitSalesCode?: string;
  totalUnitSalesName?: string;
  totalUnitSplitCode?: string;
  totalUnitSplitName?: string;
}): string {
  const c = String(item.totalAmountUnit || '').trim();
  if (!c) return '';
  const pc = String(item.totalUnitPackageCode ?? '').trim();
  const sc = String(item.totalUnitSalesCode ?? '').trim();
  const spc = String(item.totalUnitSplitCode ?? '').trim();
  if (pc && c === pc) return String(item.totalUnitPackageName ?? '').trim() || c;
  if (sc && c === sc) return String(item.totalUnitSalesName ?? '').trim() || c;
  if (spc && c === spc) return String(item.totalUnitSplitName ?? '').trim() || c;
  return c;
}

/**
 * 单次用量「拆零 = 换算 × 剂量」中的换算系数：剂量带 `ratioToSplit` / 拆零带 `ratioToSplit`。
 * 缺任一带或非正拆零比时返回 undefined。
 */
/** 草稿保存：单次剂量取 DOSE 带数值（右侧剂量单位，落库 6 位），单位取 DOSE unitCode。 */
export function resolveMedicationDraftDosePayload(item: {
  doseConvertRatio?: number;
  doseSubUnit?: string;
  singleDose?: number;
  unitBands?: DoctorStationMedicationUnitBandDto[];
}): { dose?: number; doseUnitCode?: string } {
  const doseUnitCode =
    unitCodeByBandKind(item.unitBands, 'DOSE') ||
    String(item.doseSubUnit ?? '').trim() ||
    undefined;

  const doseQtyRaw = Number(item.doseConvertRatio ?? Number.NaN);
  if (Number.isFinite(doseQtyRaw) && doseQtyRaw > 0) {
    return {
      dose: roundMedicationQty(doseQtyRaw),
      ...(doseUnitCode ? { doseUnitCode } : {}),
    };
  }

  const singleRaw = Number(item.singleDose ?? Number.NaN);
  const dose =
    Number.isFinite(singleRaw) && singleRaw > 0 ? roundMedicationQty(singleRaw) : undefined;
  const fallbackUnitCode = unitCodeByBandKind(item.unitBands, 'SPLIT') || doseUnitCode;
  return {
    ...(dose === undefined ? {} : { dose }),
    ...(fallbackUnitCode ? { doseUnitCode: fallbackUnitCode } : {}),
  };
}

/** 后端 dose（DOSE 带）→ 编辑行单次剂量双字段（计量 6 位；拆零换算最高 6 位）。 */
export function hydrateAdviceRowDoseFromBackend(params: {
  dose?: null | number | string;
  doseUnitCode?: null | string;
  doseUnitName?: null | string;
  unitBands?: DoctorStationMedicationUnitBandDto[];
}): {
  doseBandConvertK?: number;
  doseConvertRatio?: number;
  doseMainUnit: string;
  doseSubUnit: string;
  singleDose?: number;
} {
  const doseRaw = Number(params.dose);
  const doseQty = Number.isFinite(doseRaw) && doseRaw > 0 ? doseRaw : undefined;
  const bands = params.unitBands;
  const splitName = unitNameByBandKind(bands, 'SPLIT');
  const doseName = String(params.doseUnitName ?? '').trim() || unitNameByBandKind(bands, 'DOSE');
  const k = doseConvertRatioSplitToDose(bands);

  const base = {
    doseMainUnit: splitName,
    doseSubUnit: doseName,
    doseBandConvertK: k !== undefined && Number.isFinite(k) && k > 0 ? k : undefined,
    singleDose: undefined as number | undefined,
    doseConvertRatio: undefined as number | undefined,
  };

  if (doseQty === undefined) return base;

  if (k !== undefined && Number.isFinite(k) && k > 0) {
    return {
      ...base,
      doseConvertRatio: roundMedicationQty(doseQty),
      singleDose: roundMedicationSplitQty(doseQty / k),
    };
  }

  return {
    ...base,
    singleDose: roundMedicationSplitQty(doseQty),
    doseConvertRatio: roundMedicationQty(doseQty),
  };
}

export function doseConvertRatioSplitToDose(
  bands: DoctorStationMedicationUnitBandDto[] | undefined,
): number | undefined {
  const splitBand = (bands ?? []).find(
    (b) =>
      String(b.bandKind ?? '')
        .trim()
        .toUpperCase() === 'SPLIT',
  );
  const doseBand = (bands ?? []).find(
    (b) =>
      String(b.bandKind ?? '')
        .trim()
        .toUpperCase() === 'DOSE',
  );
  const sr = Number(splitBand?.ratioToSplit);
  const dr = Number(doseBand?.ratioToSplit);
  if (!Number.isFinite(sr) || !Number.isFinite(dr) || sr <= 0) {
    return undefined;
  }
  return dr / sr;
}

/**
 * 总量拆零(SPLIT)与售卖(SALES)换算：售卖数量 = 拆零数量 × k，k = split.ratioToSplit / sales.ratioToSplit。
 */
export function totalAmountSplitToSalesFactor(
  bands: DoctorStationMedicationUnitBandDto[] | undefined,
): number | undefined {
  const splitBand = (bands ?? []).find(
    (b) =>
      String(b.bandKind ?? '')
        .trim()
        .toUpperCase() === 'SPLIT',
  );
  const salesBand = (bands ?? []).find(
    (b) =>
      String(b.bandKind ?? '')
        .trim()
        .toUpperCase() === 'SALES',
  );
  const sr = Number(splitBand?.ratioToSplit);
  const br = Number(salesBand?.ratioToSplit);
  if (!Number.isFinite(sr) || !Number.isFinite(br) || sr <= 0 || br <= 0) {
    return undefined;
  }
  return sr / br;
}

/** 切换总量单位时换算数量；优先经拆零基准中转，避免盒↔片往返丢精度。 */
export function convertTotalAmountWhenUnitChanges(params: {
  bands?: DoctorStationMedicationUnitBandDto[] | undefined;
  currentAmount: number;
  newUnit: string;
  oldUnit: string;
  salesCode?: string;
  splitCode?: string;
  splitToSalesK?: number | undefined;
}): number | undefined {
  const ou = String(params.oldUnit ?? '').trim();
  const nu = String(params.newUnit ?? '').trim();
  if (!ou || !nu || ou === nu) return undefined;
  const amt = Number(params.currentAmount);
  if (!Number.isFinite(amt) || amt < 0) return undefined;

  if (params.bands?.length) {
    const splitCode =
      String(params.splitCode ?? '').trim() || unitCodeByBandKind(params.bands, 'SPLIT');
    if (splitCode && ou !== nu) {
      const viaSplit =
        ou === splitCode ? amt : convertQtyBetweenUnitCodes(amt, ou, splitCode, params.bands);
      if (viaSplit !== undefined) {
        const toTarget =
          nu === splitCode
            ? viaSplit
            : convertQtyBetweenUnitCodes(viaSplit, splitCode, nu, params.bands);
        if (toTarget !== undefined) return toTarget;
      }
    }
    const fromBands = convertQtyBetweenUnitCodes(amt, ou, nu, params.bands);
    if (fromBands !== undefined) return fromBands;
  }

  const sc = String(params.splitCode ?? '').trim();
  const sac = String(params.salesCode ?? '').trim();
  const k = params.splitToSalesK;
  if (k === undefined || !Number.isFinite(k) || k <= 0) return undefined;
  if (ou === sc && nu === sac) return roundMedicationQty(amt * k);
  if (ou === sac && nu === sc) return roundMedicationQty(amt / k);
  return undefined;
}

import type { DispenseInventoryPickOption, DispensePrescriptionLine } from '../components/types';

import type { MedicationDispenseInventoryDetailDto } from '#/api/outpatient-pharmacy-dispense/outpatient-pharmacy-dispense.types';

import {
  formatDispenseRemainingStockText,
  parseInventoryRemainingMinQty,
  type DispenseRemainingStockUnitContext,
} from './format-dispense-remaining-stock';
import { decodeInventoryPick, encodeInventoryPick } from './inventory-pick-codec';

/**
 * 仅保留发药单已锚定库房下的批号候选（禁止换发放药房）。
 *
 * @param inventoryList 接口候选库存明细
 * @param lockedLocationId 发放行 dispenseLocationId
 */
export function filterInventoryByLockedPharmacy(
  inventoryList: MedicationDispenseInventoryDetailDto[] | null | undefined,
  lockedLocationId: null | string | undefined,
): MedicationDispenseInventoryDetailDto[] {
  if (!Array.isArray(inventoryList) || inventoryList.length === 0) return [];
  const loc = String(lockedLocationId ?? '').trim();
  if (!loc) return [];
  // 只保留与发放行库房主键一致的批次
  return inventoryList.filter((inv) => String(inv.pharmacyOrganizationId ?? '').trim() === loc);
}

/**
 * 单条库存候选 → 剩余数量展示文案（最小单位换算）。
 *
 * @param inv 库房×批号库存行
 * @param unitCtx 发放行单位上下文
 */
export function formatInventoryLotRemainingText(
  inv: MedicationDispenseInventoryDetailDto,
  unitCtx: DispenseRemainingStockUnitContext,
): string {
  const minQty = parseInventoryRemainingMinQty(inv);
  return formatDispenseRemainingStockText(minQty, unitCtx);
}

/**
 * 批号下拉选项文案：批号 + 真实货位名（有才带）+ 剩余。
 * 无货位 / 「库房级」占位不拼进文案；药房已锁定不再展示库房名。
 *
 * @param inv 库存候选
 * @param unitCtx 单位上下文
 */
export function formatLotPickOptionLabel(
  inv: MedicationDispenseInventoryDetailDto,
  unitCtx: DispenseRemainingStockUnitContext,
): string {
  const lot = inv.lotNumber?.trim() || '未指定批号';
  const store = String(inv.locationStoreName ?? '').trim();
  const storePart =
    store && store !== '—' && store !== '库房级' && String(inv.locationStoreId ?? '').trim()
      ? ` / ${store}`
      : '';
  const remaining = formatInventoryLotRemainingText(inv, unitCtx);
  if (!remaining || remaining === '—') {
    return `批号 ${lot}${storePart}`;
  }
  return `批号 ${lot}${storePart}（剩余 ${remaining}）`;
}

/**
 * 锚定库房下批号选项（value 仍编码库房+批号，提交时库房以发放行为准）。
 *
 * @param inventoryList 已按库房过滤的候选
 * @param lockedLocationId 发放库房
 * @param unitCtx 单位上下文
 */
export function buildLockedPharmacyLotPickOptions(
  inventoryList: MedicationDispenseInventoryDetailDto[],
  lockedLocationId: string,
  unitCtx: DispenseRemainingStockUnitContext,
): DispenseInventoryPickOption[] {
  const loc = lockedLocationId.trim();
  if (!loc || inventoryList.length === 0) return [];
  // 逐批生成可选批号
  return inventoryList.map((inv) => {
    const remainingStockText = formatInventoryLotRemainingText(inv, unitCtx);
    return {
      value: encodeInventoryPick({
        pharmacyOrganizationId: loc,
        locationStoreId: inv.locationStoreId,
        lotNumber: inv.lotNumber,
      }),
      label: formatLotPickOptionLabel(inv, unitCtx),
      remainingStockText,
      lotNumber: inv.lotNumber?.trim() || undefined,
    };
  });
}

/**
 * 按当前选中项解析剩余库存展示；无选中时回落行上默认文案。
 *
 * @param options 批号选项
 * @param pickValue 当前选中编码
 * @param fallback 行默认剩余文案
 */
export function resolveRemainingStockTextByPick(
  options: DispenseInventoryPickOption[] | undefined,
  pickValue: string | undefined,
  fallback: string | undefined,
): string {
  if (pickValue && options?.length) {
    const hit = options.find((o) => o.value === pickValue);
    if (hit?.remainingStockText?.trim()) {
      return hit.remainingStockText;
    }
  }
  return fallback?.trim() || '—';
}

/**
 * 批号下拉当前值是否仍落在候选内（编码含货位时，空货位过滤后易失配）。
 *
 * @param options 当前批号选项
 * @param pickValue inventoryPick 编码
 */
export function isInventoryPickInOptions(
  options: DispenseInventoryPickOption[] | undefined,
  pickValue: string | undefined,
): boolean {
  const pick = String(pickValue ?? '').trim();
  if (!pick || !options?.length) return false;
  return options.some((o) => o.value === pick);
}

/**
 * ElSelect 绑定值：仅当编码仍在选项内才回传，避免失配时把 JSON 原文搂到界面。
 *
 * @param options 当前批号选项
 * @param pickValue inventoryPick 编码
 */
export function resolveInventoryPickSelectValue(
  options: DispenseInventoryPickOption[] | undefined,
  pickValue: string | undefined,
): string | undefined {
  return isInventoryPickInOptions(options, pickValue) ? String(pickValue).trim() : undefined;
}

/**
 * 按行上下文解析批号下拉。
 *
 * <p>有货位能力：下拉=本库全部批号×货位（不按当前货位收窄）；
 * 无货位能力：回落行上静态选项。默认回显由 FIFO 货位/批号承担，不靠下拉过滤。</p>
 *
 * @param line 处方明细
 * @param _selectedStoreId 保留兼容；批号下拉不再按货位收窄
 */
export function resolveLotPickOptionsForDispenseLine(
  line: Pick<
    DispensePrescriptionLine,
  | 'dispenseLocationId'
  | 'inventoryCandidates'
  | 'inventoryPickOptions'
  | 'locationStorePickEnabled'
  | 'packageSplitRatioText'
  | 'packageUnitCode'
  | 'packageUnitRatio'
  | 'splitUnitCode'
  | 'unitCode'
  | 'unitText'
  | 'doseUnitCode'
  | 'doseUnitText'
  >,
  _selectedStoreId?: string | undefined,
): DispenseInventoryPickOption[] {
  if (line.locationStorePickEnabled) {
    const lockedLocationId = String(line.dispenseLocationId ?? '').trim();
    if (!lockedLocationId) {
      return [];
    }
    // 下拉：本库全部批号及货位（选项文案有货位才带名）
    const lockedInv = filterInventoryByLockedPharmacy(line.inventoryCandidates, lockedLocationId);
    const unitCtx = {
      unitCode: line.unitCode,
      unitText: line.unitText,
      packageUnitCode: line.packageUnitCode,
      packageUnitRatio: line.packageUnitRatio,
      packageSplitRatioText: line.packageSplitRatioText,
      splitUnitCode: line.splitUnitCode,
      doseUnitCode: line.doseUnitCode,
      doseUnitText: line.doseUnitText,
    };
    return buildLockedPharmacyLotPickOptions(lockedInv, lockedLocationId, unitCtx);
  }
  return line.inventoryPickOptions ?? [];
}

/**
 * 默认选中：对齐开药 FIFO 批号+货位；无精确命中再回落同批任意货位 / 首项。
 *
 * @param options 本库批号选项
 * @param fifoLotNumber 发放行 FIFO 批号
 * @param fifoLocationStoreId 发放行 FIFO 货位（可空）
 */
export function resolveFifoInventoryPickValue(
  options: DispenseInventoryPickOption[] | undefined,
  fifoLotNumber: null | string | undefined,
  fifoLocationStoreId?: null | string | undefined,
): string | undefined {
  if (!options?.length) return undefined;
  const lotRaw = String(fifoLotNumber ?? '').trim();
  const lot = lotRaw && lotRaw !== '—' ? lotRaw : '';
  const storeId = String(fifoLocationStoreId ?? '').trim();
  if (lot) {
    let lotOnlyFallback: string | undefined;
    for (const opt of options) {
      try {
        const decoded = decodeInventoryPick(opt.value);
        if ((decoded.lotNumber ?? '') !== lot) continue;
        const optStore = String(decoded.locationStoreId ?? '').trim();
        if (storeId) {
          if (optStore === storeId) return opt.value;
          if (!lotOnlyFallback) lotOnlyFallback = opt.value;
        } else if (!optStore) {
          // FIFO 无货位：优先挂库房级行
          return opt.value;
        } else if (!lotOnlyFallback) {
          lotOnlyFallback = opt.value;
        }
      } catch {
        /* 非法编码跳过 */
      }
    }
    if (lotOnlyFallback) return lotOnlyFallback;
  }
  return options[0]?.value;
}

/**
 * 按选中项解析批号展示；无选中时回落行上 batchNo。
 * 选项为空时仍尝试解码 pick，避免货位过滤后只剩编码却把 JSON 当批号展示。
 *
 * @param options 批号选项
 * @param pickValue 当前选中编码
 * @param fallbackBatchNo 行默认批号
 */
export function resolveBatchNoByPick(
  options: DispenseInventoryPickOption[] | undefined,
  pickValue: string | undefined,
  fallbackBatchNo: string | undefined,
): string {
  const pick = String(pickValue ?? '').trim();
  if (pick) {
    if (options?.length) {
      const hit = options.find((o) => o.value === pick);
      if (hit?.lotNumber?.trim()) {
        return hit.lotNumber.trim();
      }
    }
    try {
      const decoded = decodeInventoryPick(pick);
      if (decoded.lotNumber?.trim()) {
        return decoded.lotNumber.trim();
      }
    } catch {
      /* 非法编码回落 */
    }
  }
  const fb = (fallbackBatchNo ?? '').trim();
  return fb || '—';
}

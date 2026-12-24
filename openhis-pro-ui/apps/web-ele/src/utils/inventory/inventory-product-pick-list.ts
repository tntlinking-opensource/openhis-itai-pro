/**
 * 库房/药房/科室「库存批号行」选品下拉：表格列与接口字段 1:1，禁止「A 为空取 B」式回退。
 * 行键为 `inventoryItemId`（品+批+货位级展开）；**须展示 `lotNumber`（批号）与 `locationStoreName`（货位）**。
 * 库存数量列：接口 `availableQuantity` 为 SPLIT 基准，展示按包装倍数换算（同码多带冲突时优先 PACKAGE，见 inbound-product-unit-bands）。
 */

import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  normalizeInboundProductUnitBands,
  resolveWarehouseOpQtyUnitFromSplit,
} from '#/utils/inventory/inbound-product-unit-bands';
import { sanitizeInvDocStoreDisplayName } from '#/utils/inventory/inv-doc-line-location-store';

export const INVENTORY_PRODUCT_PICK_TABLE_COLUMNS = [
  { prop: 'productBusNo', label: '项目编码', width: 140 },
  { prop: 'productName', label: '项目名称', width: 180 },
  { prop: 'specification', label: '规格', width: 120 },
  { prop: 'lotNumber', label: '批号', width: 120 },
  { prop: 'locationStoreName', label: '货位', width: 120 },
  { prop: 'expirationDate', label: '有效期', width: 120 },
  { prop: 'stockAvailableDisplay', label: '库存数量', width: 112 },
  { prop: 'manufacturer', label: '厂家/产地', width: 180 },
  { prop: 'purchaseUnitPrice', label: '进货价', width: 96 },
  { prop: 'retailPrice', label: '零售价', width: 96 },
  { prop: 'stockUnitName', label: '单位', width: 96 },
  { prop: 'approvalNumber', label: '批准文号', width: 140 },
] as const;

interface UnitBandLike {
  bandKind?: string;
  unitName?: string;
}

/** 从 unitBands 中取指定 bandKind 的 unitName（仅此字段，不回落到其他带或 unitCode）。 */
export function unitBandNameByKind(unitBands: unknown, bandKind: string): string {
  if (!Array.isArray(unitBands)) return '';
  const target = bandKind.trim().toUpperCase();
  for (const raw of unitBands) {
    const b = raw as UnitBandLike;
    if (String(b.bandKind ?? '').toUpperCase() !== target) continue;
    if (b.unitName === undefined || b.unitName === null) return '';
    return String(b.unitName);
  }
  return '';
}

export function inventoryPickNumberField(pick: Record<string, unknown>, key: string): number {
  const n = Number(pick[key]);
  return Number.isFinite(n) ? n : 0;
}

/**
 * 解析选品行货位主键：locationStoreId → source → purpose（现所在侧单据）。
 *
 * @param r 选品接口原行
 */
export function resolveInventoryPickLocationStoreId(
  r: Record<string, unknown>,
): string | undefined {
  return (
    preserveApiIdForRequest(r.locationStoreId) ??
    preserveApiIdForRequest(r.sourceLocationStoreId) ??
    preserveApiIdForRequest(r.purposeLocationStoreId) ??
    undefined
  );
}

/**
 * 选品列表行：保留接口原字段，仅补充下拉表格展示列与 SelectTable 的 value-key（inventoryItemId）。
 * 货位列：接口名优先；无 id/无名时空串（填了回显，没填空着）。
 */
export function mapInventoryProductPickListRow(
  r: Record<string, unknown>,
): Record<string, unknown> {
  const inventoryItemId = r.inventoryItemId;
  const id =
    inventoryItemId === undefined || inventoryItemId === null ? '' : String(inventoryItemId);

  const bands = normalizeInboundProductUnitBands(r.unitBands);
  const splitAvail = inventoryPickNumberField(r, 'availableQuantity');
  const legacyRatio = r.packageUnitRatio ?? r.stockUnitRatio;
  // 包装/库存带有小数时下拉改显最小单位（如 0.75 盒 → 6 支）；最小单位小数原样保留
  const opQtyUnit = resolveWarehouseOpQtyUnitFromSplit(splitAvail, bands, legacyRatio);
  const stockQty = opQtyUnit.displayQty;
  const stockUnit =
    opQtyUnit.unitName ||
    unitBandNameByKind(r.unitBands, 'STOCK') ||
    unitBandNameByKind(r.unitBands, 'PACKAGE');
  const stockAvailableDisplay = stockUnit !== '' ? `${stockQty} ${stockUnit}` : String(stockQty);

  const productBusNo =
    inventoryPickStringField(r, 'productBusNo') || inventoryPickStringField(r, 'busNo');

  // 有效期展示：截取日期部分，便于选品表与回填一致
  const expirationRaw = r.expirationDate ?? r.endTime;
  let expirationDate = r.expirationDate;
  if (
    expirationRaw !== undefined &&
    expirationRaw !== null &&
    String(expirationRaw).trim() !== ''
  ) {
    const s = String(expirationRaw).trim();
    if (s.includes('T')) {
      expirationDate = s.split('T')[0] ?? s;
    } else if (s.includes(' ')) {
      expirationDate = s.split(' ')[0] ?? s;
    } else {
      expirationDate = s;
    }
  }

  // 货位：统一 locationStoreId + 展示名；未填空着，洗掉「库房级」占位
  const locationStoreId = resolveInventoryPickLocationStoreId(r);
  const locationStoreName = locationStoreId
    ? sanitizeInvDocStoreDisplayName(inventoryPickStringField(r, 'locationStoreName'))
    : '';

  return {
    ...r,
    ...(productBusNo ? { productBusNo } : {}),
    ...(expirationDate !== undefined && expirationDate !== null && expirationDate !== ''
      ? { expirationDate }
      : {}),
    id,
    ...(locationStoreId ? { locationStoreId, sourceLocationStoreId: locationStoreId } : {}),
    locationStoreName,
    packageUnitName: unitBandNameByKind(r.unitBands, 'PACKAGE'),
    splitUnitName: unitBandNameByKind(r.unitBands, 'SPLIT'),
    stockUnitName: stockUnit,
    stockAvailableQty: stockQty,
    stockAvailableDisplay,
  };
}

/**
 * 选品行可用库存（SPLIT 基准）→ 库房操作展示数量。
 * 与下拉「库存数量」列同源：不满整包装时为最小单位数量。
 */
export function inventoryPickAvailableQtyAsStockDisplay(pick: Record<string, unknown>): number {
  const bands = normalizeInboundProductUnitBands(pick.unitBands);
  const splitAvail = inventoryPickNumberField(pick, 'availableQuantity');
  const legacyRatio = pick.packageUnitRatio ?? pick.stockUnitRatio;
  return resolveWarehouseOpQtyUnitFromSplit(splitAvail, bands, legacyRatio).displayQty;
}

/**
 * 选品行可用库存 → 操作计量带 + 展示数量（盘点/出库等回填单位下拉与数量）。
 *
 * @param pick 选品行（含 availableQuantity / unitBands）
 */
export function inventoryPickAvailableQtyUnitForOp(pick: Record<string, unknown>): {
  bandKind: string;
  displayQty: number;
  unitCode: string;
  unitName: string;
} {
  const bands = normalizeInboundProductUnitBands(pick.unitBands);
  const splitAvail = inventoryPickNumberField(pick, 'availableQuantity');
  const legacyRatio = pick.packageUnitRatio ?? pick.stockUnitRatio;
  return resolveWarehouseOpQtyUnitFromSplit(splitAvail, bands, legacyRatio);
}

export function inventoryPickStringField(pick: Record<string, unknown>, key: string): string {
  const v = pick[key];
  if (v === undefined || v === null) return '';
  return String(v).trim();
}

/** 选品格展示：仅用 productName + inventoryItemId。 */
export function inventoryPickMedicineCell(
  pick: Record<string, unknown>,
): { id?: number | string; name: string } | undefined {
  const name = inventoryPickStringField(pick, 'productName');
  const idRaw = pick.inventoryItemId;
  const id = idRaw === undefined || idRaw === null ? undefined : (idRaw as number | string);
  if (!name && id === undefined) return undefined;
  return { id, name };
}

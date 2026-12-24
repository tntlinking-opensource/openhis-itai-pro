/**
 * 收费折扣配置 — POST /api/app/chargeDiscountConfig/<method>
 *
 * 套餐 + 四种方案；编辑=停用旧行后新增；无删除。
 */
import type { ApiOptionItem, PageParams } from '#/types/api-response';

import { publicRequestClient } from '#/api/request';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

/** 配置状态 code（仅 ACTIVE 参与使用） */
export const CHARGE_DISCOUNT_STATUS = {
  ACTIVE: 'ACTIVE',
  INACTIVE: 'INACTIVE',
} as const;

export type ChargeDiscountStatusCode =
  (typeof CHARGE_DISCOUNT_STATUS)[keyof typeof CHARGE_DISCOUNT_STATUS];

/** 套餐方案 code */
export const CHARGE_DISCOUNT_SCHEME = {
  FIXED_RATE: 'FIXED_RATE',
  FREE_RATE: 'FREE_RATE',
  FIXED_AMOUNT: 'FIXED_AMOUNT',
  FREE_AMOUNT: 'FREE_AMOUNT',
} as const;

export type ChargeDiscountSchemeCode =
  (typeof CHARGE_DISCOUNT_SCHEME)[keyof typeof CHARGE_DISCOUNT_SCHEME];

/** 选品检索模式（仅 UI，不落库） */
export const DISCOUNT_CATALOG_SEARCH_MODE = {
  CATEGORY: 'CATEGORY',
  ITEM: 'ITEM',
} as const;

export type DiscountCatalogSearchMode =
  (typeof DISCOUNT_CATALOG_SEARCH_MODE)[keyof typeof DISCOUNT_CATALOG_SEARCH_MODE];

/** 行形态（仅 UI：大类行 / 单项行） */
export type DiscountRowShape = 'CATEGORY' | 'PRODUCT';

export interface ChargeDiscountConfigItem {
  id?: string;
  busNo?: string;
  packageName?: string;
  schemeEnum?: string;
  schemeEnumText?: string;
  productTable?: string;
  productTableName?: string;
  categoryCode?: null | string;
  categoryName?: null | string;
  productId?: null | string;
  productName?: null | string;
  discountRate?: null | number | string;
  discountAmount?: null | number | string;
  statusEnum?: string;
  statusEnumText?: string;
  remark?: null | string;
  orgId?: null | string;
}

export interface ChargeDiscountConfigPageInit {
  productTableOptions?: ApiOptionItem[];
  statusOptions?: ApiOptionItem[];
  schemeOptions?: ApiOptionItem[];
}

export interface PageChargeDiscountConfigsParams extends PageParams {
  packageName?: string;
  schemeEnum?: string;
  productTable?: string;
  statusEnum?: string;
  keyword?: string;
}

export interface CreateChargeDiscountConfigParams {
  packageName: string;
  schemeEnum: ChargeDiscountSchemeCode | string;
  productTable: string;
  categoryCode?: null | string;
  /** 雪花主键以 string 提交 */
  productId?: null | string;
  /** 仅固定折扣；有值须 (0,1] */
  discountRate?: null | number;
  /** 仅固定金额；有值须 &gt;0 */
  discountAmount?: null | number;
  remark?: null | string;
}

export interface ModifyChargeDiscountConfigParams extends CreateChargeDiscountConfigParams {
  id: string;
}

export interface DiscountCatalogOption {
  id?: string;
  value?: string;
  label?: string;
  name?: string;
  busNo?: string;
  /** 规格/型号 */
  specText?: string;
  packageUnitCode?: string;
  packageUnitText?: string;
  /** 包装单位售价（SALE） */
  packageUnitPrice?: null | number | string;
  /** 大类模式下：本院目录挂项数 */
  itemCount?: number;
}

export interface SearchDiscountCatalogOptionsParams extends PageParams {
  productTable: string;
  searchMode: DiscountCatalogSearchMode;
  keyword?: string;
}

/** 整包范围一行 */
export interface ChargeDiscountPackageScopeParams {
  productTable: string;
  categoryCode?: null | string;
  productId?: null | string;
}

/** 整包保存入参 */
export interface SaveChargeDiscountPackageParams {
  packageName: string;
  /** 编辑必传：仅用于停用旧包；新建行由后端发新编号，不复用 */
  busNo?: null | string;
  schemeEnum: ChargeDiscountSchemeCode | string;
  discountRate?: null | number;
  discountAmount?: null | number;
  remark?: null | string;
  /** true=编辑：按旧 busNo 停用 ACTIVE 后以新号重建 */
  replaceExisting?: boolean;
  scopes: ChargeDiscountPackageScopeParams[];
}

/** 套餐聚合列表/详情 */
export interface ChargeDiscountPackageDetail {
  packageName?: string;
  /** 列表「编号」：套餐 busNo */
  busNo?: string;
  /** 套餐内首行 id（辅助） */
  packageId?: string;
  schemeEnum?: string;
  schemeEnumText?: string;
  discountRate?: null | number | string;
  discountAmount?: null | number | string;
  statusEnum?: string;
  statusEnumText?: string;
  remark?: null | string;
  lineCount?: number;
  scopeSummary?: string;
  lines?: ChargeDiscountConfigItem[];
}

/** 判断配置是否为有效态 */
export function isChargeDiscountConfigActive(statusEnum: null | string | undefined): boolean {
  return String(statusEnum ?? '').trim() === CHARGE_DISCOUNT_STATUS.ACTIVE;
}

/** 是否固定折扣方案 */
export function isFixedRateScheme(scheme: null | string | undefined): boolean {
  return String(scheme ?? '').trim() === CHARGE_DISCOUNT_SCHEME.FIXED_RATE;
}

/** 是否固定金额方案 */
export function isFixedAmountScheme(scheme: null | string | undefined): boolean {
  return String(scheme ?? '').trim() === CHARGE_DISCOUNT_SCHEME.FIXED_AMOUNT;
}

/** 是否自由类方案（折率/金额均由款员填） */
export function isFreeScheme(scheme: null | string | undefined): boolean {
  const code = String(scheme ?? '').trim();
  return (
    code === CHARGE_DISCOUNT_SCHEME.FREE_RATE || code === CHARGE_DISCOUNT_SCHEME.FREE_AMOUNT
  );
}

/** 由列表行推断 UI 行形态 */
export function resolveDiscountRowShape(
  row: Pick<ChargeDiscountConfigItem, 'categoryCode' | 'productId'>,
): DiscountRowShape {
  const productId = preserveApiIdForRequest(row.productId);
  if (productId) {
    return 'PRODUCT';
  }
  return 'CATEGORY';
}

/** 折扣率 → 折（0.85 → 8.5）；非法返回 null */
export function discountRateToZhe(rate: null | number | string | undefined): null | number {
  if (rate === null || rate === undefined || rate === '') {
    return null;
  }
  const n = Number(rate);
  if (!Number.isFinite(n) || n <= 0 || n > 1) {
    return null;
  }
  // 保留一位小数，与「8.5折」录入对齐
  return Math.round(n * 1000) / 100;
}

/** 折 → 折扣率（8.5 / 「8.5折」 → 0.85）；非法返回 null */
export function zheToDiscountRate(zhe: null | number | string | undefined): null | number {
  if (zhe === null || zhe === undefined || zhe === '') {
    return null;
  }
  const n = Number(normalizeZheInput(zhe));
  if (!Number.isFinite(n) || n <= 0 || n > 10) {
    return null;
  }
  return Math.round(n * 1000) / 10000;
}

/**
 * 把下拉/手输文案收成纯折值：去掉「折」和空白。
 *
 * @param zhe 下拉 value 或手输「9折」
 */
export function normalizeZheInput(zhe: number | string): string {
  return String(zhe)
    .trim()
    .replace(/折\s*$/u, '')
    .trim();
}

/** 折扣率展示：空=—；有值展示「x折」 */
export function formatDiscountRateDisplay(rate: null | number | string | undefined): string {
  if (rate === null || rate === undefined || rate === '') {
    return '—';
  }
  const zhe = discountRateToZhe(rate);
  if (zhe === null) {
    return String(rate);
  }
  const text = Number.isInteger(zhe) ? String(zhe) : zhe.toFixed(1).replace(/\.0$/, '');
  return `${text}折`;
}

/** 方案优惠值展示：固定折/固定额有值，自由类显示「款员定」 */
export function formatSchemeValueDisplay(
  row: Pick<
    ChargeDiscountConfigItem,
    'schemeEnum' | 'discountRate' | 'discountAmount'
  >,
): string {
  if (isFixedRateScheme(row.schemeEnum)) {
    return formatDiscountRateDisplay(row.discountRate);
  }
  if (isFixedAmountScheme(row.schemeEnum)) {
    if (row.discountAmount === null || row.discountAmount === undefined || row.discountAmount === '') {
      return '—';
    }
    return `¥${Number(row.discountAmount).toFixed(2)}`;
  }
  return '款员定';
}

export async function loadChargeDiscountConfigPageInitApi() {
  return publicRequestClient.post<ChargeDiscountConfigPageInit>(
    '/chargeDiscountConfig/loadChargeDiscountConfigPageInit',
    {},
  );
}

export async function pageChargeDiscountConfigsApi(params: PageChargeDiscountConfigsParams) {
  return publicRequestClient.post<unknown>(
    '/chargeDiscountConfig/pageChargeDiscountConfigs',
    params,
  );
}

export async function createChargeDiscountConfigApi(params: CreateChargeDiscountConfigParams) {
  return publicRequestClient.post<{ id?: string }>(
    '/chargeDiscountConfig/createChargeDiscountConfig',
    {
      packageName: params.packageName,
      schemeEnum: params.schemeEnum,
      productTable: params.productTable,
      categoryCode: params.categoryCode ?? null,
      productId: preserveApiIdForRequest(params.productId) ?? null,
      discountRate: params.discountRate ?? null,
      discountAmount: params.discountAmount ?? null,
      remark: params.remark ?? null,
    },
  );
}

export async function modifyChargeDiscountConfigApi(params: ModifyChargeDiscountConfigParams) {
  return publicRequestClient.post<{ id?: string }>('/chargeDiscountConfig/modifyChargeDiscountConfig', {
    id: preserveApiIdForRequest(params.id),
    packageName: params.packageName,
    schemeEnum: params.schemeEnum,
    productTable: params.productTable,
    categoryCode: params.categoryCode ?? null,
    productId: preserveApiIdForRequest(params.productId) ?? null,
    discountRate: params.discountRate ?? null,
    discountAmount: params.discountAmount ?? null,
    remark: params.remark ?? null,
  });
}

export async function changeChargeDiscountConfigStatusApi(params: {
  id: string;
  statusEnum: ChargeDiscountStatusCode;
}) {
  return publicRequestClient.post<void>('/chargeDiscountConfig/changeChargeDiscountConfigStatus', {
    id: preserveApiIdForRequest(params.id),
    statusEnum: params.statusEnum,
  });
}

export async function searchDiscountCatalogOptionsApi(params: SearchDiscountCatalogOptionsParams) {
  return publicRequestClient.post<unknown>(
    '/chargeDiscountConfig/searchDiscountCatalogOptions',
    params,
  );
}

/** 整包保存（多选范围一次落多行） */
export async function saveChargeDiscountPackageApi(params: SaveChargeDiscountPackageParams) {
  return publicRequestClient.post<{ ids?: string[]; packageName?: string }>(
    '/chargeDiscountConfig/saveChargeDiscountPackage',
    {
      packageName: params.packageName,
      busNo: params.busNo?.trim() || null,
      schemeEnum: params.schemeEnum,
      discountRate: params.discountRate ?? null,
      discountAmount: params.discountAmount ?? null,
      remark: params.remark ?? null,
      replaceExisting: params.replaceExisting ?? false,
      scopes: (params.scopes ?? []).map((scope) => ({
        productTable: scope.productTable,
        categoryCode: scope.categoryCode ?? null,
        productId: preserveApiIdForRequest(scope.productId) ?? null,
      })),
    },
  );
}

/** 按套餐编号加载整包（编辑回填） */
export async function getChargeDiscountPackageApi(params: {
  busNo: string;
  statusEnum?: string;
}) {
  return publicRequestClient.post<ChargeDiscountPackageDetail>(
    '/chargeDiscountConfig/getChargeDiscountPackage',
    {
      busNo: params.busNo.trim(),
      statusEnum: params.statusEnum,
    },
  );
}

/** 分页查询套餐聚合列表 */
export async function pageChargeDiscountPackagesApi(params: PageChargeDiscountConfigsParams) {
  return publicRequestClient.post<unknown>(
    '/chargeDiscountConfig/pageChargeDiscountPackages',
    params,
  );
}

/** 停用整包（按编号） */
export async function deactivateChargeDiscountPackageApi(params: { busNo: string }) {
  return publicRequestClient.post<void>('/chargeDiscountConfig/deactivateChargeDiscountPackage', {
    busNo: params.busNo.trim(),
  });
}

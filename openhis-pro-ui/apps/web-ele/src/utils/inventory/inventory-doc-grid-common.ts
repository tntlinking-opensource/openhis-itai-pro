import type { VxeGridPropTypes, VxeGridProps } from '#/adapter/vxe-table';

import { nextTick } from 'vue';

import type { useInventoryDocGridEdit } from '#/composables/use-inventory-doc-grid-edit';
import {
  applyWarehouseNonInboundBandKindToRow,
  findInboundUnitBandByKind,
  hydrateWarehouseDetailQtyFromPersisted,
  hydrateWarehouseSupplyLineQtyForGrid,
  inboundUnitBandNameByKind,
  inboundUnitBandSelectOptions,
  isWholeWarehouseOpDisplayQty,
  normalizeInboundProductUnitBands,
  resolveWarehouseOpBandAfterConvert,
  resolveWarehouseOpQtyUnitFromSplit,
  type InboundProductUnitBand,
  warehouseNonInboundDefaultBandKind,
} from '#/utils/inventory/inbound-product-unit-bands';
import {
  inventoryPickNumberField,
  inventoryPickStringField,
} from '#/utils/inventory/inventory-product-pick-list';
import {
  applyInventoryRowCategoryCode,
  resolveInventoryRowCategoryCode,
} from '#/utils/inventory/inventory-qty-unit-display';

export { applyInventoryRowCategoryCode } from '#/utils/inventory/inventory-qty-unit-display';

/** 选品可选数字字段：缺省/空串 → undefined（区分 inventoryPickNumberField 缺省回 0）。 */
function readPickOptionalNumber(pick: Record<string, unknown>, key: string): number | undefined {
  const raw = pick[key];
  if (raw === undefined || raw === null || String(raw).trim() === '') {
    return undefined;
  }
  const n = Number(raw);
  return Number.isFinite(n) ? n : undefined;
}

/**
 * 选品顶栏包装进价：显式非 0 → purchaseUnitPrice → purchasePrice → 显式 0。
 * 兼容调用方把 `inventoryPickNumberField`（缺省 0）当入参，避免挡住三位的 purchasePrice。
 */
export function resolveInventoryPickPackagePurchasePrice(
  pick: Record<string, unknown>,
  explicit?: null | number,
): number | undefined {
  if (explicit !== undefined && explicit !== null && Number.isFinite(Number(explicit))) {
    const n = Number(explicit);
    if (n !== 0) {
      return n;
    }
  }
  const fromUnit = readPickOptionalNumber(pick, 'purchaseUnitPrice');
  if (fromUnit !== undefined) {
    return fromUnit;
  }
  const fromPurchase = readPickOptionalNumber(pick, 'purchasePrice');
  if (fromPurchase !== undefined) {
    return fromPurchase;
  }
  if (explicit !== undefined && explicit !== null && Number.isFinite(Number(explicit))) {
    return Number(explicit);
  }
  return undefined;
}

/**
 * 单头表单栅格（对齐进货单/订货单金标准）。
 * 常见 5 字段（单据号/库位/经手人/项目类型/制单时间）宽屏一行铺满，避免末字段孤行留白。
 */
export const INV_DOC_HEAD_FORM_GRID_CLASS =
  'grid grid-cols-1 gap-x-4 gap-y-2 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-5';

/** 单头 6 字段（如调拨：源+目的）宽屏一行。 */
export const INV_DOC_HEAD_FORM_GRID_CLASS_6 =
  'grid grid-cols-1 gap-x-4 gap-y-2 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6';

/** 单头区：与明细仅靠父级 gap，禁止再叠 mb/mt。 */
export const INV_DOC_HEAD_SECTION_CLASS = 'inv-doc-head-section shrink-0 pb-2';

/** 明细行是否已绑定后端项目主键（选品完成） */
export function isPresentItemId(v: unknown): boolean {
  if (v === undefined || v === null) return false;
  if (typeof v === 'string') return v.trim() !== '';
  if (typeof v === 'number') return Number.isFinite(v);
  if (typeof v === 'bigint') return true;
  return String(v).trim() !== '';
}

export interface CreateDefaultInvDocGridOptionsParams {
  columns: VxeGridPropTypes.Column[];
  /** vxe beforeEditMethod；默认始终允许（由外层 patch 控制 enabled） */
  beforeEditMethod?: () => boolean;
}

/** 库房单据明细表 gridOptions 基线（row 编辑 + keepSource + 纵向虚拟滚动） */
export function createDefaultInvDocGridOptions<TRow extends object>(
  params: CreateDefaultInvDocGridOptionsParams,
): VxeGridProps<TRow> {
  return {
    autoResize: true,
    height: '100%',
    border: true,
    stripe: true,
    showOverflow: true,
    showFooter: false,
    size: 'medium',
    keepSource: true,
    columnConfig: { resizable: true },
    // 固定行高：纵向虚拟滚动前提；medium 约 48px
    rowConfig: {
      isHover: true,
      height: 48,
    },
    // 超过 gt 行启用虚拟滚动，避免上百行全量挂载 DOM（期初迁移常见 200+ 行）
    virtualYConfig: {
      enabled: true,
      gt: 40,
    },
    data: [],
    editConfig: {
      enabled: true,
      trigger: 'click',
      mode: 'row',
      autoClear: false,
      beforeEditMethod: params.beforeEditMethod ?? (() => true),
    },
    columns: params.columns,
    pagerConfig: { enabled: false },
  };
}

/** 读取 vxe 全量明细行 */
export function collectInventoryGridFullData<TRow>(
  gridApi: { grid?: unknown } | null | undefined,
): TRow[] {
  const g = gridApi?.grid as null | { getFullData?: () => TRow[] };
  return g?.getFullData?.() ?? [];
}

type InvGridVm = {
  insertAt?: (record: unknown, pos: null) => Promise<unknown>;
  loadData?: (data: unknown[]) => unknown | Promise<unknown>;
};

/** vxe 实例是否已 mount（api.grid 初始是空对象，直接调 loadData 会抛 not a function） */
export function isInventoryGridReady(
  gridApi: { grid?: unknown } | null | undefined,
): boolean {
  const g = gridApi?.grid as InvGridVm | undefined;
  return typeof g?.loadData === 'function';
}

/**
 * 安全 loadData：欢迎空态 ↔ 明细区 v-if 切换后，下一拍可能尚未 mount。
 * 短重试等实例就绪；仍未就绪则跳过（避免 Uncaught TypeError 打断后续添加行）。
 */
export async function loadInventoryGridData(
  gridApi: { grid?: unknown } | null | undefined,
  rows: unknown[],
  retries = 24,
): Promise<boolean> {
  for (let i = 0; i < retries; i++) {
    const g = gridApi?.grid as InvGridVm | undefined;
    if (typeof g?.loadData === 'function') {
      await g.loadData(rows);
      return true;
    }
    await nextTick();
  }
  return false;
}

/** 选品回调后：双 nextTick 再聚焦首填列 */
export function scheduleInventoryProductPickFocus<TRow extends object>(
  gridEdit: Pick<ReturnType<typeof useInventoryDocGridEdit<TRow>>, 'onProductSelected'>,
  row: TRow,
): void {
  void nextTick(async () => {
    await nextTick();
    await gridEdit.onProductSelected(row);
  });
}

export type InventoryQtyUnitListRow = {
  unitCode?: string;
  unitCodeDictText?: string;
  selectedBandKind?: string;
  __prevBandKind?: string;
  unitList?: { label?: string; value: string; value_dictText?: string }[];
  unitBands?: InboundProductUnitBand[];
  price?: number;
  /** 药品分类码（medication_category_code）；中药=4 时进价三位展示 */
  categoryCode?: string;
  productCatalog?: { categoryCode?: string; unitBands?: unknown; unitBandsJson?: unknown } | null;
};

/** 药库非入库选品回填：从 pick.unitBands 写入计量带、单位码与展示单价（与出库单同构）。 */
export function applyWarehouseNonInboundProductPickUnitsToRow(
  pick: Record<string, unknown>,
  row: InventoryQtyUnitListRow,
  options?: { legacyUnitPrice?: number },
): void {
  applyInventoryRowCategoryCode(row as Record<string, unknown>, pick);
  const bands = normalizeInboundProductUnitBands(pick.unitBands);
  row.unitBands = bands.length > 0 ? bands : undefined;
  // 包装进价：显式入参 → purchaseUnitPrice → purchasePrice（中药可三位）
  const legacyUnitPrice = resolveInventoryPickPackagePurchasePrice(pick, options?.legacyUnitPrice);
  if (bands.length > 0) {
    // 可用量换算后非整包装时默认最小单位，与选品下拉「库存数量」列一致
    const splitAvail = inventoryPickNumberField(pick, 'availableQuantity');
    const legacyRatio = pick.packageUnitRatio ?? pick.stockUnitRatio;
    const opQtyUnit = resolveWarehouseOpQtyUnitFromSplit(splitAvail, bands, legacyRatio);
    const kind = opQtyUnit.bandKind || warehouseNonInboundDefaultBandKind(bands);
    row.selectedBandKind = kind;
    row.unitList = inboundUnitBandSelectOptions(bands);
    row.__prevBandKind = kind;
    applyWarehouseNonInboundBandKindToRow(row, kind, legacyUnitPrice);
    return;
  }
  // 选品未带回 unitBands：会话态单码路径（LEGACY），非「库内历史计量双轨」
  const fallbackCode =
    inventoryPickStringField(pick, 'minUnitCode') || inventoryPickStringField(pick, 'unitCode');
  row.selectedBandKind = 'LEGACY';
  row.__prevBandKind = 'LEGACY';
  row.unitCode = fallbackCode;
  row.unitList = [{ value: 'LEGACY', label: fallbackCode || '单位' }];
  if (legacyUnitPrice !== undefined && Number.isFinite(legacyUnitPrice)) {
    row.price = legacyUnitPrice;
  }
}

/** 药库/药房/科室非入库明细：切换计量带时换算数量并回写 unitCode / 单价。 */
export function handleWarehouseNonInboundUnitBandChanged(
  row: InventoryQtyUnitListRow,
  args: {
    getQty: () => number;
    setQty: (qty: number) => void;
    onAfterChanged?: () => void;
  },
): void {
  let newK = String(row.selectedBandKind ?? '')
    .trim()
    .toUpperCase();
  const oldK = String(row.__prevBandKind ?? '')
    .trim()
    .toUpperCase();
  const bands = row.unitBands ?? [];
  if (oldK && newK && oldK !== newK && oldK !== 'LEGACY' && newK !== 'LEGACY' && bands.length > 0) {
    const resolved = resolveWarehouseOpBandAfterConvert(bands, oldK, newK, args.getQty());
    if (resolved) {
      newK = resolved.bandKind;
      row.selectedBandKind = resolved.bandKind;
      args.setQty(resolved.displayQty);
    }
  }
  applyWarehouseNonInboundBandKindToRow(row, newK);
  row.__prevBandKind = newK;
  args.onAfterChanged?.();
}

/** 同步行 unitList/selectedBandKind，供 `_qtyUnit` + InventoryQtyUnitCell 合并展示。 */
export function applyInventoryRowQtyUnitList(row: InventoryQtyUnitListRow): void {
  if (row.unitBands && row.unitBands.length > 0) {
    row.unitList = inboundUnitBandSelectOptions(row.unitBands);
    if (!row.selectedBandKind) {
      row.selectedBandKind = warehouseNonInboundDefaultBandKind(row.unitBands);
      row.__prevBandKind = row.selectedBandKind;
    }
    return;
  }
  const label = String(row.unitCodeDictText ?? row.unitCode ?? '').trim() || '单位';
  row.selectedBandKind = row.selectedBandKind ?? 'LEGACY';
  row.__prevBandKind = row.selectedBandKind;
  row.unitList = [{ value: 'LEGACY', label }];
}

/** 详情/上游行输入：后端 SPLIT 数量 + 保存时 unitCode */
export interface HydrateInventoryDetailLineInput {
  itemQuantity?: null | number;
  unitCode?: null | string;
  unitCodeDictText?: null | string;
  productCatalog?: {
    categoryCode?: string;
    unitBands?: unknown;
    unitBandsJson?: unknown;
  } | null;
  unitBands?: unknown;
  unitBandsJson?: unknown;
  /** 部分接口把分类码放在明细顶层 */
  categoryCode?: null | string;
}

export interface HydratedInventoryDetailQty {
  bandKind: string;
  displayQty: number;
  unitBands?: InboundProductUnitBand[];
  unitCode: string;
  unitCodeDictText?: string;
  unitList?: { label: string; value: string }[];
  /** 药品分类码（中药进价三位展示） */
  categoryCode?: string;
  productCatalog?: HydrateInventoryDetailLineInput['productCatalog'];
}

/** 详情/上游明细：SPLIT → 按 unitCode 还原展示数量与计量带（INV 改造清单 §1.2） */
export function hydrateInventoryDetailLineQtyForGrid(
  ln: HydrateInventoryDetailLineInput,
  options?: { useSupplyLineHydrate?: boolean },
): HydratedInventoryDetailQty {
  const catalog = ln.productCatalog;
  const bands = normalizeInboundProductUnitBands(
    ln.unitBands ?? catalog?.unitBands,
    ln.unitBandsJson ?? catalog?.unitBandsJson,
  );
  const rawQty =
    ln.itemQuantity === undefined || ln.itemQuantity === null ? 0 : Number(ln.itemQuantity);
  const persistedQty = Number.isFinite(rawQty) ? rawQty : 0;
  const unitCodeStr = String(ln.unitCode ?? '').trim();
  const dictTextRaw = String(ln.unitCodeDictText ?? '').trim();
  // 调用方若把裸 unitCode（如「9」）误填进 unitCodeDictText，勿压过计量带展示名
  const dictText = dictTextRaw !== '' && dictTextRaw !== unitCodeStr ? dictTextRaw : '';
  const categoryCode = resolveInventoryRowCategoryCode(ln as unknown as Record<string, unknown>);

  if (bands.length === 0) {
    return {
      displayQty: persistedQty,
      bandKind: 'LEGACY',
      unitCode: unitCodeStr,
      unitCodeDictText: dictText || unitCodeStr,
      categoryCode: categoryCode || undefined,
      productCatalog: catalog,
    };
  }

  const hydrateFn = options?.useSupplyLineHydrate
    ? hydrateWarehouseSupplyLineQtyForGrid
    : hydrateWarehouseDetailQtyFromPersisted;
  let hydrated = hydrateFn({
    bands,
    persistedItemQuantity: persistedQty,
    persistedUnitCode: unitCodeStr,
  });
  // 详情回显操作单位数量非整 → 改最小单位（最小单位小数原样保留）
  if (
    !isWholeWarehouseOpDisplayQty(hydrated.displayQty) &&
    hydrated.bandKind !== 'SPLIT' &&
    findInboundUnitBandByKind(bands, 'SPLIT')
  ) {
    const splitBand = findInboundUnitBandByKind(bands, 'SPLIT');
    hydrated = {
      bandKind: 'SPLIT',
      displayQty: persistedQty,
      unitCode: String(splitBand?.unitCode ?? '').trim(),
    };
  }
  const unitList = inboundUnitBandSelectOptions(bands);
  const bandLabel =
    inboundUnitBandNameByKind(bands, hydrated.bandKind) || dictText || hydrated.unitCode;
  const enrichedUnitList = unitList.map((o) => {
    if (o.value !== hydrated.bandKind) return o;
    const lbl = String(o.label ?? '').trim();
    if (!lbl || lbl === o.value) {
      return { ...o, label: bandLabel || lbl || o.value };
    }
    return o;
  });

  return {
    displayQty: hydrated.displayQty,
    bandKind: hydrated.bandKind,
    unitBands: bands,
    unitCode: hydrated.unitCode,
    unitCodeDictText: dictText || bandLabel || hydrated.unitCode,
    unitList: enrichedUnitList,
    categoryCode: categoryCode || undefined,
    productCatalog: catalog,
  };
}

/** 将 {@link hydrateInventoryDetailLineQtyForGrid} 结果写入网格行（itemQuantity + selectedBandKind 模式） */
export function applyHydratedInventoryDetailQtyToRow(
  row: InventoryQtyUnitListRow & { itemQuantity?: number },
  hydrated: HydratedInventoryDetailQty,
): void {
  row.itemQuantity = hydrated.displayQty;
  row.unitCode = hydrated.unitCode;
  if (hydrated.unitCodeDictText) {
    row.unitCodeDictText = hydrated.unitCodeDictText;
  }
  if (hydrated.categoryCode) {
    row.categoryCode = hydrated.categoryCode;
  }
  if (hydrated.productCatalog) {
    row.productCatalog = hydrated.productCatalog;
  }
  if (hydrated.unitBands?.length) {
    row.unitBands = hydrated.unitBands;
    row.unitList = hydrated.unitList ?? inboundUnitBandSelectOptions(hydrated.unitBands);
    row.selectedBandKind = hydrated.bandKind;
    row.__prevBandKind = hydrated.bandKind;
    return;
  }
  applyInventoryRowQtyUnitList(row);
}

export interface CreateInventoryQtyUnitColumnOptions {
  qtyField?: string;
  unitField?: string;
  title?: string;
  width?: number;
  /** 允许负数（损溢单：负=报损，正=报溢） */
  allowNegative?: boolean;
  /** 自定义表头 slot 名（如 `gainLossQtyHeader`） */
  headerSlot?: string;
  onUnitChange?: (row: Record<string, unknown>) => void;
}

/** 可编辑明细：数量 + 单位合并列（金标准 InventoryQtyUnitCell）。 */
export function createInventoryQtyUnitColumn(
  options?: CreateInventoryQtyUnitColumnOptions,
): VxeGridPropTypes.Column {
  const qtyField = options?.qtyField ?? 'itemQuantity';
  const unitField = options?.unitField ?? 'selectedBandKind';
  return {
    field: '_qtyUnit',
    title: options?.title ?? '数量',
    width: options?.width ?? 168,
    align: 'center',
    headerAlign: 'center',
    ...(options?.headerSlot ? { slots: { header: options.headerSlot } } : {}),
    editRender: {
      name: 'InventoryQtyUnitCell',
      props: {
        qtyField,
        unitField,
        ...(options?.allowNegative ? { allowNegative: true } : {}),
        ...(options?.onUnitChange ? { onUnitChange: options.onUnitChange } : {}),
      },
    },
  };
}

export interface CreateInventoryQtyUnitReadonlyColumnOptions {
  qtyField?: string;
  unitLabelField?: string;
  unitCodeField?: string;
  unitBandsField?: string;
  /** 为 true 时按 unitBands + unitCode 将 SPLIT 数量换算后再展示 */
  hydrateFromSplit?: boolean;
  title?: string;
  width?: number;
}

function formatInventoryQtyUnitReadonlyText(
  row: Record<string, unknown>,
  options?: CreateInventoryQtyUnitReadonlyColumnOptions,
): string {
  const qtyField = options?.qtyField ?? 'itemQuantity';
  const unitLabelField = options?.unitLabelField ?? 'unitCode';
  const unitCodeField = options?.unitCodeField ?? 'unitCode';
  const unitBandsField = options?.unitBandsField ?? 'unitBands';
  const rawQty = Number(row[qtyField]);
  const persistedQty = Number.isFinite(rawQty) ? rawQty : 0;
  const dictText = String(row[unitLabelField] ?? row[unitCodeField] ?? '').trim();

  if (options?.hydrateFromSplit) {
    const catalog = row.productCatalog as
      | { unitBands?: unknown; unitBandsJson?: unknown }
      | undefined;
    const hydrated = hydrateInventoryDetailLineQtyForGrid({
      itemQuantity: persistedQty,
      unitCode: String(row[unitCodeField] ?? ''),
      unitCodeDictText: dictText,
      productCatalog: catalog,
      unitBands: row[unitBandsField],
    });
    const qtyPart = String(hydrated.displayQty);
    const unitPart =
      hydrated.unitCodeDictText ||
      inboundUnitBandNameByKind(hydrated.unitBands, hydrated.bandKind) ||
      hydrated.unitCode ||
      dictText;
    if (!qtyPart && !unitPart) return '';
    if (!unitPart) return qtyPart;
    if (!qtyPart) return unitPart;
    return `${qtyPart} ${unitPart}`;
  }

  const qtyPart = Number.isFinite(rawQty) ? String(rawQty) : '';
  const unitPart = dictText;
  if (!qtyPart && !unitPart) return '';
  if (!unitPart) return qtyPart;
  if (!qtyPart) return unitPart;
  return `${qtyPart} ${unitPart}`;
}

/** 只读明细：数量 + 单位合并展示。 */
export function createInventoryQtyUnitReadonlyColumn(
  options?: CreateInventoryQtyUnitReadonlyColumnOptions,
): VxeGridPropTypes.Column {
  return {
    field: '_qtyUnit',
    title: options?.title ?? '数量',
    width: options?.width ?? 120,
    align: 'center',
    headerAlign: 'center',
    formatter: ({ row }) => formatInventoryQtyUnitReadonlyText(row, options),
  };
}

import type { VxeGridPropTypes } from '#/adapter/vxe-table';

import type { ComputedRef, Ref } from 'vue';

import { computed, nextTick, ref, watch } from 'vue';

import { listActiveWarehouseStoreOptionsApi } from '#/api/basic/warehouse';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { isSpecificInventoryLocationId } from '#/utils/inventory/inventory-workbench-list';

export interface InvDocLineStoreOption {
  label: string;
  value: string;
}

export interface InvDocLineLocationRowFields {
  sourceLocationStoreId?: number | string;
  sourceLocationStoreName?: string;
  purposeLocationStoreId?: number | string;
  purposeLocationStoreName?: string;
}

/**
 * @deprecated 已废除「库房级」展示文案；保留导出避免旧引用编译失败，恒为空串。
 */
export const INV_DOC_WAREHOUSE_LEVEL_STORE_LABEL = '';

/**
 * 货位展示名清洗：禁止「库房级」等占位冒充真实货位名。
 * 无货位 id 时单元格必须空着。
 */
export function sanitizeInvDocStoreDisplayName(name?: null | string): string {
  const t = String(name ?? '').trim();
  if (!t || t === '库房级' || t === '-' || t === '—') {
    return '';
  }
  return t;
}

/**
 * 会话级缓存：库房 id → 是否有 ACTIVE 货位。
 * 首进/切单命中缓存可立刻显列，避免干等接口。
 */
const warehouseHasActiveStoreCache: Record<string, boolean> = {};

/** 规范化行货位主键：空串视为未选。 */
export function normalizeInvDocLineStoreId(v?: null | number | string): string {
  return String(preserveApiIdForRequest(v) ?? '').trim();
}

/** 选品/库存行带回的源货位（现所在：含 purpose 侧盘点/损益等）。 */
export function resolveSourceLocationStoreIdFromPick(
  pick: Record<string, unknown>,
): string | undefined {
  const raw =
    pick.locationStoreId ?? pick.sourceLocationStoreId ?? pick.purposeLocationStoreId;
  return preserveApiIdForRequest(raw) ?? undefined;
}

/** 选品建议的目的货位（无则 undefined）。 */
export function resolvePurposeLocationStoreIdFromPick(
  pick: Record<string, unknown>,
): string | undefined {
  const raw = pick.purposeLocationStoreId ?? pick.suggestedPurposeLocationStoreId;
  return preserveApiIdForRequest(raw) ?? undefined;
}

/**
 * 选品回填行货位：有货位带回 id+名；无货位清空，单元格空着。
 * 目的默认不预填；仅 defaultPurposeFromPick=true 才用建议货位。
 * clearEmptyPurpose：清空目的货位 id/名（货位分配下架等）。
 */
export function applyProductPickToInvDocLineLocationStores(
  pick: Record<string, unknown>,
  row: InvDocLineLocationRowFields,
  opts?: {
    defaultPurposeFromPick?: boolean;
    /** @deprecated 旧名；等同 clearEmptyPurpose */
    echoEmptyPurposeAsWarehouseLevel?: boolean;
    clearEmptyPurpose?: boolean;
  },
): void {
  const srcId = resolveSourceLocationStoreIdFromPick(pick);
  if (srcId) {
    // 有货位库存行：源货位只读带回 id+名（洗掉「库房级」）
    row.sourceLocationStoreId = srcId;
    const srcName =
      pick.locationStoreName ?? pick.sourceLocationStoreName ?? pick.purposeLocationStoreName;
    row.sourceLocationStoreName = sanitizeInvDocStoreDisplayName(
      srcName === undefined || srcName === null ? '' : String(srcName),
    );
  } else {
    // 无货位：清空，单元格空着
    row.sourceLocationStoreId = undefined;
    row.sourceLocationStoreName = '';
  }
  // 默认不预填目的货位
  if (opts?.defaultPurposeFromPick === true && !normalizeInvDocLineStoreId(row.purposeLocationStoreId)) {
    const purposeId = resolvePurposeLocationStoreIdFromPick(pick);
    if (purposeId) {
      row.purposeLocationStoreId = purposeId;
      const purposeName = pick.purposeLocationStoreName ?? pick.suggestedPurposeLocationStoreName;
      row.purposeLocationStoreName = sanitizeInvDocStoreDisplayName(
        purposeName === undefined || purposeName === null ? '' : String(purposeName),
      );
    }
  }
  const clearPurpose =
    opts?.clearEmptyPurpose === true || opts?.echoEmptyPurposeAsWarehouseLevel === true;
  // 货位分配下架等：未选手选目的 → 空着
  if (clearPurpose && !normalizeInvDocLineStoreId(row.purposeLocationStoreId)) {
    row.purposeLocationStoreId = undefined;
    row.purposeLocationStoreName = '';
  }
}

/**
 * 按货位 id 在选项中解析展示名。
 * 有 id：名优先（已洗占位），否则下拉 label，再否则 id；无 id：空串（禁止「库房级」）。
 */
export function resolveInvDocLineStoreLabel(
  storeId: unknown,
  options: InvDocLineStoreOption[],
  fallbackName?: string,
): string {
  const id = normalizeInvDocLineStoreId(storeId as number | string);
  // 未填货位：单元格空着，绝不回显「库房级」
  if (!id) {
    return '';
  }
  const fromName = sanitizeInvDocStoreDisplayName(fallbackName);
  if (fromName) {
    return fromName;
  }
  const hit = options.find((o) => o.value === id);
  return sanitizeInvDocStoreDisplayName(hit?.label) || id;
}

/** 详情行或 DTO 回填行货位字段：填了回显，没填空着（洗掉「库房级」）。 */
export function mapDetailLineLocationStoresToRow(
  line: Record<string, unknown>,
  row: InvDocLineLocationRowFields,
  purposeOptions: InvDocLineStoreOption[],
  sourceOptions: InvDocLineStoreOption[],
): void {
  const srcId = preserveApiIdForRequest(line.sourceLocationStoreId);
  if (srcId) {
    row.sourceLocationStoreId = srcId;
    row.sourceLocationStoreName =
      sanitizeInvDocStoreDisplayName(String(line.sourceLocationStoreName ?? '')) ||
      resolveInvDocLineStoreLabel(srcId, sourceOptions);
  } else {
    row.sourceLocationStoreId = undefined;
    // 无 id：禁止保留后端旧占位「库房级」
    row.sourceLocationStoreName = '';
  }
  const purposeId = preserveApiIdForRequest(line.purposeLocationStoreId);
  if (purposeId) {
    row.purposeLocationStoreId = purposeId;
    row.purposeLocationStoreName =
      sanitizeInvDocStoreDisplayName(String(line.purposeLocationStoreName ?? '')) ||
      resolveInvDocLineStoreLabel(purposeId, purposeOptions);
  } else {
    row.purposeLocationStoreId = undefined;
    row.purposeLocationStoreName = '';
  }
}

/**
 * 写请求行货位：行上有主键即带出，不跟列显隐挂钩。
 *
 * @param row 明细行
 * @param opts include* 为 false 时跳过该侧；默认两侧都带
 * @param opts.mirrorSourceToPurpose 为 true 时：目的空且源有值则 purpose=源（盘点/损益等）
 */
export function packInvDocLineLocationStoresForApi(
  row: InvDocLineLocationRowFields,
  opts?: {
    includeSource?: boolean;
    includePurpose?: boolean;
    mirrorSourceToPurpose?: boolean;
  },
): {
  sourceLocationStoreId?: string;
  purposeLocationStoreId?: string;
} {
  const includeSource = opts?.includeSource !== false;
  const includePurpose = opts?.includePurpose !== false;
  const out: { sourceLocationStoreId?: string; purposeLocationStoreId?: string } = {};
  if (includeSource) {
    const sid = normalizeInvDocLineStoreId(row.sourceLocationStoreId);
    if (sid) {
      out.sourceLocationStoreId = sid;
    }
  }
  if (includePurpose) {
    let pid = normalizeInvDocLineStoreId(row.purposeLocationStoreId);
    // 源只读 + 后端 persist 用 purpose：镜像源货位
    if (!pid && opts?.mirrorSourceToPurpose === true) {
      const sid = normalizeInvDocLineStoreId(row.sourceLocationStoreId);
      if (sid) {
        pid = sid;
      }
    }
    if (pid) {
      out.purposeLocationStoreId = pid;
    }
  }
  return out;
}

/**
 * @deprecated 列显隐只跟库房是否有 ACTIVE 货位；本函数保留为空操作，兼容旧调用。
 */
export function applyInvDocLineStoreColumnForceVisibleFromRows(
  _rows: InvDocLineLocationRowFields[] | undefined | null,
  flags: {
    sourceForceVisible: Ref<boolean>;
    purposeForceVisible: Ref<boolean>;
  },
): void {
  flags.sourceForceVisible.value = false;
  flags.purposeForceVisible.value = false;
}

export interface UseInvDocLineWarehouseStoreOptionsParams {
  sourceWarehouseId: Ref<number | string | undefined>;
  purposeWarehouseId: Ref<number | string | undefined>;
}

/**
 * 解析可探测的库房主键；无效则空串。
 *
 * @param locationId 单头库房
 */
export function resolveInvDocProbeWarehouseId(
  locationId: number | string | undefined,
): string {
  const id = preserveApiIdForRequest(locationId);
  if (!id || id === '0' || !isSpecificInventoryLocationId(id)) {
    return '';
  }
  return id;
}

/**
 * 按单头源/目的库房加载启用货位选项，并驱动列显隐。
 *
 * <p><b>显隐唯一规则</b>：该侧库房有 ACTIVE 货位 → 显列；没有 → 藏列。
 * 单元格：填了回显名，没填空着。列头固定「源货位」「目的货位」，不改。</p>
 */
export function useInvDocLineWarehouseStoreOptions(
  params: UseInvDocLineWarehouseStoreOptionsParams,
) {
  const sourceStoreOptions = ref<InvDocLineStoreOption[]>([]);
  const purposeStoreOptions = ref<InvDocLineStoreOption[]>([]);
  /** 源库房是否有 ACTIVE 货位（探测结果）。 */
  const sourceHasActiveStores = ref(false);
  /** 目的库房是否有 ACTIVE 货位（探测结果）。 */
  const purposeHasActiveStores = ref(false);
  /** @deprecated 不再参与显隐；保留兼容旧调用。 */
  const sourceForceVisible = ref(false);
  /** @deprecated 不再参与显隐；保留兼容旧调用。 */
  const purposeForceVisible = ref(false);
  let sourceFetchSeq = 0;
  let purposeFetchSeq = 0;

  // 唯一规则：有启用货位才显列
  const sourceStoreColumnVisible = computed(() => sourceHasActiveStores.value);
  const purposeStoreColumnVisible = computed(() => purposeHasActiveStores.value);

  /** 库房 id / hasActive 变化时页面须重载列。 */
  const storeColumnsLayoutRevision = computed(
    () =>
      `${resolveInvDocProbeWarehouseId(params.sourceWarehouseId.value)}|${resolveInvDocProbeWarehouseId(params.purposeWarehouseId.value)}|${sourceHasActiveStores.value ? 1 : 0}|${purposeHasActiveStores.value ? 1 : 0}`,
  );

  /**
   * 按库房拉取 ACTIVE 货位；有则该侧列显、无则藏。失败不改当前显隐。
   *
   * @param locationId 库房主键
   * @param side 源/目的
   */
  async function reloadStoreOptionsForWarehouse(
    locationId: number | string | undefined,
    side: 'purpose' | 'source',
  ): Promise<void> {
    const id = resolveInvDocProbeWarehouseId(locationId);
    const seq = side === 'source' ? ++sourceFetchSeq : ++purposeFetchSeq;

    // 未选库房：该侧无货位列
    if (!id) {
      if (side === 'source') {
        sourceStoreOptions.value = [];
        sourceHasActiveStores.value = false;
      } else {
        purposeStoreOptions.value = [];
        purposeHasActiveStores.value = false;
      }
      return;
    }

    // 缓存命中：立刻落地显隐
    if (Object.prototype.hasOwnProperty.call(warehouseHasActiveStoreCache, id)) {
      const cached = warehouseHasActiveStoreCache[id] === true;
      if (side === 'source') {
        sourceHasActiveStores.value = cached;
        if (!cached) {
          sourceStoreOptions.value = [];
        }
      } else {
        purposeHasActiveStores.value = cached;
        if (!cached) {
          purposeStoreOptions.value = [];
        }
      }
    }

    try {
      const rows = await listActiveWarehouseStoreOptionsApi({ id });
      if (side === 'source' && seq !== sourceFetchSeq) {
        return;
      }
      if (side === 'purpose' && seq !== purposeFetchSeq) {
        return;
      }
      if (
        resolveInvDocProbeWarehouseId(
          side === 'source' ? params.sourceWarehouseId.value : params.purposeWarehouseId.value,
        ) !== id
      ) {
        return;
      }
      const list = Array.isArray(rows) ? rows : [];
      const options = list.map((r) => ({
        label: String(r.label ?? '').trim() || String(r.value ?? ''),
        value: preserveApiIdForRequest(r.value) ?? String(r.value ?? ''),
      }));
      const hasActive = options.length > 0;
      warehouseHasActiveStoreCache[id] = hasActive;
      if (side === 'source') {
        sourceStoreOptions.value = options;
        sourceHasActiveStores.value = hasActive;
      } else {
        purposeStoreOptions.value = options;
        purposeHasActiveStores.value = hasActive;
      }
    } catch (error) {
      console.error('加载明细货位选项失败:', error);
      // 失败：保留缓存/当前显隐，绝不误藏
    }
  }

  watch(
    () => resolveInvDocProbeWarehouseId(params.sourceWarehouseId.value),
    (id) => {
      void reloadStoreOptionsForWarehouse(id || undefined, 'source');
    },
    { immediate: true },
  );

  watch(
    () => resolveInvDocProbeWarehouseId(params.purposeWarehouseId.value),
    (id) => {
      void reloadStoreOptionsForWarehouse(id || undefined, 'purpose');
    },
    { immediate: true },
  );

  /**
   * @deprecated 列显隐只跟 hasActive；保留空操作兼容旧调用。
   */
  function noteDetailLinesHaveStores(
    _rows?: InvDocLineLocationRowFields[] | undefined | null,
  ): void {
    sourceForceVisible.value = false;
    purposeForceVisible.value = false;
  }

  return {
    sourceStoreOptions,
    purposeStoreOptions,
    sourceStoreColumnVisible,
    purposeStoreColumnVisible,
    storeColumnsLayoutRevision,
    sourceForceVisible,
    purposeForceVisible,
    sourceHasActiveStores,
    purposeHasActiveStores,
    reloadStoreOptionsForWarehouse,
    noteDetailLinesHaveStores,
  };
}

export interface BuildInvDocLineLocationColumnParams {
  sourceStoreOptions: Ref<InvDocLineStoreOption[]> | ComputedRef<InvDocLineStoreOption[]>;
  purposeStoreOptions: Ref<InvDocLineStoreOption[]> | ComputedRef<InvDocLineStoreOption[]>;
  sourceVisible: Ref<boolean> | ComputedRef<boolean>;
  purposeVisible: Ref<boolean> | ComputedRef<boolean>;
  /** both=双列可编目的；readonly-both=双列只读；source-readonly-only=仅源只读 */
  mode: 'both' | 'purpose-only' | 'readonly-both' | 'source-readonly-only';
}

/** 组装源/目的货位列；列头固定「源货位」「目的货位」，显隐只跟该侧库房是否有货位。 */
export function buildInvDocLineLocationStoreColumns(
  params: BuildInvDocLineLocationColumnParams,
): VxeGridPropTypes.Column[] {
  const cols: VxeGridPropTypes.Column[] = [];
  if (params.mode !== 'purpose-only') {
    cols.push({
      field: 'sourceLocationStoreName',
      title: '源货位',
      width: 112,
      visible: params.sourceVisible.value,
      showOverflow: true,
      formatter: ({ row }: { row: InvDocLineLocationRowFields }) =>
        resolveInvDocLineStoreLabel(
          row.sourceLocationStoreId,
          params.sourceStoreOptions.value,
          row.sourceLocationStoreName,
        ),
    });
  }
  const purposeEditable = params.mode === 'both' || params.mode === 'purpose-only';
  if (purposeEditable) {
    cols.push({
      field: 'purposeLocationStoreId',
      title: '目的货位',
      width: 132,
      visible: params.purposeVisible.value,
      showOverflow: true,
      formatter: ({ row }: { row: InvDocLineLocationRowFields }) =>
        resolveInvDocLineStoreLabel(
          row.purposeLocationStoreId,
          params.purposeStoreOptions.value,
          row.purposeLocationStoreName,
        ),
      editRender: {
        name: 'InventoryPersistElSelect',
        props: {
          clearable: true,
          filterable: true,
          placeholder: '请选择',
          getOptions: () => params.purposeStoreOptions.value,
        },
      },
    });
  }
  if (params.mode === 'readonly-both') {
    cols.push({
      field: 'purposeLocationStoreName',
      title: '目的货位',
      width: 112,
      visible: params.purposeVisible.value,
      showOverflow: true,
      formatter: ({ row }: { row: InvDocLineLocationRowFields }) =>
        resolveInvDocLineStoreLabel(
          row.purposeLocationStoreId,
          params.purposeStoreOptions.value,
          row.purposeLocationStoreName,
        ),
    });
  }
  return cols;
}

type InvDocGridColumnApi = {
  grid?: {
    loadColumn?: (cols: VxeGridPropTypes.Column[]) => void;
    showColumn?: (field: string | string[]) => void;
    hideColumn?: (field: string | string[]) => void;
  };
};

const STORE_COLUMN_FIELDS = new Set([
  'sourceLocationStoreName',
  'purposeLocationStoreId',
  'purposeLocationStoreName',
]);

/**
 * 重载列定义，并按 visible 对货位列 show/hide。
 *
 * @param gridApi 网格 API
 * @param columns 完整列
 * @param attempt 内部重试计数
 */
export function reloadInvDocGridColumns(
  gridApi: InvDocGridColumnApi | null | undefined,
  columns: VxeGridPropTypes.Column[],
  attempt = 0,
): void {
  const grid = gridApi?.grid;
  if (!grid || typeof grid.loadColumn !== 'function') {
    if (attempt < 12) {
      void nextTick(() => reloadInvDocGridColumns(gridApi, columns, attempt + 1));
    }
    return;
  }
  grid.loadColumn(columns);
  const showFields: string[] = [];
  const hideFields: string[] = [];
  for (const col of columns) {
    const field = String(col.field ?? '').trim();
    if (!STORE_COLUMN_FIELDS.has(field)) {
      continue;
    }
    if (col.visible === false) {
      hideFields.push(field);
    } else {
      showFields.push(field);
    }
  }
  if (showFields.length > 0 && typeof grid.showColumn === 'function') {
    grid.showColumn(showFields);
  }
  if (hideFields.length > 0 && typeof grid.hideColumn === 'function') {
    grid.hideColumn(hideFields);
  }
}

/** 单库房单据（订货/进货/请购）：仅目的货位列（有货位才显）。 */
export function useInvDocLinePurposeStoreOptions(
  purposeWarehouseId: Ref<number | string | undefined>,
) {
  const emptySource = ref<number | string | undefined>(undefined);
  return useInvDocLineWarehouseStoreOptions({
    sourceWarehouseId: emptySource,
    purposeWarehouseId,
  });
}

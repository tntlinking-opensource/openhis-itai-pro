import type { ApiOptionItem } from '#/types/api-response';

import { computed, ref, type Ref, type WritableComputedRef } from 'vue';

import { listActiveWarehouseStoreOptionsApi } from '#/api/basic/warehouse';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

type StoreIdsBinding =
  | Ref<string[] | undefined>
  | WritableComputedRef<string[] | undefined>;

type StoreIdBinding =
  | Ref<null | number | string | undefined>
  | WritableComputedRef<null | number | string | undefined>;

export interface AdaptiveLocationStoreFilterOptions {
  /**
   * 解析当前查询所选库房主键（单选或多选）。
   * 与 {@link loadStoreOptionsForWarehouses} 二选一使用。
   */
  resolveParentLocationIds?: () => Array<number | string>;
  /** 单选货位绑定（报表常用） */
  locationStoreIdRef?: StoreIdBinding;
  /** 多选货位绑定（库存明细常用） */
  selectedStoreIds?: StoreIdsBinding;
  /** 单选货位绑定别名 */
  selectedStoreId?: StoreIdBinding;
}

/**
 * 库房查询区自适应货位筛选（DD-库存货位）。
 *
 * <p>选中库房后探测 ACTIVE STORE；有货位才展示下拉；无货位则清空货位条件，行为与改前一致。</p>
 */
export function useAdaptiveLocationStoreFilter(
  options: AdaptiveLocationStoreFilterOptions = {},
) {
  /** 启用货位下拉 */
  const locationStoreOptions = ref<ApiOptionItem[]>([]);

  /** 是否展示货位筛选项 */
  const storeFilterVisible = computed(() => locationStoreOptions.value.length > 0);
  /** 别名：与部分报表页 `visible` 用法对齐 */
  const visible = storeFilterVisible;

  /**
   * 规范化库房主键列表（去空、保雪花精度）。
   *
   * @param warehouseIds 库房主键（单选或多选）
   */
  function normalizeWarehouseIds(
    warehouseIds: null | number | string | Array<number | string> | undefined,
  ): string[] {
    if (warehouseIds === null || warehouseIds === undefined) {
      return [];
    }
    const rawList = Array.isArray(warehouseIds) ? warehouseIds : [warehouseIds];
    const result: string[] = [];
    for (const raw of rawList) {
      const id = String(preserveApiIdForRequest(raw) ?? raw ?? '').trim();
      if (!id) {
        continue;
      }
      result.push(id);
    }
    return result;
  }

  /**
   * 清空已选货位绑定。
   */
  function clearSelectedBindings() {
    if (options.locationStoreIdRef) {
      options.locationStoreIdRef.value = undefined;
    }
    if (options.selectedStoreId) {
      options.selectedStoreId.value = undefined;
    }
    if (options.selectedStoreIds) {
      options.selectedStoreIds.value = undefined;
    }
  }

  /**
   * 清空货位选项与已选值。
   */
  function clearStoreFilter() {
    locationStoreOptions.value = [];
    clearSelectedBindings();
  }

  /** 别名：报表页 `clear()` */
  function clear() {
    clearStoreFilter();
  }

  /**
   * 按库房加载启用货位；无库房或无货位时清空。
   *
   * @param warehouseIds 库房主键（单选或多选）；省略时走 resolveParentLocationIds
   */
  async function loadStoreOptionsForWarehouses(
    warehouseIds?: null | number | string | Array<number | string>,
  ): Promise<ApiOptionItem[]> {
    let ids: string[];
    if (warehouseIds === undefined && options.resolveParentLocationIds) {
      ids = normalizeWarehouseIds(options.resolveParentLocationIds());
    } else {
      ids = normalizeWarehouseIds(warehouseIds);
    }
    if (ids.length === 0) {
      clearStoreFilter();
      return [];
    }

    // 逐库房拉启用货位并按 value 去重合并
    const merged: ApiOptionItem[] = [];
    const seen = new Set<string>();
    for (const warehouseId of ids) {
      try {
        const rows = await listActiveWarehouseStoreOptionsApi({ id: warehouseId });
        for (const row of rows ?? []) {
          const value = String(preserveApiIdForRequest(row.value) ?? row.value ?? '').trim();
          if (!value || seen.has(value)) {
            continue;
          }
          seen.add(value);
          merged.push({
            label: String(row.label ?? value).trim() || value,
            value,
          });
        }
      } catch (error) {
        console.error('加载货位选项失败:', error);
      }
    }

    locationStoreOptions.value = merged;

    // 已选货位若不在新选项中则剔除
    if (options.selectedStoreIds) {
      const selected = options.selectedStoreIds.value ?? [];
      const next = selected.filter((id) => seen.has(String(id)));
      options.selectedStoreIds.value = next.length > 0 ? next : undefined;
    }
    const singleRefs = [options.locationStoreIdRef, options.selectedStoreId].filter(
      Boolean,
    ) as StoreIdBinding[];
    for (const binding of singleRefs) {
      const current = String(binding.value ?? '').trim();
      if (current && !seen.has(current)) {
        binding.value = undefined;
      }
    }

    return merged;
  }

  /**
   * 按 resolveParentLocationIds 重载货位（报表页用法）。
   */
  async function reload() {
    await loadStoreOptionsForWarehouses();
  }

  /**
   * 单选货位请求值（保精度）；无货位能力时调用方应不传。
   */
  function preserveForRequest(): string | undefined {
    const binding = options.locationStoreIdRef ?? options.selectedStoreId;
    if (!binding) {
      return undefined;
    }
    return preserveApiIdForRequest(binding.value) ?? undefined;
  }

  return {
    locationStoreOptions,
    storeFilterVisible,
    visible,
    loadStoreOptionsForWarehouses,
    reload,
    clearStoreFilter,
    clear,
    preserveForRequest,
    normalizeWarehouseIds,
  };
}

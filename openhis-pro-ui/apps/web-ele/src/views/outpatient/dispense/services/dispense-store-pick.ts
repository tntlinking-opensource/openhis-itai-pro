import type { MedicationDispenseInventoryDetailDto } from '#/api/outpatient-pharmacy-dispense/outpatient-pharmacy-dispense.types';

import { listActiveWarehouseStoreOptionsApi } from '#/api/basic/warehouse';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';

/** 货位下拉选项（与库房单据同构） */
export interface DispenseLocationStoreOption {
  label: string;
  value: string;
}

/**
 * 批量加载各发放库房下的启用货位选项。
 *
 * @param locationIds 发放库房主键集合
 */
export async function loadActiveStoreOptionsByPharmacyIds(
  locationIds: string[],
): Promise<Record<string, DispenseLocationStoreOption[]>> {
  const unique = [...new Set(locationIds.map((id) => String(id ?? '').trim()).filter(Boolean))];
  const result: Record<string, DispenseLocationStoreOption[]> = {};
  if (unique.length === 0) {
    return result;
  }
  // 逐库房探测启用货位（药房数量通常极少）
  for (const locId of unique) {
    try {
      const rows = await listActiveWarehouseStoreOptionsApi({
        id: preserveApiIdForRequest(locId) ?? locId,
      });
      const opts: DispenseLocationStoreOption[] = [];
      for (const row of rows ?? []) {
        const value = String(row.value ?? '').trim();
        if (!value) continue;
        opts.push({
          value,
          label: String(row.label ?? value).trim() || value,
        });
      }
      result[locId] = opts;
    } catch {
      result[locId] = [];
    }
  }
  return result;
}

/**
 * 在已锁定发放库房前提下，按货位收窄库存候选。
 *
 * <p>发药批号下拉口径：本库全部批号×货位，一般不调用本函数收窄。
 * 若调用方显式传入货位 id，则精确匹配该货位；空串不收窄。</p>
 *
 * @param inventoryList 候选库存明细
 * @param locationStoreId 选中货位主键；空串/空表示不按货位收窄
 */
export function filterInventoryByLocationStore(
  inventoryList: MedicationDispenseInventoryDetailDto[] | null | undefined,
  locationStoreId: null | string | undefined,
): MedicationDispenseInventoryDetailDto[] {
  if (!Array.isArray(inventoryList) || inventoryList.length === 0) return [];
  const store = String(locationStoreId ?? '').trim();
  if (!store) {
    return inventoryList;
  }
  return inventoryList.filter(
    (inv) => String(inv.locationStoreId ?? '').trim() === store,
  );
}
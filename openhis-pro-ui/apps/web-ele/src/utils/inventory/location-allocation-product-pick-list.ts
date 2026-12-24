import {
  INVENTORY_PRODUCT_PICK_TABLE_COLUMNS,
  mapInventoryProductPickListRow,
} from '#/utils/inventory/inventory-product-pick-list';

/**
 * 货位分配选品下拉列：与通用库存选品列同构（已含货位列）。
 */
export const LOCATION_ALLOCATION_PRODUCT_PICK_TABLE_COLUMNS = [
  ...INVENTORY_PRODUCT_PICK_TABLE_COLUMNS,
] as const;

/**
 * 货位分配选品行：复用通用库存选品映射（含货位名；未填空着）。
 */
export function mapLocationAllocationProductPickListRow(
  r: Record<string, unknown>,
): Record<string, unknown> {
  return mapInventoryProductPickListRow(r);
}

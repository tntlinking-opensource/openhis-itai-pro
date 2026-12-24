/**
 * 出库/退库选品下拉列：与货位分配金标准同构（品+批+货位一行；含零售价/批准文号）。
 * 禁止再裁掉货位或价文字段，否则同批多货位无法区分、价文空白。
 */

import { INVENTORY_PRODUCT_PICK_TABLE_COLUMNS } from '#/utils/inventory/inventory-product-pick-list';

export const STOCK_OUT_PRODUCT_PICK_TABLE_COLUMNS = [
  ...INVENTORY_PRODUCT_PICK_TABLE_COLUMNS,
] as const;

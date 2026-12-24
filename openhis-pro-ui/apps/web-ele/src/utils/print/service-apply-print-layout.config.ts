/**
 * 检查/检验申请单打印前是否改写成院点 A4 单栏版式。
 *
 * 产品默认 false：沿用库模板，不在前端改 JSON。
 * 院点 override 为 true。
 *
 * 须以 `#/utils/print/service-apply-print-layout.config` 导入。
 */
export const SERVICE_APPLY_PRINT_REWRITE_SINGLE_COLUMN = false;

/**
 * 选「A5纸」时物理纸是否仍走 A4（库模板为 A4 纸 + 居中 A5 版心）。
 *
 * 产品默认 false：A5 场景用 A5 纸。
 * 院点 override 为 true。
 *
 * 须以 `#/utils/print/service-apply-print-layout.config` 导入。
 */
export const SERVICE_APPLY_A5_USE_A4_PAPER = false;

/**
 * 检查/检验/治疗申请单项目行是否带出数量单位；备注统一进注意事项。
 *
 * 产品默认 false。
 * 院点 override 为 true（A4/A5 场景共用 mapper）。
 *
 * 须以 `#/utils/print/service-apply-print-layout.config` 导入。
 */
export const SERVICE_APPLY_PRINT_SHOW_ITEM_QUANTITY = false;

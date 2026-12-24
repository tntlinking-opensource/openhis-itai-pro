/**
 * 住院结算页是否展示折扣套餐控件。
 *
 * 产品默认 true（有 ACTIVE 配置时才真正显示，与 init.discountFeatureEnabled 相与）。
 * 院点暂不开放时在 overrides 写 false；禁止产品 yml 开关。
 * 须以 `#/views/inpatient/charge/settle/inpatient-settle-discount.config` 导入。
 */
export const INPATIENT_SETTLE_DISCOUNT_UI_ENABLED = true;

/**
 * 病案首页「预览」是否强制先整页保存（与正式打印同口径）。
 *
 * 主线默认关闭：预览可直接看当前表单，不校不存。
 * 院点在
 * projects/project-H\{code\}/overrides/…
 * override 为 true（预览失败/未保存则不能预览）。
 *
 * 注意：须以 `#/views/mrms/homepage/homepage-preview-save.config` 导入，相对路径不走院点 override。
 */
export const MRMS_HOMEPAGE_PREVIEW_REQUIRE_SAVE = false;

/**
 * 住院业务打印是否将有目录子项的诊疗展开为子项行（不打父项名）。
 *
 * 产品默认 false。院点 override 为 true（检验/检查/治疗等同；页面仍只见父项）。
 *
 * 注意：本常量须以 `#/utils/print/activity-definition-children-print.config` 导入，
 * 相对路径不走院点 override。
 */
export const EXPAND_ACTIVITY_DEFINITION_CHILDREN_ON_BUSINESS_PRINT = false;

/**
 * 长/临医嘱单是否把同组西药合并为一行表格（共用用法/频次）。
 * 产品默认关：其它院点仍逐药一行。
 * 院点 override 为 true；须以 `#/views/inpatient/nurse-station/print-center/long-order-print.config` 导入。
 */
export const ORDER_PRINT_MERGE_MED_GROUP = false;

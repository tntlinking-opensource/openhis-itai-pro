import type { PrintDocType } from './print-center.types';

/**
 * 打印中心 / 执行页不展示的单据 code。
 * 主线默认展示检查/检验/治疗申请单；院点经 `#/` override 本文件隐藏。
 * 相对路径不走院点 override。
 */
export const PRINT_CENTER_HIDDEN_DOC_TYPES: readonly PrintDocType[] = [];

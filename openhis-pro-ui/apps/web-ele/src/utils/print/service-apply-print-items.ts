import type {
  ServiceApplyKind,
  ServiceApplySelectedItem,
} from '#/views/outpatient/doctor-station/service-apply/service-apply.types';

import { resolveAdviceQuantityUnitLabel } from '#/utils/doctor-station/advice-quantity-unit-display';
import { SERVICE_APPLY_PRINT_SHOW_ITEM_QUANTITY } from '#/utils/print/service-apply-print-layout.config';
import { resolveServiceBillingQuantity } from '#/views/outpatient/doctor-station/advice/services/service-quantity-calc';
import { resolveServiceApplyLineExecutionCount } from '#/views/outpatient/doctor-station/service-apply/service-apply.service';

/** 申请单项目区一行：名称与部位/标本成对，按项目纵向排列 */
export interface ServiceApplyPrintItemLine {
  itemName: string;
  /** 检查部位 / 治疗部位 / 标本类型 */
  detailLabel: string;
  detailText: string;
  /** 数量+单位展示（如「2次」）；院点开启后由 formatter 拼进项目名后 */
  quantityText?: string;
}

/** 部位或标本栏目标题（检查、治疗、检验申请单共用项目区） */
export function resolveServiceApplyDetailLabel(applyKind: ServiceApplyKind): string {
  if (applyKind === 'lab') {
    return '标本类型';
  }
  if (applyKind === 'treatment') {
    return '治疗部位';
  }
  return '检查部位';
}

/** 单条项目；名称与部位都空则跳过 */
export function toServiceApplyItemLine(
  applyKind: ServiceApplyKind,
  itemName: string,
  detailText: string,
  quantityText?: string,
): null | ServiceApplyPrintItemLine {
  const name = itemName.trim();
  const detail = detailText.trim();
  const qty = String(quantityText ?? '').trim();
  if (!name && !detail) {
    return null;
  }
  return {
    itemName: name,
    detailLabel: resolveServiceApplyDetailLabel(applyKind),
    detailText: detail,
    ...(qty ? { quantityText: qty } : {}),
  };
}

function str(value: null | number | string | undefined): string {
  if (value === null || value === undefined) {
    return '';
  }
  return String(value).trim();
}

/**
 * 检查/检验/治疗申请单项目数量单位文案。
 * 院点开关打开后才返回；诊疗默认「次」；绑定耗材跟目录单位（支/个等）。
 */
export function resolveServiceApplyPrintQuantityText(line: ServiceApplySelectedItem): string {
  if (SERVICE_APPLY_PRINT_SHOW_ITEM_QUANTITY !== true) {
    return '';
  }
  const exec = resolveServiceApplyLineExecutionCount(line.executionCount);
  const total = resolveServiceBillingQuantity(line.quantity, exec) ?? Number(line.quantity);
  if (!Number.isFinite(total) || total <= 0) {
    return '';
  }
  const qtyText = Number.isInteger(total) ? String(total) : String(total);
  if (line.printQuantityUseCatalogUnit === true) {
    const unit = resolveAdviceQuantityUnitLabel(line.unitName, line.unitCode);
    return unit ? `${qtyText}${unit}` : qtyText;
  }
  return `${qtyText}次`;
}

/**
 * 项目行部位/标本：院点打印数量模式下去掉部位（只留「项目名 1次」）。
 * 传入已解析的部位/样本文案；开关关闭时原样返回。
 */
export function resolveServiceApplyPrintItemDetailText(detailText: string): string {
  if (SERVICE_APPLY_PRINT_SHOW_ITEM_QUANTITY === true) {
    return '';
  }
  return String(detailText ?? '').trim();
}

/** 行备注 + 明细备注，全部进注意事项（不进项目区） */
export function collectServiceApplyRemarkTexts(lines: ServiceApplySelectedItem[]): string[] {
  const parts: string[] = [];
  for (const line of lines) {
    const lineRemark = str(line.remark);
    if (lineRemark) {
      parts.push(lineRemark);
    }
    for (const detail of line.detailItems ?? []) {
      const detailRemark = str(detail.remark);
      if (detailRemark) {
        parts.push(detailRemark);
      }
    }
  }
  return parts;
}

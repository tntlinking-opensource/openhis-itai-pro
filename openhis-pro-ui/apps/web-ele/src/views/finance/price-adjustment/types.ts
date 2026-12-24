/** 调价单审批状态（与后端 PriceAdjustmentStatus code 一致） */
export type PriceAdjustmentStatusEnum =
  | 'approved'
  | 'deprecated'
  | 'draft'
  | 'pending'
  | 'rejected';

/**
 * 调价子表明细行（对齐 PriceAdjustmentDetailDto）。
 * 药/耗：库房+批号细行，可含 location；诊疗：一对一，无 location。
 */
export interface PriceAdjustmentDetailRow {
  id?: string;
  /** 库位主键（仅药/耗；诊疗为空） */
  locationId?: string;
  /** 库房/药房展示名（仅药/耗；诊疗为空） */
  locationName?: string;
  lotNumber?: string;
  /** 本库本批包装量（物流）；诊疗固定 1 */
  quantity?: number;
  oldPurchaseAmount?: number;
  oldSellingAmount?: number;
  purchaseImpact?: number;
  sellingImpact?: number;
}

/** 调价项目行（对齐 PriceAdjustmentLineDto + 编辑态） */
export interface PriceAdjustmentLineRow {
  id?: string;
  itemTable?: string;
  itemTableText?: string;
  itemId?: string;
  /** 行内选品单元格（同构药库进货单 medicinePick） */
  itemPick?: { id?: string; name?: string };
  itemName?: string;
  itemCode?: string;
  specification?: string;
  manufacturer?: string;
  categoryCodeDictText?: string;
  unitName?: string;
  /** 调前进价（选品时写入快照；已保存单取自批号明细 oldPurchaseAmount） */
  currentPurchasePrice?: number;
  /** 调前售价（选品时写入快照；已保存单取自明细 oldSellingAmount） */
  currentSellingPrice?: number;
  /** 影响数量（物流：包装量合计，与包装单价同阶；非拆零账面） */
  quantity?: number;
  newPurchaseAmount?: number | string;
  newSellingAmount?: number | string;
  oldSellingAmount?: number;
  adjustmentReason?: string;
  adjustmentReasonText?: string;
  adjustmentTime?: string;
  adjustmentStyle?: string;
  adjustmentStyleText?: string;
  orgId?: string;
  details?: PriceAdjustmentDetailRow[];
}

/** 单头表单（对齐 SavePriceAdjustmentDraftRequest 头字段） */
export interface PriceAdjustmentHeadForm {
  busNo?: string;
  orgId?: string;
  adjustmentReason?: string;
  adjustmentTime?: string;
}

/** 盈亏汇总（对齐详情 totalPurchaseImpact / totalSellingImpact） */
export interface PriceAdjustmentImpactSummary {
  totalPurchaseImpact?: number;
  totalSellingImpact?: number;
}

/** 费用明细展示模式 */
export type NurseStationCostDetailPresentationMode = 'DETAIL' | 'SUMMARY';

/** 费用明细状态筛选（与 ChargeItemStatus code 一致） */
export type NurseStationCostDetailStatusFilter = 'PENDING_SETTLEMENT' | 'SETTLED';

/** 筛选项（与后端 OptionDto value/label 对齐） */
export interface NurseStationCostDetailFilterOptionDto {
  value?: string;
  label?: string;
}

/** 费用明细页初始化响应 */
export interface LoadNurseStationCostDetailPageInitResponse {
  dateFrom?: string;
  dateTo?: string;
  defaultStatusEnum?: NurseStationCostDetailStatusFilter | string;
  presentationOptions?: NurseStationCostDetailPresentationOptionDto[];
  statusFilterOptions?: NurseStationCostDetailPresentationOptionDto[];
  expenseBlockOrder?: string[];
  /** 类型（产品实际分类）筛选选项 */
  categoryOptions?: NurseStationCostDetailFilterOptionDto[];
  /** 病案结算项筛选选项 */
  mrSettlementTypeOptions?: NurseStationCostDetailFilterOptionDto[];
}

/** 展示模式选项 */
export interface NurseStationCostDetailPresentationOptionDto {
  code?: NurseStationCostDetailPresentationMode | string;
  display?: string;
}

/** 查询住院费用明细请求 */
export interface QueryNurseStationInpatientCostDetailRequest {
  encounterId: string;
  patientId: string;
  dateFrom: string;
  dateTo: string;
  presentationMode: NurseStationCostDetailPresentationMode;
  statusEnum: NurseStationCostDetailStatusFilter;
  /** 项目关键字：名称或院内编码模糊（可选） */
  keyword?: string;
  /** 类型（产品实际分类 code）多选；空不过滤 */
  categoryCodes?: string[];
  /** 病案结算项 code 多选；空不过滤；打印不输出该列 */
  mrSettlementTypeCodes?: string[];
  /**
   * 费用清单打印：成对剔除冲销留痕（原行+冲销行均不返回；
   * 冲销可在日期窗外仍剔除窗内原行）。页面 Tab 勿传。
   */
  excludeOffsetPairs?: boolean;
  /**
   * 住院业务打印：true 时有诊疗子账单的费用清单/明细单只出子项、不出父项
   * （检验/检查/治疗等同；父子不同时出）；并按目录执行次数拆成「数量=1」多行。
   * 页面 Tab 勿传（默认 false）。院点住院打印入口传 true。
   */
  printExpandPackageChildren?: boolean;
  /**
   * 麻醉统计：true=仅麻醉申请已执行费用 + 手麻计费中挂麻醉申请父项的划价费用；
   * 明细/汇总/合计同一口径。未勾选勿传。
   */
  anesthesiaStatisticsOnly?: boolean;
  /**
   * 手术统计：true=仅手术相关费用 + 手麻计费中挂手术父项的划价费用；
   * 明细/汇总/合计同一口径。与麻醉统计互斥；未勾选勿传。
   */
  surgeryStatisticsOnly?: boolean;
}

/** 查询住院费用明细响应 */
export interface QueryNurseStationInpatientCostDetailResponse {
  presentationMode?: NurseStationCostDetailPresentationMode | string;
  detailLines?: NurseStationCostDetailLineDto[];
  summaryLines?: NurseStationCostSummaryLineDto[];
  /** 与明细/汇总行同口径合计（含手术/麻醉统计过滤） */
  totals?: NurseStationCostDetailTotalsDto;
  /**
   * 住院就诊合计（未做手术/麻醉统计域过滤）。
   * 仅 surgeryStatisticsOnly / anesthesiaStatisticsOnly 场景返回。
   */
  encounterTotals?: NurseStationCostDetailTotalsDto;
  /** 类型筛选项（本窗产品分类去重；优先于 init 术语） */
  categoryOptions?: NurseStationCostDetailFilterOptionDto[];
  /** 病案结算项筛选项（本窗目录去重） */
  mrSettlementTypeOptions?: NurseStationCostDetailFilterOptionDto[];
}

/** 费用明细行 */
export interface NurseStationCostDetailLineDto {
  chargeItemId?: number | string;
  productId?: number | string;
  productTableName?: string;
  itemName?: string;
  itemSpec?: string;
  quantityValue?: number | string;
  quantityUnit?: string;
  quantityUnitDisplay?: string;
  unitPrice?: number | string;
  totalPrice?: number | string;
  businessDateTime?: string;
  /** 展示时间（与业务时间同源：recorded / 发放 / 滚费 occurrence） */
  displayDateTime?: string;
  statusEnum?: string;
  statusDisplay?: string;
  generateSourceEnum?: string;
  generateSourceDisplay?: string;
  refundHighlight?: boolean;
  serviceTable?: string;
  expenseBlockCode?: string;
  /** 产品实际分类 code（明细单按分类分组） */
  categoryCode?: string;
  /** 产品实际分类展示名 */
  categoryDisplay?: string;
  /** 医保等级 code（CHRGITM_LV） */
  chrgitmLv?: number | string;
  /** 医保等级展示（甲类/乙类/丙类等） */
  chrgitmLvText?: string;
  /** 病案结算类型 code（页面列/筛选；打印不输出） */
  mrSettlementTypeCode?: string;
  /** 病案结算项展示名（页面列；打印不输出） */
  mrSettlementTypeDisplay?: string;
}

/** 费用汇总行 */
export interface NurseStationCostSummaryLineDto {
  productId?: number | string;
  productTableName?: string;
  itemName?: string;
  itemSpec?: string;
  categoryCode?: string;
  categoryDisplay?: string;
  /** 医保等级 code（CHRGITM_LV） */
  chrgitmLv?: number | string;
  /** 医保等级展示（甲类/乙类/丙类等） */
  chrgitmLvText?: string;
  /** 病案结算类型 code（页面列/筛选；打印不输出） */
  mrSettlementTypeCode?: string;
  /** 病案结算项展示名（页面列；打印不输出） */
  mrSettlementTypeDisplay?: string;
  unitPrice?: number | string;
  lineTotalAmount?: number | string;
  packageQuantity?: number;
  /**
   * 诊疗子账单同一父套餐重复次数；仅同槽数量单位一致且 >1 时数量列缀「(×N)」；
   * 各位数量不等时后端不回填，数量列改为合计。
   */
  packageRepeatCount?: number;
  splitUnitQuantity?: number | string;
  packageUnitCode?: string;
  packageUnitDisplay?: string;
  splitUnitCode?: string;
  splitUnitDisplay?: string;
  expenseBlockCode?: string;
  expenseBlockDisplay?: string;
  activityLines?: NurseStationCostSummaryActivityLineDto[];
}

/** 汇总展开：单次执行或划价记录 */
export interface NurseStationCostSummaryActivityLineDto {
  chargeItemId?: number | string;
  activityDateTime?: string;
  /** 展示时间（执行 recorded；无则回落 activityDateTime） */
  displayDateTime?: string;
  operatorName?: string;
  quantityValue?: number | string;
  quantityUnit?: string;
  quantityUnitDisplay?: string;
  /** 本次账单行合计（原样；冲销负金额保留） */
  totalPrice?: number | string;
  activityTypeEnum?: NurseStationCostSummaryActivityType | string;
  activityTypeDisplay?: string;
  cancelHighlight?: boolean;
}

/** 汇总展开活动类型（与后端 code 一致） */
export type NurseStationCostSummaryActivityType = 'EXECUTE' | 'PRICING' | 'AUTO_ROLL';

/** 费用合计 */
export interface NurseStationCostDetailTotalsDto {
  /** 预交金合计（本就诊原交预交金；不含退款；不计入 grandTotal） */
  prepayNetBalance?: number | string;
  medicationTotal?: number | string;
  serviceTotal?: number | string;
  deviceTotal?: number | string;
  categoryTotals?: NurseStationCostCategoryTotalDto[];
  grandTotal?: number | string;
}

/** 分类小计 */
export interface NurseStationCostCategoryTotalDto {
  categoryCode?: string;
  categoryDisplay?: string;
  amount?: number | string;
}

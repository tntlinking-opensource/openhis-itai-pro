import type {
  DoctorStationAdviceInventoryRowDto,
  DoctorStationMedicationUnitBandDto,
  ServiceRequestDetailSummaryDto,
} from '#/api/doctor-station/advice.types';
import type { DrugGroupDisplayItem } from '#/utils/doctor-station/drug-group-table';

/** 编辑卡、嘱保存、目录选品共用类型 */

export interface ProductColumn {
  prop: string;
  label: string;
  width?: number;
}

export interface AdviceEditForm {
  orderType: string;
  selectedId: string;
  diagnosis: string;
  feeNature: string;
  /** 费用性质/合同主键（落库 `contract_id`） */
  contractId?: string;
  skinTest?: boolean;
  pharmacy: string;
  /** 未录入时为 `undefined`，避免界面默认显示 0 */
  singleDose?: number;
  /**
   * 首日/首次用量：编辑卡内存为<strong>计量单位数量</strong>（同写剂量）；
   * 暂存落库由草稿层换算为最小单位（与长期 quantity 同口径）。
   */
  firstDose?: number;
  /** 首日用量单位编码（编辑卡可不持；落库为最小/拆零单位码） */
  firstDoseUnitCode?: string;
  /**
   * 用量是否不一致（仅住院长期西药；开则按频次展开多剂量框；BR-IP-ORD-037）。
   */
  unevenDoseEnabled?: boolean;
  /**
   * 分次剂量框（计量单位数量；长度=频次 day_times 段数；早→晚）。
   */
  doseScheduleSlots?: Array<number | undefined>;
  frequency: string;
  usage: string;
  /** 输液滴速编码（术语 speed_code） */
  speedCode?: string;
  medicationDays?: number;
  totalAmount?: number;
  /** 诊疗开立数量（与 servicePayload.quantity 对应；执行次数仍用 totalAmount） */
  serviceQuantity?: number;
}

export interface AdviceDrugItem extends AdviceEditForm {
  selectedDrugName: string;
  selectedDrugSpec: string;
  selectedDrugPrice: number | string;
  /** 医保等级码（CHRGITM_LV）；展示用 chrgitmLvText */
  chrgitmLv?: number | string;
  /** 医保等级展示（甲类/乙类/丙类） */
  chrgitmLvText?: string;
  doseMainUnit: string;
  doseSubUnit: string;
  doseConvertRatio?: number;
  doseBandConvertK?: number;
  totalAmountUnit: string;
  totalUnitPackageCode?: string;
  totalUnitPackageName?: string;
  totalUnitSplitCode?: string;
  totalUnitSplitName?: string;
  totalUnitSalesCode?: string;
  totalUnitSalesName?: string;
  totalAmountSplitToSalesK?: number;
  /**
   * 住院临时医嘱拆分属性（OrderCalcRule code "1"~"4"）。
   * 选品时由目录 {@code thoPartAttributeEnum} 归一写入，不是门诊 partAttributeEnum。
   */
  partAttributeEnum?: string;
  /** 频次模块计算得到的计划执行次数（供前端推算总量） */
  frequencyExecutionCount?: number;
  /** 医生手工改过总量/单位后，自动推算不再覆盖本行 */
  totalAmountManualOverride?: boolean;
  /** 目录原始单价（SALES 带，未换算） */
  catalogUnitPrice?: number | string;
  unitBands?: DoctorStationMedicationUnitBandDto[];
  /** 选品时目录可开库存（包装口径；展示优先 availableQuantityText） */
  availableQuantity?: number | string;
  /** 满包+拆零库存展示（如 4盒6片） */
  availableQuantityText?: string;
  /** 库存明细（拆零 SPLIT；缺 Text 时本地拼展示） */
  inventoryList?: DoctorStationAdviceInventoryRowDto[];
  expanded: boolean;
  medicationRequestId?: string;
  productTableName?: string;
  sortNumber?: number;
  groupId?: string;
  tcmSpecialDecoction?: string;
  performOrgId?: string;
  performOrgName?: string;
  /** 住院治疗类型：LONG_TERM / TEMPORARY / DISCHARGE_MEDICATION */
  therapyEnum?: string;
  /** 目录分类码（如 52=嘱托、26=护理级别） */
  catalogCategoryCode?: string;
  /** 医嘱优先级 code（检验/检查加急=EM） */
  priorityEnum?: string;
  /** 嘱托正文（servicePayload.entrustContent；BR-IP-ORD-028） */
  entrustContent?: string;
  /** 嘱托细分类型（SURGERY / SELF_BROUGHT_MED；空=普通嘱托） */
  entrustTypeEnum?: string;
  /** 麻醉方法字典码（手术嘱托） */
  anesthesiaMethodCode?: string;
  /** 麻醉医师主键（手术嘱托） */
  anesthetistId?: string;
  /** 医嘱备注（药嘱/诊嘱 remark；与嘱托正文分立） */
  remark?: string;
  /** 目录/列表注射输液标志；为 true 时编辑卡展示滴速 */
  injectFlag?: boolean;
  /** 目录默认单次剂量（剂量单位） */
  catalogDose?: number;
  /** 目录单次最小剂量（剂量单位） */
  catalogMinUnit?: number;
  /** 目录单次最大剂量（剂量单位） */
  catalogMaxUnit?: number;
  /** 当前剂量快捷预设：默认 / 最大 / 最小 */
  dosePresetKind?: 'default' | 'max' | 'min';
}

/** 住院医嘱编辑卡 · 长期/临时/出院带药（与 AS-IP-DOR-003 出院带药处方类别 code 对齐） */
export type InpatientAdviceTherapyType = 'DISCHARGE_MEDICATION' | 'LONG_TERM' | 'TEMPORARY';

export type AdviceDrugPatchPayload = {
  key: keyof AdviceDrugItem;
  value: AdviceDrugItem[keyof AdviceDrugItem];
};

export interface ProductQueryParams {
  pageNo: number;
  pageSize: number;
  keyword?: string;
  productTableNames?: string[];
  /** 仅看库存>0；后端分页过滤，禁止前端筛当前页 */
  positiveQuantityOnly?: boolean;
  /** 诊疗目录类目（如麻醉 25、手术 24）；空=不限 */
  categoryEnum?: string;
}

export interface AdviceProductOption {
  id: string;
  code: string;
  name: string;
  /** 目录展示排序号（诊疗 AD；可空，麻醉选品可按此优先排） */
  sortOrder?: number;
  /** 商品名称（药品）；空时列表展示「—」 */
  merchandiseName?: string;
  category: string;
  spec: string;
  price?: number;
  availableQuantity?: number | string;
  /** 满包整数 + 拆零余量展示（如 4盒6片） */
  availableQuantityText?: string;
  /** 厂家/产地 */
  manufacturer?: string;
  inventoryList?: DoctorStationAdviceInventoryRowDto[];
  unitName?: string;
  rateCode?: string;
  methodCode?: string;
  /** 目录注射/输液标志（inject_flag）；开立卡用于展示滴速 */
  injectFlag?: boolean;
  /**
   * 药典皮试标记（目录 skin_test_flag）。
   * 目录维护字段；医生站开立皮试默认不选，须医生手勾，不跟本字段预勾。
   */
  skinTestFlag?: boolean;
  productDefinitionId?: string;
  productTableName?: string;
  unitBands?: DoctorStationMedicationUnitBandDto[];
  defaultPerformOrgId?: string;
  defaultPerformOrgName?: string;
  defaultUnitCode?: string;
  defaultUnitName?: string;
  /** 目录分类码（活动定义 category_code，如 52 嘱托） */
  categoryCode?: string;
  /** 目录原始单价（SALES 带） */
  catalogUnitPrice?: number;
  /**
   * 住院侧选品后的拆分属性（OrderCalcRule code "1"~"4"）。
   * 选品映射已优先写入目录「住院临时医嘱拆分属性」thoPartAttributeEnum。
   */
  partAttributeEnum?: string;
  /** 默认单次剂量（剂量单位） */
  dose?: number;
  /** 单次最小剂量（剂量单位） */
  minUnit?: number;
  /** 单次最大剂量（剂量单位） */
  maxUnit?: number;
  /** 医保等级码（CHRGITM_LV） */
  chrgitmLv?: number | string;
  /** 医保等级展示（甲类/乙类/丙类） */
  chrgitmLvText?: string;
  /** 中药特殊煎法术语码（目录 dosage_instruction） */
  dosageInstruction?: string;
  /** 中药特殊煎法展示名 */
  dosageInstructionDictText?: string;
}

/** 病案/开立列表中药方内一味药的展示单元 */
export interface TcmAdviceListHerbLine {
  name: string;
  dose: string;
}

/** 开立页主表行（含嵌入编辑卡用的虚拟行） */
export interface AdviceRowItem {
  key: string;
  isEditor?: boolean;
  status: string;
  type: string;
  content: string;
  /** 起止时间列·开立时间（仅时间文案，人名见 orderingDoctor） */
  startTime: string;
  /** 起止时间列·停嘱时间（仅时间文案；未停嘱为空） */
  endTime?: string;
  /** 接口原始开立时间（改时 DatePicker 回填） */
  openedTimeRaw?: string;
  /** 接口原始停嘱时间（改时 DatePicker 回填） */
  stopTimeRaw?: string;
  /** 停嘱人姓名（改停嘱时间门禁/展示） */
  stopperName?: string;
  /** 停嘱校对人主键；非空时禁止取消停嘱 */
  stopPerformerCheckId?: string;
  extension: string;
  lineTotalAmount: string;
  diagnosisSummary: string;
  orderingDoctor: string;
  skinTestText: string;
  /** 皮试结果 code（AllergyIntolerance clinicalStatus），驱动 Tag 颜色 */
  skinTestOutcomeCode?: string;
  /** 皮试检查锚定的皮试药请求主键；非空表示伴随行，复制时排除 */
  basedOnMedicationRequestId?: string;
  /** 术前嘱托锚定的术式 requestId；普通嘱托为空 */
  basedOnServiceRequestId?: string;
  /** 长嘱皮试药换批提示：建议追加皮试检查 */
  needAppendSkinTestFlag?: boolean;
  dosageText?: string;
  groupItems?: Array<AdviceDrugItem | DrugGroupDisplayItem>;
  mergedAdviceRows?: AdviceRowItem[];
  /**
   * 申请单主行下挂的派生辅助行（耗材 / 采血费等诊疗费用）。
   * 仅展示用；签发等资源操作经 flatten 展开。
   */
  serviceApplyBoundRows?: AdviceRowItem[];
  productTableName?: string;
  /** 产品业务编码（采血费等按此识别） */
  productBusNo?: string;
  sortNumber?: number;
  skinTestFlag?: boolean;
  resourceType?: string;
  requestId?: string;
  groupId?: string;
  statusEnum?: string;
  /** 住院列表：LONG_TERM / TEMPORARY / DISCHARGE_MEDICATION */
  therapyTypeCode?: string;
  /** 住院列表：治疗类型展示文案 */
  therapyTypeText?: string;
  /** 嘱托正文回显（列表内容列优先） */
  entrustContent?: string;
  /** 嘱托细分类型回显 */
  entrustTypeEnum?: string;
  /** 是否当前登录医师开立（结算后嘱托改错按钮预判） */
  isAuthoredByCurrentUser?: boolean;
  /** 麻醉方法字典码（手术嘱托） */
  anesthesiaMethodCode?: string;
  /** 麻醉医师主键（手术嘱托） */
  anesthetistId?: string;
  /** 医嘱备注回显（编辑卡 / 暂存） */
  remark?: string;
  /** 列表行频次 code（诊疗/药品编辑回填） */
  rateCode?: string;
  productDefinitionId?: string;
  /** 列表行数量（诊疗执行次数 / 药品总量等） */
  listQuantity?: number;
  adviceDisplayName?: string;
  specificationText?: string;
  conditionDefinitionName?: string;
  methodCode?: string;
  /** 列表行输液滴速编码 */
  speedCode?: string;
  /** 列表行输液滴速展示名 */
  speedName?: string;
  /** 列表注射/输液标志（injectionFlag） */
  injectionFlag?: boolean;
  listDose?: number;
  listDoseUnitCode?: string;
  /** 首日/首次用量（列表回显 → 编辑卡） */
  listFirstDose?: number;
  listFirstDoseUnitCode?: string;
  /** 首日用量单位展示名（列表剂量列「首日…」） */
  listFirstDoseUnitName?: string;
  /** 分次剂量序列（列表回显 → 编辑卡多框；BR-IP-ORD-037） */
  listDoseSchedule?: string;
  /** 分次用量序列（拆零；编辑卡可忽略，落库由计量框重算） */
  listQuantitySchedule?: string;
  listUnitCode?: string;
  /** 列表行单位展示名（与 listUnitCode 成对，编辑卡回显） */
  listUnitName?: string;
  /** 列表行执行次数（诊疗临时医嘱编辑回填） */
  listExecutionCount?: number;
  /** 列表行执行科室（诊疗编辑回填） */
  performOrgId?: string;
  performOrgName?: string;
  dispensePerDuration?: number;
  /** 申请单整单号（诊疗 AR 前缀 prescriptionNo，同单多行共享） */
  applyFormNo?: string;
  /** 行绑定就诊诊断 ids 串（申请单复制沿用） */
  encounterDiagnosisIds?: string;
  /** 申请单部位/样本明细（编辑弹窗回显） */
  serviceRequestDetails?: ServiceRequestDetailSummaryDto[];
  /** 诊疗服务类目 code（26=护理级别） */
  serviceCategoryEnum?: string;
  /** 目录分类码（与 serviceCategoryEnum 对齐时可用于识别护理级别） */
  catalogCategoryCode?: string;
  /** 医嘱优先级 code（加急=EM） */
  priorityEnum?: string;
  /** 医保项目等级码（CHRGITM_LV） */
  chrgitmLv?: number | string;
  /** 医保项目等级展示（甲类/乙类/丙类） */
  chrgitmLvText?: string;
  /** 口服一盒一点剩余文案（已吃/剩余/下次领盒） */
  oralPackageRemainText?: string;
  oralPackageBatchInventoryApplied?: boolean;
  /** 中药饮片行（tcm_flag）；病案首页按方合并后仍为 true */
  tcmFlag?: boolean;
  /** 中药方号（同方合并键） */
  prescriptionNo?: string;
  /** 中药付数 */
  chineseHerbsDoseQuantity?: number | string;
  /** 特殊煎法展示名 */
  dosageInstructionText?: string;
  /** 单次剂量展示串（中药味剂量） */
  dosageDisplay?: string;
  /** 中药方折叠后的饮片行（一张方一行） */
  tcmHerbLines?: TcmAdviceListHerbLine[];
  /** 中药方标题（如中药汤剂） */
  tcmPrescriptionTitle?: string;
  /** 中药方闭合行：用法/付数 */
  tcmClosingMeta?: string;
  /** 代煎 companion 展示（挂在方下行） */
  tcmDecoctionText?: string;
}

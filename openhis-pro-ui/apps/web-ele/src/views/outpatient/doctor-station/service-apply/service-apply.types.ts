import type {
  AdvicePackageChildItemDto,
  DoctorStationAdviceCatalogRowDto,
  ServiceApplyFormDetailItemRequest,
} from '#/api/doctor-station/advice.types';

/** 申请单类型：检验 / 检查 / 治疗（AS-OP-DOR-003 BR-REQ-003） */
export type ServiceApplyKind = 'exam' | 'lab' | 'treatment';

/** 目录行（与 `DoctorStationAdviceCatalogRowDto` 一致，不做字段改名） */
export type ServiceApplyCatalogRow = DoctorStationAdviceCatalogRowDto;

/** 诊疗模板绑定的带出项（耗材可改；合管采血费只读，落库为独立 SR） */
export interface ServiceApplyBoundConsumable {
  key: string;
  targetItemId: string;
  targetItemName: string;
  /** 目标业务编码（采血费按保留 bus_no 识别） */
  targetItemBusNo?: string;
  quantity: number;
  unitCode: string;
  unitName?: string;
  /** 目标表；缺省按耗材；采血费为 wkf_activity_definition */
  targetProductTableName?: string;
  /** 合管采血费等诊疗派生：卡内只读不可删 */
  readOnly?: boolean;
}

/** 已选申请行：保存字段与 `ServiceApplyFormLineRequest` 对齐，另加 UI 辅助字段 */
export interface ServiceApplySelectedItem {
  rowKey: string;
  catalogRowKey: string;
  activityDefinitionId: string;
  activityName: string;
  /** 目录业务编码；采血费等内置项按此识别（组套主项与合管带出去重） */
  activityBusNo?: string;
  /** UI：单次执行数量；保存时 × 本行 executionCount 写入账单 quantity */
  quantity: number;
  /** UI：本行执行次数（默认 1）；落库 ServiceRequest.execution_count */
  executionCount: number;
  /**
   * 住院申请单行治疗类型：LONG_TERM / TEMPORARY；默认临时。
   * 门诊不展示、不提交。
   */
  therapyTypeCode?: string;
  /**
   * 住院申请单行频次 code（长期必填）。
   * 门诊不展示、不提交。
   */
  rateCode?: string;
  unitCode: string;
  /** 单位展示名（耗材打印优先于 unitCode） */
  unitName?: string;
  /**
   * 打印数量用目录单位（耗材「1支」）；缺省诊疗固定「次」（院点开关打开时）。
   */
  printQuantityUseCatalogUnit?: boolean;
  /** 展示单价，来自目录 `unitPrice` */
  unitPrice: number;
  /** 医保等级展示（甲类/乙类/丙类）；仅展示，不参与分支 */
  chrgitmLvText?: string;
  remark?: string;
  detailItems: ServiceApplyFormDetailItemRequest[];
  /** 带出耗材是否已尝试加载（区分「无绑定」与「加载中/失败」） */
  boundConsumablesLoaded?: boolean;
  /** 诊疗绑定的带出耗材，可在卡内改数量或删行 */
  boundConsumables?: ServiceApplyBoundConsumable[];
  /** 医嘱优先级 code（按项目加急=EM；空=非急） */
  priorityEnum?: string;
  /**
   * 费用性质（合同）主键；保存写入 service_request.contract_id。
   * 空则后端按就诊默认费别回填；复制/编辑回填源行时带上。
   */
  contractId?: string;
  /**
   * 带子项诊疗的目录子项（列表不展示；院点**检验**申请单打印展开用）。
   */
  packageChildren?: AdvicePackageChildItemDto[];
  /**
   * 由申请单组套套用加入；签发时跳过绑定/合管自动带出（BR-ORD-038）。
   */
  fromOrderTemplate?: boolean;
}

/** 弹窗顶部患者摘要（展示用，非申请单保存契约） */
export interface ServiceApplyPatientSummary {
  patientName: string;
  genderText: string;
  ageText: string;
  encounterNo: string;
  feeNatureText: string;
}

/** 申请单诊断下拉项（就诊诊断主键 + 展示名） */
export interface ServiceApplyDiagnosisOption {
  label: string;
  value: string;
  conditionDefinitionId?: string;
}

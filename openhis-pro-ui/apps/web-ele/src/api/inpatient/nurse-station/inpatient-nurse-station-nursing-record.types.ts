/** 住院护士站护理记录（nurseStationNursingRecord）请求/响应类型 */

export interface NurseStationNursingRecordViewModeOptionDto {
  code?: null | string;
  defaultSelected?: boolean | null;
  displayText?: null | string;
}

export interface NurseStationNursingRecordEnumOptionDto {
  label?: null | string;
  value?: null | string;
}

/** 护理评估单选+说明（与后台 NursingAssessmentCheckboxGroupDto 对齐） */
export interface NurseStationNursingAssessmentChoiceDto {
  detail?: null | string;
  items?: null | string[];
  value?: null | string;
}

/** 护理评估单结构化载荷（对齐纸质图二；禁止透出 JSON 串） */
export interface NurseStationNursingAssessmentPayloadDto {
  acceptance?: null | string;
  activity?: null | NurseStationNursingAssessmentChoiceDto;
  admissionDiagnosis?: null | string;
  admissionEducation?: null | string;
  admissionMethod?: null | string;
  admissionTime?: null | string;
  age?: null | string;
  allergen?: null | NurseStationNursingAssessmentChoiceDto;
  appetite?: null | string;
  assessDate?: null | string;
  assessorId?: null | string;
  assessorName?: null | string;
  bedNo?: null | string;
  bloodPressure?: null | string;
  caregiverAwareness?: null | string;
  catheterReplaceDate?: null | string;
  chiefComplaint?: null | string;
  consciousness?: null | string;
  constipationDays?: null | string;
  constipationTimes?: null | string;
  defecation?: null | string;
  department?: null | string;
  diarrheaTimes?: null | string;
  diet?: null | string;
  drinking?: null | NurseStationNursingAssessmentChoiceDto | string;
  drinkingYears?: null | string;
  drugAllergy?: null | NurseStationNursingAssessmentChoiceDto;
  education?: null | string;
  educationMethod?: null | string | string[];
  educationTarget?: null | string | string[];
  ethnicity?: null | string;
  facialExpression?: null | string;
  gender?: null | string;
  height?: null | string;
  illnessAwareness?: null | string;
  inpatientNo?: null | string;
  language?: null | string;
  lastDefecationTime?: null | string;
  mentalState?: null | string;
  name?: null | string;
  nursingMeasures?: null | string;
  nutrition?: null | string;
  occupation?: null | string;
  oralMucosa?: null | string;
  pastHistory?: null | NurseStationNursingAssessmentChoiceDto;
  position?: null | string;
  preference?: null | NurseStationNursingAssessmentChoiceDto;
  pulse?: null | string;
  respiratory?: null | string;
  secondhandSmoke?: null | string;
  selfCare?: null | string;
  skinColor?: null | string;
  skinElasticity?: null | NurseStationNursingAssessmentChoiceDto | string;
  skinElasticityDegree?: null | string;
  skinIntegrity?: null | NurseStationNursingAssessmentChoiceDto;
  skinIntegritySize?: null | string;
  sleep?: null | string;
  sleepAid?: null | NurseStationNursingAssessmentChoiceDto;
  smoking?: null | NurseStationNursingAssessmentChoiceDto;
  smokingYears?: null | string;
  stomaSite?: null | string;
  temperature?: null | string;
  urination?: null | string;
  weight?: null | string;
}

/** 血糖监测表一日时段载荷（对齐纸质七列；禁止透出 JSON 串） */
export interface NurseStationNursingGlucosePayloadDto {
  afterBreakfast2h?: null | string;
  afterDinner2h?: null | string;
  afterLunch2h?: null | string;
  beforeDinner?: null | string;
  beforeLunch?: null | string;
  beforeSleep?: null | string;
  fasting?: null | string;
}

export interface NurseStationNursingRecordRowDto {
  /** 评估单结构化载荷（仅 docKind=ASSESSMENT） */
  assessmentPayload?: null | NurseStationNursingAssessmentPayloadDto;
  bloodPressure?: null | string;
  conditionMeasure?: null | string;
  consciousness?: null | string;
  /** 护理子单据种类 RECORD/ASSESSMENT/GLUCOSE */
  docKind?: null | string;
  /** 血糖监测表一日时段载荷（仅 docKind=GLUCOSE） */
  glucosePayload?: null | NurseStationNursingGlucosePayloadDto;
  heartRate?: null | string;
  intakeAmount?: null | string;
  intakeName?: null | string;
  intakeRoute?: null | string;
  nurseSignature?: null | string;
  outputAmount?: null | string;
  outputColorCharacter?: null | string;
  outputName?: null | string;
  oxygenFlow?: null | string;
  oxygenMode?: null | string;
  oxygenRate?: null | string;
  oxygenSaturation?: null | string;
  pupilLeft?: null | string;
  pupilRight?: null | string;
  pulse?: null | string;
  recordDate?: null | string;
  recordTime?: null | string;
  respiratory?: null | string;
  skinStatus?: null | string;
  temperature?: null | string;
  tubeCare?: null | string;
  vitalSignId?: null | string;
}

export interface NurseStationNursingRecordPaperHeaderDto {
  admitAt?: null | string;
  age?: null | string;
  bedNo?: null | string;
  dischargeAt?: null | string;
  gender?: null | string;
  inpatientNo?: null | string;
  /** 患者病历号（主档 busNo；评估单「病历号」取此值） */
  patientBusNo?: null | string;
  /** 病案号（主档 medcasno，可空） */
  medcasno?: null | string;
  name?: null | string;
  wardName?: null | string;
}

/** 护理 init 内联的单据种类选项（来自 doc_kind_def_org，已回落 label/uiKey） */
export interface NurseStationNursingDocKindOptionDto {
  code?: null | string;
  label?: null | string;
  printTemplateCode?: null | string;
  uiKey?: null | string;
}

export interface LoadNurseStationNursingRecordInitResponse {
  /** 意识下拉选项（术语 consciousness_code） */
  consciousnessOptions?: NurseStationNursingRecordEnumOptionDto[] | null;
  /** 默认单据种类编码；无法解析时后台回落 RECORD */
  defaultDocKind?: null | string;
  /** 当前组织启用的单据种类下拉（库表；前端按本院点已实现纸面再过滤） */
  docKindOptions?: NurseStationNursingDocKindOptionDto[] | null;
  /** 有效种类大于 1 时为 true */
  docKindSwitchEnabled?: boolean | null;
  defaultWeekRangeDescription?: null | string;
  viewModeOptions?: NurseStationNursingRecordViewModeOptionDto[] | null;
  vitalSignItemOptions?: NurseStationNursingRecordEnumOptionDto[] | null;
}

export interface ListNurseStationNursingRecordsRequest {
  /** 护理子单据种类 RECORD/ASSESSMENT/GLUCOSE；空则后台按 RECORD */
  docKind?: string;
  encounterId: string;
  patientId: string;
  recordedAtFrom?: string;
  recordedAtTo?: string;
  sortAsc?: boolean;
}

export interface ListNurseStationNursingRecordsResponse {
  paperHeader?: NurseStationNursingRecordPaperHeaderDto | null;
  rows?: NurseStationNursingRecordRowDto[] | null;
}

/** 单条保存请求字段（与批量行项同构，另含就诊上下文） */
export interface SaveNurseStationNursingRecordRequest {
  assessmentPayload?: null | NurseStationNursingAssessmentPayloadDto;
  bloodPressure?: null | string;
  conditionMeasure?: null | string;
  consciousness?: null | string;
  docKind?: null | string;
  glucosePayload?: null | NurseStationNursingGlucosePayloadDto;
  encounterId: string;
  heartRate?: null | string;
  intakeAmount?: null | string;
  intakeName?: null | string;
  intakeRoute?: null | string;
  nurseSignature?: null | string;
  /** 护士签名对应医务人员 id */
  recorderId?: null | string;
  outputAmount?: null | string;
  outputColorCharacter?: null | string;
  outputName?: null | string;
  oxygenFlow?: null | string;
  oxygenMode?: null | string;
  oxygenRate?: null | string;
  oxygenSaturation?: null | string;
  patientId: string;
  pupilLeft?: null | string;
  pupilRight?: null | string;
  pulse?: null | string;
  recordDate: string;
  recordTime?: null | string;
  respiratory?: null | string;
  skinStatus?: null | string;
  temperature?: null | string;
  tubeCare?: null | string;
  vitalSignId?: null | string;
}

export interface SaveNurseStationNursingRecordResponse {
  row?: NurseStationNursingRecordRowDto | null;
}

export interface SaveNurseStationNursingRecordBatchItemRequest {
  assessmentPayload?: null | NurseStationNursingAssessmentPayloadDto;
  bloodPressure?: null | string;
  conditionMeasure?: null | string;
  consciousness?: null | string;
  docKind?: null | string;
  glucosePayload?: null | NurseStationNursingGlucosePayloadDto;
  heartRate?: null | string;
  intakeAmount?: null | string;
  intakeName?: null | string;
  intakeRoute?: null | string;
  nurseSignature?: null | string;
  /** 护士签名对应医务人员 id */
  recorderId?: null | string;
  outputAmount?: null | string;
  outputColorCharacter?: null | string;
  outputName?: null | string;
  oxygenFlow?: null | string;
  oxygenMode?: null | string;
  oxygenRate?: null | string;
  oxygenSaturation?: null | string;
  pupilLeft?: null | string;
  pupilRight?: null | string;
  pulse?: null | string;
  recordDate?: string;
  recordTime?: null | string;
  respiratory?: null | string;
  rowType?: null | string;
  skinStatus?: null | string;
  temperature?: null | string;
  tubeCare?: null | string;
  vitalSignId?: null | string;
}

export interface SaveNurseStationNursingRecordsBatchRequest {
  encounterId: string;
  patientId: string;
  records: SaveNurseStationNursingRecordBatchItemRequest[];
}

export interface SaveNurseStationNursingRecordsBatchResponse {
  rows?: NurseStationNursingRecordRowDto[] | null;
  savedCount?: null | number;
}

export interface DeleteNurseStationNursingRecordRequest {
  encounterId: string;
  patientId: string;
  vitalSignId: string;
}

export interface DeleteNurseStationNursingRecordResponse {
  success?: boolean;
}

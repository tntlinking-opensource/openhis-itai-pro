/**
 * 门诊医生站 · 日志 API 类型（AS-OP-DOR-012 IF-DOR-40/41）。
 * 雪花 ID 一律 string，禁止 Number。
 */

/** IF-DOR-40 加载请求 */
export interface GetOutpatientLogRequest {
  encounterId: string;
  patientId: string;
}

/** 门诊日志详情（产品全集） */
export interface OutpatientLogDetailDto {
  encounterId?: string;
  patientId?: string;
  visitDate?: string;
  patientName?: string;
  genderEnum?: string;
  genderEnumText?: string;
  ageText?: string;
  birthDate?: string;
  idCard?: string;
  prfsEnum?: string;
  prfsEnumText?: string;
  populationCategoryText?: string;
  insutype?: string;
  address?: string;
  phone?: string;
  onsetText?: string;
  /** 初复诊：`1`=初诊、`0`=复诊 */
  firstEnum?: string;
  firstEnumText?: string;
  /** 本诊全部已开立诊断名，换行分隔（只读展示） */
  preliminaryDiagnosis?: string;
  /** 主诊定义主键（可空；日志页不再回写诊断） */
  conditionDefinitionId?: string;
  treatmentMethod?: string;
  healthGuidance?: string;
  doctorName?: string;
  organizationName?: string;
}

/** IF-DOR-40 响应 */
export interface GetOutpatientLogResponse {
  detail?: OutpatientLogDetailDto;
}

/** IF-DOR-41 保存请求 */
export interface SaveOutpatientLogRequest {
  encounterId: string;
  patientId: string;
  /** 当前院点可见字段键（服务端仅校验列表内非空） */
  requiredFieldKeys: string[];
  patientName?: string;
  genderEnum?: string;
  birthDate?: string;
  idCard?: string;
  prfsEnum?: string;
  address?: string;
  phone?: string;
  onsetText?: string;
  firstEnum?: string;
  /** 可选；含换行的多诊断展示文案保存侧忽略；诊断改在诊断录入 */
  preliminaryDiagnosis?: string;
  conditionDefinitionId?: string;
  treatmentMethod?: string;
  healthGuidance?: string;
}

/** IF-DOR-41 响应 */
export interface SaveOutpatientLogResponse {
  detail?: OutpatientLogDetailDto;
}

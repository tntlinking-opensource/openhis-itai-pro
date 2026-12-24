/**
 * 门诊日志 Tab 表单模型（与 OutpatientLogDetailDto 字段键对齐）。
 */

/** 产品全集字段键 */
export type OutpatientLogFieldKey =
  | 'visitDate'
  | 'patientName'
  | 'genderEnum'
  | 'ageText'
  | 'idCard'
  | 'prfsEnum'
  | 'populationCategoryText'
  | 'address'
  | 'phone'
  | 'onsetText'
  | 'firstEnum'
  | 'preliminaryDiagnosis'
  | 'treatmentMethod'
  | 'healthGuidance'
  | 'doctorName';

/** 表单可编辑态（含只读回显字段） */
export interface OutpatientLogFormState {
  encounterId: string;
  patientId: string;
  visitDate: string;
  patientName: string;
  genderEnum: string;
  ageText: string;
  birthDate: string;
  idCard: string;
  prfsEnum: string;
  populationCategoryText: string;
  address: string;
  phone: string;
  onsetText: string;
  /** `1` 初诊 / `0` 复诊 */
  firstEnum: string;
  preliminaryDiagnosis: string;
  conditionDefinitionId: string;
  treatmentMethod: string;
  healthGuidance: string;
  doctorName: string;
}

/** 初复诊码 */
export const OUTPATIENT_LOG_FIRST_VISIT = '1';
export const OUTPATIENT_LOG_FOLLOW_UP = '0';

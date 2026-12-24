/** 登记列表状态筛选（与后端 InpatientRegistrationConstants 一致） */
export const REGISTRATION_LIST_STATUS = {
  PLANNED: 'PLANNED',
  WAIT_ADMISSION: 'WAIT_ADMISSION',
  ADMITTED: 'ADMITTED',
  PRE_ADMISSION: 'PRE_ADMISSION',
  ON_HOLD: 'ON_HOLD',
  PENDING: 'PENDING',
  COMPLETED: 'COMPLETED',
  DISCHARGED: 'DISCHARGED',
  CANCELLED: 'CANCELLED',
  ENTERED_IN_ERROR: 'ENTERED_IN_ERROR',
} as const;

export type RegistrationListStatus =
  (typeof REGISTRATION_LIST_STATUS)[keyof typeof REGISTRATION_LIST_STATUS];

/** 登记状态筛选项（对齐住院 IMP 状态展示文案） */
export const REGISTRATION_LIST_STATUS_OPTIONS = [
  { label: '待登记', value: REGISTRATION_LIST_STATUS.PLANNED },
  { label: '待入科', value: REGISTRATION_LIST_STATUS.WAIT_ADMISSION },
  { label: '已入科', value: REGISTRATION_LIST_STATUS.ADMITTED },
  { label: '预入院', value: REGISTRATION_LIST_STATUS.PRE_ADMISSION },
  { label: '暂离', value: REGISTRATION_LIST_STATUS.ON_HOLD },
  { label: '待结算', value: REGISTRATION_LIST_STATUS.PENDING },
  { label: '已结算', value: REGISTRATION_LIST_STATUS.COMPLETED },
  { label: '已出院', value: REGISTRATION_LIST_STATUS.DISCHARGED },
  { label: '取消登记', value: REGISTRATION_LIST_STATUS.CANCELLED },
  { label: '错误录入', value: REGISTRATION_LIST_STATUS.ENTERED_IN_ERROR },
] as const;

/** 就诊状态 code（EncounterStatus） */
export const ENCOUNTER_STATUS = {
  PLANNED: 'PLANNED',
  REGISTERED: 'REGISTERED',
  IN_PROGRESS: 'IN_PROGRESS',
  CANCELLED: 'CANCELLED',
} as const;

/** 行政性别 code（AdministrativeGender） */
export const GENDER_OPTIONS = [
  { label: '男性', value: 'MALE' },
  { label: '女性', value: 'FEMALE' },
  { label: '未知', value: 'UNKNOWN' },
] as const;

export {
  FALLBACK_DEFAULT_PAY_CHANNEL as DEFAULT_PAY_CHANNEL_CODE,
  FALLBACK_PAY_CHANNEL_OPTIONS as PAY_CHANNEL_OPTIONS,
} from '#/utils/payment/payment-channel-options';

/** @deprecated 禁止使用中文当民族码；请用 {@link NATY_OPTIONS}（chs/demographics-dict）。 */
export { NATY_OPTIONS as ETHNICITY_OPTIONS } from '#/chs/constants/demographics-dict';

/** 住院医保医疗类别：普通住院（2401 默认 med_type=21）。 */
export const INPATIENT_MED_TYPE = '21';

/** 诊断类别（联调前静态选项，页面已不展示） */
export const DIAGNOSIS_CATEGORY_OPTIONS = [
  { label: '普通住院', value: 'GENERAL' },
  { label: '日间手术', value: 'DAY_SURGERY' },
  { label: '日间病房', value: 'DAY_WARD' },
] as const;

export const DEFAULT_DIAGNOSIS_CATEGORY = 'GENERAL';

/** 门诊转住院默认入院途径码（与医保 adm_way / in_way_code=2「门诊」对齐） */
export const DEFAULT_IN_WAY_CODE_OUTPATIENT_TRANSFER = '2';

/** 默认入院类型码（与后端 admit_source_code 术语 code=6「常规」对齐） */
export const DEFAULT_ADMIT_SOURCE_CODE_ROUTINE = '6';

/** 默认病情优先级码（与后端 adm_cond_code 术语 code=3「一般」对齐） */
export const DEFAULT_ADM_COND_CODE_GENERAL = '3';

/**
 * 治疗类别（医保 trt_type；与病案首页 TRT_TYPE_OPTIONS 同码）。
 * 登记采集后写入 adm_encounter.trt_type_code → 病案 autoFill。
 */
export const TRT_TYPE_OPTIONS = [
  { label: '西医', value: '1' },
  { label: '中医', value: '2.1' },
  { label: '民族医', value: '2.2' },
  { label: '中西医', value: '3' },
] as const;

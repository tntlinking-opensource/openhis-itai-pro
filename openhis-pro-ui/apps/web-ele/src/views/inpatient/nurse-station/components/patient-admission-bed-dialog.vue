<script setup lang="ts">
import type {
  AdmissionVitalSignSubmitDto,
  OptionDto,
  PatientDetailDto,
} from '#/api/inpatient/nurse-station/inpatient-nurse-station.types';
import type { AdmissionBedOperationIntent } from '../services/admission-bed-operation';
import type { NurseStationModulePatient } from './nurse-station-module-patient.types';
import type { PatientItem } from '../types';

import { computed, reactive, ref, watch } from 'vue';

import dayjs from 'dayjs';
import {
  ElButton,
  ElForm,
  ElFormItem,
  ElInput,
  ElMessage,
  ElOption,
  ElSelect,
} from 'element-plus';

import {
  httpGetPatientDetail,
  httpLoadAdmissionParticipantInit,
  httpSavePatientInfo,
} from '#/api/inpatient/nurse-station/inpatient-nurse-station.http';
import { httpExecuteBedOperation } from '#/api/inpatient/nurse-station/inpatient-nurse-station-atd.http';
import AppDialog from '#/components/app-dialog.vue';
import PatientAllergyHistoryPanel from '#/components/clinical/patient-allergy-history-panel.vue';
import { useRequest } from '#/hooks/use-request';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { isStaleCrossRoleError } from '#/utils/http/stale-cross-role-error';
import { isEncounterClinicalOrderMutationBlocked } from '#/utils/inpatient/encounter-clinical-order-gate';
import { normalizeAdmCondTermCode } from '#/utils/terminology/resolve-adm-cond-code-label';
import { normalizeTerminologyOptions } from '#/utils/terminology/resolve-terminology-option-label';
import { DEFAULT_ADM_COND_CODE_GENERAL } from '#/views/inpatient/charge/register/inpatient-register.constants';
import { SHOW_ADMISSION_RESPIRATORY } from '#/views/inpatient/nurse-station/components/admission-vitals.config';

import {
  admissionBedConfirmLabel,
  admissionBedDialogTitle,
  buildExecuteBedOperationFromIntent,
} from '../services/admission-bed-operation';
import {
  bedOperationSuccessMessage,
  ENCOUNTER_STATUS_REGISTERED,
} from '../services/execute-bed-operation';
import {
  buildParticipantSubmitRows,
  mapParticipantsToFormIds,
  mergeParticipantsIntoOptionLists,
} from '../services/map-patient-detail-participants';
import { loadPrintPendingRows } from '../print-center/load-print-pending';
import { printInpatientPrintCenter } from '../print-center/print-center-print';
import PatientInfoCard from './patient-info-card.vue';

defineOptions({
  name: 'InpatientNurseStationPatientAdmissionBedDialog',
});

interface Props {
  /** 列表行摘要（详情加载前展示） */
  patient: PatientItem | null;
  /** 拖放/选床后的待确认写操作；无则仅维护患者信息 */
  bedOperation: AdmissionBedOperationIntent | null;
  regionNameById: Record<string, string>;
  wardNameById: Record<string, string>;
}

const props = withDefaults(defineProps<Props>(), {
  patient: null,
  bedOperation: null,
  regionNameById: () => ({}),
  wardNameById: () => ({}),
});

const visible = defineModel<boolean>({ default: false });

const emit = defineEmits<{
  saved: [];
}>();

const detail = ref<PatientDetailDto | null>(null);
const doctorOptions = ref<OptionDto[]>([]);
const primaryNurseOptions = ref<OptionDto[]>([]);
const admCondCodeOptions = ref<OptionDto[]>([]);
/** 打开弹窗时回填的入院体征快照；用于判断后续保存是否需要再写体征 */
const loadedAdmissionVitals = ref<AdmissionVitalSignSubmitDto | undefined>();

const vitalForm = reactive({
  heightCm: '',
  weightKg: '',
  temperature: '',
  heartRate: '',
  pulse: '',
  respiratory: '',
  bloodPressureHigh: '',
  bloodPressureLow: '',
});

const admissionForm = reactive({
  inpatientDoctorId: '',
  attendingDoctorId: '',
  chiefDoctorId: '',
  primaryNurseId: '',
  priorityEnum: DEFAULT_ADM_COND_CODE_GENERAL,
  admissionTimeDisplay: '',
});

const detailRequest = useRequest(httpGetPatientDetail, { manual: true });
const saveRequest = useRequest(httpSavePatientInfo, { manual: true });
const bedOperationRequest = useRequest(httpExecuteBedOperation, {
  manual: true,
  refreshOnStale: () => {
    emit('saved');
  },
});

const dialogTitle = computed(() => admissionBedDialogTitle(props.bedOperation));
const confirmButtonLabel = computed(() => admissionBedConfirmLabel(props.bedOperation));

const dialogLoading = computed(
  () =>
    detailRequest.loading.value || saveRequest.loading.value || bedOperationRequest.loading.value,
);

/** 打印腕带中 */
const printingWristband = ref(false);
/** 打印床头卡中 */
const printingBedCard = ref(false);

const encounterId = computed(() => props.patient?.id ?? '');

/** 过敏史写接口用患者主键（详情优先，列表摘要兜底） */
const allergyPatientId = computed(
  () => preserveApiIdForRequest(detail.value?.patientId ?? props.patient?.patientId) ?? '',
);

/** 过敏史写接口用就诊主键 */
const allergyEncounterId = computed(() => preserveApiIdForRequest(encounterId.value) ?? '');

/** 出院/待结算/已结算时过敏史只读 */
const allergyReadOnly = computed(() =>
  isEncounterClinicalOrderMutationBlocked(detail.value?.statusEnum ?? props.patient?.statusEnum),
);

const allergyHistoryPanelRef = ref<{ persist: (silent?: boolean) => Promise<void> } | null>(null);

/** 体征卡保存时顺带提交过敏史文本 */
async function persistAllergyHistory() {
  if (allergyReadOnly.value) {
    return;
  }
  await allergyHistoryPanelRef.value?.persist(true);
}

/** 患者姓名（打印/成功提示） */
const patientName = computed(
  () => (detail.value?.patientName ?? props.patient?.name ?? '—').trim() || '—',
);

/** 互换时展示对手信息 */
const swapPartnerHint = computed(() => {
  const op = props.bedOperation;
  if (op?.type !== 'swap' || !op.swapPartnerName) {
    return '';
  }
  return `将与「${op.swapPartnerName}」（床位 ${op.targetBedName}）互换`;
});

/** 入院科室（病区）只读 */
const admissionDepartment = computed(() => {
  const op = props.bedOperation;
  if (op) {
    return op.targetRegionName;
  }
  return (
    (detail.value?.wardName ?? props.regionNameById[props.patient?.regionId ?? ''] ?? '—').trim() ||
    '—'
  );
});

/** 入院病区只读 */
const admissionWard = computed(() => {
  const op = props.bedOperation;
  if (op) {
    return op.targetHouseName;
  }
  return (
    (detail.value?.houseName ?? props.wardNameById[props.patient?.wardId ?? ''] ?? '—').trim() ||
    '—'
  );
});

/** 入住床位只读 */
const assignedBed = computed(() => {
  const op = props.bedOperation;
  if (op) {
    return op.targetBedName;
  }
  return (detail.value?.bedName ?? props.patient?.bedNo ?? '未分床').trim() || '未分床';
});

/** 入科时间回显：待入科取当前精确时分秒；已入科读后端 start_time/admissionTime */
function resolveAdmissionTimeDisplay(row: PatientDetailDto): string {
  const status = (row.statusEnum ?? '').trim();
  if (status === ENCOUNTER_STATUS_REGISTERED) {
    return dayjs().format('YYYY-MM-DD HH:mm:ss');
  }
  const admissionRaw = (row.admissionTime ?? row.startTime ?? '').trim();
  if (!admissionRaw) {
    return dayjs().format('YYYY-MM-DD HH:mm:ss');
  }
  const parsed = dayjs(admissionRaw);
  return parsed.isValid() ? parsed.format('YYYY-MM-DD HH:mm:ss') : admissionRaw;
}

/** 重置体征与入院表单 */
function resetForms() {
  vitalForm.heightCm = '';
  vitalForm.weightKg = '';
  vitalForm.temperature = '';
  vitalForm.heartRate = '';
  vitalForm.pulse = '';
  vitalForm.respiratory = '';
  vitalForm.bloodPressureHigh = '';
  vitalForm.bloodPressureLow = '';
  loadedAdmissionVitals.value = undefined;
  admissionForm.inpatientDoctorId = '';
  admissionForm.attendingDoctorId = '';
  admissionForm.chiefDoctorId = '';
  admissionForm.primaryNurseId = '';
  admissionForm.priorityEnum = DEFAULT_ADM_COND_CODE_GENERAL;
  admissionForm.admissionTimeDisplay = '';
}

/** 归一化体征块字段，便于比较是否改动 */
function normalizeAdmissionVitalSigns(
  vitals?: AdmissionVitalSignSubmitDto,
): Required<
  Pick<
    AdmissionVitalSignSubmitDto,
    | 'heightCm'
    | 'weightKg'
    | 'temperature'
    | 'heartRate'
    | 'pulse'
    | 'respiratory'
    | 'bloodPressureHigh'
    | 'bloodPressureLow'
  >
> {
  const pulseOrHeartRate = (vitals?.pulse ?? '').trim() || (vitals?.heartRate ?? '').trim();
  return {
    heightCm: (vitals?.heightCm ?? '').trim(),
    weightKg: (vitals?.weightKg ?? '').trim(),
    temperature: (vitals?.temperature ?? '').trim(),
    heartRate: pulseOrHeartRate,
    pulse: pulseOrHeartRate,
    respiratory: (vitals?.respiratory ?? '').trim(),
    bloodPressureHigh: (vitals?.bloodPressureHigh ?? '').trim(),
    bloodPressureLow: (vitals?.bloodPressureLow ?? '').trim(),
  };
}

/** 体征块是否至少有一项非空 */
function hasAnyAdmissionVitalValue(vitals?: AdmissionVitalSignSubmitDto): boolean {
  const normalized = normalizeAdmissionVitalSigns(vitals);
  return Object.values(normalized).some((value) => Boolean(value));
}

/** 当前表单相对打开时快照是否有改动 */
function isAdmissionVitalsChangedFromLoaded(current?: AdmissionVitalSignSubmitDto): boolean {
  const next = normalizeAdmissionVitalSigns(current);
  const prev = normalizeAdmissionVitalSigns(loadedAdmissionVitals.value);
  return (
    next.heightCm !== prev.heightCm ||
    next.weightKg !== prev.weightKg ||
    next.temperature !== prev.temperature ||
    next.pulse !== prev.pulse ||
    next.respiratory !== prev.respiratory ||
    next.bloodPressureHigh !== prev.bloodPressureHigh ||
    next.bloodPressureLow !== prev.bloodPressureLow
  );
}

/** 体征表单 → 提交块；全空时返回 undefined */
function buildAdmissionVitalSignsFromForm(): AdmissionVitalSignSubmitDto | undefined {
  const normalized = normalizeAdmissionVitalSigns({
    heightCm: vitalForm.heightCm,
    weightKg: vitalForm.weightKg,
    temperature: vitalForm.temperature,
    heartRate: vitalForm.pulse,
    pulse: vitalForm.pulse,
    respiratory: vitalForm.respiratory,
    bloodPressureHigh: vitalForm.bloodPressureHigh,
    bloodPressureLow: vitalForm.bloodPressureLow,
  });
  if (!hasAnyAdmissionVitalValue(normalized)) {
    return undefined;
  }
  return {
    heightCm: normalized.heightCm || undefined,
    weightKg: normalized.weightKg || undefined,
    temperature: normalized.temperature || undefined,
    heartRate: normalized.heartRate || undefined,
    pulse: normalized.pulse || undefined,
    respiratory: normalized.respiratory || undefined,
    bloodPressureHigh: normalized.bloodPressureHigh || undefined,
    bloodPressureLow: normalized.bloodPressureLow || undefined,
  };
}

/**
 * 组装本次是否提交入院体征：
 * 已有入院体征且未改动 → 不提交（后续保存只改医护，不再写/新增体征）；
 * 首次填写或确有改动 → 提交（后端按入科时点 upsert，不新增第二份）。
 */
function resolveAdmissionVitalSignsForSave(): AdmissionVitalSignSubmitDto | undefined {
  const payload = buildAdmissionVitalSignsFromForm();
  if (!payload) {
    return undefined;
  }
  if (
    hasAnyAdmissionVitalValue(loadedAdmissionVitals.value) &&
    !isAdmissionVitalsChangedFromLoaded(payload)
  ) {
    return undefined;
  }
  return payload;
}

/** 详情回填块 → 体征表单 */
function applyAdmissionVitalSignsToForm(vitals?: AdmissionVitalSignSubmitDto) {
  const normalized = normalizeAdmissionVitalSigns(vitals);
  vitalForm.heightCm = normalized.heightCm;
  vitalForm.weightKg = normalized.weightKg;
  vitalForm.temperature = normalized.temperature;
  vitalForm.pulse = normalized.pulse;
  vitalForm.heartRate = normalized.heartRate;
  vitalForm.respiratory = normalized.respiratory;
  vitalForm.bloodPressureHigh = normalized.bloodPressureHigh;
  vitalForm.bloodPressureLow = normalized.bloodPressureLow;
  // 快照用归一化结果，比较时与表单口径一致
  loadedAdmissionVitals.value = hasAnyAdmissionVitalValue(normalized)
    ? {
        heightCm: normalized.heightCm || undefined,
        weightKg: normalized.weightKg || undefined,
        temperature: normalized.temperature || undefined,
        heartRate: normalized.heartRate || undefined,
        pulse: normalized.pulse || undefined,
        respiratory: normalized.respiratory || undefined,
        bloodPressureHigh: normalized.bloodPressureHigh || undefined,
        bloodPressureLow: normalized.bloodPressureLow || undefined,
      }
    : undefined;
}

/** 关闭弹窗 */
function closeDialog() {
  visible.value = false;
}

/** 弹窗患者 → 打印模块入参（腕带/床头卡字段来自列表摘要 + 详情兜底） */
function mapDialogPatientToModulePatient(item: PatientItem): NurseStationModulePatient {
  const d = detail.value;
  return {
    id: item.id,
    patientId: item.patientId ?? d?.patientId,
    encounterBusNo: item.encounterBusNo ?? d?.encounterBusNo,
    admissionAt: item.admissionTime ?? item.startTime ?? d?.admissionTime,
    inWardAt: item.startTime ?? d?.startTime,
    dischargeAt: item.endTime,
    bedNo: (d?.bedName ?? item.bedNo ?? '').trim(),
    name: (d?.patientName ?? item.name ?? '').trim(),
    gender: (d?.genderEnumText ?? item.gender ?? '').trim(),
    age: item.age,
    nurseLevel: item.level,
    feeType: (d?.contractDisplay ?? item.feeType ?? '').trim() || undefined,
    attendingDoctorName:
      (d?.attendingDoctorName ?? item.attendingDoctorName ?? '').trim() || undefined,
    primaryNurseName: (d?.primaryNurseName ?? item.primaryNurseName ?? '').trim() || undefined,
    diagnosis: item.diagnosis || d?.diagnosisSummary,
    // 入院科室：详情优先，勿漏传到腕带/床头卡打印
    organizationName: (d?.organizationName ?? item.organizationName ?? '').trim() || undefined,
    organizationId: (d?.organizationId ?? item.organizationId ?? '').trim() || undefined,
    regionName: props.regionNameById[item.regionId] || d?.wardName || '-',
    wardName: props.wardNameById[item.wardId] || d?.houseName || '-',
    pendingAudit: item.pendingAudit,
    pendingExecute: item.pendingExecute,
    accountId: item.accountId,
    accountBalance: item.accountBalance,
    accountBalanceDisplayMode: item.accountBalanceDisplayMode,
    accountBalanceSummaryText: item.accountBalanceSummaryText,
    accountBalanceSubText: item.accountBalanceSubText,
    availableBalance: item.availableBalance,
    pendingSettlementTotal: item.pendingSettlementTotal,
    lowBalanceWarning: item.lowBalanceWarning,
    riskTags: item.riskText ? [item.riskText] : [],
    statusEnum: item.statusEnum,
  };
}

/** 打印当前弹窗患者腕带 */
async function handlePrintWristband() {
  const row = props.patient;
  if (!row) {
    ElMessage.warning('患者信息未加载');
    return;
  }
  if (printingWristband.value) {
    return;
  }
  printingWristband.value = true;
  try {
    const patients = [mapDialogPatientToModulePatient(row)];
    const today = dayjs().format('YYYY-MM-DD');
    const selectedRows = await loadPrintPendingRows({
      docType: 'wristband',
      patients,
      dateFrom: today,
      dateTo: today,
      executionDeadline: `${today} 23:59:59`,
    });
    if (selectedRows.length <= 0) {
      ElMessage.warning('暂无「腕带」可打印数据');
      return;
    }
    const result = await printInpatientPrintCenter({
      docType: 'wristband',
      patients,
      selectedRows,
      dateFrom: today,
      dateTo: today,
      executionDeadline: `${today} 23:59:59`,
    });
    if (result.ok) {
      ElMessage.success(`已发送打印：腕带，共 ${result.count} 份`);
    }
  } finally {
    printingWristband.value = false;
  }
}

/** 打印当前弹窗患者床头卡 */
async function handlePrintBedCard() {
  const row = props.patient;
  if (!row) {
    ElMessage.warning('患者信息未加载');
    return;
  }
  if (printingBedCard.value) {
    return;
  }
  printingBedCard.value = true;
  try {
    const patients = [mapDialogPatientToModulePatient(row)];
    const today = dayjs().format('YYYY-MM-DD');
    const selectedRows = await loadPrintPendingRows({
      docType: 'bed_card',
      patients,
      dateFrom: today,
      dateTo: today,
      executionDeadline: `${today} 23:59:59`,
    });
    if (selectedRows.length <= 0) {
      ElMessage.warning('暂无「床头卡」可打印数据');
      return;
    }
    const result = await printInpatientPrintCenter({
      docType: 'bed_card',
      patients,
      selectedRows,
      dateFrom: today,
      dateTo: today,
      executionDeadline: `${today} 23:59:59`,
    });
    if (result.ok) {
      ElMessage.success(`已发送打印：床头卡，共 ${result.count} 份`);
    }
  } finally {
    printingBedCard.value = false;
  }
}

/** 解析当前表单适用的入院病区位置 id */
function resolveWardLocationId(): string {
  const op = props.bedOperation;
  if (op?.targetWardLocationId) {
    return op.targetWardLocationId.trim();
  }
  const fromDetail = (detail.value?.wardId ?? '').trim();
  if (fromDetail) {
    return fromDetail;
  }
  return (props.patient?.regionId ?? '').trim();
}

/**
 * 加载住院医师与责任护士下拉；院点默认主任/主治/住院医生在空位上回填。
 *
 * @returns init 响应（含院点默认主键，供打开表单时带出）
 */
async function loadParticipantOptions() {
  const orgId = detail.value?.organizationId;
  const wardLocationId = resolveWardLocationId();
  const res = await httpLoadAdmissionParticipantInit({
    ...(orgId ? { organizationId: String(orgId) } : {}),
    ...(wardLocationId ? { wardLocationId } : {}),
  });
  const merged = mergeParticipantsIntoOptionLists(
    res.doctorOptions ?? [],
    res.primaryNurseOptions ?? [],
    detail.value?.participants,
  );
  doctorOptions.value = merged.doctorOptions;
  primaryNurseOptions.value = merged.primaryNurseOptions;
  admCondCodeOptions.value = normalizeTerminologyOptions(res.admCondCodeOptions);
  return res;
}

/**
 * 院点默认医护带入患者体征卡/入科弹窗：有默认主键则覆盖回显（院点固定三角色），
 * 且须已在医生下拉中（后端会把默认医生并入 options）。
 *
 * @param defaults init 响应上的默认主任/主治/住院医生主键
 */
function applyDefaultDoctorIds(defaults: {
  defaultChiefDoctorId?: string;
  defaultAttendingDoctorId?: string;
  defaultInpatientDoctorId?: string;
}) {
  const optionValues = new Set(
    (doctorOptions.value ?? []).map((item) => String(item.value ?? '').trim()).filter(Boolean),
  );
  const chiefId = preserveApiIdForRequest(defaults.defaultChiefDoctorId) ?? '';
  const attendingId = preserveApiIdForRequest(defaults.defaultAttendingDoctorId) ?? '';
  const inpatientId = preserveApiIdForRequest(defaults.defaultInpatientDoctorId) ?? '';
  // 无任何院点默认：保持详情参与者回显
  if (!chiefId && !attendingId && !inpatientId) {
    return;
  }
  // 主任：有默认且在下拉内 → 带出（覆盖原值）
  if (chiefId && optionValues.has(chiefId)) {
    admissionForm.chiefDoctorId = chiefId;
  }
  // 主治：有默认且在下拉内 → 带出（覆盖原值）
  if (attendingId && optionValues.has(attendingId)) {
    admissionForm.attendingDoctorId = attendingId;
  }
  // 住院医生：有默认且在下拉内 → 带出（覆盖原值）
  if (inpatientId && optionValues.has(inpatientId)) {
    admissionForm.inpatientDoctorId = inpatientId;
  }
}

/** 打开时拉取患者详情并回填表单 */
async function loadDetailAndForm() {
  const id = encounterId.value;
  if (!id) {
    return;
  }
  const sameEncounter = (detail.value?.encounterId ?? props.patient?.id ?? '') === id;
  const keepVitals =
    sameEncounter && hasAnyAdmissionVitalValue(buildAdmissionVitalSignsFromForm())
      ? buildAdmissionVitalSignsFromForm()
      : undefined;
  resetForms();
  detail.value = null;
  const res = await detailRequest.run({ encounterId: id });
  const row = res.detail;
  if (!row) {
    ElMessage.warning('未获取到患者详情');
    if (keepVitals) {
      applyAdmissionVitalSignsToForm(keepVitals);
    }
    return;
  }
  detail.value = row;
  // 待入科首次分床：办理入院 / 门诊转住院带来的医生默认回显到住院医生（必填）
  const bringDoctorToInpatientDoctor =
    (row.statusEnum ?? '').trim() === ENCOUNTER_STATUS_REGISTERED;
  const participantIds = mapParticipantsToFormIds(row.participants, {
    bringDoctorToInpatientDoctor,
  });
  admissionForm.inpatientDoctorId = participantIds.inpatientDoctorId;
  admissionForm.attendingDoctorId = participantIds.attendingDoctorId;
  admissionForm.chiefDoctorId = participantIds.chiefDoctorId;
  admissionForm.primaryNurseId = participantIds.primaryNurseId;
  admissionForm.priorityEnum =
    normalizeAdmCondTermCode(row.priorityEnum) || DEFAULT_ADM_COND_CODE_GENERAL;
  applyAdmissionVitalSignsToForm(row.admissionVitalSigns);
  if (keepVitals && !hasAnyAdmissionVitalValue(row.admissionVitalSigns)) {
    applyAdmissionVitalSignsToForm(keepVitals);
  }
  admissionForm.admissionTimeDisplay = resolveAdmissionTimeDisplay(row);
  const initRes = await loadParticipantOptions();
  // 患者体征卡/入科：命中院点科室映射时强制带出默认主任/主治/住院医生
  applyDefaultDoctorIds(initRes ?? {});
}

/** 校验入院信息必填项 */
function validateAdmissionForm(): boolean {
  if (!admissionForm.inpatientDoctorId) {
    ElMessage.warning('请选择住院医生');
    return false;
  }
  if (!admissionForm.primaryNurseId) {
    ElMessage.warning('请选择责任护士');
    return false;
  }
  return true;
}

/**
 * 保存体征卡表单（医护/病情 + 入院体征）；不触发分床，保存后不关窗。
 * 有体征时须已入科（有 start_time），否则体温单锚点无法落库。
 */
async function handleSaveVitals() {
  const id = encounterId.value;
  if (!id) {
    return;
  }
  if (!validateAdmissionForm()) {
    return;
  }
  // 已有入院体征且未改动时不提交，避免后续保存重复写/新增
  const vitalPayload = resolveAdmissionVitalSignsForSave();
  // 未入科无 start_time 时后端跳过写体温单，避免假成功
  const inWardAt = (
    detail.value?.startTime ??
    detail.value?.admissionTime ??
    props.patient?.startTime ??
    props.patient?.admissionTime ??
    ''
  ).trim();
  if (vitalPayload && !inWardAt) {
    ElMessage.warning('请先完成入科分床，体征将按入科时间写入体温单');
    return;
  }
  const participants = buildParticipantSubmitRows({
    inpatientDoctorId: admissionForm.inpatientDoctorId,
    attendingDoctorId: admissionForm.attendingDoctorId,
    chiefDoctorId: admissionForm.chiefDoctorId,
    primaryNurseId: admissionForm.primaryNurseId,
  });
  try {
    await saveRequest.run({
      encounterId: id,
      priorityEnum: admissionForm.priorityEnum || undefined,
      participants: participants.length > 0 ? participants : undefined,
      admissionVitalSigns: vitalPayload,
    });
    await persistAllergyHistory();
    if (vitalPayload) {
      ElMessage.success('已保存并带入体温单');
    } else {
      ElMessage.success('入院信息已保存');
    }
    emit('saved');
    // 回读详情，保证医护与体征以服务端为准；读空时保留刚保存的体征
    await loadDetailAndForm();
    if (vitalPayload && !hasAnyAdmissionVitalValue(buildAdmissionVitalSignsFromForm())) {
      applyAdmissionVitalSignsToForm(vitalPayload);
    }
  } catch (error) {
    if (isStaleCrossRoleError(error)) {
      emit('saved');
    }
  }
}

/** 确认：保存医护信息后按需提交分床/换床/互换 */
async function handleAdmit() {
  const id = encounterId.value;
  if (!id) {
    return;
  }
  if (!validateAdmissionForm()) {
    return;
  }
  const participants = buildParticipantSubmitRows({
    inpatientDoctorId: admissionForm.inpatientDoctorId,
    attendingDoctorId: admissionForm.attendingDoctorId,
    chiefDoctorId: admissionForm.chiefDoctorId,
    primaryNurseId: admissionForm.primaryNurseId,
  });
  const op = props.bedOperation;
  const assignWithBed = op?.type === 'assign';
  // 首次分床仍可随身征；维护路径：未改动则不重复提交入院体征
  const vitalPayload = assignWithBed
    ? buildAdmissionVitalSignsFromForm()
    : resolveAdmissionVitalSignsForSave();
  try {
    await saveRequest.run({
      encounterId: id,
      priorityEnum: admissionForm.priorityEnum || undefined,
      participants: participants.length > 0 ? participants : undefined,
      admissionVitalSigns: assignWithBed ? undefined : vitalPayload,
    });
    await persistAllergyHistory();
    if (op) {
      const execBody = buildExecuteBedOperationFromIntent(
        op,
        id,
        participants,
        admissionForm.priorityEnum || undefined,
        assignWithBed ? vitalPayload : undefined,
      );
      await bedOperationRequest.run(execBody);
      ElMessage.success(
        bedOperationSuccessMessage(execBody.operationType, patientName.value, op.targetBedName),
      );
    } else {
      ElMessage.success('患者信息已保存');
    }
    emit('saved');
    closeDialog();
  } catch (error) {
    if (isStaleCrossRoleError(error)) {
      emit('saved');
      closeDialog();
    }
  }
}

watch(visible, (open) => {
  if (open) {
    void loadDetailAndForm();
  } else {
    detail.value = null;
    resetForms();
  }
});
</script>

<template>
  <AppDialog
    v-model="visible"
    :title="dialogTitle"
    width="920px"
    destroy-on-close
    :close-on-click-modal="false"
    class="patient-admission-bed-dialog"
  >
    <div v-loading="dialogLoading" class="admission-dialog">
      <PatientInfoCard
        :detail="detail"
        :summary="patient"
        :region-name-by-id="regionNameById"
        :ward-name-by-id="wardNameById"
        :bed-operation="bedOperation"
        :swap-partner-hint="swapPartnerHint"
      />

      <section class="admission-dialog__section">
        <div class="admission-dialog__section-title">入院体征</div>
        <ElForm label-width="72px" class="admission-dialog__form-grid">
          <div class="admission-dialog__row">
            <ElFormItem label="身高">
              <ElInput v-model="vitalForm.heightCm" placeholder="请输入">
                <template #suffix>cm</template>
              </ElInput>
            </ElFormItem>
            <ElFormItem label="体重">
              <ElInput v-model="vitalForm.weightKg" placeholder="请输入">
                <template #suffix>kg</template>
              </ElInput>
            </ElFormItem>
            <ElFormItem label="体温">
              <ElInput v-model="vitalForm.temperature" placeholder="请输入">
                <template #suffix>°C</template>
              </ElInput>
            </ElFormItem>
          </div>
          <div class="admission-dialog__row">
            <ElFormItem label="脉搏">
              <ElInput v-model="vitalForm.pulse" placeholder="请输入">
                <template #suffix>次/分</template>
              </ElInput>
            </ElFormItem>
            <ElFormItem v-if="SHOW_ADMISSION_RESPIRATORY" label="呼吸">
              <ElInput v-model="vitalForm.respiratory" placeholder="请输入">
                <template #suffix>次/分</template>
              </ElInput>
            </ElFormItem>
            <ElFormItem label="血压">
              <div class="admission-dialog__bp">
                <ElInput v-model="vitalForm.bloodPressureHigh" placeholder="请输入" />
                <span class="admission-dialog__bp-sep">~</span>
                <ElInput v-model="vitalForm.bloodPressureLow" placeholder="请输入" />
                <span class="admission-dialog__bp-unit">mmHg</span>
              </div>
            </ElFormItem>
          </div>
          <div class="admission-dialog__row admission-dialog__row--full">
            <ElFormItem label="过敏史">
              <PatientAllergyHistoryPanel
                v-if="allergyPatientId && allergyEncounterId"
                ref="allergyHistoryPanelRef"
                :patient-id="allergyPatientId"
                :encounter-id="allergyEncounterId"
                default-verification-status="UNCONFIRMED"
                :read-only="allergyReadOnly"
              />
              <ElInput v-else disabled placeholder="正在加载患者信息…" />
            </ElFormItem>
          </div>
        </ElForm>
      </section>

      <section class="admission-dialog__section">
        <div class="admission-dialog__section-title">入院信息</div>
        <ElForm label-width="88px" class="admission-dialog__form-grid">
          <div class="admission-dialog__row">
            <ElFormItem label="入院科室">
              <ElInput :model-value="admissionDepartment" disabled />
            </ElFormItem>
            <ElFormItem label="入院病区">
              <ElInput :model-value="admissionWard" disabled />
            </ElFormItem>
            <ElFormItem label="入住床位">
              <ElInput :model-value="assignedBed" disabled />
            </ElFormItem>
          </div>
          <div class="admission-dialog__row">
            <ElFormItem label="住院医生" required>
              <ElSelect
                v-model="admissionForm.inpatientDoctorId"
                filterable
                clearable
                placeholder="请选择住院医生"
                class="w-full"
              >
                <ElOption
                  v-for="opt in doctorOptions"
                  :key="opt.value"
                  :label="opt.label"
                  :value="String(opt.value)"
                />
              </ElSelect>
            </ElFormItem>
            <ElFormItem label="主治医生">
              <ElSelect
                v-model="admissionForm.attendingDoctorId"
                filterable
                clearable
                placeholder="请选择主治医生"
                class="w-full"
              >
                <ElOption
                  v-for="opt in doctorOptions"
                  :key="`att-${opt.value}`"
                  :label="opt.label"
                  :value="String(opt.value)"
                />
              </ElSelect>
            </ElFormItem>
            <ElFormItem label="主任医生">
              <ElSelect
                v-model="admissionForm.chiefDoctorId"
                filterable
                clearable
                placeholder="请选择主任医生"
                class="w-full"
              >
                <ElOption
                  v-for="opt in doctorOptions"
                  :key="`chief-${opt.value}`"
                  :label="opt.label"
                  :value="String(opt.value)"
                />
              </ElSelect>
            </ElFormItem>
          </div>
          <div class="admission-dialog__row">
            <ElFormItem label="入科时间">
              <ElInput v-model="admissionForm.admissionTimeDisplay" disabled />
            </ElFormItem>
            <ElFormItem label="责任护士" required>
              <ElSelect
                v-model="admissionForm.primaryNurseId"
                filterable
                clearable
                placeholder="请选择责任护士"
                class="w-full"
              >
                <ElOption
                  v-for="opt in primaryNurseOptions"
                  :key="`nurse-${opt.value}`"
                  :label="opt.label"
                  :value="String(opt.value)"
                />
              </ElSelect>
            </ElFormItem>
            <ElFormItem label="患者病情">
              <ElSelect
                v-model="admissionForm.priorityEnum"
                clearable
                placeholder="请选择患者病情"
                class="w-full"
              >
                <ElOption
                  v-for="opt in admCondCodeOptions"
                  :key="opt.value"
                  :label="opt.label"
                  :value="opt.value"
                />
              </ElSelect>
            </ElFormItem>
          </div>
        </ElForm>
      </section>
    </div>

    <template #footer>
      <div class="admission-dialog__footer">
        <ElButton
          plain
          :loading="printingWristband"
          :disabled="!patient"
          @click="handlePrintWristband"
        >
          打腕带
        </ElButton>
        <ElButton plain :loading="printingBedCard" :disabled="!patient" @click="handlePrintBedCard">
          打床头卡
        </ElButton>
        <div class="admission-dialog__footer-actions">
          <ElButton @click="closeDialog">取消</ElButton>
          <ElButton :loading="saveRequest.loading.value" @click="handleSaveVitals">保存</ElButton>
          <ElButton type="primary" :loading="dialogLoading" @click="handleAdmit">
            {{ confirmButtonLabel }}
          </ElButton>
        </div>
      </div>
    </template>
  </AppDialog>
</template>

<style scoped>
.admission-dialog__section + .admission-dialog__section {
  margin-top: 8px;
}
.admission-dialog__section-title {
  border-left: 3px solid var(--el-color-primary);
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 600;
  line-height: 1;
  margin-bottom: 12px;
  padding-left: 8px;
}
.admission-dialog__row {
  display: grid;
  gap: 0 12px;
  grid-template-columns: repeat(3, minmax(0, 1fr));
}
.admission-dialog__row--full {
  grid-template-columns: minmax(0, 1fr);
}
.admission-dialog__bp {
  align-items: center;
  display: flex;
  gap: 6px;
  width: 100%;
}
.admission-dialog__bp-sep {
  color: var(--el-text-color-secondary);
  flex-shrink: 0;
}
.admission-dialog__bp-unit {
  color: var(--el-text-color-secondary);
  flex-shrink: 0;
  font-size: 12px;
}
.admission-dialog__footer {
  align-items: center;
  display: flex;
  justify-content: space-between;
  width: 100%;
}
.admission-dialog__footer-actions {
  display: flex;
  gap: 8px;
}
:deep(.patient-admission-bed-dialog .el-dialog__body) {
  padding-top: 8px;
}
</style>

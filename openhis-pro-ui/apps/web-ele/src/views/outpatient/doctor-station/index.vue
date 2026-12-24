<script setup lang="ts">
import type { Component } from 'vue';

import type { DoctorStationPatient } from './doctorPatientStore';
import type {
  ServiceApplyKind,
  ServiceApplyPatientSummary,
} from './service-apply/service-apply.types';
import type { ServiceApplyDocumentGroup } from './service-apply/service-apply-doc-groups';
import { inferServiceApplyKindFromAdviceRow } from './service-apply/service-apply-doc-groups';

import type { EnsureClinicalReceptionFn } from '#/components/doctor-station';
import type { PatientInfoBarPayload } from '#/components/outpatient/patient-card.types';

import { computed, nextTick, onBeforeUnmount, onMounted, provide, ref, watch } from 'vue';

import { useUserStore } from '@zxplat/stores';

import { ElButton, ElMessage, ElMessageBox } from 'element-plus';
import { storeToRefs } from 'pinia';

import { formatContractWithInsutype } from '#/chs/constants/reconciliation';
import PatientAllergyHistoryDialog from '#/components/clinical/patient-allergy-history-dialog.vue';

import {
  httpAwaitHookCompleteDecision,
  httpCancelOutpatientReception,
  httpCompleteOutpatientEncounter,
  httpPageOutpatientInfoForDoctorStation,
  httpStartOutpatientReception,
} from '#/api/doctor-station/encounter.http';
import {
  DiagnosisList,
  ElepAdvice,
  ENSURE_CHARGE_PRODUCING_WRITE_KEY,
  ENSURE_CLINICAL_RECEPTION_KEY,
  TcmAdvice,
} from '#/components/doctor-station';
import CommonDiagnosisMaintainDialog from '#/components/doctor-station/diagnosis/components/common-diagnosis-maintain-dialog.vue';
import { COMMON_DIAGNOSIS_MAINTAIN_VERSION_KEY } from '#/components/doctor-station/diagnosis/common-diagnosis-maintain.context';
import DoctorHeader from '#/components/outpatient/doctor-header.vue';
import EmrTemplateMaintainDialog from '#/components/outpatient/emr-template-maintain-dialog.vue';
import MedicalRecordForm from '#/components/outpatient/medical-record-form.vue';
import { EMR_TEMPLATE_STATION_KIND } from '#/views/basic/emr-template/emr-template-scope.constants';
import {
  confirmClinicalDiscardUnsaved,
  confirmEmrDiscardUnsaved,
} from '#/utils/emr/unsaved-guard';
import { clearEncounterDiagnosisSession } from '#/components/doctor-station/diagnosis/services/encounter-diagnosis-session';
import { useAuthStore } from '#/store';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { resolveRequestErrorMessage } from '#/utils/http/resolve-request-error-message';
import {
  formatLocalDateYmd,
  getLocalDayRangeDateTimeStrings,
} from '#/utils/format/date-range-quick';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { printDoctorStationPrescriptions } from '#/utils/print/print-doctor-station-prescription';
import { resolvePrintHospitalName } from '#/utils/print/resolve-print-hospital-name';

import { AdviceList } from './advice';
import OrderOverviewPanel from './components/order-overview-panel.vue';
import PrescriptionSheetDialog from './components/prescription-sheet-dialog.vue';
import DoctorPatientList from './doctor-patient-list.vue';
import { useDoctorPatientStore } from './doctorPatientStore';
import InpatientAdmissionDialog from './inpatient-admission/inpatient-admission-dialog.vue';
import RefundApplicationDialog from './refund/refund-application-dialog.vue';
import ServiceApplyDialog from './service-apply/service-apply-dialog.vue';
import {
  isOrderHubApplyCommand,
  type OrderHubFlatCommand,
  type OverviewDrillTab,
} from './services/order-panel-tabs';
import { writeDoctorOrderTabPreference } from './services/order-tab-preference.service';
import {
  isOutpatientClinicalWriteExpired,
  MSG_OUTPATIENT_CLINICAL_WRITE_EXPIRED,
} from './services/outpatient-clinical-write-validity';
import { tryCrbSsoOnDoctorStationEnter } from '#/utils/crb/try-crb-sso-on-doctor-station';

defineOptions({
  name: 'Doctor',
});

const QUEUE_IN_PROGRESS = 'IN_PROGRESS';

/**
 * IF-DOR-01 单页条数。
 * 待诊/在诊/完诊共用同一次四态并集结果再本地筛。
 */
const DOCTOR_STATION_QUEUE_PAGE_SIZE = 150;

/** 患者队列 Tab 内：全部 / 待诊 / 在诊 / 完诊状态筛选 */
type DoctorWaitingQueueStatusFilter = 'all' | 'completed' | 'in-progress' | 'waiting';

const WAITING_STATUS_CODES = new Set(['PLANNED', 'REGISTERED', 'TRIAGED']);
const IN_PROGRESS_STATUS_CODES = new Set(['IN_PROGRESS', 'ON_HOLD']);
const COMPLETED_STATUS_CODES = new Set(['COMPLETED', 'DISCHARGED']);

/**
 * 单击接诊需调写接口的状态（与后端契约对齐）。
 * 门诊诊毕为 `DISCHARGED`（非财务态 `COMPLETED`）；漏判会导致只切 UI 不写库、状态仍显示完诊。
 */
const RECEPTION_WRITE_STATUSES = new Set([
  'DISCHARGED',
  'ON_HOLD',
  'PLANNED',
  'REGISTERED',
  'TRIAGED',
]);

/** 与 `QUEUE_IN_PROGRESS` 比较用，避免接口返回大小写或数字枚举。 */
function normalizeQueueStatusEnum(value: DoctorStationPatient['statusEnum']): string {
  if (value === null || value === undefined || value === '') return '';
  return String(value).trim().toUpperCase();
}

/** 患者队列侧栏：按全部 / 待诊 / 在诊 / 完诊筛选 */
function matchDoctorQueueStatusFilter(
  statusEnum: DoctorStationPatient['statusEnum'],
  filter: DoctorWaitingQueueStatusFilter,
): boolean {
  if (filter === 'all') return true;
  const code = normalizeQueueStatusEnum(statusEnum);
  if (filter === 'waiting') return WAITING_STATUS_CODES.has(code);
  if (filter === 'in-progress') return IN_PROGRESS_STATUS_CODES.has(code);
  if (filter === 'completed') return COMPLETED_STATUS_CODES.has(code);
  return true;
}

/** 当前关键字结果集内、按状态筛选后的患者队列行 */
function filterWaitingPatientsByStatus(
  rows: DoctorStationPatient[],
  filter: DoctorWaitingQueueStatusFilter,
): DoctorStationPatient[] {
  return rows.filter((p) => matchDoctorQueueStatusFilter(p.statusEnum, filter));
}

/**
 * 按已记录的当前接诊 encounterId，从队列结果集刷新 `currentPatients`（0～1 人）。
 * 禁止用「左侧任意选中」填充，避免未接诊误入当前接诊。
 */
function refreshCurrentPatientsFromQueue(rows: DoctorStationPatient[]): void {
  const id = String(currentPatients.value[0]?.encounterId ?? '').trim();
  if (!id) {
    currentPatients.value = [];
    return;
  }
  const fresh = rows.find((p) => String(p.encounterId ?? '').trim() === id);
  if (fresh && IN_PROGRESS_STATUS_CODES.has(normalizeQueueStatusEnum(fresh.statusEnum))) {
    currentPatients.value = [fresh];
    return;
  }
  currentPatients.value = [];
}

/**
 * 患者队列拉取后：当前为「待诊」筛选且无待诊行时，自动切到「在诊」（仅在有在诊行时切换）。
 * 不改变「当前接诊 / 患者队列」顶栏；当前接诊仅由接诊流程程序切入。
 */
function maybeAutoSwitchQueueStatusFilter(
  rows: DoctorStationPatient[],
  options?: { skip?: boolean },
): void {
  if (options?.skip) return;
  if (patientQueue.value !== 'waiting') return;
  if (queueStatusFilter.value !== 'waiting') return;
  if (filterWaitingPatientsByStatus(rows, 'waiting').length > 0) return;
  if (filterWaitingPatientsByStatus(rows, 'in-progress').length === 0) return;
  queueStatusFilter.value = 'in-progress';
}

const authStore = useAuthStore();
const userStore = useUserStore();
const doctorPatientStore = useDoctorPatientStore();
const { selectedPatient, currentPatientInfo } = storeToRefs(doctorPatientStore);

/** 医生站列表/接诊写库用：当前登录医师主键（须与挂号/接诊参与者 practitionerId 一致，禁用 number 防雪花精度丢失） */
function resolveStaffPractitionerIdForInProgressQueue(): string | undefined {
  const raw = userStore.userInfo?.practitionerId;
  if (raw === null || raw === undefined || raw === '') {
    return undefined;
  }
  const normalized = String(raw).trim();
  if (!normalized) {
    return undefined;
  }
  return normalized;
}

/** 接诊分支用状态：与头信息条同源（同一就诊时取条上 `statusEnum`，否则取列表行）。 */
function statusEnumForReceptionDecision(
  row: DoctorStationPatient,
  info: PatientInfoBarPayload,
): string {
  const id = (row.encounterId ?? '').trim();
  const infoId = (info.encounterId ?? '').trim();
  const raw = id && id === infoId ? info.statusEnum : row.statusEnum;
  return normalizeQueueStatusEnum(raw);
}

// 标签枚举（顺序即页签展示序）：总览置首（内含日志）；申请单已并入开立医嘱
const DOCTOR_TABS = {
  OVERVIEW: '总览',
  MEDICAL_RECORD: '门诊病历',
  DIAGNOSIS: '诊断录入',
  ORDER: '开立医嘱',
  TCM: '中医处方',
  PRESCRIPTION: '电子处方',
} as const;

type DoctorTab = (typeof DOCTOR_TABS)[keyof typeof DOCTOR_TABS];

/** 页签展示列表。电子处方未完成，暂不露出入口，组件与映射仍保留。 */
const visibleDoctorTabs = computed(() =>
  Object.values(DOCTOR_TABS).filter((tab) => tab !== DOCTOR_TABS.PRESCRIPTION),
);

// 当前激活的功能标签：进站默认总览
const activeTab = ref<DoctorTab>(DOCTOR_TABS.OVERVIEW);
const patientQueue = ref<'current' | 'waiting'>('waiting');
/** 患者队列 Tab：全部 / 待诊 / 在诊 / 完诊筛选；进入页默认全部（接口一次拉并集，本地再筛） */
const queueStatusFilter = ref<DoctorWaitingQueueStatusFilter>('all');

/** 侧栏列表查询日（默认当天） */
const listDateStr = ref(formatLocalDateYmd());
/** 待诊列表关键字（仅患者队列请求携带） */
const listKeyword = ref('');
const waitingPatients = ref<DoctorStationPatient[]>([]);
const currentPatients = ref<DoctorStationPatient[]>([]);
const listLoading = ref(false);
/** 正在提交接诊，避免双击等重复触发 */
const acceptingEncounterId = ref<null | string>(null);
/** 正在提交完诊，避免重复触发 */
const completingEncounterId = ref<null | string>(null);
/** 正在提交取消接诊，避免重复触发 */
const cancellingReceptionEncounterId = ref<null | string>(null);

/** 侧栏只展示统一队列（不再切「当前接诊」子集）；状态筛本地完成 */
const filteredPatients = computed(() =>
  filterWaitingPatientsByStatus(waitingPatients.value, queueStatusFilter.value),
);

/** 「患者队列」角标 / 标题人数：当前日期/关键字结果集全部患者数（不含状态筛选） */
const waitingPatientCount = computed(() => waitingPatients.value.length);

/** 吸底统计：当前列表结果集内待诊人数 */
const waitingStatusStatCount = computed(
  () =>
    waitingPatients.value.filter((p) => matchDoctorQueueStatusFilter(p.statusEnum, 'waiting'))
      .length,
);

/** 吸底统计：当前列表结果集内已接诊（在诊/暂离）人数 */
const receivedStatusStatCount = computed(
  () =>
    waitingPatients.value.filter((p) => matchDoctorQueueStatusFilter(p.statusEnum, 'in-progress'))
      .length,
);

/** 与侧栏「病历号」一致：就诊业务号优先，否则 encounterId */
function resolveOutpatientEmrMedicalRecordNo(p: DoctorStationPatient): string {
  const bus = (p.encounterBusNo ?? '').trim();
  if (bus) return bus;
  return (p.encounterId ?? '').trim();
}

/** 病历编辑器元数据仍使用 name/gender/age 等扁平字段 */
const emrPatientInfo = computed(() => {
  const p = selectedPatient.value;
  if (!p) return undefined;
  const ageRaw = (p.ageText ?? '').trim();
  const age = ageRaw.replace(/岁\s*$/u, '');
  return {
    name: p.patientName ?? '',
    gender: (p.genderEnumText ?? '').trim(),
    age,
    phone: p.phone ?? '',
    insurance: formatContractWithInsutype(p.contractDisplay, p.insutype),
    medicalRecordNo: resolveOutpatientEmrMedicalRecordNo(p),
    idCard: p.idCard ?? '',
  };
});

const doctorDisplayName = computed(() => {
  const u = userStore.userInfo;
  if (!u) return '—';
  return u.realName || u.name || u.userName || u.username || '—';
});

// 病历表单数据
const medicalRecordData = ref({});

const tabComponents = computed<Partial<Record<DoctorTab, Component>>>(() => {
  return {
    [DOCTOR_TABS.OVERVIEW]: OrderOverviewPanel,
    [DOCTOR_TABS.MEDICAL_RECORD]: MedicalRecordForm,
    [DOCTOR_TABS.DIAGNOSIS]: DiagnosisList,
    [DOCTOR_TABS.ORDER]: AdviceList,
    [DOCTOR_TABS.TCM]: TcmAdvice,
    [DOCTOR_TABS.PRESCRIPTION]: ElepAdvice,
  };
});

/** 诊断/医嘱/病历/日志/总览等 Tab 注入就诊上下文 */
const doctorStationContextBindings = computed(() => {
  const patient = selectedPatient.value;
  const encounterId = patient?.encounterId ?? '';
  const patientId = patient?.patientId ?? '';
  if (activeTab.value === DOCTOR_TABS.OVERVIEW) {
    // 总览简报：把队列行身份/险种/状态带入，避免再拆一层 store
    return {
      encounterId,
      patientId,
      patientName: patient?.patientName ?? '',
      genderText: patient?.genderEnumText ?? '',
      genderEnum: patient?.genderEnum ?? null,
      ageText: patient?.ageText ?? '',
      contractDisplay: patient?.contractDisplay ?? '',
      insutype: patient?.insutype ?? '',
      firstEnumText: patient?.firstEnumText ?? '',
      statusEnum: patient?.statusEnum ?? '',
      totalAmount: patient?.totalAmount ?? null,
      phone: patient?.phone ?? '',
      idCard: patient?.idCard ?? '',
      encounterBusNo: patient?.encounterBusNo ?? '',
      organizationName: patient?.organizationName ?? '',
    };
  }
  if (
    activeTab.value === DOCTOR_TABS.DIAGNOSIS ||
    activeTab.value === DOCTOR_TABS.ORDER ||
    activeTab.value === DOCTOR_TABS.TCM ||
    activeTab.value === DOCTOR_TABS.PRESCRIPTION
  ) {
    return { encounterId, patientId };
  }
  if (activeTab.value === DOCTOR_TABS.MEDICAL_RECORD) {
    // 门诊提交归档暂不露出；医生站仅书写/保存
    return {
      encounterId,
      patientId,
      stationKind: 'OUTPATIENT' as const,
      archiveEnabled: false,
    };
  }
  return {};
});

/** 拉取患者队列分页（不传 encounterStatus，后端按 BR-DOR-009 返回挂当前医生号的各状态就诊；在诊 Tab 仍由本地维护）。 */
async function loadDoctorStationLists(options?: {
  skipDefaultSelection?: boolean;
}): Promise<DoctorStationPatient[]> {
  const organizationId = Number(authStore.getSelectedOrganization());
  if (!organizationId || Number.isNaN(organizationId)) {
    ElMessage.warning('请先选择科室');
    waitingPatients.value = [];
    currentPatients.value = [];
    doctorPatientStore.setSelectedPatient(null);
    return [];
  }

  const staffPractitionerId = resolveStaffPractitionerIdForInProgressQueue();
  if (!staffPractitionerId) {
    ElMessage.warning('当前账号未关联医师身份，无法加载患者队列');
    waitingPatients.value = [];
    currentPatients.value = [];
    doctorPatientStore.setSelectedPatient(null);
    return [];
  }

  const { startDate, endDate } = getLocalDayRangeDateTimeStrings(listDateStr.value);

  listLoading.value = true;
  try {
    const waitingRes = await httpPageOutpatientInfoForDoctorStation({
      organizationId,
      staffPractitionerId,
      keyword: listKeyword.value.trim() || undefined,
      startDate,
      endDate,
      pageNo: 1,
      pageSize: DOCTOR_STATION_QUEUE_PAGE_SIZE,
    });

    const { content: waitingRows } = parsePagedRowsFromApiData<DoctorStationPatient>(waitingRes);
    waitingPatients.value = waitingRows;
    refreshCurrentPatientsFromQueue(waitingRows);

    maybeAutoSwitchQueueStatusFilter(waitingRows, { skip: options?.skipDefaultSelection });

    if (options?.skipDefaultSelection) return waitingRows;

    // 右侧工作区只跟「当前接诊」：禁止自动预览排队首行，避免看着 A、写落到 B
    if (currentPatients.value.length > 0) {
      patientQueue.value = 'current';
      const cur = currentPatients.value[0] ?? null;
      const prevId = (selectedPatient.value?.encounterId ?? '').trim();
      const curId = String(cur?.encounterId ?? '').trim();
      if (prevId === curId) {
        doctorPatientStore.setSelectedPatient(cur);
      } else {
        await applySelectedPatientChange(cur);
      }
      return waitingRows;
    }

    patientQueue.value = 'waiting';
    if ((selectedPatient.value?.encounterId ?? '').trim()) {
      await applySelectedPatientChange(null);
    } else {
      doctorPatientStore.setSelectedPatient(null);
    }
    return waitingRows;
  } catch {
    waitingPatients.value = [];
    currentPatients.value = [];
    return [];
  } finally {
    listLoading.value = false;
  }
}

/** 离开病历 Tab 前确认未保存（病历组件 KeepAlive 内注册守卫） */
async function guardEmrUnsavedBeforeLeaveMedicalRecord(): Promise<boolean> {
  return confirmEmrDiscardUnsaved();
}

/** 换患者 / 切当前接诊前：病历 + 医嘱编辑都过闸 */
async function guardClinicalUnsavedBeforeSwitchPatient(): Promise<boolean> {
  return confirmClinicalDiscardUnsaved();
}

/** 切患时右侧主区淡入反馈（约 180ms） */
const patientSwitchFlash = ref(false);
let patientSwitchFlashTimer: null | ReturnType<typeof setTimeout> = null;

function triggerPatientSwitchFlash() {
  if (patientSwitchFlashTimer) clearTimeout(patientSwitchFlashTimer);
  patientSwitchFlash.value = false;
  requestAnimationFrame(() => {
    patientSwitchFlash.value = true;
    patientSwitchFlashTimer = setTimeout(() => {
      patientSwitchFlash.value = false;
      patientSwitchFlashTimer = null;
    }, 180);
  });
}

/** 页签切换：白罩淡出，不碰内容节点 opacity（Transition+KeepAlive 会卡空白） */
const tabSwitchFlash = ref(false);
let tabSwitchFlashTimer: null | ReturnType<typeof setTimeout> = null;
let tabSwitchFlashToken = 0;

function triggerTabSwitchFlash() {
  if (tabSwitchFlashTimer) {
    clearTimeout(tabSwitchFlashTimer);
    tabSwitchFlashTimer = null;
  }
  const token = ++tabSwitchFlashToken;
  tabSwitchFlash.value = false;
  requestAnimationFrame(() => {
    if (token !== tabSwitchFlashToken) return;
    tabSwitchFlash.value = true;
    tabSwitchFlashTimer = setTimeout(() => {
      if (token !== tabSwitchFlashToken) return;
      tabSwitchFlash.value = false;
      tabSwitchFlashTimer = null;
    }, 280);
  });
}

/** 同步右侧选中患者前做临床未保存确认；返回 false 表示取消切换 */
async function applySelectedPatientChange(next: DoctorStationPatient | null): Promise<boolean> {
  const prevId = (selectedPatient.value?.encounterId ?? '').trim();
  const nextId = (next?.encounterId ?? '').trim();
  if (prevId && prevId !== nextId) {
    const ok = await guardClinicalUnsavedBeforeSwitchPatient();
    if (!ok) return false;
    // 换就诊清空医嘱/申请单共用的诊断会话记忆
    clearEncounterDiagnosisSession();
  }
  doctorPatientStore.setSelectedPatient(next);
  if (prevId !== nextId && nextId) {
    triggerPatientSwitchFlash();
  }
  return true;
}

// 事件处理
const handleTabChange = async (tab: string) => {
  const next = tab as DoctorTab;
  if (activeTab.value === next) return;
  if (activeTab.value === DOCTOR_TABS.MEDICAL_RECORD && next !== DOCTOR_TABS.MEDICAL_RECORD) {
    const ok = await guardEmrUnsavedBeforeLeaveMedicalRecord();
    if (!ok) return;
  }
  activeTab.value = next;
  triggerTabSwitchFlash();
  // 只记开药相关页签：西药医生常停在开立医嘱，中药医生常停在中医处方
  if (next === DOCTOR_TABS.ORDER || next === DOCTOR_TABS.TCM) {
    writeDoctorOrderTabPreference(next);
  }
};

/**
 * 侧栏单击不再接诊/预览：开立目标只跟「当前接诊」。
 * 接诊/切换仅双击触发，避免误点把 A 的药开到 B。
 */
const handlePatientSelect = async (_patient: DoctorStationPatient) => {
  // no-op：保留事件位，防止旧调用误切写目标
};

// 将关键字写回后重新拉取待诊列表。
const handlePatientSearch = (keyword: string) => {
  listKeyword.value = keyword;
  loadDoctorStationLists();
};

const handleDateChange = (_date: string) => {
  loadDoctorStationLists();
};

const handleRefresh = () => {
  loadDoctorStationLists();
};

onMounted(() => {
  loadDoctorStationLists();
  // 进入门诊医生站后静默本机传染病前置 SSO（失败不挡）
  void tryCrbSsoOnDoctorStationEnter();
});

onBeforeUnmount(() => {
  if (patientSwitchFlashTimer) clearTimeout(patientSwitchFlashTimer);
  if (tabSwitchFlashTimer) clearTimeout(tabSwitchFlashTimer);
  tabSwitchFlashToken += 1;
});

const handleAction = (_action: string) => {
  // TODO: 实现各种操作
};

const serviceApplyDialogVisible = ref(false);
const allergyDialogVisible = ref(false);
const serviceApplyKind = ref<ServiceApplyKind>('lab');
/** 申请单编辑回显组；新建时为空 */
const serviceApplyEditGroup = ref<ServiceApplyDocumentGroup | null>(null);

/** 检验/检查申请弹窗顶部患者摘要 */
const serviceApplyPatientSummary = computed<ServiceApplyPatientSummary>(() => {
  const info = currentPatientInfo.value;
  const gender = (info.genderEnumText ?? '').trim() || '—';
  const ageRaw = (info.ageText ?? '').trim();
  const age = ageRaw ? (ageRaw.includes('岁') ? ageRaw : `${ageRaw}岁`) : '—';
  return {
    patientName: (info.patientName ?? '').trim() || '—',
    genderText: gender,
    ageText: age,
    encounterNo: (info.medicalRecordNo ?? info.encounterId ?? '').trim() || '—',
    feeNatureText: (info.serviceTypeName ?? '').trim() || '普通门诊',
  };
});

/** 检验/检查申请单打印抬头 */
const serviceApplyPrintMeta = computed(() => ({
  hospitalName: resolvePrintHospitalName(),
  departmentName: (selectedPatient.value?.organizationName ?? '').trim(),
  orderingPractitionerName: doctorDisplayName.value === '—' ? '' : doctorDisplayName.value.trim(),
}));

/** 打开检验/检查/治疗申请弹窗（收费开立入口，过 BR-DOR-012） */
async function openServiceApplyDialog(kind: ServiceApplyKind) {
  const ok = await ensureChargeProducingWrite();
  if (!ok) return;
  serviceApplyEditGroup.value = null;
  serviceApplyKind.value = kind;
  serviceApplyDialogVisible.value = true;
}

/** 医嘱列表双击草稿申请单：打开编辑弹窗（收费开立入口，过 BR-DOR-012） */
async function handleEditServiceApply(group: ServiceApplyDocumentGroup) {
  const ok = await ensureChargeProducingWrite();
  if (!ok) return;
  const head = group.lines[0];
  serviceApplyKind.value = head
    ? (inferServiceApplyKindFromAdviceRow(head) ?? 'lab')
    : 'lab';
  serviceApplyEditGroup.value = group;
  serviceApplyDialogVisible.value = true;
}

/** 申请单弹窗关闭后清空编辑回显，避免下次新建串单 */
watch(serviceApplyDialogVisible, (open) => {
  if (!open) {
    serviceApplyEditGroup.value = null;
  }
});

/** 申请单暂存/签发成功后刷新开立医嘱共用列表（申请单已并入医嘱页） */
async function handleServiceApplyPersisted() {
  if (activeTab.value !== DOCTOR_TABS.ORDER && activeTab.value !== DOCTOR_TABS.OVERVIEW) {
    return;
  }
  await nextTick();
  const inst = tabPanelRef.value as undefined | { reload?: () => Promise<void> };
  if (inst && typeof inst.reload === 'function') {
    await inst.reload();
  }
}

/** 总览下钻到顶栏对应 Tab */
async function handleOverviewDrill(tab: OverviewDrillTab) {
  await handleTabChange(tab);
}

/** 总览「去录入」→ 诊断录入（保留慢病等完整能力） */
async function handleOverviewEditDiagnosis() {
  await handleTabChange(DOCTOR_TABS.DIAGNOSIS);
}

/** 总览快捷入口：跳转后自动打开对应开立面板 */
async function handleOverviewHub(command: OrderHubFlatCommand) {
  if (isOrderHubApplyCommand(command)) {
    await openServiceApplyDialog(command);
    return;
  }
  if (command === 'tcm') {
    await handleTabChange(DOCTOR_TABS.TCM);
    await nextTick();
    await nextTick();
    const tcmPanel = tabPanelRef.value as null | {
      openNewPrescription?: () => Promise<void> | void;
    };
    await tcmPanel?.openNewPrescription?.();
    return;
  }
  await handleTabChange(DOCTOR_TABS.ORDER);
  await nextTick();
  await nextTick();
  const orderPanel = tabPanelRef.value as null | {
    openAdviceEditor?: (kind?: 'DEVICE' | 'INFUSION' | 'MEDICATION') => Promise<void> | void;
  };
  await orderPanel?.openAdviceEditor?.(command === 'infusion' ? 'INFUSION' : 'MEDICATION');
}

/**
 * 接诊或切在诊：与侧栏单击同源；返回是否成功（含「已接诊仅切 UI」）。
 * 临床写操作 / 打开申请单弹窗等通过 `ensureReceptionForClinicalWork` 间接调用。
 */
async function ensureReceptionForPatient(patient: DoctorStationPatient): Promise<boolean> {
  if (acceptingEncounterId.value !== null) {
    ElMessage.warning('接诊处理中，请稍候');
    return false;
  }

  const status = statusEnumForReceptionDecision(patient, currentPatientInfo.value);

  // IN_PROGRESS 等不在写接口集合内的状态：不调接诊写接口，但仍须切「当前接诊」并选中（禁止在此处 return 掉切换）。
  if (!RECEPTION_WRITE_STATUSES.has(status)) {
    patientQueue.value = 'current';
    currentPatients.value = [patient];
    doctorPatientStore.setSelectedPatient(patient);
    return true;
  }

  // 过期号（BR-DOR-012）：病历等非收费写只切 UI，禁止再调 IF-DOR-02 resume（与双击过期口径一致）
  if (isOutpatientClinicalWriteExpired(patient.receptionTime)) {
    patientQueue.value = 'current';
    currentPatients.value = [patient];
    doctorPatientStore.setSelectedPatient(patient);
    return true;
  }

  const me = userStore.userInfo;
  if (!me) {
    ElMessage.warning('请先登录后再接诊');
    return false;
  }

  acceptingEncounterId.value = patient.encounterId;
  try {
    const doctorPractitionerId = resolveStaffPractitionerIdForInProgressQueue();
    if (!doctorPractitionerId) {
      ElMessage.warning('当前账号未关联医师身份，无法接诊');
      return false;
    }
    await httpStartOutpatientReception({
      encounterId: patient.encounterId,
      doctorId: doctorPractitionerId,
      operatorId: doctorPractitionerId,
      directFromPlanned: true,
    });
    const patientName = String(patient.patientName ?? '').trim() || '患者';
    ElMessage.success(`已接诊 · ${patientName}`);
    const waitingRows = await loadDoctorStationLists({ skipDefaultSelection: true });
    patientQueue.value = 'current';
    const encounterKey = patient.encounterId.trim();
    const fresh = waitingRows.find((row) => String(row.encounterId ?? '').trim() === encounterKey);
    const inProgressPatient: DoctorStationPatient =
      fresh ??
      ({
        ...patient,
        statusEnum: QUEUE_IN_PROGRESS,
      } as DoctorStationPatient);
    currentPatients.value = [inProgressPatient];
    doctorPatientStore.setSelectedPatient(inProgressPatient);
    return true;
  } catch (error) {
    ElMessage.error(resolveRequestErrorMessage(error, '接诊失败，请稍后重试'));
    return false;
  } finally {
    acceptingEncounterId.value = null;
  }
}

/**
 * 已接诊且超过 2 个自然日：提示不可收费开立/签发并返回 true（表示已提示）。
 *
 * @param patient 当前/目标就诊行
 */
function notifyClinicalWriteReadonlyIfExpired(
  patient: DoctorStationPatient | null | undefined,
): boolean {
  if (!patient || !isOutpatientClinicalWriteExpired(patient.receptionTime)) {
    return false;
  }
  ElMessage.warning(MSG_OUTPATIENT_CLINICAL_WRITE_EXPIRED);
  return true;
}

/**
 * 解析当前开立目标患者：优先「当前接诊」，并纠正选中与接诊不一致。
 *
 * @returns 目标患者；无当前接诊且无选中时返回 null（已提示）
 */
function resolveClinicalWorkTargetPatient(): DoctorStationPatient | null {
  const current = currentPatients.value[0] ?? null;
  if (current) {
    const currentId = String(current.encounterId ?? '').trim();
    const selectedId = String(selectedPatient.value?.encounterId ?? '').trim();
    if (selectedId && selectedId !== currentId) {
      const name = String(current.patientName ?? '').trim() || '当前接诊患者';
      doctorPatientStore.setSelectedPatient(current);
      ElMessage.warning(`开立目标已拉回【${name}】，请确认后再操作`);
      return null;
    }
    if (!selectedId) {
      doctorPatientStore.setSelectedPatient(current);
    }
    return current;
  }
  const p = selectedPatient.value;
  if (!p) {
    ElMessage.warning('请先双击左侧患者接诊');
    return null;
  }
  return p;
}

/**
 * 病历/诊断/日志等写操作前：只认「当前接诊」为目标并接诊/切在诊。
 * **不过** BR-DOR-012（过期仍可改病历等）；完诊/退费亦不经此函数。
 */
const ensureReceptionForClinicalWork: EnsureClinicalReceptionFn = async () => {
  const target = resolveClinicalWorkTargetPatient();
  if (!target) {
    return false;
  }
  return ensureReceptionForPatient(target);
};

/**
 * 医嘱开立/签发/申请单等会产生收费项的写：接诊守卫 + BR-DOR-012 有效期。
 */
const ensureChargeProducingWrite: EnsureClinicalReceptionFn = async () => {
  const target = resolveClinicalWorkTargetPatient();
  if (!target) {
    return false;
  }
  // Gate（BR-DOR-012）：过期禁止开立/签发等产生收费项的写
  if (notifyClinicalWriteReadonlyIfExpired(target)) {
    return false;
  }
  return ensureReceptionForPatient(target);
};

provide(ENSURE_CLINICAL_RECEPTION_KEY, ensureReceptionForClinicalWork);
provide(ENSURE_CHARGE_PRODUCING_WRITE_KEY, ensureChargeProducingWrite);

/** 常用诊断维护变更计数：诊断 Tab 注入后刷新快捷树 */
const commonDxMaintainVersion = ref(0);
provide(COMMON_DIAGNOSIS_MAINTAIN_VERSION_KEY, commonDxMaintainVersion);

/**
 * 侧栏双击接诊/切换：RECEPTION_WRITE_STATUSES 内调接诊写接口；其余仅切当前接诊。
 * 从当前接诊 A 切到 B 前必过临床未保存闸门。
 */
const handlePatientAccept = async (patient: DoctorStationPatient) => {
  if (acceptingEncounterId.value !== null) return;
  const leaving = currentPatients.value[0] ?? null;
  const currentId = String(leaving?.encounterId ?? '').trim();
  const nextId = String(patient.encounterId ?? '').trim();
  // 已是当前接诊：只对齐选中，不重复写库、不打断页签；过期号提示仅可查看
  if (currentId && nextId && currentId === nextId) {
    doctorPatientStore.setSelectedPatient(currentPatients.value[0] ?? patient);
    notifyClinicalWriteReadonlyIfExpired(patient);
    return;
  }
  if (currentId && nextId && currentId !== nextId) {
    const ok = await guardClinicalUnsavedBeforeSwitchPatient();
    if (!ok) return;
    clearEncounterDiagnosisSession();
  } else {
    const prevId = (selectedPatient.value?.encounterId ?? '').trim();
    if (prevId && nextId && prevId !== nextId) {
      const ok = await guardClinicalUnsavedBeforeSwitchPatient();
      if (!ok) return;
      clearEncounterDiagnosisSession();
    }
  }
  // 已接诊且过期：只切 UI 选中进总览，禁止再调接诊写接口
  if (isOutpatientClinicalWriteExpired(patient.receptionTime)) {
    currentPatients.value = [patient];
    doctorPatientStore.setSelectedPatient(patient);
    notifyClinicalWriteReadonlyIfExpired(patient);
    triggerPatientSwitchFlash();
    activeTab.value = DOCTOR_TABS.OVERVIEW;
    return;
  }
  const accepted = await ensureReceptionForPatient(patient);
  if (!accepted) return;
  triggerPatientSwitchFlash();
  // 接诊后默认进总览，便于一眼看本诊
  activeTab.value = DOCTOR_TABS.OVERVIEW;
};

const handleFormUpdate = (data: Record<string, unknown>) => {
  medicalRecordData.value = data;
};

const ensurePatientSelected = () => {
  if (!selectedPatient.value) {
    ElMessage.warning('请先双击左侧患者接诊');
    return false;
  }
  return true;
};

/** 主内容区当前页签若暴露 `reload`（如诊断录入），则与激活页签共用同一套拉数逻辑 */
const tabPanelRef = ref<null | { reload?: () => Promise<void> | void }>(null);

async function handleToolbarRefresh() {
  const inst = tabPanelRef.value;
  if (inst && typeof inst.reload === 'function') {
    await inst.reload();
  }
}

/** 完诊：校验状态、确认后调用 IF-DOR-04 并刷新患者队列 */
async function handleCompleteVisit(): Promise<void> {
  if (!ensurePatientSelected()) return;
  if (completingEncounterId.value !== null) {
    ElMessage.warning('完诊处理中，请稍候');
    return;
  }

  const patient = selectedPatient.value;
  if (!patient) return;

  const status = statusEnumForReceptionDecision(patient, currentPatientInfo.value);
  if (WAITING_STATUS_CODES.has(status)) {
    ElMessage.warning('当前患者处于待诊状态，不能完诊');
    return;
  }
  if (COMPLETED_STATUS_CODES.has(status)) {
    ElMessage.warning('当前患者已完诊');
    return;
  }
  if (!IN_PROGRESS_STATUS_CODES.has(status)) {
    ElMessage.warning('当前状态不允许完诊');
    return;
  }

  const ok = await guardClinicalUnsavedBeforeSwitchPatient();
  if (!ok) return;

  const patientName = (patient.patientName ?? '').trim() || '当前患者';
  try {
    await ElMessageBox.confirm(
      `完诊后患者将进入「完诊」列表，也可在完诊列表中重新接诊。确定完成患者【${patientName}】的就诊？`,
      '完诊确认',
      { type: 'warning', confirmButtonText: '确定完诊', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }

  const operatorId = resolveStaffPractitionerIdForInProgressQueue();
  if (!operatorId) {
    ElMessage.warning('当前账号未关联医师身份，无法完诊');
    return;
  }

  const encounterId = (patient.encounterId ?? '').trim();
  if (!encounterId) {
    ElMessage.warning('缺少就诊标识，无法完诊');
    return;
  }

  completingEncounterId.value = encounterId;
  try {
    const first = await httpCompleteOutpatientEncounter({
      encounterId,
      operatorId,
    });
    // 业务：有合规问题且 WPF 已弹决策窗 → 单次 await，再按终态二次完诊或提示
    if (
      first?.pendingHookDecision &&
      first.decisionRequestId &&
      first.decisionAwaitToken
    ) {
      ElMessage.info('请在 CQS 客户端选择「继续完诊」或「返回调整」');
      const expiresAt = Number(first.decisionExpiresAt ?? 0);
      const remainMs =
        expiresAt > 0 ? expiresAt - Date.now() + 5_000 : 130_000;
      const timeoutMs = Math.max(10_000, Math.min(remainMs, 180_000));
      const awaitResult = await httpAwaitHookCompleteDecision(
        {
          decisionRequestId: first.decisionRequestId,
          awaitToken: first.decisionAwaitToken,
        },
        timeoutMs,
      );
      const status = (awaitResult?.status ?? '').trim();
      if (status === 'Continue') {
        await httpCompleteOutpatientEncounter({
          encounterId,
          operatorId,
          approvedDecisionRequestId: first.decisionRequestId,
        });
        ElMessage.success('完诊成功');
        doctorPatientStore.setSelectedPatient(null);
        currentPatients.value = [];
        patientQueue.value = 'waiting';
        await loadDoctorStationLists();
        return;
      }
      if (status === 'Declined') {
        ElMessage.warning(
          awaitResult?.message || '已返回调整，未完诊',
        );
        return;
      }
      ElMessage.warning(
        awaitResult?.message || '合规确认超时，未完诊，请重新完诊',
      );
      return;
    }

    ElMessage.success('完诊成功');
    doctorPatientStore.setSelectedPatient(null);
    currentPatients.value = [];
    patientQueue.value = 'waiting';
    await loadDoctorStationLists();
  } catch (error) {
    ElMessage.error(resolveRequestErrorMessage(error, '完诊失败，请稍后重试'));
  } finally {
    completingEncounterId.value = null;
  }
}

/**
 * 取消接诊：在诊/暂离/完诊回退待诊，表示医生同意窗口退号。
 * 后端门禁为本诊非挂号费用净清零；病历/诊断不拦截；待诊不可取消；成功后清空当前接诊并刷新队列。
 */
async function handleCancelReception(): Promise<void> {
  if (!ensurePatientSelected()) return;
  if (cancellingReceptionEncounterId.value !== null) {
    ElMessage.warning('取消接诊处理中，请稍候');
    return;
  }

  const patient = selectedPatient.value;
  if (!patient) return;

  const status = statusEnumForReceptionDecision(patient, currentPatientInfo.value);
  // 仅已接诊后的状态可取消（与后端 assertCancelReceptionAllowed 对齐）。
  if (WAITING_STATUS_CODES.has(status)) {
    ElMessage.warning('当前患者尚未接诊，无需取消接诊');
    return;
  }
  if (!IN_PROGRESS_STATUS_CODES.has(status) && !COMPLETED_STATUS_CODES.has(status)) {
    ElMessage.warning('当前状态不允许取消接诊');
    return;
  }

  const ok = await guardClinicalUnsavedBeforeSwitchPatient();
  if (!ok) return;

  const patientName = (patient.patientName ?? '').trim() || '当前患者';
  try {
    await ElMessageBox.confirm(
      `取消接诊前须本诊非挂号费用已全部退清（或无待收）；确认后患者将回到「待诊」，收费窗口方可退挂号费。确定取消患者【${patientName}】的接诊？`,
      '取消接诊确认',
      { type: 'warning', confirmButtonText: '确定取消接诊', cancelButtonText: '取消' },
    );
  } catch {
    return;
  }

  const operatorId = resolveStaffPractitionerIdForInProgressQueue();
  if (!operatorId) {
    ElMessage.warning('当前账号未关联医师身份，无法取消接诊');
    return;
  }

  const encounterId = (patient.encounterId ?? '').trim();
  if (!encounterId) {
    ElMessage.warning('缺少就诊标识，无法取消接诊');
    return;
  }

  cancellingReceptionEncounterId.value = encounterId;
  try {
    await httpCancelOutpatientReception({
      encounterId,
      operatorId,
    });
    ElMessage.success('已取消接诊');
    doctorPatientStore.setSelectedPatient(null);
    currentPatients.value = [];
    patientQueue.value = 'waiting';
    await loadDoctorStationLists();
  } catch (error) {
    ElMessage.error(resolveRequestErrorMessage(error, '取消接诊失败，请稍后重试'));
  } finally {
    cancellingReceptionEncounterId.value = null;
  }
}

const handleTemporaryLeave = () => {
  if (!ensurePatientSelected()) return;
  ElMessage.info('暂离功能待实现');
};

const refundDialogVisible = ref(false);
const admissionDialogVisible = ref(false);
const prescriptionSheetDialogVisible = ref(false);
const commonDxMaintainDialogVisible = ref(false);
const emrTemplateMaintainDialogVisible = ref(false);

/** 打开病历模板维护（个人/科室） */
function handleMaintainEmrTemplate() {
  emrTemplateMaintainDialogVisible.value = true;
}

/** 模板维护变更后：若当前在病历 Tab 则刷新侧栏模板树 */
function handleEmrTemplateMaintainChanged() {
  if (activeTab.value !== DOCTOR_TABS.MEDICAL_RECORD) return;
  const inst = tabPanelRef.value as null | { refreshTemplateTree?: () => unknown };
  if (inst && typeof inst.refreshTemplateTree === 'function') {
    void inst.refreshTemplateTree();
  }
}

/** 打开诊断维护（个人/科室常用） */
function handleMaintainCommonDiagnosis() {
  commonDxMaintainDialogVisible.value = true;
}

/** 维护弹窗变更后递增版本，驱动诊断快捷树刷新 */
function handleCommonDiagnosisMaintainChanged() {
  commonDxMaintainVersion.value += 1;
}
const prescriptionPrintSubmitting = ref(false);

/** 打开申请退费弹窗（须已选就诊；退费不经 BR-DOR-012 临床写有效期） */
const handleRefund = async () => {
  if (!ensurePatientSelected()) return;
  refundDialogVisible.value = true;
};

/** 退费申请提交成功：刷新侧栏队列；当前在开立医嘱时同步刷新医嘱列表（收费/退费状态可能已变） */
const handleRefundSubmitted = async () => {
  void loadDoctorStationLists({ skipDefaultSelection: true });
  if (activeTab.value !== DOCTOR_TABS.ORDER) return;
  await nextTick();
  const inst = tabPanelRef.value;
  if (inst && typeof inst.reload === 'function') {
    await inst.reload();
  }
};

/** 打开处方单查看弹窗（仅展示已签发药品） */
const handlePrescription = () => {
  if (!ensurePatientSelected()) return;
  const patientId = (selectedPatient.value?.patientId ?? '').trim();
  if (!patientId) {
    ElMessage.warning('缺少患者标识，无法查看处方单');
    return;
  }
  prescriptionSheetDialogVisible.value = true;
};

/** 打印当前就诊已签发中西药处方（直接用处方单笺面数据，不依赖收费） */
const handlePrintPrescription = async () => {
  if (!ensurePatientSelected()) return;
  const encounterId = preserveApiIdForRequest(selectedPatient.value?.encounterId);
  const patientId = preserveApiIdForRequest(selectedPatient.value?.patientId);
  const patient = selectedPatient.value;
  if (!encounterId || !patientId || !patient) {
    ElMessage.warning('缺少就诊或患者信息，无法打印处方');
    return;
  }
  prescriptionPrintSubmitting.value = true;
  try {
    const result = await printDoctorStationPrescriptions({
      encounterId,
      patientId,
      patient,
      prescriptionScopeTabCode: 'CURRENT_ENCOUNTER',
      jobName: '门诊医生站处方',
    });
    if (!result.ok) {
      ElMessage.warning('暂无已签发的处方可打印');
      return;
    }
    ElMessage.success(`已发送 ${result.count} 张处方单打印`);
  } catch {
    ElMessage.error('处方打印失败');
  } finally {
    prescriptionPrintSubmitting.value = false;
  }
};

/** 打开办理住院弹窗（须已选就诊；打开前自动接诊） */
const handleAdmission = async () => {
  if (!ensurePatientSelected()) return;
  const ok = await ensureReceptionForClinicalWork();
  if (!ok) return;
  admissionDialogVisible.value = true;
};
</script>

<template>
  <div class="doctor-station-shell flex h-full w-full min-w-0 flex-row">
    <DoctorPatientList
      v-model:filter-date="listDateStr"
      v-model:queue-status-filter="queueStatusFilter"
      :patients="filteredPatients"
      :waiting-count="waitingPatientCount"
      :waiting-status-stat-count="waitingStatusStatCount"
      :received-status-stat-count="receivedStatusStatCount"
      :loading="listLoading"
      :reception-locked="acceptingEncounterId !== null"
      :accepting-encounter-id="acceptingEncounterId"
      :selected-patient-id="selectedPatient?.encounterId"
      :current-reception-patient="currentPatients[0] ?? null"
      @accept="handlePatientAccept"
      @select="handlePatientSelect"
      @search="handlePatientSearch"
      @date-change="handleDateChange"
      @refresh="handleRefresh"
    />

    <!-- 主内容区 -->
    <div
      class="doctor-station-main bg-background-card flex min-h-0 flex-1 flex-col overflow-hidden"
      :class="{ 'is-patient-switching': patientSwitchFlash }"
    >
      <div class="flex min-h-0 flex-1 flex-col">
        <DoctorHeader
          :patient="currentPatientInfo"
          :doctor-name="doctorDisplayName"
          :active-tab="activeTab"
          :tabs="visibleDoctorTabs"
          @tab-change="handleTabChange"
          @action="handleAction"
        >
          <template #actions>
            <ElButton type="primary" link @click="handleToolbarRefresh">刷新</ElButton>
            <ElButton type="primary" link @click="handleCompleteVisit">完诊</ElButton>
            <ElButton type="primary" link @click="handleCancelReception">取消接诊</ElButton>
            <ElButton type="primary" link @click="handleTemporaryLeave"> 暂离 </ElButton>
            <ElButton type="primary" link @click="handleRefund">退费</ElButton>
            <ElButton type="primary" link @click="handlePrescription"> 处方单 </ElButton>
            <ElButton
              type="primary"
              link
              :loading="prescriptionPrintSubmitting"
              @click="handlePrintPrescription"
            >
              打印处方
            </ElButton>
            <ElButton type="primary" link @click="handleMaintainEmrTemplate"> 病历模板 </ElButton>
            <ElButton type="primary" link @click="handleMaintainCommonDiagnosis">
              诊断维护
            </ElButton>
            <ElButton type="primary" link @click="handleAdmission">办理住院</ElButton>
          </template>
        </DoctorHeader>
        <div class="doctor-station-main__body flex min-h-0 flex-1 flex-col">
          <KeepAlive>
            <component
              :is="tabComponents[activeTab]"
              ref="tabPanelRef"
              :key="activeTab"
              v-if="tabComponents[activeTab]"
              class="h-full min-h-0 overflow-hidden"
              :patient-info="emrPatientInfo"
              :form-data="medicalRecordData"
              v-bind="doctorStationContextBindings"
              @update="handleFormUpdate"
              @open-apply="openServiceApplyDialog"
              @edit-apply="handleEditServiceApply"
              @drill="handleOverviewDrill"
              @hub="handleOverviewHub"
              @edit-diagnosis="handleOverviewEditDiagnosis"
            />
          </KeepAlive>
          <!-- 罩层淡出：不改面板 opacity，避免 KeepAlive/Transition 卡空白 -->
          <div v-if="tabSwitchFlash" class="doctor-station-main__tab-veil" aria-hidden="true" />
        </div>
      </div>
    </div>

    <RefundApplicationDialog
      v-model="refundDialogVisible"
      :encounter-id="selectedPatient?.encounterId ?? ''"
      :patient-name="selectedPatient?.patientName ?? ''"
      @submitted="handleRefundSubmitted"
    />

    <InpatientAdmissionDialog
      v-model="admissionDialogVisible"
      :amb-encounter-id="selectedPatient?.encounterId ?? ''"
      :patient-id="selectedPatient?.patientId ?? ''"
      :patient="selectedPatient"
    />

    <PrescriptionSheetDialog
      v-model:visible="prescriptionSheetDialogVisible"
      :encounter-id="selectedPatient?.encounterId ?? ''"
      :patient-id="selectedPatient?.patientId ?? ''"
      :patient="selectedPatient"
    />

    <PatientAllergyHistoryDialog
      v-model="allergyDialogVisible"
      :patient-id="selectedPatient?.patientId ?? ''"
      :encounter-id="selectedPatient?.encounterId ?? ''"
      default-verification-status="CONFIRMED"
    />

    <ServiceApplyDialog
      v-model="serviceApplyDialogVisible"
      :apply-kind="serviceApplyKind"
      :edit-document-group="serviceApplyEditGroup"
      :encounter-id="selectedPatient?.encounterId ?? ''"
      :patient-id="selectedPatient?.patientId ?? ''"
      :patient="serviceApplyPatientSummary"
      :print-meta="serviceApplyPrintMeta"
      @saved="handleServiceApplyPersisted"
      @signed="handleServiceApplyPersisted"
    />

    <CommonDiagnosisMaintainDialog
      v-model="commonDxMaintainDialogVisible"
      station-scope="outpatient"
      @changed="handleCommonDiagnosisMaintainChanged"
    />

    <EmrTemplateMaintainDialog
      v-model="emrTemplateMaintainDialogVisible"
      :station-kind="EMR_TEMPLATE_STATION_KIND.OUTPATIENT"
      @changed="handleEmrTemplateMaintainChanged"
    />
  </div>
</template>

<style scoped>
.doctor-station-shell {
  /* 左右齐线：页签行 / 患者头带，侧栏与总览共用 */
  --doctor-align-tab-h: 40px;
  --doctor-align-brief-h: 88px;
  width: 100%;
  min-width: 0;
}

.doctor-station-main {
  min-width: 0;
}

.doctor-station-main__body {
  position: relative;
  min-height: 0;
  background: var(--el-bg-color);
}

.doctor-station-main__tab-veil {
  position: absolute;
  inset: 0;
  z-index: 6;
  pointer-events: none;
  background: var(--el-bg-color);
  animation: doctor-station-tab-veil 0.28s ease-out forwards;
}

.doctor-station-main.is-patient-switching {
  animation: doctor-station-patient-switch 0.18s ease-out;
}

@keyframes doctor-station-tab-veil {
  from {
    opacity: 1;
  }
  to {
    opacity: 0;
  }
}

@keyframes doctor-station-patient-switch {
  from {
    opacity: 0.72;
  }
  to {
    opacity: 1;
  }
}
</style>

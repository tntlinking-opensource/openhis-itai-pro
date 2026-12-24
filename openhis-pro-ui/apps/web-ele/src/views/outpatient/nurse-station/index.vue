<script setup lang="ts">
import type {
  ActionRecord,
  NurseActionRecordActionCode,
  NurseActionRecordTypeFilter,
  NurseAdviceExecuteRow,
  NursePatient,
  SupplyItem,
  SupplyRoomOption,
} from './components/types';
import { LOCAL_DEDUP_ACTION_CODES, NURSE_ACTION_RECORD_ACTION_LABEL } from './components/types';
import type { NurseSkinTestRowDraft } from './services/map-nurse-skin-test';
import { mapSkinTestDraftToSaveRequest } from './services/map-nurse-skin-test';

import type {
  BatchPerformDispositionRequest,
  NetRemainingProcedureRecordItemDto,
  NurseStationPatientQueueItemDto,
  NurseStationTreatmentLineDto,
  OrderExecutionSheetItemDto,
  LoadOutpatientSkinTestInitResponse,
  OutpatientSkinTestEnumOptionDto,
  OutpatientSkinTestRowDto,
} from '#/api/outpatient-nurse-station/outpatient-nurse-station.types';
import type { PatientInfoBarPayload } from '#/components/outpatient/patient-card.types';

import { computed, nextTick, onMounted, ref, watch } from 'vue';

import { useUserStore } from '@zxplat/stores';

import { useDebounceFn } from '@vueuse/core';
import { ElMessage, ElMessageBox } from 'element-plus';

import type { OptionDto } from '#/api/outpatient-registration';

import {
  httpBatchCancelDisposition,
  httpBatchPerformDisposition,
  httpDeleteOutpatientSkinTestRecord,
  httpListManagedSupplyRoomOptions,
  httpListNetRemainingProcedureRecordsForNurseStation,
  httpListOutpatientSkinTestRows,
  httpListProcedureRecordsForNurseStation,
  httpLoadOutpatientSkinTestInit,
  httpPageNurseStationPatientQueue,
  httpQueryEncounterTreatmentSheet,
  httpSaveOutpatientSkinTestRecord,
} from '#/api/outpatient-nurse-station/outpatient-nurse-station.http';
import { httpListDepartments } from '#/api/outpatient-registration';
import { usePrintClientWarmup } from '#/composables/use-print-client-warmup';
import StationTriPaneLayout from '#/components/layouts/station-tri-pane-layout.vue';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import {
  getDateRangeQuick,
  getLocalDayRangeDateTimeStrings,
} from '#/utils/format/date-range-quick';
import { NURSE_SUPPLY_ROOM_REQUIRED } from '#/views/outpatient/nurse-station/constants/nurse-supply-room.config';
import {
  preserveApiIdForRequest,
  resolveLoginPractitionerIdForRequest,
} from '#/utils/format/preserve-api-id';
import {
  printInfusionLabel,
  printNursePrescription,
  printSpecimenBarcode,
  printTreatmentSheet,
} from '#/utils/print/print-nurse-station';
import {
  hasPrintableNurseServiceApply,
  printServiceApplyFromNurseTreatmentLines,
} from '#/utils/print/print-service-apply';
import {
  groupMedicationExecuteRequestIds,
  groupMedicationLabelPrintTargets,
  groupSpecimenBarcodePrintTargets,
  isLabSpecimenExecuteRow,
} from '#/utils/print/nurse-station-print-targets';
import type { ServiceApplyKind } from '#/views/outpatient/doctor-station/service-apply/service-apply.types';
import { SERVICE_APPLY_KIND_LABEL } from '#/views/outpatient/doctor-station/service-apply/service-apply.constants';

import NurseActionRecordDrawer from './components/nurse-action-record-drawer.vue';
import NurseCancelProcedureDialog from './components/nurse-cancel-procedure-dialog.vue';
import NurseFooterBar from './components/nurse-footer-bar.vue';
import NurseQueuePanel from './components/nurse-queue-panel.vue';
import NurseRightSidebar from './components/nurse-right-sidebar.vue';
import NurseWorkstationCenter from './components/nurse-workstation-center.vue';
import { isNurseExecuteRowCompleted } from '#/utils/nurse-station/nurse-execute-status';
import {
  isNurseExecuteMedicationRow,
  mapDeviceLinesToSupplyItems,
  mapOrderExecutionToActionRecord,
  mapQueueItemToNursePatient,
  mapTreatmentSheetToExecuteRows,
  normalizeNurseStationRequestTableForApi,
  parseExecuteKeysToBatchIds,
  parseTreatmentSheetFromApiData,
  resolveSupplyDispenseIdForApi,
} from './services/map-nurse-station-api';
import { OUTPATIENT_NURSE_SERVICE_APPLY_PRINT_ENABLED } from '#/views/outpatient/nurse-station/constants/nurse-print-apply.config';
import {
  NURSE_PRINT_ACTION,
  NURSE_PRINT_ACTION_LABEL,
  type NursePrintActionCode,
} from './constants/nurse-print-action';

defineOptions({
  name: 'OutpatientNurseStation',
});

usePrintClientWarmup();

/** IF-NUR-05 必填取消原因，前端不再弹窗采集 */
const DEFAULT_CANCEL_STATUS_REASON = '护士站取消执行';

/** 就诊 id 写入请求体：禁止 Number 转换导致雪花 Long 丢精度 */
function resolveEncounterIdForApi(raw: string): string {
  return preserveApiIdForRequest(raw) ?? '';
}

const userStore = useUserStore();

const keyword = ref('');
/** 护士站队列默认近一周（筛结算 ChargeItem.entered_date） */
const QUEUE_DEFAULT_SPAN_DAYS = 7;
const selectedQueueListDateRange = ref<[string, string] | null>(
  getDateRangeQuick({ strategy: 'rolling-days', spanDays: QUEUE_DEFAULT_SPAN_DAYS }),
);
/** 开立科室筛选：空串=全部（默认） */
const selectedOrgId = ref('');
/** 仅看待发耗材患者 */
const pendingDeviceOnly = ref(false);
/** 可挂号科室下拉（开立科室选项） */
const orgOptions = ref<OptionDto[]>([]);
const selectedPatientId = ref('');
const selectedExecuteKeys = ref<string[]>([]);
const selectedSupplyIds = ref<string[]>([]);
/** 程序化全选表格时忽略 selection-change，避免先被 clear 成空数组 */
const isApplyingDefaultExecuteSelection = ref(false);
const selectedSupplyRoomId = ref<string | undefined>(undefined);

const supplyRoomOptions = ref<SupplyRoomOption[]>([]);

const showRecordDrawer = ref(false);
const recordTypeFilter = ref<NurseActionRecordTypeFilter>('');
const workstationCenterRef = ref<InstanceType<typeof NurseWorkstationCenter> | null>(null);
const activeWorkbenchTab = ref<'execute' | 'skintest'>('execute');
const executeTableLoading = ref(false);
const batchPerforming = ref(false);

const cancelExecuting = ref(false);
const cancelProcedureDialogOpen = ref(false);
const cancelProcedureRecords = ref<NetRemainingProcedureRecordItemDto[]>([]);
const cancelProcedureItemLabel = ref('');
const queueLoading = ref(false);

const patients = ref<NursePatient[]>([]);
const executeItems = ref<NurseAdviceExecuteRow[]>([]);
const supplyItems = ref<SupplyItem[]>([]);
/** 当前就诊处置单原始读模型（打印 mapper 入参） */
const treatmentSheetRaw = ref<{
  deviceLines: NurseStationTreatmentLineDto[];
  medicationLines: NurseStationTreatmentLineDto[];
  serviceLines: NurseStationTreatmentLineDto[];
}>({
  serviceLines: [],
  medicationLines: [],
  deviceLines: [],
});

const printSubmitting = ref(false);

const skinTestRows = ref<OutpatientSkinTestRowDto[]>([]);
const skinTestTableLoading = ref(false);
const skinTestInitLoading = ref(false);
const savingSkinTestServiceRequestId = ref('');
const deletingSkinTestAllergyRecordId = ref('');
const clinicalStatusOptions = ref<OutpatientSkinTestEnumOptionDto[]>([]);
const verificationStatusOptions = ref<OutpatientSkinTestEnumOptionDto[]>([]);
const criticalityOptions = ref<OutpatientSkinTestEnumOptionDto[]>([]);
const severityOptions = ref<OutpatientSkinTestEnumOptionDto[]>([]);
const practitionerOptions = ref<{ label: string; value: string }[]>([]);
/** 皮试表单 init 是否已加载（护士下拉与枚举） */
const skinTestPageInitialized = ref(false);
/** init 进行中的 Promise，避免 onMounted 与选患者并发重复请求 */
let skinTestInitInFlight: null | Promise<void> = null;
/** 列表行带回的 patientId，用于保存时患者一致 Gate */
const skinTestPatientIdByEncounter = ref<Record<string, string>>({});

/** 服务端执行单读模型映射后的记录 */
const serverActionRecords = ref<ActionRecord[]>([]);
/** 本机打印与批量成功等补充记录 */
const localClientRecords = ref<ActionRecord[]>([]);

const currentNurseName = computed(() => {
  const u = userStore.userInfo;
  if (!u) return '—';
  return u.realName || u.name || u.userName || u.username || '—';
});

/** 解析记录时间字符串用于合并排序 */
function actionRecordTimeKey(t: string): number {
  const n = Date.parse(t.replaceAll('-', '/'));
  return Number.isNaN(n) ? 0 : n;
}

const mergedActionRecords = computed(() => {
  // 批量执行/取消已由 IF-NUR-03 服务端记录覆盖，过滤历史本机汇总行避免重复展示
  const localRows = localClientRecords.value.filter(
    (item) => !item.actionCode || !LOCAL_DEDUP_ACTION_CODES.has(item.actionCode),
  );
  const list = [...serverActionRecords.value, ...localRows];
  list.sort((a, b) => actionRecordTimeKey(b.time) - actionRecordTimeKey(a.time));
  return list;
});

const currentPatient = computed(() => {
  if (!selectedPatientId.value) return null;
  return patients.value.find((item) => item.id === selectedPatientId.value) ?? null;
});

const nurseCurrentPatientInfo = computed((): PatientInfoBarPayload => {
  const p = currentPatient.value;
  if (!p) {
    return {
      patientName: '',
      genderEnum: undefined,
      ageText: '',
      phone: '',
      medicalRecordNo: '',
      serviceTypeName: '',
      startTime: '',
    };
  }
  return {
    encounterId: p.id,
    patientName: p.name ?? '',
    genderEnumText: p.genderEnumText ?? null,
    genderEnum: undefined,
    ageText: p.age,
    phone: p.phone ?? '',
    medicalRecordNo: p.medicalRecordNo ?? '',
    serviceTypeName: p.paymentType ?? '',
    startTime: (p.registrationTime || p.admissionTime || '').trim(),
  };
});

const nursePatientDoctorName = computed(() => {
  const p = currentPatient.value;
  if (!p) return '';
  return (p.doctor ?? '').trim() || '—';
});

const recentActionRecords = computed(() => mergedActionRecords.value.slice(0, 5));

const defaultPractitionerId = computed(() => {
  return resolveLoginPractitionerIdForRequest(userStore.userInfo) ?? '';
});

const showExecuteFooter = computed(() => activeWorkbenchTab.value === 'execute');

const showSupplySection = computed(() => activeWorkbenchTab.value === 'execute');

/** 侧栏检查/检验/治疗申请单按钮红点：有可打印行时显示 */
const printableExamApply = computed(() =>
  hasPrintableNurseServiceApply(treatmentSheetRaw.value.serviceLines, 'exam'),
);
const printableLabApply = computed(() =>
  hasPrintableNurseServiceApply(treatmentSheetRaw.value.serviceLines, 'lab'),
);
const printableTreatmentApply = computed(() =>
  hasPrintableNurseServiceApply(treatmentSheetRaw.value.serviceLines, 'treatment'),
);

const clearExecuteTableCheckbox = async () => {
  await workstationCenterRef.value?.clearTableSelection();
};

const handleExecuteSelectionChange = (keys: string[]) => {
  if (isApplyingDefaultExecuteSelection.value) {
    return;
  }
  selectedExecuteKeys.value = keys;
};

const totalSelectedCount = computed(() => {
  return selectedExecuteKeys.value.length + selectedSupplyIds.value.length;
});

const totalPendingCount = computed(() => {
  const pendingExecute = executeItems.value.filter(
    (item) =>
      !isLabSpecimenExecuteRow(item) &&
      !isNurseExecuteMedicationRow(item) &&
      !(item.statusEnum && isNurseExecuteRowCompleted(item.statusEnum)),
  ).length;
  const pendingSupply = supplyItems.value.filter((item) => item.statusCode === 'PENDING').length;
  return pendingExecute + pendingSupply;
});

const canExecuteSelected = computed(() => {
  return (
    (selectedExecuteKeys.value.length > 0 || selectedSupplyIds.value.length > 0) &&
    !batchPerforming.value
  );
});

const filteredActionRecords = computed(() => {
  if (!recordTypeFilter.value) {
    return mergedActionRecords.value;
  }
  return mergedActionRecords.value.filter((item) => item.type === recordTypeFilter.value);
});

const createTimeText = () => {
  const now = new Date();
  const year = now.getFullYear();
  const month = `${now.getMonth() + 1}`.padStart(2, '0');
  const day = `${now.getDate()}`.padStart(2, '0');
  const hour = `${now.getHours()}`.padStart(2, '0');
  const minute = `${now.getMinutes()}`.padStart(2, '0');
  const second = `${now.getSeconds()}`.padStart(2, '0');
  return `${year}-${month}-${day} ${hour}:${minute}:${second}`;
};

function resolvePrintHospitalName(): string {
  const userInfo = userStore.userInfo as null | Record<string, unknown> | undefined;
  if (!userInfo) {
    return '';
  }
  const candidates = [userInfo.hospitalName, userInfo.tenantName, userInfo.orgName];
  for (const item of candidates) {
    const text = String(item ?? '').trim();
    if (text) {
      return text;
    }
  }
  return '';
}

function buildNursePrintContext() {
  const patient = currentPatient.value;
  const info = nurseCurrentPatientInfo.value;
  return {
    hospitalName: resolvePrintHospitalName(),
    patientName: patient?.name ?? info.patientName ?? '',
    ageText: patient?.age ?? info.ageText ?? '',
    genderEnumText: patient?.genderEnumText ?? info.genderEnumText ?? '',
    feeNatureText: patient?.paymentType ?? info.serviceTypeName ?? '',
    orderDateText: (patient?.registrationTime ?? info.startTime ?? '').trim(),
    encounterBusNo: (patient?.encounterBusNo ?? '').trim(),
    orderingPractitionerName:
      nursePatientDoctorName.value === '—' ? '' : nursePatientDoctorName.value,
    registerTimeText: (patient?.registrationTime ?? info.startTime ?? '').trim(),
    executorName: currentNurseName.value === '—' ? '' : currentNurseName.value,
    executeTimeText: createTimeText(),
  };
}

const appendRecord = (payload: Omit<ActionRecord, 'id' | 'operator' | 'result' | 'time'>) => {
  const operatorLabel =
    String(payload.operatorLabel ?? '').trim() ||
    (payload.actionCode === 'CANCEL_EXECUTE' ? '取消执行人' : '执行人');
  localClientRecords.value.unshift({
    id: `local-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
    time: createTimeText(),
    operator: currentNurseName.value,
    result: '成功',
    ...payload,
    operatorLabel,
  });
};

/** 加载开立科室下拉（可挂号科室；失败不阻塞队列） */
async function loadOrgOptions() {
  try {
    const res = await httpListDepartments({});
    orgOptions.value = res?.departmentOptions ?? [];
  } catch {
    orgOptions.value = [];
  }
}

/** 将队列日期范围转为接口起止时刻（起日 00:00:00～止日 23:59:59） */
function resolveQueueDateRangeDateTimes(range: [string, string] | null): {
  endDate: string;
  startDate: string;
} {
  // 未选完整起止日时不组装接口时间窗
  if (!range || range.length !== 2) {
    return { endDate: '', startDate: '' };
  }
  const startBound = getLocalDayRangeDateTimeStrings(String(range[0] ?? '').trim());
  const endBound = getLocalDayRangeDateTimeStrings(String(range[1] ?? '').trim());
  return {
    startDate: startBound.startDate,
    endDate: endBound.endDate,
  };
}

/** 拉取护士站患者队列（可选开立科室 + 就诊日区间 + 仅待发耗材；默认全部科室、当天起止） */
async function loadPatientQueue() {
  queueLoading.value = true;
  try {
    const { startDate, endDate } = resolveQueueDateRangeDateTimes(selectedQueueListDateRange.value);
    // 起止日非法（非 YYYY-MM-DD）时不请求，避免后端按空窗扫全量
    if (!startDate || !endDate) {
      ElMessage.warning('请选择有效的就诊日期范围');
      patients.value = [];
      selectedPatientId.value = '';
      return;
    }
    // 空串不传 orgId，后端按全部开立科室返回
    const orgId = preserveApiIdForRequest(selectedOrgId.value) || undefined;
    const res = await httpPageNurseStationPatientQueue({
      orgId,
      keyword: keyword.value.trim() || undefined,
      startDate,
      endDate,
      pendingDeviceOnly: pendingDeviceOnly.value || undefined,
      pageNo: 1,
      pageSize: 50,
    });
    const { content: queueRows } = parsePagedRowsFromApiData<NurseStationPatientQueueItemDto>(res);
    patients.value = queueRows.map((r, i) => mapQueueItemToNursePatient(r, i));
    if (patients.value.length > 0) {
      const still = patients.value.some((p) => p.id === selectedPatientId.value);
      if (still) {
        const encounterId = resolveEncounterIdForApi(selectedPatientId.value);
        if (encounterId) {
          void loadEncounterTreatmentSheet(encounterId);
        }
      } else {
        selectedPatientId.value = patients.value[0]?.id ?? '';
      }
    } else {
      selectedPatientId.value = '';
    }
  } finally {
    queueLoading.value = false;
  }
}

/** 开立科室变更：立即重拉队列 */
function handleOrgChange() {
  void loadPatientQueue();
}

/** 仅待发耗材开关：立即重拉队列 */
function handlePendingDeviceOnlyChange() {
  void loadPatientQueue();
}

const debouncedReloadQueueByKeyword = useDebounceFn(() => {
  void loadPatientQueue();
}, 350);

/** 默认勾选：待执行非药品，且排除检验（检验仅下方采血贴列表） */
function defaultSelectableExecuteKeys(): string[] {
  return executeItems.value
    .filter(
      (row) =>
        !isLabSpecimenExecuteRow(row) &&
        !isNurseExecuteMedicationRow(row) &&
        !(row.statusEnum && isNurseExecuteRowCompleted(row.statusEnum)),
    )
    .map((r) => r.key);
}

function defaultSelectableSupplyIds(): string[] {
  return supplyItems.value.filter((s) => s.statusCode === 'PENDING').map((s) => s.id);
}

/** 同步表格勾选状态（会触发子表 clear/toggle，期间忽略 selection-change） */
async function applyDefaultExecuteTableSelection(keys: string[]) {
  isApplyingDefaultExecuteSelection.value = true;
  try {
    await workstationCenterRef.value?.setTableSelectionForKeys(keys);
    selectedExecuteKeys.value = [...keys];
  } finally {
    isApplyingDefaultExecuteSelection.value = false;
  }
}

/** 按就诊加载处置单与耗材侧栏；加载完成后默认勾选全部可执行诊疗与待发放耗材 */
async function loadEncounterTreatmentSheet(encounterId: string) {
  const normalizedEncounterId = resolveEncounterIdForApi(encounterId);
  if (!normalizedEncounterId) {
    executeItems.value = [];
    supplyItems.value = [];
    treatmentSheetRaw.value = { serviceLines: [], medicationLines: [], deviceLines: [] };
    return;
  }
  executeTableLoading.value = true;
  try {
    const res = await httpQueryEncounterTreatmentSheet({
      encounterId: normalizedEncounterId,
    });
    const sheet = parseTreatmentSheetFromApiData(res);
    treatmentSheetRaw.value = {
      serviceLines: sheet.serviceLines,
      medicationLines: sheet.medicationLines,
      deviceLines: sheet.deviceLines,
    };
    executeItems.value = mapTreatmentSheetToExecuteRows(sheet.serviceLines, sheet.medicationLines);
    supplyItems.value = mapDeviceLinesToSupplyItems(sheet.deviceLines);
  } catch {
    executeItems.value = [];
    supplyItems.value = [];
    treatmentSheetRaw.value = { serviceLines: [], medicationLines: [], deviceLines: [] };
  } finally {
    executeTableLoading.value = false;
  }
  await nextTick();
  selectedSupplyIds.value = [...defaultSelectableSupplyIds()];
  const keys = defaultSelectableExecuteKeys();
  await applyDefaultExecuteTableSelection(keys);
}

/** 加载登录者管辖药房作为耗材房下拉 */
async function loadSupplyRoomOptions() {
  try {
    const res = await httpListManagedSupplyRoomOptions();
    supplyRoomOptions.value = (res.supplyRoomOptions ?? [])
      .map((opt) => {
        const value = preserveApiIdForRequest(opt.value) ?? '';
        return {
          value,
          label: (opt.label ?? '').trim() || value,
        };
      })
      .filter((opt) => opt.value.length > 0);
  } catch {
    supplyRoomOptions.value = [];
  }
}

/** 归一化护士下拉，并补全当前登录护士（避免默认双签只显示 ID） */
function buildPractitionerOptionsFromInit(
  nurseOptions: LoadOutpatientSkinTestInitResponse['nurseOptions'],
): { label: string; value: string }[] {
  const options = (nurseOptions ?? [])
    .map((opt) => {
      const value = preserveApiIdForRequest(opt.value) ?? '';
      return {
        value,
        label: (opt.label ?? '').trim() || value,
      };
    })
    .filter((opt) => opt.value.length > 0);

  const defaultId = resolveLoginPractitionerIdForRequest(userStore.userInfo) ?? '';
  if (defaultId && !options.some((opt) => opt.value === defaultId)) {
    const name = currentNurseName.value;
    options.unshift({
      value: defaultId,
      label: name === '—' ? defaultId : name,
    });
  }
  return options;
}

/** 加载皮试表单枚举与护士候选 */
async function loadSkinTestPageInit() {
  if (skinTestPageInitialized.value) {
    return;
  }
  if (skinTestInitInFlight) {
    await skinTestInitInFlight;
    return;
  }

  skinTestInitInFlight = (async () => {
    skinTestInitLoading.value = true;
    try {
      const initRes = await httpLoadOutpatientSkinTestInit();
      clinicalStatusOptions.value = initRes.clinicalStatusOptions ?? [];
      verificationStatusOptions.value = initRes.verificationStatusOptions ?? [];
      criticalityOptions.value = initRes.criticalityOptions ?? [];
      severityOptions.value = initRes.severityOptions ?? [];
      practitionerOptions.value = buildPractitionerOptionsFromInit(initRes.nurseOptions);
    } catch {
      clinicalStatusOptions.value = [];
      verificationStatusOptions.value = [];
      criticalityOptions.value = [];
      severityOptions.value = [];
      practitionerOptions.value = buildPractitionerOptionsFromInit([]);
    } finally {
      skinTestPageInitialized.value = true;
      skinTestInitLoading.value = false;
      skinTestInitInFlight = null;
    }
  })();

  await skinTestInitInFlight;
}

/** 按就诊加载皮试待登记/已登记列表 */
async function loadSkinTestRows(encounterId: string) {
  if (!skinTestPageInitialized.value) {
    await loadSkinTestPageInit();
  }
  const normalizedEncounterId = resolveEncounterIdForApi(encounterId);
  if (!normalizedEncounterId) {
    skinTestRows.value = [];
    return;
  }
  skinTestTableLoading.value = true;
  try {
    const cachedPatientId = skinTestPatientIdByEncounter.value[normalizedEncounterId];
    const res = await httpListOutpatientSkinTestRows({
      encounterId: normalizedEncounterId,
      patientId: cachedPatientId || undefined,
    });
    const rows = res.rows ?? [];
    skinTestRows.value = rows;
    const patientIdFromRow = String(rows[0]?.patientId ?? '').trim();
    if (patientIdFromRow) {
      skinTestPatientIdByEncounter.value = {
        ...skinTestPatientIdByEncounter.value,
        [normalizedEncounterId]: patientIdFromRow,
      };
    }
  } catch {
    skinTestRows.value = [];
  } finally {
    skinTestTableLoading.value = false;
  }
}

/** 保存单行皮试登记 */
async function handleSaveSkinTestRow(draft: NurseSkinTestRowDraft) {
  const encounterId = resolveEncounterIdForApi(selectedPatientId.value);
  if (!encounterId) {
    ElMessage.warning('请先选择患者');
    return;
  }
  const patientId =
    preserveApiIdForRequest(draft.patientId) ??
    skinTestPatientIdByEncounter.value[encounterId] ??
    '';
  if (!patientId) {
    ElMessage.warning('患者信息无效，请刷新列表');
    return;
  }
  const body = mapSkinTestDraftToSaveRequest(
    { ...draft, patientId },
    encounterId,
    verificationStatusOptions.value,
  );
  savingSkinTestServiceRequestId.value = body.serviceRequestId;
  try {
    await httpSaveOutpatientSkinTestRecord(body);
    ElMessage.success('皮试结果已保存');
    appendRecord({
      type: 'EXECUTE',
      actionCode: 'REGISTER_SKIN_TEST',
      action: NURSE_ACTION_RECORD_ACTION_LABEL.REGISTER_SKIN_TEST,
      target: draft.medicationName || '皮试药品',
    });
    await loadSkinTestRows(encounterId);
  } finally {
    savingSkinTestServiceRequestId.value = '';
  }
}

/** 删除误录皮试记录 */
async function handleDeleteSkinTestRow(allergyRecordId: string) {
  const encounterId = resolveEncounterIdForApi(selectedPatientId.value);
  const recordId = preserveApiIdForRequest(allergyRecordId) ?? '';
  if (!encounterId || !recordId) {
    return;
  }
  try {
    await ElMessageBox.confirm('确认删除该误录的皮试结果？删除后不影响已收费用。', '删除皮试记录', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  deletingSkinTestAllergyRecordId.value = recordId;
  try {
    await httpDeleteOutpatientSkinTestRecord({ encounterId, allergyRecordId: recordId });
    ElMessage.success('皮试记录已删除');
    appendRecord({
      type: 'EXECUTE',
      actionCode: 'DELETE_SKIN_TEST',
      action: NURSE_ACTION_RECORD_ACTION_LABEL.DELETE_SKIN_TEST,
      target: recordId,
    });
    await loadSkinTestRows(encounterId);
  } finally {
    deletingSkinTestAllergyRecordId.value = '';
  }
}

/** 加载执行记录抽屉数据源 */
async function loadServerExecutionLog(encounterId: string) {
  const normalizedEncounterId = resolveEncounterIdForApi(encounterId);
  if (!normalizedEncounterId) {
    serverActionRecords.value = [];
    return;
  }
  try {
    const res = await httpListProcedureRecordsForNurseStation({
      encounterId: normalizedEncounterId,
      pageNo: 1,
      pageSize: 100,
    });
    const { content: execRows } = parsePagedRowsFromApiData<OrderExecutionSheetItemDto>(res);
    serverActionRecords.value = execRows.map((row) => mapOrderExecutionToActionRecord(row));
  } catch {
    serverActionRecords.value = [];
  }
}

watch(
  () => selectedPatientId.value,
  (id) => {
    void reloadSelectedPatientWorkbench(id);
  },
);

watch(
  selectedQueueListDateRange,
  () => {
    void loadPatientQueue();
  },
  { deep: true },
);

watch(keyword, () => {
  void debouncedReloadQueueByKeyword();
});

onMounted(() => {
  void loadOrgOptions();
  void loadPatientQueue();
  void loadSupplyRoomOptions();
  void loadSkinTestPageInit();
});

/** 提交所选诊疗/药品与耗材发放 */
async function executeSelectedItems() {
  const encounterId = resolveEncounterIdForApi(selectedPatientId.value);
  if (!encounterId) {
    ElMessage.warning('请先选择患者');
    return;
  }
  const {
    serviceRequestIds,
    medicationRequestIds,
    deviceDispenseIds: fromExecute,
  } = parseExecuteKeysToBatchIds(selectedExecuteKeys.value);
  const fromSupply = [...selectedSupplyIds.value];
  const deviceDispenseIds = [...new Set([...fromExecute, ...fromSupply])];
  const hasAny =
    serviceRequestIds.length > 0 || medicationRequestIds.length > 0 || deviceDispenseIds.length > 0;
  if (!hasAny) {
    ElMessage.warning('请至少选择一项再执行');
    return;
  }

  const roomRaw = (selectedSupplyRoomId.value ?? '').trim();
  const inventoryLocationId = /^\d+$/.test(roomRaw) ? roomRaw : undefined;
  // 有待发耗材且配置为必选：未选耗材房则拦截（未选时后端回落医生签发库位）
  if (NURSE_SUPPLY_ROOM_REQUIRED && deviceDispenseIds.length > 0 && !inventoryLocationId) {
    ElMessage.warning('请先选择耗材房再执行');
    return;
  }

  batchPerforming.value = true;
  try {
    // 组批量执行载荷；耗材房仅在选中时下发，后端未传则回落医生签发库位
    const performBody: BatchPerformDispositionRequest = {
      encounterId,
      serviceRequestIds: serviceRequestIds.length > 0 ? serviceRequestIds : undefined,
      medicationRequestIds: medicationRequestIds.length > 0 ? medicationRequestIds : undefined,
      deviceDispenseIds: deviceDispenseIds.length > 0 ? deviceDispenseIds : undefined,
    };
    if (inventoryLocationId) {
      performBody.inventoryLocationId = inventoryLocationId;
    }
    await httpBatchPerformDisposition(performBody);
    ElMessage.success('执行成功');
    selectedExecuteKeys.value = [];
    selectedSupplyIds.value = [];
    await clearExecuteTableCheckbox();
    await loadEncounterTreatmentSheet(encounterId);
    await loadServerExecutionLog(encounterId);
    await loadPatientQueue();
  } finally {
    batchPerforming.value = false;
  }
}

const clearSelectedItems = async () => {
  selectedExecuteKeys.value = [];
  selectedSupplyIds.value = [];
  await clearExecuteTableCheckbox();
};

/** 选中患者后加载处置单、执行记录与皮试（watch 与重复点击共用） */
async function reloadSelectedPatientWorkbench(encounterId: string) {
  await clearSelectedItems();
  await loadEncounterTreatmentSheet(encounterId);
  void loadServerExecutionLog(encounterId);
  void loadSkinTestRows(encounterId);
}

/** 选中卡片切换当前就诊；再次点击已选患者仍刷新处置单（避免 ref 不变导致 watch 不触发） */
const handleSelectPatient = (patient: { id: string }) => {
  const id = patient.id;
  if (selectedPatientId.value === id) {
    void reloadSelectedPatientWorkbench(id);
    return;
  }
  selectedPatientId.value = id;
};

/** 日期范围变更：清空时回落到近一周结算窗，避免队列无起止条件 */
const handleQueueListDateRangeChange = (range: [string, string] | null) => {
  // 清空控件时回落到近一周，保持与进入页面默认一致
  if (!range || range.length !== 2) {
    selectedQueueListDateRange.value = getDateRangeQuick({
      strategy: 'rolling-days',
      spanDays: QUEUE_DEFAULT_SPAN_DAYS,
    });
    return;
  }
  selectedQueueListDateRange.value = range;
};

const toggleSupplySelection = (id: string, checked: boolean) => {
  const target = supplyItems.value.find((item) => item.id === id);
  if (!target || target.statusCode !== 'PENDING') {
    return;
  }
  if (checked) {
    if (!selectedSupplyIds.value.includes(id)) {
      selectedSupplyIds.value.push(id);
    }
    return;
  }
  selectedSupplyIds.value = selectedSupplyIds.value.filter((itemId) => itemId !== id);
};

/** 提交 IF-NUR-05：诊疗 procedure 与/或耗材发放回退 */
async function submitBatchCancel(params: {
  deviceDispenseIds?: string[];
  procedureIds?: string[];
  targetLabel: string;
}) {
  const encounterId = resolveEncounterIdForApi(selectedPatientId.value);
  if (!encounterId) {
    ElMessage.warning('请先选择患者');
    return;
  }
  const procedureIds = params.procedureIds ?? [];
  const deviceDispenseIds = params.deviceDispenseIds ?? [];
  if (procedureIds.length === 0 && deviceDispenseIds.length === 0) {
    ElMessage.warning('请至少选择一项可取消内容');
    return;
  }
  cancelExecuting.value = true;
  try {
    await httpBatchCancelDisposition({
      encounterId,
      statusReasonText: DEFAULT_CANCEL_STATUS_REASON,
      procedureIds: procedureIds.length > 0 ? procedureIds : undefined,
      deviceDispenseIds: deviceDispenseIds.length > 0 ? deviceDispenseIds : undefined,
    });
    ElMessage.success('取消执行成功');
    cancelProcedureDialogOpen.value = false;
    await loadEncounterTreatmentSheet(encounterId);
    await loadServerExecutionLog(encounterId);
    await loadPatientQueue();
  } finally {
    cancelExecuting.value = false;
  }
}

/** 提交 procedureIds 批量取消执行 */
async function submitBatchCancelProcedure(procedureIds: string[]) {
  await submitBatchCancel({
    procedureIds,
    targetLabel: cancelProcedureItemLabel.value || `共 ${procedureIds.length} 条`,
  });
}

/** 侧栏耗材取消执行（PREPARED / COMPLETED / PART_COMPLETED） */
async function handleCancelSupplyExecute(supplyId: string) {
  const item = supplyItems.value.find((row) => row.id === supplyId);
  if (!item?.canCancelExecute) {
    return;
  }
  const dispenseId = resolveSupplyDispenseIdForApi(item);
  if (!dispenseId) {
    ElMessage.warning('发放单无效，无法取消');
    return;
  }
  await submitBatchCancel({
    deviceDispenseIds: [dispenseId],
    targetLabel: item.name?.trim() || '耗材',
  });
}

/** 拉取当前诊疗项目净剩可取消执行记录 */
async function loadNetRemainingProcedureRecords(
  row: NurseAdviceExecuteRow,
): Promise<NetRemainingProcedureRecordItemDto[]> {
  const encounterId = resolveEncounterIdForApi(selectedPatientId.value);
  const requestId = preserveApiIdForRequest(row.requestId) ?? '';
  const requestTable = normalizeNurseStationRequestTableForApi(row.requestTable ?? '');
  if (!encounterId || !requestId || !requestTable) {
    return [];
  }
  const res = await httpListNetRemainingProcedureRecordsForNurseStation({
    encounterId,
    requestId,
    requestTable,
  });
  return res.records ?? [];
}

/** 打印动作 code → 操作记录 actionCode */
const PRINT_ACTION_TO_RECORD_CODE: Record<NursePrintActionCode, NurseActionRecordActionCode> = {
  [NURSE_PRINT_ACTION.INFUSION_LABEL]: 'PRINT_INFUSION_LABEL',
  [NURSE_PRINT_ACTION.TREATMENT_SHEET]: 'PRINT_TREATMENT_SHEET',
  [NURSE_PRINT_ACTION.PRESCRIPTION]: 'PRINT_PRESCRIPTION',
  [NURSE_PRINT_ACTION.SPECIMEN_BARCODE]: 'PRINT_SPECIMEN_BARCODE',
  [NURSE_PRINT_ACTION.SKIN_TEST_LABEL]: 'PRINT_SKIN_TEST_LABEL',
  [NURSE_PRINT_ACTION.NEBULIZATION_LABEL]: 'PRINT_NEBULIZATION_LABEL',
  [NURSE_PRINT_ACTION.EXAM_APPLY]: 'PRINT_EXAM_APPLY',
  [NURSE_PRINT_ACTION.LAB_APPLY]: 'PRINT_LAB_APPLY',
  [NURSE_PRINT_ACTION.TREATMENT_APPLY]: 'PRINT_TREATMENT_APPLY',
};

/** 侧栏申请单打印动作 → 申请种类 */
const PRINT_ACTION_TO_APPLY_KIND: Partial<Record<NursePrintActionCode, ServiceApplyKind>> = {
  [NURSE_PRINT_ACTION.EXAM_APPLY]: 'exam',
  [NURSE_PRINT_ACTION.LAB_APPLY]: 'lab',
  [NURSE_PRINT_ACTION.TREATMENT_APPLY]: 'treatment',
};

/** 从处置单药品行中解析当前执行行对应的输液组（同 groupId 打一张瓶贴） */
function resolveInfusionMedicationLinesForExecuteRow(
  row: NurseAdviceExecuteRow,
  allLines: NurseStationTreatmentLineDto[],
): NurseStationTreatmentLineDto[] {
  const groupId = String(row.groupId ?? '').trim();
  if (groupId) {
    // 同组全部输液行（成组瓶贴）
    return allLines.filter(
      (line) => String(line.groupId ?? '').trim() === groupId && line.infusionFlag === true,
    );
  }
  // 无组号：展开成组成员或单行 requestId
  const requestIds = new Set<string>();
  const members = row.mergedMedicationMembers;
  if (members && members.length > 0) {
    for (const member of members) {
      const id = String(member.requestId ?? '').trim();
      if (id) {
        requestIds.add(id);
      }
    }
  } else {
    const id = String(row.requestId ?? '').trim();
    if (id) {
      requestIds.add(id);
    }
  }
  if (requestIds.size === 0) {
    return [];
  }
  return allLines.filter(
    (line) => requestIds.has(String(line.requestId ?? '').trim()) && line.infusionFlag === true,
  );
}

/** 行内「打印」：仅当前输液组瓶贴（侧栏「打印瓶贴」仍打全部） */
async function handlePrintInfusionLabelRow(row: NurseAdviceExecuteRow) {
  if (row.infusionFlag !== true) {
    ElMessage.warning('仅输液药品可打印瓶贴');
    return;
  }
  if (!currentPatient.value) {
    ElMessage.warning('请先选择患者');
    return;
  }
  const encounterId = resolveEncounterIdForApi(selectedPatientId.value);
  if (!encounterId) {
    ElMessage.warning('请先选择患者');
    return;
  }
  const medicationLines = resolveInfusionMedicationLinesForExecuteRow(
    row,
    treatmentSheetRaw.value.medicationLines,
  );
  if (medicationLines.length === 0) {
    ElMessage.warning('当前医嘱暂无输液药品可打印瓶签');
    return;
  }
  printSubmitting.value = true;
  try {
    const ctx = buildNursePrintContext();
    const patientName = currentPatient.value.name || '—';
    const result = await printInfusionLabel({
      encounterId,
      source: {
        patientName: ctx.patientName,
        genderEnumText: ctx.genderEnumText,
        ageText: ctx.ageText,
        registerTimeText: ctx.registerTimeText,
        medicationLines,
        executorName: ctx.executorName,
        executeTimeText: ctx.executeTimeText,
      },
    });
    if (result.ok) {
      appendRecord({
        type: 'PRINT',
        actionCode: 'PRINT_INFUSION_LABEL',
        action: NURSE_PRINT_ACTION_LABEL[NURSE_PRINT_ACTION.INFUSION_LABEL],
        target: `${patientName}（单组） · ${result.count} 张`,
      });
    }
  } finally {
    printSubmitting.value = false;
  }
}

/** 医技列表打印：仅检验行，走采血贴 */
async function handlePrintLabRows(rows: NurseAdviceExecuteRow[]) {
  if (!currentPatient.value) {
    ElMessage.warning('请先选择患者');
    return;
  }
  const encounterId = resolveEncounterIdForApi(selectedPatientId.value);
  if (!encounterId) {
    ElMessage.warning('请先选择患者');
    return;
  }
  // 只打传入的检验行，不带上项目列表里勾选的其它医嘱
  const keys = rows.map((row) => row.key).filter((key) => key.length > 0);
  const targets = groupSpecimenBarcodePrintTargets(executeItems.value, keys);
  if (!targets.length) {
    ElMessage.warning('没有可打印的采血/检验医嘱');
    return;
  }
  printSubmitting.value = true;
  try {
    const ctx = buildNursePrintContext();
    const patientName = currentPatient.value.name || '—';
    const result = await printSpecimenBarcode({
      encounterId,
      patientName: ctx.patientName,
      genderEnumText: ctx.genderEnumText,
      ageText: ctx.ageText,
      items: targets.map((target) => ({
        serviceRequestId: target.serviceRequestId,
        barcode: target.barcode,
        itemName: target.itemName,
        labelCount: target.labelCount,
        priorityEnum: target.priorityEnum,
        tubeColorText: target.tubeColorText,
        memberServiceRequestIds: target.memberServiceRequestIds,
      })),
    });
    if (result.ok) {
      appendRecord({
        type: 'PRINT',
        actionCode: 'PRINT_SPECIMEN_BARCODE',
        action: NURSE_PRINT_ACTION_LABEL[NURSE_PRINT_ACTION.SPECIMEN_BARCODE],
        target: `${patientName}（检验${targets.length}项） · ${result.count} 张`,
      });
      // 多条时 printSpecimenBarcode 已提示；单条由这里补一句
      if (targets.length <= 1) {
        ElMessage.success(`已发送 ${result.count} 张采血贴`);
      }
    }
  } finally {
    printSubmitting.value = false;
  }
}

/** 侧栏打印按钮统一入口 */
async function handlePrint(actionCode: NursePrintActionCode) {
  const actionLabel = NURSE_PRINT_ACTION_LABEL[actionCode];
  const recordActionCode = PRINT_ACTION_TO_RECORD_CODE[actionCode];
  if (!currentPatient.value) {
    ElMessage.warning('请先选择患者');
    return;
  }
  const encounterId = resolveEncounterIdForApi(selectedPatientId.value);
  if (!encounterId) {
    ElMessage.warning('请先选择患者');
    return;
  }
  const selectedCount = totalSelectedCount.value;
  const patientName = currentPatient.value.name || '—';
  const targetText =
    selectedCount > 0
      ? `${patientName}（所选${selectedCount}项）`
      : `${patientName}（全部待执行项）`;
  const selectedKeys = selectedExecuteKeys.value.length > 0 ? selectedExecuteKeys.value : undefined;

  if (actionCode === NURSE_PRINT_ACTION.INFUSION_LABEL) {
    printSubmitting.value = true;
    try {
      const ctx = buildNursePrintContext();
      const result = await printInfusionLabel({
        encounterId,
        source: {
          patientName: ctx.patientName,
          genderEnumText: ctx.genderEnumText,
          ageText: ctx.ageText,
          registerTimeText: ctx.registerTimeText,
          medicationLines: treatmentSheetRaw.value.medicationLines,
          executorName: ctx.executorName,
          executeTimeText: ctx.executeTimeText,
        },
      });
      if (result.ok) {
        appendRecord({
          type: 'PRINT',
          actionCode: recordActionCode,
          action: actionLabel,
          target: `${targetText} · ${result.count} 张`,
        });
      }
    } finally {
      printSubmitting.value = false;
    }
    return;
  }

  if (actionCode === NURSE_PRINT_ACTION.TREATMENT_SHEET) {
    printSubmitting.value = true;
    try {
      const ctx = buildNursePrintContext();
      const result = await printTreatmentSheet({
        encounterId,
        source: {
          ...ctx,
          serviceLines: treatmentSheetRaw.value.serviceLines,
          deviceLines: treatmentSheetRaw.value.deviceLines,
        },
      });
      if (result.ok) {
        appendRecord({
          type: 'PRINT',
          actionCode: recordActionCode,
          action: actionLabel,
          target: targetText,
        });
      }
    } finally {
      printSubmitting.value = false;
    }
    return;
  }

  if (actionCode === NURSE_PRINT_ACTION.PRESCRIPTION) {
    const medicationRequestIds = groupMedicationExecuteRequestIds(executeItems.value, selectedKeys);
    if (!medicationRequestIds.length) {
      ElMessage.warning('没有可打印的药品医嘱');
      return;
    }
    printSubmitting.value = true;
    try {
      const result = await printNursePrescription({
        encounterId,
        medicationRequestIds,
        executeRows: executeItems.value,
      });
      if (result.ok) {
        appendRecord({
          type: 'PRINT',
          actionCode: recordActionCode,
          action: actionLabel,
          target: `${targetText} · ${result.count} 张`,
        });
        ElMessage.success(`已发送 ${result.count} 张处方单`);
      }
    } finally {
      printSubmitting.value = false;
    }
    return;
  }

  if (actionCode === NURSE_PRINT_ACTION.SPECIMEN_BARCODE) {
    // 右侧采血码只打医技列表里的检验行；合管仍一组一张（名称拼接、张数取组内最大）
    const labKeys = executeItems.value
      .filter((row) => isLabSpecimenExecuteRow(row))
      .map((row) => row.key)
      .filter((key) => key.length > 0);
    if (labKeys.length === 0) {
      ElMessage.warning('没有可打印的采血/检验医嘱');
      return;
    }
    const targets = groupSpecimenBarcodePrintTargets(executeItems.value, labKeys);
    if (!targets.length) {
      ElMessage.warning('没有可打印的采血/检验医嘱');
      return;
    }
    printSubmitting.value = true;
    try {
      const ctx = buildNursePrintContext();
      const result = await printSpecimenBarcode({
        encounterId,
        patientName: ctx.patientName,
        genderEnumText: ctx.genderEnumText,
        ageText: ctx.ageText,
        items: targets.map((target) => ({
          serviceRequestId: target.serviceRequestId,
          barcode: target.barcode,
          itemName: target.itemName,
          labelCount: target.labelCount,
          priorityEnum: target.priorityEnum,
          tubeColorText: target.tubeColorText,
          memberServiceRequestIds: target.memberServiceRequestIds,
        })),
      });
      if (result.ok) {
        appendRecord({
          type: 'PRINT',
          actionCode: recordActionCode,
          action: actionLabel,
          target: `${targetText} · ${result.count} 张`,
        });
      }
    } finally {
      printSubmitting.value = false;
    }
    return;
  }

  if (actionCode === NURSE_PRINT_ACTION.SKIN_TEST_LABEL) {
    const groups = groupMedicationLabelPrintTargets(executeItems.value, selectedKeys, 'skin_test');
    if (!groups.length) {
      ElMessage.warning('没有可打印的皮试医嘱');
      return;
    }
    ElMessage.warning('皮试标签打印模板暂未接入，请联系管理员配置');
    return;
  }

  if (actionCode === NURSE_PRINT_ACTION.NEBULIZATION_LABEL) {
    const groups = groupMedicationLabelPrintTargets(
      executeItems.value,
      selectedKeys,
      'nebulization',
    );
    if (!groups.length) {
      ElMessage.warning('没有可打印的雾化/吸入医嘱');
      return;
    }
    ElMessage.warning('雾化标签打印模板暂未接入，请联系管理员配置');
    return;
  }

  const applyKind = PRINT_ACTION_TO_APPLY_KIND[actionCode];
  if (applyKind) {
    if (!OUTPATIENT_NURSE_SERVICE_APPLY_PRINT_ENABLED) {
      ElMessage.warning('当前院点不支持打印检查/检验/治疗申请单');
      return;
    }
    // 检查/检验/治疗申请单：不按勾选，直接打当前患者该类目全部项目
    printSubmitting.value = true;
    try {
      const ctx = buildNursePrintContext();
      const results = await printServiceApplyFromNurseTreatmentLines({
        applyKind,
        encounterId,
        patient: {
          patientName: ctx.patientName,
          genderText: ctx.genderEnumText,
          ageText: ctx.ageText,
          encounterNo: ctx.encounterBusNo,
          feeNatureText: ctx.feeNatureText,
        },
        serviceLines: treatmentSheetRaw.value.serviceLines,
        printMeta: {
          hospitalName: ctx.hospitalName,
          orderingPractitionerName: ctx.orderingPractitionerName,
        },
        orderDateText: ctx.orderDateText,
      });
      const successCount = results.filter((item) => item.ok).length;
      if (successCount <= 0) {
        ElMessage.warning(`没有可打印的${SERVICE_APPLY_KIND_LABEL[applyKind]}申请单`);
        return;
      }
      appendRecord({
        type: 'PRINT',
        actionCode: recordActionCode,
        action: actionLabel,
        target: `${patientName} · ${successCount} 张`,
      });
      ElMessage.success(
        `已提交 ${successCount} 张${SERVICE_APPLY_KIND_LABEL[applyKind]}申请单打印`,
      );
    } finally {
      printSubmitting.value = false;
    }
    return;
  }

  ElMessage.warning('未知打印类型');
}

/** 行内「取消执行」：仅 1 条记录直接取消，多条打开勾选弹窗 */
async function handleCancelExecute(row: NurseAdviceExecuteRow) {
  if (!row.canCancelExecute) {
    return;
  }
  const encounterId = resolveEncounterIdForApi(selectedPatientId.value);
  if (!encounterId) {
    ElMessage.warning('请先选择患者');
    return;
  }
  cancelProcedureItemLabel.value = row.content?.trim() || row.name?.trim() || '诊疗项目';
  cancelExecuting.value = true;
  let records: NetRemainingProcedureRecordItemDto[] = [];
  try {
    records = await loadNetRemainingProcedureRecords(row);
  } catch {
    return;
  } finally {
    cancelExecuting.value = false;
  }
  if (records.length === 0) {
    ElMessage.warning('暂无可取消的执行记录');
    return;
  }
  if (records.length === 1) {
    const onlyId = preserveApiIdForRequest(records[0]?.procedureId) ?? '';
    if (!onlyId) {
      ElMessage.warning('执行记录无效');
      return;
    }
    await submitBatchCancelProcedure([onlyId]);
    return;
  }
  cancelProcedureRecords.value = records;
  cancelProcedureDialogOpen.value = true;
}

/** 弹窗内多选后直接取消 */
async function handleCancelProcedureDialogConfirm(procedureIds: string[]) {
  await submitBatchCancelProcedure(procedureIds);
}
</script>

<template>
  <StationTriPaneLayout class="nurse-station-page" left-track="288px" left-track-lg="288px">
    <template #left>
      <NurseQueuePanel
        v-model:keyword="keyword"
        v-model:queue-date-range="selectedQueueListDateRange"
        v-model:org-id="selectedOrgId"
        v-model:pending-device-only="pendingDeviceOnly"
        :filtered-patients="patients"
        :org-options="orgOptions"
        :queue-loading="queueLoading"
        :selected-patient-id="selectedPatientId"
        @org-change="handleOrgChange"
        @pending-device-only-change="handlePendingDeviceOnlyChange"
        @queue-date-range-change="handleQueueListDateRangeChange"
        @refresh="loadPatientQueue"
        @select-patient="handleSelectPatient"
      />
    </template>

    <template #center>
      <NurseWorkstationCenter
        ref="workstationCenterRef"
        v-model:active-tab="activeWorkbenchTab"
        :execute-items="executeItems"
        :execute-table-loading="executeTableLoading"
        :current-patient="currentPatient"
        :patient="nurseCurrentPatientInfo"
        :doctor-name="nursePatientDoctorName"
        :can-execute-selected="canExecuteSelected"
        :skin-test-rows="skinTestRows"
        :skin-test-table-loading="skinTestTableLoading || skinTestInitLoading"
        :clinical-status-options="clinicalStatusOptions"
        :verification-status-options="verificationStatusOptions"
        :criticality-options="criticalityOptions"
        :severity-options="severityOptions"
        :practitioner-options="practitionerOptions"
        :default-practitioner-id="defaultPractitionerId"
        :default-practitioner-name="currentNurseName"
        :saving-skin-test-service-request-id="savingSkinTestServiceRequestId"
        :deleting-skin-test-allergy-record-id="deletingSkinTestAllergyRecordId"
        @selection-change="handleExecuteSelectionChange"
        @execute="executeSelectedItems"
        @cancel-execute="handleCancelExecute"
        @print-infusion-label="handlePrintInfusionLabelRow"
        @print-lab-rows="handlePrintLabRows"
        @refresh-skin-test="loadSkinTestRows(selectedPatientId)"
        @save-skin-test-row="handleSaveSkinTestRow"
        @delete-skin-test-row="handleDeleteSkinTestRow"
      />
    </template>

    <template #right>
      <NurseRightSidebar
        v-model:supply-room-id="selectedSupplyRoomId"
        :show-supply-section="showSupplySection"
        :can-print="Boolean(currentPatient)"
        :printable-exam-apply="printableExamApply"
        :printable-lab-apply="printableLabApply"
        :printable-treatment-apply="printableTreatmentApply"
        :supply-items="supplyItems"
        :selected-supply-ids="selectedSupplyIds"
        :supply-room-options="supplyRoomOptions"
        :supply-room-required="NURSE_SUPPLY_ROOM_REQUIRED"
        :recent-action-records="recentActionRecords"
        @supply-change="toggleSupplySelection"
        @cancel-supply="handleCancelSupplyExecute"
        @print="handlePrint"
        @show-all-records="showRecordDrawer = true"
      />
    </template>

    <template v-if="showExecuteFooter" #footer>
      <NurseFooterBar
        :selected-execute-count="selectedExecuteKeys.length"
        :selected-supply-count="selectedSupplyIds.length"
        :total-pending-count="totalPendingCount"
        :total-selected-count="totalSelectedCount"
        :can-execute-selected="canExecuteSelected"
        @clear="clearSelectedItems"
        @execute="executeSelectedItems"
      />
    </template>

    <template #drawer>
      <NurseActionRecordDrawer
        v-model:open="showRecordDrawer"
        v-model:record-type-filter="recordTypeFilter"
        :records="filteredActionRecords"
      />
      <NurseCancelProcedureDialog
        v-model:open="cancelProcedureDialogOpen"
        :records="cancelProcedureRecords"
        :item-label="cancelProcedureItemLabel"
        :submitting="cancelExecuting"
        @confirm="handleCancelProcedureDialogConfirm"
      />
    </template>
  </StationTriPaneLayout>
</template>

<style scoped>
.nurse-station-page :deep(.execute-primary-btn) {
  min-width: 7.5rem;
  font-weight: 600;
}
</style>

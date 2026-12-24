<script setup lang="ts">
import type { HomepageListRow } from '../homepage/homepage-list.types';
import type { InpatientAdviceQuickAction } from '#/views/inpatient/doctor-station/advice/components/inpatient-advice-quick-action.types';
import type { InpatientDoctorStationPatient } from '#/views/inpatient/doctor-station/doctorPatientStore';
import type { NurseStationModulePatient } from '#/views/inpatient/nurse-station/components/nurse-station-module-patient.types';
import type { PrintDocType } from '#/views/inpatient/nurse-station/print-center/print-center.types';
import type { ServiceApplyDocumentGroup } from '#/views/outpatient/doctor-station/service-apply/service-apply-doc-groups';
import type {
  ServiceApplyKind,
  ServiceApplyPatientSummary,
} from '#/views/outpatient/doctor-station/service-apply/service-apply.types';

import { computed, defineAsyncComponent, nextTick, provide, reactive, ref, watch } from 'vue';

import { useUserStore } from '@zxplat/stores';

import { ElButton, ElDialog, ElMessage, ElTabPane, ElTabs } from 'element-plus';

import { loadHomepagePageApi, lookupByEncounterApi } from '#/api/mrms/case-record-homepage';
import PatientAllergyHistoryDialog from '#/components/clinical/patient-allergy-history-dialog.vue';
import { ENSURE_CLINICAL_RECEPTION_KEY, ReportQuery } from '#/components/doctor-station';
import MedicalRecordForm from '#/components/outpatient/medical-record-form.vue';
import { useAuthStore } from '#/store';
import {
  preserveApiIdForRequest,
  resolveLoginOrganizationIdForRequest,
  resolveLoginPractitionerIdForRequest,
} from '#/utils/format/preserve-api-id';
import { resolveAdministrativeGenderLabel } from '#/utils/gender/resolve-administrative-gender-label';
import { EMR_TEMPLATE_STATION_KIND } from '#/views/basic/emr-template/emr-template-scope.constants';
import { InpatientAdviceList } from '#/views/inpatient/doctor-station/advice';
import { useInpatientDoctorPatientStore } from '#/views/inpatient/doctor-station/doctorPatientStore';
import { parseAgeTextToNumber } from '#/views/inpatient/nurse-station/services/map-inpatient-nurse-station-api';
import { printInpatientPrintCenter } from '#/views/inpatient/nurse-station/print-center/print-center-print';
import { inferServiceApplyKindFromAdviceRow } from '#/views/outpatient/doctor-station/service-apply/service-apply-doc-groups';
import ServiceApplyDialog from '#/views/outpatient/doctor-station/service-apply/service-apply-dialog.vue';

import {
  resolveInpatientClinicalEditDenial,
  resolveInpatientNurseSheetEditDenial,
} from '../mrms-clinical-edit-gate';
import { loadManagedWardLocationIds } from '../mrms-managed-ward-ids';

defineOptions({ name: 'MrmsInpatientClinicalHost' });

/** 临床侧栏模块；report=LIS/PACS 报告查询（只读，出院后调阅） */
export type MrmsInpatientClinicalKind =
  | 'emr'
  | 'nursing'
  | 'temperature'
  | 'order'
  | 'bill'
  | 'report';

/** 弹层内可切换页签（看病历同时可切医嘱/体温单，无需关窗回列表） */
const CLINICAL_HOST_TABS: ReadonlyArray<{
  kind: MrmsInpatientClinicalKind;
  label: string;
}> = [
  { kind: 'emr', label: '病历' },
  { kind: 'order', label: '医嘱' },
  { kind: 'temperature', label: '体温单' },
  { kind: 'nursing', label: '护理记录' },
  { kind: 'report', label: '报告查询' },
  { kind: 'bill', label: '费用清单' },
];

interface Props {
  /**
   * 组件默认是否只读；具体打开时由 open(..., { forceReadOnly }) 覆盖。
   * 未传 options 时默认只读，避免病案首页等入口误放开写权限。
   */
  defaultReadOnly?: boolean;
}

const props = withDefaults(defineProps<Props>(), {
  defaultReadOnly: true,
});

const userStore = useUserStore();
const authStore = useAuthStore();

const visible = ref(false);
const kind = ref<MrmsInpatientClinicalKind>('emr');
const row = ref<HomepageListRow | null>(null);
/**
 * 本会话已访问过的页签：首次挂载后用 v-show 隐藏，切回不卸载、不重刷。
 * 关弹层或换就诊时清空。
 */
const visitedByKind = reactive<Partial<Record<MrmsInpatientClinicalKind, true>>>({});
/** 各页签首次进入时的只读态；切 tab 不改其它页签 props，避免缓存组件被带跑 */
const readonlyByKind = reactive<Partial<Record<MrmsInpatientClinicalKind, boolean>>>({});
/** 页签切换中：避免连点重复门禁请求 */
const tabSwitching = ref(false);
const adviceListRef = ref<InstanceType<typeof InpatientAdviceList> | null>(null);
/** 病案侧栏医嘱打印中（长期/临时） */
const orderPrinting = ref(false);

/**
 * 取某模块只读态（报告固定只读；未访问过默认只读）。
 *
 * @param moduleKind 临床模块
 */
function readonlyOf(moduleKind: MrmsInpatientClinicalKind): boolean {
  if (moduleKind === 'report') {
    return true;
  }
  return readonlyByKind[moduleKind] ?? true;
}

/** 当前页签只读（标题、医嘱快捷改错等） */
const effectiveReadonly = computed(() => readonlyOf(kind.value));

/** 登录医务人员主键（页签切换门禁） */
const loginPractitionerId = computed(() =>
  resolveLoginPractitionerIdForRequest(userStore.userInfo as Record<string, unknown> | null),
);

/** 登录所选/所属科室（页签切换门禁） */
const loginOrganizationId = computed(() =>
  resolveLoginOrganizationIdForRequest(
    userStore.userInfo as Record<string, unknown> | null,
    authStore.getSelectedOrganization(),
  ),
);

const doctorPatientStore = useInpatientDoctorPatientStore();
/** 打开医嘱前暂存医生站选中，关闭后还原，避免污染医生站 */
const previousDoctorPatient = ref<InpatientDoctorStationPatient | null>(null);

const TemperatureSheet = defineAsyncComponent(
  () => import('#/views/inpatient/nurse-station/temperature-sheet/index.vue'),
);
const NursingRecord = defineAsyncComponent(
  () => import('#/views/inpatient/nurse-station/nursing-record/index.vue'),
);
const CostDetails = defineAsyncComponent(
  () => import('#/views/inpatient/nurse-station/cost-details/index.vue'),
);

const title = computed(() => {
  const name = row.value?.patientName?.trim() || '患者';
  const iptNo = (row.value?.iptNo ?? '').trim();
  // 模块名由页签展示；标题只留患者身份，避免与页签重复
  const base = iptNo ? `${name}（${iptNo}）` : name;
  // 门禁只读时标题明示；报告查询本身无写入口，仍标只读
  if (effectiveReadonly.value || kind.value === 'report') {
    return `${base} · 临床查阅（只读）`;
  }
  return `${base} · 临床查阅`;
});

const encounterId = computed(() => preserveApiIdForRequest(row.value?.encounterId) || '');
const patientId = computed(() => preserveApiIdForRequest(row.value?.patientId) || '');

/**
 * 病案首页医嘱：已结算且病案主档未归档时开放嘱托改错入口。
 * 与 forceWriteDisabled 独立，只读会话仍可对本开立人的嘱托行改错。
 */
const allowSettledEntrustCorrection = computed(() => {
  const current = row.value;
  if (!current) {
    return false;
  }
  // 未结算：不展示改错
  if (String(current.settledCode ?? '').trim() !== '1') {
    return false;
  }
  // 病案主档已归档：冻结改错
  const status = String(current.statusCode ?? '').trim().toUpperCase();
  if (status === 'ARCHIVED') {
    return false;
  }
  return true;
});

/** 病历页眉本地回退：床号/病房/科室，服务端非空仍优先 */
const emrPatientInfo = computed(() => {
  const current = row.value;
  if (!current) {
    return undefined;
  }
  const loc = resolveEmrLocationFromListBed(current.bedName);
  const ageRaw = (current.ageText ?? '').trim();
  return {
    name: current.patientName || '',
    gender: resolveListGenderLabel(current.genderEnum),
    age: ageRaw.replace(/岁\s*$/u, ''),
    phone: '',
    insurance: (current.insuranceTypeText ?? '').trim(),
    medicalRecordNo: (current.iptNo ?? '').trim(),
    idCard: (current.certno ?? '').trim(),
    deptName: (current.admDeptName ?? '').trim(),
    wardName: loc.wardName,
    bedNo: loc.bedNo,
  };
});

/** 医嘱门禁用的医生站患者占位 */
const stubDoctorPatient = computed<InpatientDoctorStationPatient | null>(() => {
  const current = row.value;
  if (!current?.encounterId) {
    return null;
  }
  const encId = preserveApiIdForRequest(current.encounterId);
  const pid = preserveApiIdForRequest(current.patientId);
  if (!encId || !pid) {
    return null;
  }
  let statusEnum: string | undefined;
  // 已结算（含已离院结过）→ 医嘱写门禁按 COMPLETED
  if (current.settledCode === '1') {
    statusEnum = 'COMPLETED';
  } else if (current.dischargedCode === '1') {
    // 已出院未走 settled 标记时，仍按 DISCHARGED 收紧写操作
    statusEnum = 'DISCHARGED';
  }
  return {
    encounterId: encId,
    patientId: pid,
    patientName: current.patientName || '',
    encounterBusNo: current.iptNo,
    admissionTime: current.admTime,
    startTime: current.admTime,
    endTime: current.dscgTime,
    organizationName: current.admDeptName,
    diagnosisSummary: current.dischargeDiagnosisText,
    genderEnum: current.genderEnum,
    genderEnumText: resolveListGenderLabel(current.genderEnum),
    ageText: current.ageText,
    statusEnum,
  };
});

/**
 * 去掉护士站「原{房}-{床}（未占床）」包装，体温单/打印抬头只保留房-床中间段。
 *
 * @param bedName 列表回填的床位展示名
 * @return 纯房-床名（如 `201-3`）；无法解析时原样返回
 */
function stripUnoccupiedBedDisplay(bedName?: string): string {
  const raw = (bedName ?? '').trim();
  // 空床位：体温单床号列留空
  if (!raw) {
    return '';
  }
  const matched = /^原(.+)（未占床）$/.exec(raw);
  // 召回/清床未占床展示包装：只留中间「房-床」供纸面抬头
  if (matched?.[1]) {
    return matched[1].trim();
  }
  return raw;
}

/**
 * 列表床位展示拆成病房/床号：支持「房-床」或未占床包装后的中间段。
 *
 * @param bedName 列表回填的床位展示名
 * @return 病房名与床号；无横杠时病房留空由服务端 HOUSE 补
 */
function resolveEmrLocationFromListBed(bedName?: string): { bedNo: string; wardName: string } {
  const middle = stripUnoccupiedBedDisplay(bedName);
  const dash = middle.lastIndexOf('-');
  // 「201-3」：前段病房、后段床号
  if (dash > 0) {
    return {
      wardName: middle.slice(0, dash).trim(),
      bedNo: middle.slice(dash + 1).trim(),
    };
  }
  return { wardName: '', bedNo: middle };
}

/**
 * 列表性别码 → 体温单抬头文案（兼容 AdministrativeGender 与首页 1/2）。
 *
 * @param gendCode 列表 gendCode / genderEnum
 * @return 男性/女性等；无法识别时空串
 */
function resolveListGenderLabel(gendCode?: string): string {
  const raw = (gendCode ?? '').trim();
  // 首页表单码：1 男 2 女（主档分页路径可能回填）
  if (raw === '1') {
    return resolveAdministrativeGenderLabel(undefined, 'MALE', '');
  }
  if (raw === '2') {
    return resolveAdministrativeGenderLabel(undefined, 'FEMALE', '');
  }
  return resolveAdministrativeGenderLabel(undefined, raw, '');
}

/** 护士站模块患者入参（id=encounterId；出院取末次已完成位置） */
const nursePatients = computed<NurseStationModulePatient[]>(() => {
  const current = row.value;
  if (!current?.encounterId) {
    return [];
  }
  const encId = preserveApiIdForRequest(current.encounterId);
  // 就诊主键精度保护失败则不组装患者，避免体温单/打印绑错人
  if (!encId) {
    return [];
  }
  const wardDisplay = (current.wardName ?? '').trim() || '-';
  const bedDisplay = stripUnoccupiedBedDisplay(current.bedName);
  return [
    {
      id: encId,
      patientId: preserveApiIdForRequest(current.patientId) || undefined,
      encounterBusNo: current.iptNo,
      admissionAt: current.admTime,
      dischargeAt: current.dscgTime,
      bedNo: bedDisplay,
      name: current.patientName || '',
      gender: resolveListGenderLabel(current.genderEnum),
      age: parseAgeTextToNumber(current.ageText),
      nurseLevel: '',
      diagnosis: current.dischargeDiagnosisText,
      organizationName: current.admDeptName,
      regionName: wardDisplay,
      // 体温单「病室」列复用病区名（列表无独立病房字段）
      wardName: wardDisplay,
      pendingAudit: 0,
      pendingExecute: 0,
      riskTags: [],
    },
  ];
});

/** 费用清单首选日期起（入院日） */
const billPreferredDateFrom = computed(() => {
  const raw = row.value?.admTime?.trim();
  if (!raw) {
    return undefined;
  }
  return raw.slice(0, 10);
});

/** 费用清单首选日期止（出院日或今日） */
const billPreferredDateTo = computed(() => {
  const raw = row.value?.dscgTime?.trim();
  if (raw) {
    return raw.slice(0, 10);
  }
  const today = new Date();
  const y = today.getFullYear();
  const m = String(today.getMonth() + 1).padStart(2, '0');
  const d = String(today.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
});

/** 护理记录首选日期：与费用清单同口径（入院～出院/今日） */
const nursingPreferredDateFrom = computed(() => billPreferredDateFrom.value);
const nursingPreferredDateTo = computed(() => billPreferredDateTo.value);

/** 已结算默认查 SETTLED，否则待结算 */
const billPreferredStatus = computed(() =>
  row.value?.settledCode === '1' ? 'SETTLED' : 'PENDING_SETTLEMENT',
);

const serviceApplyDialogVisible = ref(false);
const allergyDialogVisible = ref(false);
const serviceApplyKind = ref<ServiceApplyKind>('lab');
const serviceApplyEditGroup = ref<null | ServiceApplyDocumentGroup>(null);

const serviceApplyPatientSummary = computed<ServiceApplyPatientSummary>(() => {
  const p = stubDoctorPatient.value;
  return {
    patientName: (p?.patientName ?? '').trim() || '—',
    genderText: (p?.genderEnumText ?? '').trim() || '—',
    ageText: (p?.ageText ?? '').trim() || '—',
    encounterNo: (p?.encounterBusNo ?? '').trim() || '—',
    feeNatureText: (p?.organizationName ?? '').trim() || '住院',
  };
});

/** 病案弹层内：已绑定就诊即可继续临床操作 */
provide(ENSURE_CLINICAL_RECEPTION_KEY, async () => {
  if (!encounterId.value || !patientId.value) {
    ElMessage.warning('缺少就诊或患者主键');
    return false;
  }
  return true;
});

/** 清空页签缓存（关窗或换就诊） */
function clearTabCache() {
  for (const tab of CLINICAL_HOST_TABS) {
    delete visitedByKind[tab.kind];
    delete readonlyByKind[tab.kind];
  }
}

/**
 * 标记页签已访问，并写入该页签只读态（仅首次）。
 *
 * @param moduleKind 临床模块
 * @param forceReadOnly 是否只读
 */
function markKindVisited(moduleKind: MrmsInpatientClinicalKind, forceReadOnly: boolean) {
  if (!visitedByKind[moduleKind]) {
    visitedByKind[moduleKind] = true;
    readonlyByKind[moduleKind] = moduleKind === 'report' ? true : forceReadOnly;
  }
}

/** 打开医嘱：写入医生站选中占位 */
function bindDoctorPatientContext() {
  // 已占用暂存则不再覆盖，避免页签往返丢失医生站原选中
  if (previousDoctorPatient.value === null) {
    previousDoctorPatient.value = doctorPatientStore.selectedPatient;
  }
  const stub = stubDoctorPatient.value;
  if (stub) {
    doctorPatientStore.setSelectedPatient(stub);
  }
}

/** 关闭医嘱：还原医生站选中 */
function restoreDoctorPatientContext() {
  doctorPatientStore.setSelectedPatient(previousDoctorPatient.value);
  previousDoctorPatient.value = null;
}

/**
 * 按模块重算可写态：病历/医嘱按入院科室；体温单/护理另放行管辖病区护士。
 *
 * @param nextKind 目标模块
 * @param listRow 当前行
 */
async function resolveSessionEditable(
  nextKind: MrmsInpatientClinicalKind,
  listRow: HomepageListRow,
): Promise<boolean> {
  // LIS/PACS 报告仅调阅
  if (nextKind === 'report') {
    return false;
  }
  if (nextKind === 'temperature' || nextKind === 'nursing') {
    const managedWardIds = await loadManagedWardLocationIds();
    const denial = resolveInpatientNurseSheetEditDenial(
      loginPractitionerId.value,
      loginOrganizationId.value,
      managedWardIds,
      listRow,
    );
    return denial === null;
  }
  // 费用清单无写路径在宿主侧，仍按入院科室门禁（与列表入口一致）
  const denial = resolveInpatientClinicalEditDenial(
    loginPractitionerId.value,
    loginOrganizationId.value,
    listRow,
  );
  return denial === null;
}

/**
 * 页签离开前：按门禁刷新只读并切换模块；拒绝则高亮留在原页签。
 *
 * @param activeName 目标页签名（模块 kind）
 * @return true 允许切换
 */
async function beforeTabLeave(activeName: number | string): Promise<boolean> {
  const nextKind = String(activeName) as MrmsInpatientClinicalKind;
  const currentRow = row.value;
  // 行未就绪：禁止切换
  if (!currentRow) {
    return false;
  }
  // 点当前页签：放行（无状态变更）
  if (nextKind === kind.value) {
    return true;
  }
  const known = CLINICAL_HOST_TABS.some((tab) => tab.kind === nextKind);
  if (!known || tabSwitching.value) {
    return false;
  }
  tabSwitching.value = true;
  try {
    const prevKind = kind.value;
    // 首次进入该页签才算门禁并挂载；已访问过的直接显示缓存
    if (!visitedByKind[nextKind]) {
      const editable = await resolveSessionEditable(nextKind, currentRow);
      markKindVisited(nextKind, !editable);
    }
    // 离开医嘱：还原医生站选中
    if (prevKind === 'order' && nextKind !== 'order') {
      restoreDoctorPatientContext();
    }
    kind.value = nextKind;
    // 进入医嘱：写入占位
    if (nextKind === 'order') {
      bindDoctorPatientContext();
    }
    return true;
  } finally {
    tabSwitching.value = false;
  }
}

/**
 * 列表行缺 patientId 时按病案/就诊补齐（主档分页曾漏回填；任意筛选都不应因此打不开）。
 *
 * @param listRow 病案首页列表行
 */
async function resolvePatientIdForRow(listRow: HomepageListRow): Promise<string | undefined> {
  const existing = preserveApiIdForRequest(listRow.patientId);
  if (existing) {
    return existing;
  }
  const caseRecordId = preserveApiIdForRequest(listRow.caseRecordId);
  const encounterId = preserveApiIdForRequest(listRow.encounterId);
  try {
    // 已建档：loadPage 只读主档，不触发 bootstrap
    if (caseRecordId) {
      const page = await loadHomepagePageApi({ caseRecordId });
      return preserveApiIdForRequest(page?.caseRecord?.patientId);
    }
    // 未建档：按就诊查档；仍无则不再 bootstrap，避免点「费用清单」顺带建档
    if (encounterId) {
      const looked = await lookupByEncounterApi(encounterId);
      return preserveApiIdForRequest(looked?.patientId);
    }
  } catch {
    // 补齐失败由调用方统一提示
  }
  return undefined;
}

/** 打开指定临床模块；forceReadOnly 按行门禁传入 */
async function open(
  nextKind: MrmsInpatientClinicalKind,
  nextRow: HomepageListRow,
  options?: { forceReadOnly?: boolean },
) {
  const enc = preserveApiIdForRequest(nextRow.encounterId);
  if (!enc) {
    ElMessage.warning('缺少就诊主键，无法打开');
    return;
  }
  const needsPatientId =
    nextKind === 'emr' ||
    nextKind === 'order' ||
    nextKind === 'bill' ||
    nextKind === 'temperature' ||
    nextKind === 'nursing' ||
    nextKind === 'report';
  let workingRow = nextRow;
  if (needsPatientId && !preserveApiIdForRequest(workingRow.patientId)) {
    const resolved = await resolvePatientIdForRow(workingRow);
    if (resolved) {
      workingRow = { ...workingRow, patientId: resolved };
      // 回写列表行，避免同页再次点击再请求
      nextRow.patientId = resolved;
    } else {
      let tip = '缺少患者主键，无法打开病历';
      if (nextKind === 'order') {
        tip = '缺少患者主键，无法打开医嘱';
      } else if (nextKind === 'bill') {
        tip = '缺少患者主键，无法打开费用清单';
      } else if (nextKind === 'temperature') {
        tip = '缺少患者主键，无法打开体温单';
      } else if (nextKind === 'nursing') {
        tip = '缺少患者主键，无法打开护理记录';
      } else if (nextKind === 'report') {
        tip = '缺少患者主键，无法打开报告查询';
      }
      ElMessage.warning(tip);
      return;
    }
  }
  const prevEnc = preserveApiIdForRequest(row.value?.encounterId);
  // 同就诊弹层已开：保留已访问页签缓存；换人/重开则清空
  const sameEncounterOpen = visible.value && Boolean(prevEnc) && prevEnc === enc;
  if (!sameEncounterOpen) {
    clearTabCache();
  }
  // 弹层已开且正从医嘱切走：先还原医生站选中，避免列表二次 open 泄漏占位
  if (visible.value && kind.value === 'order' && nextKind !== 'order') {
    restoreDoctorPatientContext();
  }
  // 报告查询无写路径：强制只读；其余按行门禁；未传 options 时回落组件默认
  let forceReadOnly = props.defaultReadOnly;
  if (nextKind === 'report') {
    forceReadOnly = true;
  } else if (options && typeof options.forceReadOnly === 'boolean') {
    forceReadOnly = options.forceReadOnly;
  }
  markKindVisited(nextKind, forceReadOnly);
  kind.value = nextKind;
  row.value = workingRow;
  if (nextKind === 'order') {
    bindDoctorPatientContext();
  }
  visible.value = true;
}

/** 关闭弹层 */
function close() {
  visible.value = false;
}

/** 打开检验/检查/治疗申请弹窗（新建）；只读会话禁止 */
function openServiceApplyDialog(applyKind: ServiceApplyKind) {
  if (effectiveReadonly.value) {
    ElMessage.info('当前为只读，不可开立申请');
    return;
  }
  serviceApplyEditGroup.value = null;
  serviceApplyKind.value = applyKind;
  serviceApplyDialogVisible.value = true;
}

/** 医嘱底部快捷入口（对齐医生站主壳） */
function handleQuickAction(action: InpatientAdviceQuickAction) {
  if (action === 'lab' || action === 'exam' || action === 'treatment') {
    openServiceApplyDialog(action);
    return;
  }
  if (action === 'entrust') {
    return;
  }
  if (action === 'allergy') {
    allergyDialogVisible.value = true;
    return;
  }
  const pendingLabel: Partial<Record<InpatientAdviceQuickAction, string>> = {
    transfusion: '输血申请',
    pathology: '病理申请',
    surgery: '手术申请',
  };
  const label = pendingLabel[action];
  if (label) {
    ElMessage.info(`${label}功能待实现`);
  }
}

/** 双击草稿申请单：弹窗编辑；只读会话禁止 */
function handleEditServiceApply(group: ServiceApplyDocumentGroup) {
  if (effectiveReadonly.value) {
    ElMessage.info('当前为只读，不可编辑申请单');
    return;
  }
  const head = group.lines[0];
  const inferred = head ? inferServiceApplyKindFromAdviceRow(head) : null;
  serviceApplyKind.value = inferred ?? 'lab';
  serviceApplyEditGroup.value = group;
  serviceApplyDialogVisible.value = true;
}

/** 申请单保存后刷新医嘱列表 */
async function handleServiceApplyPersisted() {
  await nextTick();
  await adviceListRef.value?.reload?.();
}

/**
 * 病案侧栏打印长期/临时医嘱单（医生站已开立全量 + 已校对同源字段）。
 * 开立时间正倒序跟当前列表选择一致（默认正序）。
 *
 * @param docType long_order / temp_order
 */
async function handlePrintOrderDoc(docType: Extract<PrintDocType, 'long_order' | 'temp_order'>) {
  // 防重复点击：上一单未完成不二次入队
  if (orderPrinting.value) {
    return;
  }
  const patients = nursePatients.value;
  // 侧栏仅单就诊上下文；人数异常说明行未就绪
  if (patients.length !== 1) {
    ElMessage.warning('缺少患者上下文，无法打印医嘱');
    return;
  }
  const dateFrom = billPreferredDateFrom.value;
  const dateTo = billPreferredDateTo.value;
  // 开嘱日过滤依赖入院～出院/今日区间
  if (!dateFrom || !dateTo) {
    ElMessage.warning('缺少入院/出院日期，无法打印医嘱');
    return;
  }
  const label = docType === 'long_order' ? '长期医嘱' : '临时医嘱';
  // 跟医嘱列表当前正倒序；未挂载列表时回落病案默认正序
  const orderOpenedTimeSort = adviceListRef.value?.getTimeSortOrder?.() ?? 'asc';
  orderPrinting.value = true;
  try {
    const result = await printInpatientPrintCenter({
      docType,
      patients,
      // 病案归档：全量开立 + 已校对字段合并；不勾待打行
      selectedRows: [],
      dateFrom,
      dateTo,
      executionDeadline: `${dateTo} 23:59:59`,
      orderOpenedTimeSort,
      orderPrintDataSource: 'doctor_advice',
    });
    // 仅成功时提示份数；失败由打印中心内部已告警
    if (result.ok) {
      ElMessage.success(`已发送打印：${label}，共 ${result.count} 份`);
    }
  } finally {
    orderPrinting.value = false;
  }
}

watch(visible, (v) => {
  if (!v) {
    if (kind.value === 'order') {
      restoreDoctorPatientContext();
    }
    row.value = null;
    // 关窗卸缓存，下次打开重新挂载
    clearTabCache();
    serviceApplyDialogVisible.value = false;
    serviceApplyEditGroup.value = null;
  }
});

watch(serviceApplyDialogVisible, (open) => {
  if (!open) {
    serviceApplyEditGroup.value = null;
  }
});

defineExpose({ open, close });
</script>

<template>
  <ElDialog
    v-model="visible"
    :title="title"
    width="96%"
    top="2vh"
    destroy-on-close
    class="mrms-clinical-host-dialog"
    append-to-body
  >
    <div v-if="visible && row" class="mrms-clinical-host__body">
      <ElTabs
        class="mrms-clinical-host__tabs"
        :model-value="kind"
        :before-leave="beforeTabLeave"
      >
        <ElTabPane
          v-for="tab in CLINICAL_HOST_TABS"
          :key="tab.kind"
          :label="tab.label"
          :name="tab.kind"
        />
      </ElTabs>
      <div class="mrms-clinical-host__pane">
        <!-- 已访问页签：v-show 保活；未访问不挂载，避免一开弹层全量加载 -->
        <div
          v-if="visitedByKind.emr"
          v-show="kind === 'emr'"
          class="mrms-clinical-host__pane-item"
        >
          <MedicalRecordForm
            :station-kind="EMR_TEMPLATE_STATION_KIND.INPATIENT"
            :encounter-id="encounterId"
            :patient-id="patientId"
            :patient-info="emrPatientInfo"
            encounter-scoped
            :force-read-only="readonlyOf('emr')"
            :archive-enabled="true"
          />
        </div>
        <div
          v-if="visitedByKind.order"
          v-show="kind === 'order'"
          class="mrms-clinical-host__order-wrap mrms-clinical-host__pane-item"
        >
          <div class="mrms-clinical-host__order-toolbar">
            <ElButton
              type="primary"
              plain
              :loading="orderPrinting"
              @click="handlePrintOrderDoc('long_order')"
            >
              打印长期医嘱
            </ElButton>
            <ElButton
              type="primary"
              plain
              :loading="orderPrinting"
              @click="handlePrintOrderDoc('temp_order')"
            >
              打印临时医嘱
            </ElButton>
          </div>
          <InpatientAdviceList
            ref="adviceListRef"
            class="mrms-clinical-host__advice"
            :encounter-id="encounterId"
            :patient-id="patientId"
            :force-write-disabled="readonlyOf('order')"
            default-time-sort-order="asc"
            include-tcm-prescriptions
            show-execution-record
            :allow-settled-entrust-correction="allowSettledEntrustCorrection"
            @quick-action="handleQuickAction"
            @edit-service-apply="handleEditServiceApply"
          />
        </div>
        <div
          v-if="visitedByKind.temperature"
          v-show="kind === 'temperature'"
          class="mrms-clinical-host__pane-item"
        >
          <TemperatureSheet
            :patients="nursePatients"
            :readonly="readonlyOf('temperature')"
          />
        </div>
        <div
          v-if="visitedByKind.nursing"
          v-show="kind === 'nursing'"
          class="mrms-clinical-host__pane-item"
        >
          <NursingRecord
            :patients="nursePatients"
            :readonly="readonlyOf('nursing')"
            :preferred-date-from="nursingPreferredDateFrom"
            :preferred-date-to="nursingPreferredDateTo"
          />
        </div>
        <div
          v-if="visitedByKind.bill"
          v-show="kind === 'bill'"
          class="mrms-clinical-host__pane-item"
        >
          <CostDetails
            :patients="nursePatients"
            hide-patient-header
            hide-clinical-pre-settle
            :preferred-date-from="billPreferredDateFrom"
            :preferred-date-to="billPreferredDateTo"
            :preferred-status-enum="billPreferredStatus"
          />
        </div>
        <div
          v-if="visitedByKind.report"
          v-show="kind === 'report'"
          class="mrms-clinical-host__pane-item"
        >
          <ReportQuery
            class="mrms-clinical-host__report"
            station-scope="inpatient"
            :encounter-id="encounterId"
            :patient-id="patientId"
          />
        </div>
      </div>
    </div>
  </ElDialog>

  <PatientAllergyHistoryDialog
    v-model="allergyDialogVisible"
    :patient-id="patientId"
    :encounter-id="encounterId"
    default-verification-status="CONFIRMED"
    :read-only="effectiveReadonly"
  />

  <ServiceApplyDialog
    v-model="serviceApplyDialogVisible"
    station-scope="inpatient"
    shell="dialog"
    :apply-kind="serviceApplyKind"
    :edit-document-group="serviceApplyEditGroup"
    :encounter-id="encounterId"
    :patient-id="patientId"
    :patient="serviceApplyPatientSummary"
    @saved="handleServiceApplyPersisted"
  />
</template>

<style scoped>
.mrms-clinical-host__body {
  display: flex;
  height: min(86vh, 920px);
  min-height: 480px;
  flex-direction: column;
  overflow: hidden;
}

.mrms-clinical-host__tabs {
  flex-shrink: 0;
}

.mrms-clinical-host__tabs :deep(.el-tabs__header) {
  margin-bottom: 8px;
}

.mrms-clinical-host__tabs :deep(.el-tabs__nav-wrap::after) {
  height: 1px;
}

/* 页签仅作导航，内容在下方 pane 按 kind 渲染 */
.mrms-clinical-host__tabs :deep(.el-tabs__content) {
  display: none;
}

.mrms-clinical-host__pane {
  position: relative;
  min-height: 0;
  flex: 1;
  overflow: auto;
}

.mrms-clinical-host__pane-item {
  height: 100%;
  min-height: 0;
}

.mrms-clinical-host__order-wrap {
  display: flex;
  height: 100%;
  min-height: 0;
  flex-direction: column;
  gap: 8px;
}

.mrms-clinical-host__order-toolbar {
  display: flex;
  flex-shrink: 0;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.mrms-clinical-host__advice {
  height: 100%;
  min-height: 0;
  flex: 1;
}

.mrms-clinical-host__report {
  height: 100%;
  min-height: 0;
}
</style>

<style>
/* 弹层内容区拉高，便于病历/医嘱/体温单操作 */
.mrms-clinical-host-dialog.el-dialog {
  margin-bottom: 2vh;
}

.mrms-clinical-host-dialog .el-dialog__body {
  padding-top: 8px;
  padding-bottom: 12px;
}
</style>

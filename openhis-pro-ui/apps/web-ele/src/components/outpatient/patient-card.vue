<script setup lang="ts">
import type {
  InpatientPatientCardPayload,
  OutpatientPatientCardPayload,
  PatientCardPatient,
  PatientCardVariant,
} from './patient-card.types';

import { computed, onBeforeUnmount, ref, watch } from 'vue';

import {
  formatDateTime,
  getInpatientStatusTagStyles,
  getOutpatientStatusTagStyles,
  getPaymentTypeTagStyles,
} from '@zxplat/utils';

import { formatInsutype, formatInsutypeCashierLabel } from '#/chs/constants/reconciliation';
import {
  formatInpatientEncounterStatusLabel,
  resolveInpatientEncounterStatusTone,
} from '#/utils/inpatient/encounter-status-display';
import { encounterQueueStatusDisplayText } from '#/utils/outpatient/encounter-queue-status-text';

import PatientGenderAvatar from './patient-gender-avatar.vue';

defineOptions({
  name: 'PatientCard',
});

const props = withDefaults(
  defineProps<{
    patient: PatientCardPatient;
    selected?: boolean;
    variant?: PatientCardVariant;
    /** 医生站：该行正在提交接诊（开诊字链 loading） */
    accepting?: boolean;
    /** 方案 F：当前工作焦点大卡 */
    focusMode?: boolean;
    /** 新号入队短时角标 */
    isNewArrival?: boolean;
    /** 住院医生站队列：两行紧凑密度 */
    density?: 'compact' | 'default';
  }>(),
  {
    variant: 'default',
    accepting: false,
    focusMode: false,
    isNewArrival: false,
    density: 'default',
  },
);

const emit = defineEmits<{
  accept: [patient: PatientCardPatient];
  select: [patient: PatientCardPatient];
  view: [patient: PatientCardPatient];
}>();

function isInpatientPayload(p: PatientCardPatient): p is InpatientPatientCardPayload {
  return (p as InpatientPatientCardPayload).patientType === 'inpatient';
}

function formatOutpatientVisitTime(o: OutpatientPatientCardPayload): string {
  const r = o.receptionTime ? formatDateTime(o.receptionTime) : '';
  if (r && r !== '-') return r;
  const s = o.startTime ? formatDateTime(o.startTime) : '';
  if (s && s !== '-') return s;
  if (o.receptionTime) return o.receptionTime;
  if (o.startTime) return o.startTime;
  return '-';
}

/** 医生站队列：统一 MM-DD HH:mm（含当日，避免只剩时分） */
function formatDoctorQueueVisitTime(o: OutpatientPatientCardPayload): string {
  const full = formatOutpatientVisitTime(o);
  if (!full || full === '-') return '-';
  const m = full.match(/(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/);
  if (!m) return full;
  const [, , mo, d, hh, mm] = m;
  return `${mo}-${d} ${hh}:${mm}`;
}

/**
 * 住院医技队列时间展示：入院/出院分列（有 admissionTime 即走此模式）。
 */
function showInpatientAdmissionDischarge(o: OutpatientPatientCardPayload | null): boolean {
  if (!o) {
    return false;
  }
  return Boolean(String(o.admissionTime ?? '').trim());
}

/**
 * 格式化入院/出院时刻；空值显示 —。
 *
 * @param raw 原始时间串
 */
function formatCardDateTime(raw: null | string | undefined): string {
  const text = String(raw ?? '').trim();
  if (!text) {
    return '—';
  }
  const formatted = formatDateTime(text);
  if (formatted && formatted !== '-') {
    return formatted;
  }
  return text;
}

function ageLineOutpatient(ageText: null | string | undefined): string {
  const t = (ageText ?? '').trim();
  if (!t) return '-';
  if (t.includes('岁')) return t;
  return `${t}岁`;
}

/** 队列卡诊断摘要：主诊优先，否则首条 */
function formatDoctorQueueDiagnosis(o: OutpatientPatientCardPayload): string {
  const rows = Array.isArray(o.diagnoses) ? o.diagnoses : [];
  if (rows.length === 0) return '';
  const main = rows.find((r) => Number(r.mainDiagnosisFlag) === 1);
  const pick = main ?? rows[0];
  return String(pick?.conditionDefinitionName ?? '').trim();
}

/** 队列卡诊断条数（用于 +N） */
function doctorQueueDiagnosisExtraCount(o: OutpatientPatientCardPayload): number {
  const rows = Array.isArray(o.diagnoses) ? o.diagnoses : [];
  return Math.max(0, rows.length - (rows.length > 0 ? 1 : 0));
}

/** 顶部标签第三段：发药优先科室；护士站用费用性质；其余用就诊类别 */
function thirdMetaOutpatient(o: OutpatientPatientCardPayload): string {
  const variant = props.variant ?? 'default';
  if (variant === 'dispense') {
    const org = (o.organizationName ?? '').trim();
    if (org) return org;
  }
  if (variant === 'nurse') {
    const fee = (o.contractDisplay ?? '').trim();
    return fee || '-';
  }
  const name = (o.serviceTypeName ?? '').trim();
  return name || '-';
}

const variantResolved = computed(() => props.variant ?? 'default');

const display = computed(() => {
  const v = variantResolved.value;
  return {
    /** 发药队列也展示费用性质胶囊（与医生站底栏同构） */
    showPaymentTag: true,
    /** 护士站/发药不展示队列/在诊状态胶囊，避免与收费标签抢视觉 */
    showStatusTag: v !== 'dispense' && v !== 'nurse',
    showNurseAddon: v === 'nurse',
  };
});

const inpatient = computed(() => (isInpatientPayload(props.patient) ? props.patient : null));

const outpatient = computed(() =>
  isInpatientPayload(props.patient) ? null : (props.patient as OutpatientPatientCardPayload),
);

const isInpatient = computed(() => !!inpatient.value);

const statusConfig = computed(() => {
  const ip = inpatient.value;
  if (ip) {
    const code = String(ip.statusEnum ?? '').trim();
    if (code) return getInpatientStatusTagStyles(code);
    const status = ip.status;
    if (!status) return getInpatientStatusTagStyles('待入科');
    return getInpatientStatusTagStyles(status);
  }
  const o = outpatient.value;
  if (!o) return getOutpatientStatusTagStyles('待诊');
  const status = encounterQueueStatusDisplayText(o.statusEnum, o.statusEnumText);
  if (!status) return getOutpatientStatusTagStyles('待诊');
  return getOutpatientStatusTagStyles(status);
});

const feeChipLabel = computed(() => {
  const ip = inpatient.value;
  if (ip) {
    const label = (ip.paymentType ?? '').trim();
    if (variantResolved.value === 'doctor') return label || '—';
    return ip.paymentType || '自费';
  }
  const o = outpatient.value;
  if (!o) return '';
  // 有医保账户优先后端回填的合同名；缺失时才回落自费（禁止写死）
  const fromContract = (o.contractDisplay ?? '').trim();
  if (fromContract) return fromContract;
  return '自费';
});

const paymentTypeConfig = computed(() => getPaymentTypeTagStyles(feeChipLabel.value || '自费'));

/** 险种标签：职工医保/居民医保；有码才展示 */
const insutypeChipLabel = computed(() => {
  const ip = inpatient.value;
  if (ip) return formatInsutypeCashierLabel(ip.insutype);
  const o = outpatient.value;
  if (!o) return '';
  return formatInsutypeCashierLabel(o.insutype);
});

const insutypeChipTitle = computed(() => {
  const code = inpatient.value?.insutype ?? outpatient.value?.insutype;
  const full = formatInsutype(code);
  return full && full !== '—' ? full : '';
});

const defaultStatus = computed(() => (isInpatient.value ? '待入科' : '待诊'));

const showPaymentChip = computed(() => {
  if (!display.value.showPaymentTag) return false;
  if (inpatient.value) {
    // 住院医生站与门诊医生站一致：底栏始终展示费用性质胶囊
    if (variantResolved.value === 'doctor') return true;
    // 发药/退药队列：始终展示（无合同名时回落「自费」，与门诊发药同构）
    if (variantResolved.value === 'dispense') return true;
    return !!inpatient.value.paymentType;
  }
  const o = outpatient.value;
  if (!o) return false;
  // 门诊底部费用标签：有合同展示名或需展示费用区时出现
  return true;
});

const showStatusChip = computed(() => display.value.showStatusTag);

const isDoctorOutpatientQueue = computed(
  () => variantResolved.value === 'doctor' && !!outpatient.value,
);

const doctorOpStatusCode = computed(() => {
  if (!isDoctorOutpatientQueue.value || !outpatient.value) return '';
  return String(outpatient.value.statusEnum ?? '')
    .trim()
    .toUpperCase();
});

/** 医生站门诊：待诊 / 在诊 / 诊毕 */
const isDoctorOpWaiting = computed(() =>
  ['PLANNED', 'REGISTERED', 'TRIAGED'].includes(doctorOpStatusCode.value),
);

const isDoctorOpInProgress = computed(() =>
  ['IN_PROGRESS', 'ON_LEAVE', 'ON_HOLD'].includes(doctorOpStatusCode.value),
);

/** 门诊诊毕多为 DISCHARGED；兼容财务态 COMPLETED */
const isDoctorOpCompleted = computed(() =>
  ['DISCHARGED', 'COMPLETED'].includes(doctorOpStatusCode.value),
);

/** 钉住卡副行：年龄 · 号序 · 时间（性别已由头像表达） */
const doctorOpIdMeta = computed(() => {
  const o = outpatient.value;
  if (!o) return '';
  const parts: string[] = [];
  parts.push(ageLineOutpatient(o.ageText));
  const order = o.displayOrder;
  if (order !== null && order !== undefined && Number(order) > 0) {
    parts.push(`#${order}`);
  }
  const time = formatDoctorQueueVisitTime(o);
  if (time && time !== '-') parts.push(time);
  return parts.join(' · ');
});

/**
 * 钉住卡右侧短签：优先职工/城乡（险种码），否则费用性质/自费。
 * 展示用，不参与业务分支。
 */
const doctorOpDenseFee = computed(() => {
  const o = outpatient.value;
  const ip = inpatient.value;
  const insCode = String((o?.insutype ?? ip?.insutype ?? '') as string).trim();
  if (insCode === '310') return '职工';
  if (insCode === '390') return '城乡';
  if (insCode === '340') return '离休';
  const label = (feeChipLabel.value ?? '').trim();
  if (!label || label === '—') return '';
  return label;
});

/** 队列卡副行：性别 · 年龄 · 挂号时间 */
const doctorOpQueueMeta = computed(() => {
  const o = outpatient.value;
  if (!o) return '';
  const gender = (o.genderEnumText ?? '').trim() || '-';
  const age = ageLineOutpatient(o.ageText);
  const parts = [gender, age];
  const time = formatDoctorQueueVisitTime(o);
  if (time && time !== '-') parts.push(time);
  return parts.join(' · ');
});

/** 队列卡右上：省医保·职工（纯文案） */
const doctorOpQueueInsuranceText = computed(() => {
  const contract = (feeChipLabel.value ?? '').trim();
  const contractOk = contract && contract !== '—' ? contract : '';
  const code = String(outpatient.value?.insutype ?? '').trim();
  let ins = '';
  if (code === '310') ins = '职工';
  else if (code === '390') ins = '居民';
  else if (code === '340') ins = '离休';
  else {
    const full = (insutypeChipLabel.value ?? '').trim();
    ins = full.endsWith('医保') ? full.slice(0, -2) : full;
  }
  if (contractOk && ins) return `${contractOk}·${ins}`;
  return contractOk || ins;
});

/** 状态变更闪一下渐变，强化接诊/完诊等切换反馈 */
const statusFlashClass = ref('');
let statusFlashTimer: null | ReturnType<typeof setTimeout> = null;

watch(
  () => (isDoctorOutpatientQueue.value ? String(outpatient.value?.statusEnum ?? '') : ''),
  (next, prev) => {
    if (!isDoctorOutpatientQueue.value) return;
    if (prev === undefined || prev === '' || next === prev) return;
    if (statusFlashTimer) clearTimeout(statusFlashTimer);
    const code = next.toUpperCase();
    if (code === 'IN_PROGRESS') {
      statusFlashClass.value = 'patient-card--status-flash patient-card--status-flash-in-progress';
    } else if (['PLANNED', 'REGISTERED', 'TRIAGED'].includes(code)) {
      statusFlashClass.value = 'patient-card--status-flash patient-card--status-flash-waiting';
    } else if (code === 'DISCHARGED' || code === 'COMPLETED') {
      statusFlashClass.value = 'patient-card--status-flash patient-card--status-flash-completed';
    } else {
      statusFlashClass.value = 'patient-card--status-flash';
    }
    statusFlashTimer = setTimeout(() => {
      statusFlashClass.value = '';
      statusFlashTimer = null;
    }, 580);
  },
);

onBeforeUnmount(() => {
  if (statusFlashTimer) clearTimeout(statusFlashTimer);
});

/**
 * L2：性别・年龄 · 号序 · 初复诊 · 号别 · 时间 · 费用性质
 * （姓名独占 L1，便于少数民族长名折行）
 */
const doctorOpSecondLine = computed(() => {
  const o = outpatient.value;
  if (!o) return '—';
  const parts: string[] = [];
  const gender = (o.genderEnumText ?? '').trim() || '-';
  const age = ageLineOutpatient(o.ageText);
  parts.push(`${gender}・${age}`);
  const order = o.displayOrder;
  if (order !== null && order !== undefined && Number(order) > 0) {
    parts.push(`#${order}`);
  }
  const first = (o.firstEnumText ?? '').trim();
  const service = (o.serviceTypeName ?? '').trim();
  if (first) parts.push(first);
  if (service) parts.push(service);
  const time = formatDoctorQueueVisitTime(o);
  if (time && time !== '-') parts.push(time);
  const fee = (o.contractDisplay ?? '').trim() || '自费';
  parts.push(fee);
  return parts.length > 0 ? parts.join(' · ') : '—';
});

const doctorOpSecondLineTitle = computed(() => {
  const base = doctorOpSecondLine.value;
  const ins = insutypeChipTitle.value.trim() || insutypeChipLabel.value.trim();
  if (!ins) return base;
  return `${base} · ${ins}`;
});

/** 折叠/展开卡：就诊级主诊名 */
const doctorOpCompactDiagnosis = computed(() => {
  const o = outpatient.value;
  if (!o) return '';
  return formatDoctorQueueDiagnosis(o);
});

/** 折叠/展开卡：除主诊外的条数 */
const doctorOpDiagnosisExtraCount = computed(() => {
  const o = outpatient.value;
  if (!o) return 0;
  return doctorQueueDiagnosisExtraCount(o);
});

const doctorOpDiagnosisTitle = computed(() => {
  const name = doctorOpCompactDiagnosis.value;
  if (!name) return '未录诊断';
  const extra = doctorOpDiagnosisExtraCount.value;
  return extra > 0 ? `${name} 等${extra + 1}条` : name;
});

const statusChipText = computed(() => {
  const ip = inpatient.value;
  if (ip) {
    return formatInpatientEncounterStatusLabel(ip.statusEnum, ip.status) || defaultStatus.value;
  }
  const o = outpatient.value;
  if (!o) return defaultStatus.value;
  return encounterQueueStatusDisplayText(o.statusEnum, o.statusEnumText) || defaultStatus.value;
});

/** 住院医生站紧凑队列：就诊状态色调（只认 statusEnum） */
const compactStatusTone = computed(() =>
  resolveInpatientEncounterStatusTone(inpatient.value?.statusEnum),
);

/** 左轨状态文案 */
const doctorOpRailLabel = computed(() => {
  if (isDoctorOpInProgress.value) return '在诊';
  if (isDoctorOpWaiting.value) return '待诊';
  if (isDoctorOpCompleted.value) return '诊毕';
  return statusChipText.value || '待诊';
});

const bottomLeftNo = computed(() => {
  const ip = inpatient.value;
  if (ip) return ip.visitNo ?? '-';
  const o = outpatient.value;
  if (!o) return '-';
  return o.encounterBusNo ?? o.encounterId ?? '-';
});

/** 门诊底栏左侧：护士站仅展示业务流水号，无流水则不占位（避免露出 encounterId 短数字） */
const outpatientFooterLeftText = computed(() => {
  const o = outpatient.value;
  if (!o) return '';
  if (variantResolved.value === 'nurse') {
    return (o.encounterBusNo ?? '').trim();
  }
  const bus = (o.encounterBusNo ?? '').trim();
  if (bus) return bus;
  return (o.encounterId ?? '').trim() || '-';
});

/** 护士站：就诊下仍有待发放耗材时在卡片底栏点亮提醒 */
const showPendingSupplyHint = computed(() => {
  // 仅护士站队列展示耗材待发提醒，避免医生站/发药队列误亮
  if (!display.value.showNurseAddon) {
    return false;
  }
  return outpatient.value?.hasPendingSupply === true;
});

/** 住院今日入院：翡翠绿左边条 + 浅绿底（与护士站同口径） */
const isTodayAdmissionCard = computed(() => inpatient.value?.admittedToday === true);

/** 住院医生站紧凑队列（列表行，非胶囊卡） */
const isInpatientDoctorCompact = computed(
  () =>
    props.density === 'compact' &&
    !!inpatient.value &&
    variantResolved.value === 'doctor',
);

/** 紧凑队列：费用性质 · 险种（纯文案，不打彩胶囊） */
const compactInsuranceText = computed(() => {
  const fee = (feeChipLabel.value ?? '').trim();
  const category = (insutypeChipLabel.value ?? '').trim();
  if (fee && category) {
    return `${fee} · ${category}`;
  }
  return fee || category;
});

/** 卡片描边：待发耗材始终红框，选中时叠浅底以区分当前患者 */
const cardFrameClass = computed(() => {
  // 待发提醒优先于选中蓝框，避免选中后红框消失
  if (showPendingSupplyHint.value) {
    if (props.selected) {
      return 'border-[var(--el-color-danger)] bg-primary/5 shadow-sm';
    }
    return 'border-[var(--el-color-danger)] bg-[var(--el-color-danger-light-9)] hover:border-[var(--el-color-danger)]';
  }
  // 住院医生站紧凑队列：底部分割线列表行
  if (isInpatientDoctorCompact.value) {
    if (props.selected) {
      return 'patient-card--ip-queue patient-card--ip-queue-selected border-transparent';
    }
    if (isTodayAdmissionCard.value) {
      return 'patient-card--ip-queue patient-card--ip-queue-today border-transparent';
    }
    return 'patient-card--ip-queue border-transparent hover:bg-[var(--el-fill-color-light)]';
  }
  if (isTodayAdmissionCard.value) {
    if (props.selected) {
      return 'patient-card--today-admission patient-card--selected border-primary shadow-sm';
    }
    return 'patient-card--today-admission border-[#a7f3d0] hover:border-[#6ee7b7]';
  }
  // 医生站：钉住工作台卡 vs 队列轻列表卡
  if (isDoctorOutpatientQueue.value) {
    if (props.focusMode) {
      return props.selected
        ? 'patient-card--doctor-id patient-card--doctor-focus patient-card--doctor-focus-selected border-transparent'
        : 'patient-card--doctor-id patient-card--doctor-focus border-transparent';
    }
    if (props.selected) {
      return 'patient-card--doctor-id patient-card--doctor-id-selected border-[var(--doctor-queue-line,#b0b5bf)]';
    }
    return 'patient-card--doctor-id border-[var(--doctor-queue-line,#b0b5bf)] hover:border-[var(--el-color-primary-light-5)]';
  }
  if (props.selected) {
    return 'border-primary bg-primary/5 shadow-sm';
  }
  return 'hover:border-primary/30 border-gray-200 hover:bg-gray-50/50';
});

/** 护士站就诊时间略放大，避免侧栏 12px 过小 */
const outpatientVisitTimeClass = computed(() => {
  // 仅护士站队列放大，医生站/发药卡片保持原字号
  if (variantResolved.value === 'nurse') {
    return 'text-sm';
  }
  return '';
});

/** 住院医生站紧凑队列：入院时间压成 MM-DD HH:mm */
function formatCompactAdmissionTime(raw: null | string | undefined): string {
  const text = String(raw ?? '').trim();
  if (!text || text === '—') {
    return '—';
  }
  const m = text.match(/(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/);
  if (!m) {
    return text;
  }
  return `${m[2]}-${m[3]} ${m[4]}:${m[5]}`;
}

/** 紧凑卡余额：去掉多余「元」后缀，避免侧栏截断 */
function formatCompactBalance(raw: null | string | undefined): string {
  const text = String(raw ?? '').trim();
  if (!text || text === '—') {
    return '—';
  }
  return text.replace(/\s*元\s*$/u, '');
}

/** 点选卡片：把当前患者抛给队列父级 */
const handleSelect = () => {
  emit('select', props.patient);
};
</script>

<template>
  <div
    class="patient-card-root group relative cursor-pointer overflow-hidden border transition-[background-color,border-color,box-shadow] duration-150 ease-out"
    :class="[
      isDoctorOutpatientQueue || isInpatientDoctorCompact
        ? focusMode
          ? 'rounded-md'
          : 'rounded-none'
        : 'rounded-xl',
      isTodayAdmissionCard || isDoctorOutpatientQueue || isInpatientDoctorCompact
        ? ''
        : 'bg-white',
      cardFrameClass,
      statusFlashClass,
    ]"
    @click="handleSelect"
  >
    <div
      class="relative"
      :class="
        isDoctorOutpatientQueue
          ? 'patient-card__body--doctor-id'
          : isInpatientDoctorCompact
            ? 'patient-card__body--ip-compact'
            : 'p-3'
      "
    >
      <!-- 住院医生站：列表行（头像 + 床号优先，无彩胶囊） -->
      <template v-if="isInpatientDoctorCompact && inpatient">
        <div class="patient-card__ip-queue">
          <PatientGenderAvatar
            class="patient-card__gender-avatar patient-card__ip-queue__av shrink-0"
            :gender-enum="inpatient.genderEnum"
            :gender-enum-text="inpatient.genderEnumText || inpatient.gender"
            :size="40"
          />
          <div class="patient-card__ip-queue__r1">
            <span class="patient-card__ip-queue__bed shrink-0">
              {{ inpatient.priority || '未分床' }}
            </span>
            <span class="patient-card__ip-queue__name truncate">
              {{
                inpatient.isRegistered && (inpatient.name ?? '').trim()
                  ? inpatient.name
                  : '无档登记'
              }}
            </span>
            <span
              v-if="inpatient.admittedToday"
              class="patient-card__ip-queue__today shrink-0"
              title="今日入院"
            >
              今日
            </span>
          </div>
          <div class="patient-card__ip-queue__r2">
            <span class="patient-card__ip-queue__meta truncate">
              {{ inpatient.age }}岁
            </span>
            <span
              v-if="inpatient.accountBalanceSummary"
              class="patient-card__ip-queue__balance shrink-0"
              :class="{ 'is-danger': inpatient.lowBalanceWarning }"
              :title="inpatient.accountBalanceSummary"
            >
              余额 {{ formatCompactBalance(inpatient.accountBalanceSummary) }}
            </span>
          </div>
          <div class="patient-card__ip-queue__r3">
            <span class="patient-card__ip-queue__r3-left">
              <span
                v-if="compactInsuranceText"
                class="patient-card__ip-queue__ins truncate"
                :title="compactInsuranceText"
              >
                {{ compactInsuranceText }}
              </span>
              <span
                v-if="statusChipText"
                class="patient-card__ip-queue__status shrink-0"
                :class="`is-${compactStatusTone}`"
                :title="`患者状态：${statusChipText}`"
              >
                {{ statusChipText }}
              </span>
            </span>
            <span class="patient-card__ip-queue__time shrink-0">
              {{ formatCompactAdmissionTime(inpatient.admissionTime) }}
            </span>
          </div>
        </div>
      </template>

      <!-- 医生站：队列三行卡；钉住卡 = F 同构放大（无左轨） -->
      <template v-else-if="isDoctorOutpatientQueue && outpatient">
        <div
          class="patient-card__doctor-id"
          :class="{ 'is-focus': focusMode, 'is-queue': !focusMode }"
        >
          <div
            v-if="!focusMode"
            class="patient-card__status-rail"
            :class="{
              'is-waiting': isDoctorOpWaiting,
              'is-in-progress': isDoctorOpInProgress,
              'is-completed': isDoctorOpCompleted,
            }"
            :title="doctorOpRailLabel"
            :aria-label="doctorOpRailLabel"
          >
            <span class="patient-card__status-rail__text">{{ doctorOpRailLabel }}</span>
          </div>

          <div class="patient-card__doctor-queue min-w-0 flex-1">
            <PatientGenderAvatar
              class="patient-card__gender-avatar patient-card__doctor-queue__av shrink-0"
              :gender-enum="outpatient.genderEnum"
              :gender-enum-text="outpatient.genderEnumText"
              :size="40"
            />
            <div class="patient-card__doctor-queue__r1">
              <span class="patient-card__doctor-id__name truncate">
                {{
                  outpatient.patientName && String(outpatient.patientName).trim()
                    ? outpatient.patientName
                    : '无档登记'
                }}
              </span>
              <span v-if="isNewArrival" class="patient-card__new-badge shrink-0" title="新号">
                新
              </span>
              <span
                v-if="doctorOpQueueInsuranceText"
                class="patient-card__doctor-queue__ins shrink-0 truncate"
                :title="insutypeChipTitle || doctorOpQueueInsuranceText"
              >
                {{ doctorOpQueueInsuranceText }}
              </span>
              <span class="shrink-0">
                <slot name="allergy"></slot>
              </span>
            </div>
            <div
              v-if="doctorOpQueueMeta"
              class="patient-card__doctor-queue__r2 truncate"
              :title="doctorOpQueueMeta"
            >
              {{ doctorOpQueueMeta }}
            </div>
            <div
              class="patient-card__dx patient-card__doctor-queue__r3 flex min-w-0 items-center gap-1"
              :class="
                doctorOpCompactDiagnosis ? 'patient-card__dx--filled' : 'patient-card__dx--empty'
              "
              :title="doctorOpDiagnosisTitle"
            >
              <span v-if="doctorOpCompactDiagnosis" class="patient-card__dx-main shrink-0">
                主
              </span>
              <span class="patient-card__dx-name min-w-0 truncate">
                {{ doctorOpCompactDiagnosis || '未录诊断' }}
              </span>
              <span v-if="doctorOpDiagnosisExtraCount > 0" class="patient-card__dx-more shrink-0">
                +{{ doctorOpDiagnosisExtraCount }}
              </span>
            </div>
          </div>
        </div>
      </template>

      <template v-else>
        <!-- 顶部：姓名 + 右上性别・年龄・第三段（门诊类别 / 住院床位） -->
        <div class="mb-3 flex items-center justify-between gap-2">
          <template
            v-if="inpatient && (variantResolved === 'doctor' || variantResolved === 'dispense')"
          >
            <span class="flex min-w-0 items-center gap-1.5">
              <span class="shrink-0 text-base font-medium text-gray-800">
                {{
                  inpatient.isRegistered && (inpatient.name ?? '').trim()
                    ? inpatient.name
                    : '无档登记'
                }}
              </span>
              <span
                v-if="inpatient.admittedToday"
                class="patient-card__today-badge"
                title="今日入院"
              >
                今日
              </span>
            </span>
          </template>
          <template v-else-if="inpatient">
            <span class="shrink-0 text-base font-medium text-gray-700">{{
              inpatient.queueNumber ?? '-'
            }}</span>
          </template>
          <template v-else-if="outpatient">
            <span class="shrink-0 text-base font-medium text-gray-800">
              {{
                outpatient.patientName && String(outpatient.patientName).trim()
                  ? outpatient.patientName
                  : '无档登记'
              }}
            </span>
          </template>
          <span class="min-w-0 truncate text-right text-xs leading-snug text-gray-600">
            <template v-if="inpatient">
              {{ inpatient.gender }}・{{ inpatient.age }}岁・{{ inpatient.priority || '普通' }}
            </template>
            <template v-else-if="outpatient">
              {{ (outpatient.genderEnumText ?? '').trim() || '-' }}・{{
                ageLineOutpatient(outpatient.ageText)
              }}・{{ thirdMetaOutpatient(outpatient) }}
            </template>
          </span>
        </div>

        <div class="mb-3 space-y-1.5 text-xs text-gray-600">
          <template
            v-if="inpatient && (variantResolved === 'doctor' || variantResolved === 'dispense')"
          >
            <div class="flex items-center">
              <span class="text-gray-600">入院时间:</span>
              <span class="ml-1.5 font-medium text-gray-800">{{ inpatient.admissionTime }}</span>
            </div>
            <div
              v-if="inpatient.accountBalanceSummary"
              class="flex items-start justify-between gap-2"
            >
              <span class="shrink-0 text-gray-600">账户余额:</span>
              <span
                class="min-w-0 text-right text-xs font-medium leading-snug"
                :class="inpatient.lowBalanceWarning ? 'text-red-600' : 'text-gray-800'"
              >
                <span>{{ inpatient.accountBalanceSummary }}</span>
                <span
                  v-if="inpatient.accountBalanceSub"
                  class="mt-0.5 block text-[11px] font-normal text-gray-500"
                >
                  {{ inpatient.accountBalanceSub }}
                </span>
              </span>
            </div>
          </template>
          <template v-else-if="inpatient">
            <div class="flex items-center">
              <span class="text-gray-600">姓名:</span>
              <span class="ml-1.5 font-medium text-gray-800">{{
                inpatient.isRegistered ? inpatient.name || '-' : '无档登记'
              }}</span>
            </div>
            <div class="flex items-center">
              <span class="text-gray-600">住院号:</span>
              <span class="ml-1.5 font-medium text-gray-800">{{
                inpatient.hospitalizationNo || '-'
              }}</span>
            </div>
            <div class="flex items-center">
              <span class="text-gray-600">入院时间:</span>
              <span class="ml-1.5 font-medium text-gray-800">{{ inpatient.admissionTime }}</span>
            </div>
            <div class="flex items-center">
              <span class="text-gray-600">入科时间:</span>
              <span class="ml-1.5 font-medium text-gray-800">{{
                inpatient.departmentAdmissionTime || '-'
              }}</span>
            </div>
          </template>
          <template v-else-if="outpatient">
            <!-- 住院医技队列：入院/出院时间（区别门诊就诊时间） -->
            <template v-if="showInpatientAdmissionDischarge(outpatient)">
              <div class="flex items-center">
                <span class="text-[var(--el-text-color-regular)]">入院时间:</span>
                <span class="ml-1.5 font-medium text-[var(--el-text-color-primary)]">{{
                  formatCardDateTime(outpatient.admissionTime)
                }}</span>
              </div>
              <div class="flex items-center">
                <span class="text-[var(--el-text-color-regular)]">出院时间:</span>
                <span class="ml-1.5 font-medium text-[var(--el-text-color-primary)]">{{
                  formatCardDateTime(outpatient.dischargeTime)
                }}</span>
              </div>
            </template>
            <div v-else class="flex items-center" :class="outpatientVisitTimeClass">
              <span class="text-[var(--el-text-color-regular)]">就诊时间:</span>
              <span class="ml-1.5 font-medium text-[var(--el-text-color-primary)]">{{
                formatOutpatientVisitTime(outpatient)
              }}</span>
            </div>
            <div
              v-if="variantResolved === 'dispense' && (outpatient.phone ?? '').trim()"
              class="flex items-center"
            >
              <span class="text-gray-600">电话:</span>
              <span class="ml-1.5 font-medium text-gray-800">{{
                (outpatient.phone ?? '').trim()
              }}</span>
            </div>
            <div
              v-if="variantResolved === 'nurse' && (outpatient.accountBalanceSummary ?? '').trim()"
              class="flex min-w-0 items-center"
            >
              <span class="shrink-0 text-gray-600">余额:</span>
              <span
                class="ml-1.5 truncate font-medium"
                :class="
                  outpatient.lowBalanceWarning
                    ? 'text-[var(--el-color-danger)]'
                    : 'text-[var(--el-color-primary)]'
                "
              >
                {{ outpatient.accountBalanceSummary }}
                <span
                  v-if="(outpatient.accountBalanceSub ?? '').trim()"
                  class="ml-1 text-[var(--el-text-color-regular)]"
                >
                  {{ outpatient.accountBalanceSub }}
                </span>
              </span>
            </div>
          </template>

          <template v-if="display.showNurseAddon && outpatient">
            <div
              v-if="outpatient.riskHint"
              class="rounded-md bg-amber-50 px-2 py-1 text-[11px] leading-snug text-amber-900"
            >
              {{ outpatient.riskHint }}
            </div>
          </template>
          <template v-if="display.showNurseAddon && inpatient">
            <div
              v-if="inpatient.riskHint"
              class="rounded-md bg-amber-50 px-2 py-1 text-[11px] leading-snug text-amber-900"
            >
              {{ inpatient.riskHint }}
            </div>
          </template>
        </div>

        <div class="mb-3 border-t border-dashed border-gray-300"></div>

        <div class="flex items-center justify-between gap-2">
          <span
            v-if="isInpatient"
            class="min-w-0 flex-1 truncate text-xs font-medium text-gray-800"
          >
            {{ bottomLeftNo }}
          </span>
          <span
            v-else-if="outpatientFooterLeftText"
            class="patient-card__footer-no min-w-0 flex-1 truncate text-xs font-medium text-gray-800"
          >
            {{ outpatientFooterLeftText }}
          </span>
          <span v-else class="min-w-0 flex-1"></span>
          <div class="flex min-w-0 shrink-0 flex-wrap items-center justify-end gap-2">
            <span
              v-if="showPendingSupplyHint"
              class="shrink-0 rounded-full bg-[var(--el-color-danger-light-9)] px-2.5 py-0.5 text-xs font-medium text-[var(--el-color-danger)]"
              title="有未执行耗材"
            >
              待发耗材
            </span>
            <span
              v-if="showPaymentChip"
              class="shrink-0 rounded-full px-2.5 py-0.5 text-xs font-medium"
              :style="{
                backgroundColor: paymentTypeConfig.bgColor,
                color: paymentTypeConfig.textColor,
              }"
            >
              {{ feeChipLabel }}
            </span>
            <span
              v-if="insutypeChipLabel"
              class="shrink-0 rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700"
              :title="insutypeChipTitle || undefined"
            >
              {{ insutypeChipLabel }}
            </span>
            <span
              v-if="showStatusChip"
              class="shrink-0 rounded-full px-2.5 py-0.5 text-xs font-medium"
              :style="{
                backgroundColor: statusConfig.bgColor,
                color: statusConfig.textColor,
              }"
            >
              {{ statusChipText }}
            </span>
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.patient-card--ip-queue {
  background: transparent;
  border-radius: 0;
  border-bottom: 1px solid var(--el-border-color-dark, #b0b5bf);
  box-shadow: none;
}

.patient-card--ip-queue:hover {
  background: var(--el-fill-color-light);
}

.patient-card--ip-queue-selected {
  background: color-mix(in srgb, var(--el-color-primary) 16%, var(--el-bg-color));
  box-shadow: inset 4px 0 0 var(--el-color-primary);
}

.patient-card--ip-queue-today {
  background: linear-gradient(90deg, #ecfdf5 0%, transparent 40%);
  box-shadow: inset 3px 0 0 #10b981;
}

.patient-card--ip-queue-selected.patient-card--ip-queue-today,
.patient-card--ip-queue-selected:hover {
  background: color-mix(in srgb, var(--el-color-primary) 20%, var(--el-bg-color));
  box-shadow: inset 4px 0 0 var(--el-color-primary);
}

.patient-card__body--ip-compact {
  padding: 14px 12px 14px 14px;
}

.patient-card__ip-queue {
  --patient-gender-avatar-size: 40px;
  --ip-queue-av: 40px;
  display: grid;
  grid-template-columns: var(--ip-queue-av) minmax(0, 1fr);
  grid-template-rows: auto auto auto;
  column-gap: 10px;
  row-gap: 6px;
  align-items: center;
  min-width: 0;
}

.patient-card__ip-queue__av {
  grid-column: 1;
  grid-row: 1 / span 2;
  align-self: start;
}

.patient-card__ip-queue__r1,
.patient-card__ip-queue__r2 {
  display: flex;
  grid-column: 2;
  align-items: baseline;
  gap: 8px;
  min-width: 0;
}

.patient-card__ip-queue__r1 {
  grid-row: 1;
}

.patient-card__ip-queue__r2 {
  grid-row: 2;
}

/* 第三行通栏：医保贴左（头像下方起），入院时间靠右 */
.patient-card__ip-queue__r3 {
  display: flex;
  grid-column: 1 / -1;
  grid-row: 3;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  min-width: 0;
}

.patient-card__ip-queue__r3-left {
  display: flex;
  flex: 1 1 auto;
  align-items: baseline;
  gap: 8px;
  min-width: 0;
}

.patient-card__ip-queue__ins {
  flex: 0 1 auto;
  min-width: 0;
  overflow: hidden;
  color: var(--el-text-color-regular);
  font-size: 12px;
  line-height: 1.3;
  text-align: left;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.patient-card__ip-queue__time {
  flex-shrink: 0;
  margin-left: auto;
}

@media (max-width: 1679px) {
  .patient-card__ip-queue {
    --patient-gender-avatar-size: 28px;
    --ip-queue-av: 28px;
    column-gap: 8px;
    row-gap: 4px;
  }
}

.patient-card__ip-queue__bed {
  color: var(--el-color-primary);
  font-size: 16px;
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  line-height: 1.3;
}

.patient-card__ip-queue__name {
  color: var(--el-text-color-primary);
  flex: 1;
  font-size: 16px;
  font-weight: 600;
  line-height: 1.3;
}

.patient-card__ip-queue__today {
  background: #d1fae5;
  border-radius: 4px;
  color: #047857;
  font-size: 11px;
  font-weight: 700;
  line-height: 1;
  padding: 2px 5px;
}

.patient-card__ip-queue__status {
  color: var(--el-text-color-regular);
  font-size: 13px;
  font-weight: 600;
  line-height: 1.3;
}

.patient-card__ip-queue__status.is-registered {
  color: var(--el-color-info);
}

.patient-card__ip-queue__status.is-in-progress {
  color: var(--el-color-success);
}

.patient-card__ip-queue__status.is-on-hold,
.patient-card__ip-queue__status.is-pending {
  color: var(--el-color-warning);
}

.patient-card__ip-queue__status.is-completed {
  color: var(--el-text-color-regular);
}

.patient-card__ip-queue__status.is-discharged,
.patient-card__ip-queue__status.is-default {
  color: var(--el-text-color-secondary);
}

.patient-card__ip-queue__balance {
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-variant-numeric: tabular-nums;
  font-weight: 600;
  line-height: 1.3;
  margin-left: auto;
}

.patient-card__ip-queue__balance.is-danger {
  color: var(--el-color-danger);
}

.patient-card__ip-queue__meta {
  color: var(--el-text-color-regular);
  flex: 1;
  font-size: 13px;
  line-height: 1.4;
}

.patient-card__ip-queue__time {
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
  font-weight: 500;
  line-height: 1.4;
}

.patient-card__today-badge {
  background: #d1fae5;
  border-radius: 4px;
  color: #047857;
  flex-shrink: 0;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.02em;
  line-height: 1;
  padding: 2px 5px;
}

.patient-card--today-admission {
  background: linear-gradient(90deg, #ecfdf5 0%, #fff 32%);
  box-shadow: inset 3px 0 0 #10b981;
}

.patient-card--today-admission:hover {
  background: linear-gradient(90deg, #ecfdf5 0%, rgb(249 250 251 / 80%) 40%);
  box-shadow: inset 3px 0 0 #10b981;
}

.patient-card--today-admission.patient-card--selected {
  background: linear-gradient(90deg, #ecfdf5 0%, rgb(59 130 246 / 6%) 40%);
  box-shadow:
    inset 3px 0 0 #10b981,
    0 1px 2px rgb(15 23 42 / 8%);
}

/* 医生站队列卡：紧凑、可读，适配 1600 */
.patient-card--doctor-id {
  background-color: var(--el-bg-color);
  box-shadow: none;
}

.patient-card--doctor-id-selected {
  background: color-mix(in srgb, var(--el-color-primary) 11%, var(--el-bg-color));
  border-color: transparent !important;
  box-shadow: none;
}

.patient-card--doctor-id-selected:hover {
  background: color-mix(in srgb, var(--el-color-primary) 14%, var(--el-bg-color));
}

.patient-card--doctor-focus {
  background: color-mix(in srgb, var(--el-color-primary) 8%, var(--el-bg-color));
  border-color: color-mix(in srgb, var(--el-color-primary) 35%, var(--el-border-color)) !important;
  box-shadow: none;
}

.patient-card--doctor-focus-selected {
  background: color-mix(in srgb, var(--el-color-primary) 11%, var(--el-bg-color));
}

.patient-card--doctor-focus .patient-card__body--doctor-id {
  padding: 0;
}

.patient-card__body--doctor-id {
  padding: 0;
}

.patient-card__doctor-id {
  display: flex;
  gap: 0;
  align-items: stretch;
  min-width: 0;
}

.patient-card__doctor-id.is-focus {
  gap: 8px;
}

/* 队列左轨：浅底可读字，不抢主视觉 */
.patient-card__status-rail {
  position: relative;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  width: 20px;
  padding: 8px 0;
  border-right: 1px solid var(--el-border-color-lighter);
  border-radius: 0;
  background: var(--el-fill-color-lighter);
  color: var(--el-text-color-regular);
}

.patient-card__status-rail.is-waiting {
  background: color-mix(in srgb, #b45309 8%, #faf8f6);
  color: #c56a1a;
}

.patient-card__status-rail.is-in-progress {
  background: color-mix(in srgb, var(--el-color-primary) 8%, #f7fafa);
  color: var(--el-color-primary);
}

.patient-card__status-rail.is-completed {
  background: color-mix(in srgb, #64748b 10%, #f8fafc);
  color: #64748b;
}

.patient-card__status-rail__text {
  writing-mode: vertical-rl;
  text-orientation: upright;
  font-size: 12px;
  font-weight: 650;
  letter-spacing: 0.14em;
  line-height: 1;
}

@media (max-width: 1679px) {
  .patient-card__status-rail {
    width: 18px;
  }

  .patient-card__status-rail__text {
    font-size: 11px;
    letter-spacing: 0.1em;
  }
}

.patient-card__gender-avatar {
  flex-shrink: 0;
}

.patient-card__doctor-id__main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  justify-content: center;
  padding: 10px 12px;
  min-width: 0;
}

.patient-card__doctor-queue {
  --patient-gender-avatar-size: 40px;
  --doctor-queue-av: 40px;
  display: grid;
  grid-template-columns: var(--doctor-queue-av) minmax(0, 1fr);
  grid-template-rows: auto auto auto;
  column-gap: 10px;
  row-gap: 4px;
  align-items: center;
  min-width: 0;
  padding: 10px 12px 10px 10px;
}

.patient-card__doctor-queue__av {
  grid-column: 1;
  grid-row: 1 / span 2;
  align-self: start;
}

.patient-card__doctor-queue__r1 {
  grid-column: 2;
  grid-row: 1;
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.patient-card__doctor-queue__r2 {
  grid-column: 2;
  grid-row: 2;
  min-width: 0;
  color: var(--el-text-color-regular);
  font-size: 12px;
  font-weight: 500;
  line-height: 1.25;
}

.patient-card__doctor-queue__r3 {
  grid-column: 2;
  grid-row: 3;
  min-width: 0;
  margin-top: 2px;
}

.patient-card__doctor-queue__ins {
  margin-left: auto;
  max-width: 7.5em;
  color: var(--el-color-primary);
  font-size: 12px;
  font-weight: 600;
  line-height: 1.25;
}

.patient-card__doctor-id__row1 {
  display: flex;
  flex-wrap: nowrap;
  gap: 4px;
  align-items: center;
  min-width: 0;
}

.patient-card__doctor-id__name {
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 600;
  line-height: 1.25;
}

.patient-card__doctor-id.is-queue .patient-card__doctor-id__name,
.patient-card__doctor-id.is-focus .patient-card__doctor-id__name {
  flex: 1 1 auto;
  min-width: 0;
  font-size: 17px;
  font-weight: 700;
  line-height: 1.2;
}

.patient-card__doctor-id.is-focus .patient-card__doctor-queue {
  padding: 10px 12px;
}

/* compact（&lt;1680，含 1600×900）：须写在基础样式之后，否则会被 40px 盖掉 */
@media (max-width: 1679px) {
  .patient-card__doctor-queue {
    --patient-gender-avatar-size: 28px;
    --doctor-queue-av: 28px;
    column-gap: 8px;
    row-gap: 2px;
    padding: 7px 8px 7px 8px;
  }

  .patient-card__doctor-id.is-queue .patient-card__doctor-id__name,
  .patient-card__doctor-id.is-focus .patient-card__doctor-id__name {
    font-size: 15px;
  }

  .patient-card__doctor-queue__r2 {
    font-size: 11px;
  }

  .patient-card__doctor-queue__ins {
    font-size: 11px;
    max-width: 6.5em;
  }

  .patient-card__doctor-id.is-focus .patient-card__doctor-queue {
    padding: 8px 10px;
  }
}

.patient-card__doctor-id__spacer {
  flex: 1 1 auto;
  min-width: 4px;
}

.patient-card__doctor-id__fee {
  max-width: 3em;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  font-weight: 500;
  line-height: 1.25;
}

.patient-card--doctor-focus .patient-card__doctor-id__fee {
  max-width: 4em;
  font-size: 12px;
}

.patient-card__doctor-id__meta {
  color: var(--el-text-color-regular);
  font-size: 12px;
  font-weight: 400;
  line-height: 1.25;
}

.patient-card__new-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 16px;
  padding: 0 4px;
  border-radius: 3px;
  background: #ffedd5;
  color: #c2410c;
  font-size: 10px;
  font-weight: 700;
  line-height: 1;
}

/* 就诊状态变更：纯色闪一下 */
.patient-card--status-flash {
  animation: patient-card-status-wash 0.45s ease;
}

.patient-card--status-flash-waiting {
  animation: patient-card-status-to-waiting 0.45s ease;
}

.patient-card--status-flash-in-progress {
  animation: patient-card-status-to-in-progress 0.45s ease;
}

.patient-card--status-flash-completed {
  animation: patient-card-status-to-completed 0.45s ease;
}

@keyframes patient-card-status-wash {
  0% {
    filter: brightness(1);
  }
  40% {
    filter: brightness(1.04);
  }
  100% {
    filter: brightness(1);
  }
}

@keyframes patient-card-status-to-waiting {
  0% {
    background-color: #ffffff;
  }
  40% {
    background-color: #fde68a;
  }
  100% {
    background-color: #fffbeb;
  }
}

@keyframes patient-card-status-to-in-progress {
  0% {
    background-color: #fffbeb;
  }
  40% {
    background-color: #a7f3d0;
  }
  100% {
    background-color: #ecfdf5;
  }
}

@keyframes patient-card-status-to-completed {
  0% {
    background-color: #ecfdf5;
  }
  40% {
    background-color: #cbd5e1;
  }
  100% {
    background-color: #f8fafc;
  }
}

/** 医生站队列：就诊级诊断（主展示位，替代开立区横幅） */
.patient-card__dx--filled .patient-card__dx-main {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 16px;
  padding: 0 4px;
  border: 1px solid rgb(248 113 113 / 55%);
  border-radius: 3px;
  color: #dc2626;
  font-size: 10px;
  font-weight: 700;
  line-height: 1;
}

.patient-card__dx--filled .patient-card__dx-name {
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 600;
  line-height: 1.35;
}

.patient-card__dx--filled .patient-card__dx-more {
  color: #64748b;
  font-size: 11px;
  font-weight: 600;
}

.patient-card__dx--empty .patient-card__dx-name {
  color: #c2410c;
  font-size: 12px;
  font-weight: 600;
  line-height: 1.35;
}
</style>

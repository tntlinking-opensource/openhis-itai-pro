<script setup lang="ts">
/**
 * 患者体征卡上半部分（身份条 + 信息网格）。
 * 护士站入科/体征卡弹窗与病案「住院信息」只读弹窗共用。
 */
import type { PatientDetailDto } from '#/api/inpatient/nurse-station/inpatient-nurse-station.types';
import type { AdmissionBedOperationIntent } from '../services/admission-bed-operation';
import type { PatientItem } from '../types';

import { computed } from 'vue';

import dayjs from 'dayjs';
import { ElTag } from 'element-plus';

import { formatInsutypeCashierLabel } from '#/chs/constants/reconciliation';
import { formatMoneyYuan } from '#/utils/format/money-scale';
import { calcInpatientStayDays } from '#/utils/inpatient/calc-inpatient-stay-days';
import { SHOW_ADMISSION_TCM_DIAGNOSIS } from '#/views/inpatient/nurse-station/components/admission-vitals.config';

import {
  formatNurseStationAccountBalance,
  resolveInpatientAccountBalanceLabel,
} from './nurse-station-module-patient.types';

defineOptions({
  name: 'InpatientNurseStationPatientInfoCard',
});

interface Props {
  /** 详情读模型（优先） */
  detail?: PatientDetailDto | null;
  /** 列表摘要兜底（详情未回时） */
  summary?: PatientItem | null;
  /** 病区 id → 名称 */
  regionNameById?: Record<string, string>;
  /** 病房 id → 名称 */
  wardNameById?: Record<string, string>;
  /** 待确认分床/换床意图（有则位置字段用目标床） */
  bedOperation?: AdmissionBedOperationIntent | null;
  /** 互换床位提示文案 */
  swapPartnerHint?: string;
}

const props = withDefaults(defineProps<Props>(), {
  detail: null,
  summary: null,
  regionNameById: () => ({}),
  wardNameById: () => ({}),
  bedOperation: null,
  swapPartnerHint: '',
});

/** 患者姓名 */
const patientName = computed(
  () => (props.detail?.patientName ?? props.summary?.name ?? '—').trim() || '—',
);

/** 头像占位字（姓名首字） */
const patientAvatarText = computed(() => {
  const name = patientName.value;
  if (!name || name === '—') {
    return '?';
  }
  return name.slice(0, 1);
});

/** 性别展示 */
const genderDisplay = computed(
  () => (props.detail?.genderEnumText ?? props.summary?.gender ?? '—').trim() || '—',
);

/** 年龄展示 */
const ageDisplay = computed(() => {
  const ageText = (props.detail?.ageText ?? props.summary?.ageText ?? '').trim();
  if (ageText) {
    return ageText.includes('岁') ? ageText : `${ageText}岁`;
  }
  const age = props.summary?.age;
  return age != null && age > 0 ? `${age}岁` : '—';
});

/** 联系电话 */
const phoneDisplay = computed(
  () => (props.detail?.patientPhone ?? props.summary?.patientPhone ?? '').trim() || '—',
);

/** 住院号 */
const inpatientNoDisplay = computed(
  () => (props.detail?.encounterBusNo ?? props.summary?.encounterBusNo ?? '').trim() || '—',
);

/** 病人院内编码 */
const patientBusNoDisplay = computed(
  () => (props.detail?.patientBusNo ?? props.summary?.patientBusNo ?? '').trim() || '—',
);

/** 入院途径 */
const inWayDisplay = computed(
  () => (props.detail?.inWayCodeText ?? props.summary?.inWayCodeText ?? '').trim() || '—',
);

/** 身份证号 */
const idCardNoDisplay = computed(
  () => (props.detail?.idCardNo ?? props.summary?.idCardNo ?? '').trim() || '—',
);

/** 住址 */
const addressDisplay = computed(
  () => (props.detail?.address ?? props.summary?.address ?? '').trim() || '—',
);

/** 入院状态（病情展示） */
const admissionStatusDisplay = computed(
  () => (props.detail?.priorityEnumText ?? props.summary?.priorityEnumText ?? '').trim() || '—',
);

/** 入院科室（机构名） */
const organizationNameDisplay = computed(
  () => (props.detail?.organizationName ?? props.summary?.organizationName ?? '').trim() || '—',
);

/** 入院病区名称 */
const wardNameDisplay = computed(() => {
  const op = props.bedOperation;
  if (op) {
    return op.targetRegionName;
  }
  return (
    (
      props.detail?.wardName ??
      props.regionNameById[props.summary?.regionId ?? ''] ??
      ''
    ).trim() || '—'
  );
});

/** 主治医生 */
const attendingDoctorDisplay = computed(
  () =>
    (props.detail?.attendingDoctorName ?? props.summary?.attendingDoctorName ?? '').trim() || '—',
);

/** 医保人员编号 */
const insuranceNoDisplay = computed(
  () => (props.detail?.insuranceNo ?? props.summary?.insuranceNo ?? '').trim() || '—',
);

/** 医保类型（费用性质） */
const feeTypeLabel = computed(
  () => (props.detail?.contractDisplay ?? props.summary?.feeType ?? '—').trim() || '—',
);

/** 居民医疗类型 */
const medTypeDisplay = computed(
  () => (props.detail?.medTypeDisplay ?? props.summary?.medTypeDisplay ?? '').trim() || '—',
);

/** 险种类别：职工医保 / 居民医保；未知码保留原文 */
const insutypeDisplay = computed(() => {
  const code = (props.detail?.insutype ?? props.summary?.insutype ?? '').trim();
  if (!code) {
    return '—';
  }
  const label = formatInsutypeCashierLabel(code);
  if (label) {
    return label;
  }
  if (code === '1') {
    return '1-医疗保险';
  }
  return code;
});

/** 姓名旁类别标签：无标准险种码时不展示 */
const insutypeTagLabel = computed(() => {
  const code = (props.detail?.insutype ?? props.summary?.insutype ?? '').trim();
  return formatInsutypeCashierLabel(code);
});

/** 入院时间展示 */
const admissionAtDisplay = computed(() => {
  const raw = (
    props.detail?.admissionTime ??
    props.detail?.startTime ??
    props.summary?.admissionTime ??
    props.summary?.startTime ??
    ''
  ).trim();
  if (!raw) {
    return '—';
  }
  const parsed = dayjs(raw);
  return parsed.isValid() ? parsed.format('YYYY-MM-DD HH:mm:ss') : raw;
});

/** 住院天数展示（即进不计出；与后端计算器同口径）。 */
const inpatientDaysDisplay = computed(() => {
  const admissionRaw =
    props.detail?.admissionTime ??
    props.detail?.startTime ??
    props.summary?.admissionTime ??
    props.summary?.startTime;
  const endRaw = props.detail?.endTime ?? props.summary?.endTime;
  const days = calcInpatientStayDays(admissionRaw, endRaw);
  if (days == null) {
    return '—';
  }
  return `${days}天`;
});

/** 预交金（优先 prepayNetBalance，回落 paidAmount） */
const prepayAmountDisplay = computed(() => {
  const raw =
    props.detail?.prepayNetBalance ??
    props.summary?.prepayNetBalance ??
    props.detail?.paidAmount ??
    props.summary?.paidAmount;
  if (raw == null || raw === '') {
    return '—';
  }
  const num = Number(raw);
  if (Number.isFinite(num)) {
    return formatMoneyYuan(num);
  }
  return String(raw);
});

/** 账户余额标签（可用余额/账户余额） */
const balanceFieldLabel = computed(() =>
  resolveInpatientAccountBalanceLabel({
    accountBalanceDisplayMode:
      props.detail?.accountBalanceDisplayMode ?? props.summary?.accountBalanceDisplayMode,
  }),
);

/** 账户余额金额 */
const balanceAmountDisplay = computed(() =>
  formatNurseStationAccountBalance({
    accountBalance: props.detail?.accountBalance ?? props.summary?.accountBalance,
    accountBalanceSummaryText:
      props.detail?.accountBalanceSummaryText ?? props.summary?.accountBalanceSummaryText,
    availableBalance: props.detail?.availableBalance ?? props.summary?.availableBalance,
  }),
);

/** 拼接诊断展示行 */
function joinDiagnosisLines(list?: string[]): string {
  if (!list?.length) {
    return '';
  }
  return list.filter((line) => Boolean(line.trim())).join('；');
}

/** 住院西医/综合诊断 */
const diagnosisDisplay = computed(() => {
  if (SHOW_ADMISSION_TCM_DIAGNOSIS) {
    const western = joinDiagnosisLines(
      props.detail?.westernDiagnosisList ?? props.summary?.westernDiagnosisList,
    );
    if (western) {
      return western;
    }
  }
  const list = props.detail?.diagnosisList ?? props.summary?.diagnosisList;
  if (list?.length) {
    return list.join('；');
  }
  return (props.detail?.diagnosisSummary ?? props.summary?.diagnosis ?? '—').trim() || '—';
});

/** 中医诊断（病证组合并） */
const tcmDiagnosisDisplay = computed(() => {
  const joined = joinDiagnosisLines(
    props.detail?.tcmDiagnosisList ?? props.summary?.tcmDiagnosisList,
  );
  return joined || '—';
});

/** 护理级别（读模型 nursingLevelName） */
const nursingLevelLabel = computed(
  () => (props.detail?.nursingLevelName ?? props.summary?.level ?? '').trim() || '',
);

/** 是否已分床 */
const hasAssignedBed = computed(() => {
  const bed = (props.detail?.bedName ?? props.summary?.bedNo ?? '').trim();
  return Boolean(bed);
});

/** 床位标签文案 */
const bedBadgeText = computed(() => {
  const bed = (props.detail?.bedName ?? props.summary?.bedNo ?? '').trim();
  if (!bed) {
    return '未分床';
  }
  const ward = (
    props.detail?.wardName ??
    props.regionNameById[props.summary?.regionId ?? ''] ??
    ''
  ).trim();
  return ward ? `${ward} · ${bed}` : bed;
});

/** 所在位置：病区 | 病房 | 床位 */
const locationDisplay = computed(() => {
  const op = props.bedOperation;
  if (op) {
    return `${op.targetRegionName} | ${op.targetHouseName} | ${op.targetBedName}`;
  }
  const ward =
    (
      props.detail?.wardName ??
      props.regionNameById[props.summary?.regionId ?? ''] ??
      ''
    ).trim() || '—';
  const house =
    (
      props.detail?.houseName ??
      props.wardNameById[props.summary?.wardId ?? ''] ??
      ''
    ).trim() || '—';
  const bed = (props.detail?.bedName ?? props.summary?.bedNo ?? '').trim() || '未分床';
  return `${ward} | ${house} | ${bed}`;
});

/** 患者信息区展示字段（字段口径对齐大屏患者卡） */
const patientInfoFields = computed(() => {
  const fields: Array<{ label: string; value: string; span?: number }> = [
    { label: '住院号', value: inpatientNoDisplay.value },
    { label: '入院途径', value: inWayDisplay.value },
    { label: '病人ID', value: patientBusNoDisplay.value },
    { label: '电话', value: phoneDisplay.value },
    { label: '身份证号', value: idCardNoDisplay.value },
    { label: '护理级别', value: nursingLevelLabel.value || '—' },
    { label: '入院状态', value: admissionStatusDisplay.value },
    { label: '入院科室', value: organizationNameDisplay.value },
    { label: '入院病区', value: wardNameDisplay.value },
    { label: '主治医生', value: attendingDoctorDisplay.value },
    { label: '医保号', value: insuranceNoDisplay.value },
    { label: '医保类型', value: feeTypeLabel.value },
    { label: '居民医疗类型', value: medTypeDisplay.value },
    { label: '险种类别', value: insutypeDisplay.value },
    { label: '入院时间', value: admissionAtDisplay.value },
    { label: '住院天数', value: inpatientDaysDisplay.value },
    { label: balanceFieldLabel.value, value: balanceAmountDisplay.value },
    { label: '预交金', value: prepayAmountDisplay.value },
    { label: '所在位置', value: locationDisplay.value, span: 3 },
    { label: '地址', value: addressDisplay.value, span: 3 },
    { label: '入院诊断', value: diagnosisDisplay.value, span: 3 },
  ];
  if (SHOW_ADMISSION_TCM_DIAGNOSIS) {
    fields.push({ label: '中医诊断', value: tcmDiagnosisDisplay.value, span: 3 });
  }
  return fields;
});
</script>

<template>
  <section class="patient-info-card">
    <div class="patient-info-card__accent" aria-hidden="true"></div>
    <div class="patient-info-card__body">
      <div class="patient-info-card__hero">
        <div class="patient-info-card__avatar">{{ patientAvatarText }}</div>
        <div class="patient-info-card__identity">
          <div class="patient-info-card__name-row">
            <span class="patient-info-card__name">{{ patientName }}</span>
            <span class="patient-info-card__demographics">
              {{ genderDisplay }} · {{ ageDisplay }}
            </span>
          </div>
          <div class="patient-info-card__tags">
            <ElTag size="small" :type="hasAssignedBed ? 'primary' : 'warning'" effect="light">
              {{ bedBadgeText }}
            </ElTag>
            <ElTag size="small" type="info" effect="plain">{{ feeTypeLabel }}</ElTag>
            <ElTag v-if="insutypeTagLabel" size="small" type="primary" effect="plain">
              {{ insutypeTagLabel }}
            </ElTag>
            <ElTag v-if="nursingLevelLabel" size="small" type="success" effect="plain">
              {{ nursingLevelLabel }}
            </ElTag>
          </div>
        </div>
      </div>
      <div v-if="swapPartnerHint" class="patient-info-card__swap-hint">
        {{ swapPartnerHint }}
      </div>
      <div class="patient-info-card__grid">
        <div
          v-for="item in patientInfoFields"
          :key="item.label"
          class="patient-info-card__field"
          :class="{
            'patient-info-card__field--span2': item.span === 2,
            'patient-info-card__field--span3': item.span === 3,
          }"
        >
          <span class="patient-info-card__label">{{ item.label }}</span>
          <span class="patient-info-card__value" :title="item.value">{{ item.value }}</span>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.patient-info-card {
  background: #fff;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  display: flex;
  margin-bottom: 10px;
  overflow: hidden;
  box-shadow: 0 1px 2px rgb(15 23 42 / 6%);
}
.patient-info-card__accent {
  background: var(--el-color-primary);
  flex-shrink: 0;
  width: 3px;
}
.patient-info-card__body {
  flex: 1;
  min-width: 0;
  padding: 10px 14px;
}
.patient-info-card__hero {
  align-items: center;
  display: flex;
  gap: 10px;
  margin-bottom: 8px;
}
.patient-info-card__avatar {
  align-items: center;
  background: linear-gradient(145deg, var(--el-color-primary-light-3), var(--el-color-primary));
  border-radius: 50%;
  color: #fff;
  display: flex;
  flex-shrink: 0;
  font-size: 18px;
  font-weight: 600;
  height: 40px;
  justify-content: center;
  width: 40px;
}
.patient-info-card__identity {
  flex: 1;
  min-width: 0;
}
.patient-info-card__name-row {
  align-items: baseline;
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 2px;
}
.patient-info-card__name {
  color: var(--el-text-color-primary);
  font-size: 19px;
  font-weight: 600;
  line-height: 1.2;
}
.patient-info-card__demographics {
  color: var(--el-text-color-secondary);
  font-size: 16px;
}
.patient-info-card__tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
.patient-info-card__tags :deep(.el-tag) {
  font-size: 14px;
  height: 24px;
  line-height: 22px;
  padding: 0 8px;
}
.patient-info-card__swap-hint {
  background: var(--el-color-warning-light-9);
  border-radius: 4px;
  color: var(--el-color-warning-dark-2);
  font-size: 16px;
  line-height: 1.35;
  margin-bottom: 6px;
  padding: 4px 8px;
}
.patient-info-card__grid {
  border-top: 1px dashed var(--el-border-color-lighter);
  display: grid;
  gap: 4px 12px;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  padding-top: 8px;
}
.patient-info-card__field {
  align-items: baseline;
  display: flex;
  gap: 4px;
  min-width: 0;
  line-height: 1.45;
}
.patient-info-card__field--span2 {
  grid-column: span 2;
}
.patient-info-card__field--span3 {
  grid-column: span 3;
}
.patient-info-card__label {
  color: var(--el-text-color-secondary);
  flex-shrink: 0;
  font-size: 16px;
}
.patient-info-card__label::after {
  content: '：';
}
.patient-info-card__value {
  color: var(--el-text-color-primary);
  flex: 1;
  font-size: 16px;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.patient-info-card__field--span2 .patient-info-card__value,
.patient-info-card__field--span3 .patient-info-card__value {
  white-space: normal;
}
</style>

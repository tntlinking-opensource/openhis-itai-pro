<script setup lang="ts">
import type {
  EncounterScope,
  PractitionerWorkloadSummaryTotalsDto,
} from '#/api/report/practitioner-workload';

import { computed } from 'vue';

import { IconifyIcon } from '@zxplat/icons';

import { ENCOUNTER_SCOPE_INPATIENT } from '#/api/report/practitioner-workload';
import { fmtReportNumber } from '#/views/report/shared/report-format';

defineOptions({ name: 'PractitionerWorkloadDoctorCard' });

interface Props {
  discountFeatureEnabled?: boolean;
  /** 就诊范围：住院卡片突出结算人次。 */
  encounterScope?: EncounterScope;
  loading?: boolean;
  practitionerName: string;
  summaryTotals: PractitionerWorkloadSummaryTotalsDto;
}

const props = withDefaults(defineProps<Props>(), {
  discountFeatureEnabled: false,
  loading: false,
});

const emit = defineEmits<{
  click: [];
}>();

/**
 * 卡片人次指标：门诊挂号人次；住院用接诊人数（卡片 IF-05 无单医生结算人次，结算看科室层）。
 */
const metrics = computed(() => {
  const rows: Array<{ label: string; value: string }> = [];
  // 住院无挂号口径：展示接诊人数；门诊展示挂号人次
  if (props.encounterScope === ENCOUNTER_SCOPE_INPATIENT) {
    rows.push({
      label: '接诊人数',
      value: String(props.summaryTotals.encounterCountTotal ?? 0),
    });
  } else {
    rows.push({
      label: '挂号人次',
      value: String(
        props.summaryTotals.registrationNetCountTotal ??
          props.summaryTotals.encounterCountTotal ??
          0,
      ),
    });
  }
  // 门诊才展示处方数量；住院无该口径
  if (props.encounterScope !== ENCOUNTER_SCOPE_INPATIENT) {
    rows.push({
      label: '处方数量',
      value: String(props.summaryTotals.prescriptionCountTotal ?? 0),
    });
  }
  rows.push({
    label: '诊疗项目',
    value: String(props.summaryTotals.activityItemCountTotal ?? 0),
  });
  return rows;
});

const showDiscount = computed(() => Boolean(props.discountFeatureEnabled));

const amountMetrics = computed(() => {
  const rows = [
    {
      label: '售价合计',
      value: fmtReportNumber(props.summaryTotals.saleAmountTotal),
      highlight: true,
    },
  ];
  if (showDiscount.value) {
    rows.push({
      label: '优惠合计',
      value: fmtReportNumber(props.summaryTotals.discountAmountTotal),
      highlight: true,
    });
    rows.push({
      label: '实收合计',
      value: fmtReportNumber(props.summaryTotals.actualReceivedAmountTotal),
      highlight: true,
    });
  }
  return rows;
});
</script>

<template>
  <div
    role="button"
    tabindex="0"
    class="practitioner-workload-doctor-card"
    :class="{ 'practitioner-workload-doctor-card--loading': loading }"
    @click="emit('click')"
    @keydown.enter="emit('click')"
  >
    <div class="practitioner-workload-doctor-card__head">
      <div class="practitioner-workload-doctor-card__name">{{ practitionerName }}</div>
      <span class="practitioner-workload-doctor-card__link">
        明细
        <IconifyIcon icon="lucide:chevron-right" class="practitioner-workload-doctor-card__arrow" />
      </span>
    </div>

    <div class="practitioner-workload-doctor-card__metrics">
      <div
        v-for="metric in [...metrics, ...amountMetrics]"
        :key="metric.label"
        class="practitioner-workload-doctor-card__metric"
      >
        <span class="practitioner-workload-doctor-card__metric-label">{{ metric.label }}</span>
        <span
          class="practitioner-workload-doctor-card__metric-value"
          :class="{
            'practitioner-workload-doctor-card__metric-value--highlight': metric.highlight,
          }"
        >
          {{ metric.value }}
        </span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.practitioner-workload-doctor-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 14px 16px 16px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: #fff;
  cursor: pointer;
  transition:
    border-color 0.15s ease,
    box-shadow 0.15s ease;
}

.practitioner-workload-doctor-card:hover {
  border-color: var(--el-color-primary-light-5);
  box-shadow: 0 2px 8px rgb(15 23 42 / 6%);
}

.practitioner-workload-doctor-card:hover .practitioner-workload-doctor-card__link {
  color: var(--el-color-primary);
}

.practitioner-workload-doctor-card--loading {
  opacity: 0.72;
  pointer-events: none;
}

.practitioner-workload-doctor-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.practitioner-workload-doctor-card__name {
  min-width: 0;
  overflow: hidden;
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.practitioner-workload-doctor-card__link {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  gap: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  transition: color 0.15s ease;
}

.practitioner-workload-doctor-card__arrow {
  width: 14px;
  height: 14px;
}

.practitioner-workload-doctor-card__metrics {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 16px;
}

.practitioner-workload-doctor-card__metric {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.practitioner-workload-doctor-card__metric-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.practitioner-workload-doctor-card__metric-value {
  font-size: 16px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.practitioner-workload-doctor-card__metric-value--highlight {
  color: var(--el-color-primary);
}
</style>

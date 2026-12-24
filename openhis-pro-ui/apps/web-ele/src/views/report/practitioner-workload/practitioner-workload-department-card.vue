<!--
  各科室工作量卡片：与医生卡片同底子；展示结算人次/售价/优惠/实收/进价，点击钻取该科医生。
-->
<script setup lang="ts">
import type { PractitionerWorkloadDepartmentSettlementRowDto } from '#/api/report/practitioner-workload';

import { computed } from 'vue';

import { IconifyIcon } from '@zxplat/icons';

import {
  fmtReportNumber,
  fmtReportPurchaseMoney,
} from '#/views/report/shared/report-format';

defineOptions({ name: 'PractitionerWorkloadDepartmentCard' });

interface Props {
  /** 是否可点进医生层（无开立科室 id 时禁用）。 */
  clickable?: boolean;
  /**
   * 是否展示优惠/实收。
   * 仅门诊且已配置有效折扣时由父组件传 true；住院不加优惠列。
   */
  discountFeatureEnabled?: boolean;
  loading?: boolean;
  row: PractitionerWorkloadDepartmentSettlementRowDto;
}

const props = withDefaults(defineProps<Props>(), {
  clickable: true,
  discountFeatureEnabled: false,
  loading: false,
});

const emit = defineEmits<{
  click: [];
}>();

/** 科室名展示；缺名回落「未指定科室」。 */
const departmentName = computed(() => {
  const name = props.row.organizationName?.trim();
  if (name) {
    return name;
  }
  return '未指定科室';
});

/** 已配置有效折扣时展示优惠/实收，便于与费用明细对账。 */
const showDiscount = computed(() => Boolean(props.discountFeatureEnabled));

/** 卡片指标：结算人次 + 售价；有折扣时插优惠/实收；进价殿后。 */
const metrics = computed(() => {
  const rows: Array<{ highlight?: boolean; label: string; value: string }> = [
    {
      label: '结算人次',
      value: String(props.row.settlementPersonTimes ?? 0),
    },
    {
      label: '售价合计',
      value: fmtReportNumber(props.row.saleAmount),
      highlight: true,
    },
  ];
  // 优惠单独成列，禁止只晒售价导致与费用明细对不上
  if (showDiscount.value) {
    rows.push({
      label: '优惠合计',
      value: fmtReportNumber(props.row.discountAmount),
      highlight: true,
    });
    rows.push({
      label: '实收合计',
      value: fmtReportNumber(props.row.actualReceivedAmount),
      highlight: true,
    });
  }
  rows.push({
    label: '进价合计',
    value: fmtReportPurchaseMoney(props.row.purchaseAmount),
    highlight: true,
  });
  return rows;
});

/** 点击：仅可钻取时向外抛。 */
function handleActivate() {
  // 无开立科室不可钻取
  if (!props.clickable || props.loading) {
    return;
  }
  emit('click');
}
</script>

<template>
  <div
    role="button"
    tabindex="0"
    class="practitioner-workload-department-card"
    :class="{
      'practitioner-workload-department-card--loading': loading,
      'practitioner-workload-department-card--disabled': !clickable,
    }"
    @click="handleActivate"
    @keydown.enter="handleActivate"
  >
    <div class="practitioner-workload-department-card__head">
      <div class="practitioner-workload-department-card__name">{{ departmentName }}</div>
      <span v-if="clickable" class="practitioner-workload-department-card__link">
        医生
        <IconifyIcon
          icon="lucide:chevron-right"
          class="practitioner-workload-department-card__arrow"
        />
      </span>
    </div>

    <div class="practitioner-workload-department-card__metrics">
      <div
        v-for="metric in metrics"
        :key="metric.label"
        class="practitioner-workload-department-card__metric"
      >
        <span class="practitioner-workload-department-card__metric-label">{{ metric.label }}</span>
        <span
          class="practitioner-workload-department-card__metric-value"
          :class="{
            'practitioner-workload-department-card__metric-value--highlight': metric.highlight,
          }"
        >
          {{ metric.value }}
        </span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.practitioner-workload-department-card {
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

.practitioner-workload-department-card:hover {
  border-color: var(--el-color-primary-light-5);
  box-shadow: 0 2px 8px rgb(15 23 42 / 6%);
}

.practitioner-workload-department-card:hover .practitioner-workload-department-card__link {
  color: var(--el-color-primary);
}

.practitioner-workload-department-card--loading {
  opacity: 0.72;
  pointer-events: none;
}

.practitioner-workload-department-card--disabled {
  cursor: default;
}

.practitioner-workload-department-card--disabled:hover {
  border-color: var(--el-border-color-lighter);
  box-shadow: none;
}

.practitioner-workload-department-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.practitioner-workload-department-card__name {
  min-width: 0;
  overflow: hidden;
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.practitioner-workload-department-card__link {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  gap: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  transition: color 0.15s ease;
}

.practitioner-workload-department-card__arrow {
  width: 14px;
  height: 14px;
}

.practitioner-workload-department-card__metrics {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 16px;
}

.practitioner-workload-department-card__metric {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.practitioner-workload-department-card__metric-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.practitioner-workload-department-card__metric-value {
  font-size: 16px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.practitioner-workload-department-card__metric-value--highlight {
  color: var(--el-color-primary);
}
</style>

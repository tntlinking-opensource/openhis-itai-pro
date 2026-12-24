<!--
  护士站工作量卡片：与医生站科室卡同底子；展示处置/耗材/售价/进价，点击钻取该站护士。
-->
<script setup lang="ts">
import type { NurseWorkloadStationCardDto } from '#/api/report/nurse-workload';

import { computed } from 'vue';

import { IconifyIcon } from '@zxplat/icons';

import {
  fmtReportNumber,
  fmtReportPurchaseMoney,
} from '#/views/report/shared/report-format';

defineOptions({ name: 'NurseWorkloadStationCard' });

interface Props {
  loading?: boolean;
  row: NurseWorkloadStationCardDto;
}

const props = withDefaults(defineProps<Props>(), {
  loading: false,
});

const emit = defineEmits<{
  click: [];
}>();

/** 护士站名；缺名回落「未指定科室」。 */
const stationName = computed(() => {
  const name = props.row.organizationName?.trim();
  if (name) {
    return name;
  }
  return '未指定科室';
});

/** 卡片指标：处置次数、耗材数量、售价、进价。 */
const metrics = computed(() => [
  {
    label: '处置次数',
    value: String(props.row.executionTotalCount ?? 0),
  },
  {
    label: '耗材数量',
    value: fmtReportNumber(props.row.consumableTotalQuantity, 0),
  },
  {
    label: '售价合计',
    value: fmtReportNumber(props.row.saleAmountTotal),
    highlight: true,
  },
  {
    label: '进价合计',
    value: fmtReportPurchaseMoney(props.row.purchaseAmountTotal),
    highlight: true,
  },
]);

/** 点击钻取该站护士。 */
function handleActivate() {
  if (props.loading) {
    return;
  }
  emit('click');
}
</script>

<template>
  <div
    role="button"
    tabindex="0"
    class="nurse-workload-station-card"
    :class="{ 'nurse-workload-station-card--loading': loading }"
    @click="handleActivate"
    @keydown.enter="handleActivate"
  >
    <div class="nurse-workload-station-card__head">
      <div class="nurse-workload-station-card__name">{{ stationName }}</div>
      <span class="nurse-workload-station-card__link">
        护士
        <IconifyIcon icon="lucide:chevron-right" class="nurse-workload-station-card__arrow" />
      </span>
    </div>
    <div class="nurse-workload-station-card__sub">
      有数据护士 {{ row.nurseCount ?? 0 }} 人
    </div>
    <div class="nurse-workload-station-card__metrics">
      <div
        v-for="metric in metrics"
        :key="metric.label"
        class="nurse-workload-station-card__metric"
      >
        <span class="nurse-workload-station-card__metric-label">{{ metric.label }}</span>
        <span
          class="nurse-workload-station-card__metric-value"
          :class="{
            'nurse-workload-station-card__metric-value--highlight': metric.highlight,
          }"
        >
          {{ metric.value }}
        </span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.nurse-workload-station-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px 16px 16px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: #fff;
  cursor: pointer;
  transition:
    border-color 0.15s ease,
    box-shadow 0.15s ease;
}

.nurse-workload-station-card:hover {
  border-color: var(--el-color-primary-light-5);
  box-shadow: 0 2px 8px rgb(15 23 42 / 6%);
}

.nurse-workload-station-card:hover .nurse-workload-station-card__link {
  color: var(--el-color-primary);
}

.nurse-workload-station-card--loading {
  opacity: 0.72;
  pointer-events: none;
}

.nurse-workload-station-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.nurse-workload-station-card__name {
  min-width: 0;
  overflow: hidden;
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.nurse-workload-station-card__link {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  gap: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  transition: color 0.15s ease;
}

.nurse-workload-station-card__arrow {
  width: 14px;
  height: 14px;
}

.nurse-workload-station-card__sub {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.nurse-workload-station-card__metrics {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 16px;
  padding-top: 10px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.nurse-workload-station-card__metric {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.nurse-workload-station-card__metric-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.nurse-workload-station-card__metric-value {
  font-size: 16px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.nurse-workload-station-card__metric-value--highlight {
  color: var(--el-color-primary);
}
</style>

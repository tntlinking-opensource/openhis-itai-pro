<script setup lang="ts">
import type {
  EncounterScope,
  PractitionerWorkloadSummaryTotalsDto,
} from '#/api/report/practitioner-workload';

import { computed } from 'vue';

import { IconifyIcon } from '@zxplat/icons';

import { ENCOUNTER_SCOPE_INPATIENT } from '#/api/report/practitioner-workload';
import { fmtReportNumber, fmtReportPurchaseMoney } from '#/views/report/shared/report-format';

defineOptions({ name: 'PractitionerWorkloadTotalsBar' });

interface Props {
  doctorCount?: number;
  discountFeatureEnabled?: boolean;
  /** 就诊范围：住院侧重结算人次，隐藏挂号人次。 */
  encounterScope?: EncounterScope;
  /** 各科室总览层未拉医生卡片时隐藏「医生人数」。 */
  hideDoctorCount?: boolean;
  summaryTotals?: PractitionerWorkloadSummaryTotalsDto;
}

const props = withDefaults(defineProps<Props>(), {
  doctorCount: 0,
  discountFeatureEnabled: false,
  hideDoctorCount: false,
  summaryTotals: () => ({}),
});

const totals = computed(() => props.summaryTotals ?? {});

/**
 * 仅门诊且已配置有效折扣时展示优惠/实收。
 * 住院无行级折让，不展示（避免空优惠列）。
 */
const showDiscount = computed(
  () =>
    Boolean(props.discountFeatureEnabled) &&
    props.encounterScope !== ENCOUNTER_SCOPE_INPATIENT,
);

/** 住院不展示挂号人次（对齐住院费用明细看结算人次）。 */
const showRegistration = computed(
  () => props.encounterScope !== ENCOUNTER_SCOPE_INPATIENT,
);

/** 住院无门诊处方口径，不展示处方数量。 */
const showPrescription = computed(
  () => props.encounterScope !== ENCOUNTER_SCOPE_INPATIENT,
);
</script>

<template>
  <div class="practitioner-workload-stats">
    <div class="practitioner-workload-stats__row">
      <div
        v-if="!hideDoctorCount"
        class="practitioner-workload-stats__card practitioner-workload-stats__card--doctor"
      >
        <span class="practitioner-workload-stats__icon">
          <IconifyIcon icon="lucide:users" />
        </span>
        <div class="practitioner-workload-stats__content">
          <span class="practitioner-workload-stats__label">医生人数</span>
          <span class="practitioner-workload-stats__value">{{ doctorCount }}</span>
        </div>
      </div>

      <div
        v-if="showRegistration"
        class="practitioner-workload-stats__card practitioner-workload-stats__card--encounter"
      >
        <span class="practitioner-workload-stats__icon">
          <IconifyIcon icon="lucide:user-check" />
        </span>
        <div class="practitioner-workload-stats__content">
          <span class="practitioner-workload-stats__label">挂号人次</span>
          <span class="practitioner-workload-stats__value">{{
            totals.registrationNetCountTotal ?? totals.encounterCountTotal ?? 0
          }}</span>
        </div>
      </div>

      <div class="practitioner-workload-stats__card practitioner-workload-stats__card--encounter">
        <span class="practitioner-workload-stats__icon">
          <IconifyIcon icon="lucide:badge-check" />
        </span>
        <div class="practitioner-workload-stats__content">
          <span class="practitioner-workload-stats__label">结算人次</span>
          <span class="practitioner-workload-stats__value">{{
            totals.settlementPersonTimesTotal ?? 0
          }}</span>
        </div>
      </div>

      <div class="practitioner-workload-stats__card practitioner-workload-stats__card--amount">
        <span class="practitioner-workload-stats__icon">
          <IconifyIcon icon="lucide:banknote" />
        </span>
        <div class="practitioner-workload-stats__content">
          <span class="practitioner-workload-stats__label">售价合计</span>
          <span
            class="practitioner-workload-stats__value practitioner-workload-stats__value--amount"
          >
            {{ fmtReportNumber(totals.saleAmountTotal) }}
          </span>
        </div>
      </div>

      <div class="practitioner-workload-stats__card practitioner-workload-stats__card--amount">
        <span class="practitioner-workload-stats__icon">
          <IconifyIcon icon="lucide:pill" />
        </span>
        <div class="practitioner-workload-stats__content">
          <span class="practitioner-workload-stats__label">药品合计</span>
          <span
            class="practitioner-workload-stats__value practitioner-workload-stats__value--amount"
          >
            {{ fmtReportNumber(totals.medicationSaleTotal) }}
          </span>
        </div>
      </div>

      <div
        v-if="showDiscount"
        class="practitioner-workload-stats__card practitioner-workload-stats__card--amount"
      >
        <span class="practitioner-workload-stats__icon">
          <IconifyIcon icon="lucide:percent" />
        </span>
        <div class="practitioner-workload-stats__content">
          <span class="practitioner-workload-stats__label">优惠合计</span>
          <span
            class="practitioner-workload-stats__value practitioner-workload-stats__value--amount"
          >
            {{ fmtReportNumber(totals.discountAmountTotal) }}
          </span>
        </div>
      </div>

      <div
        v-if="showDiscount"
        class="practitioner-workload-stats__card practitioner-workload-stats__card--amount"
      >
        <span class="practitioner-workload-stats__icon">
          <IconifyIcon icon="lucide:wallet" />
        </span>
        <div class="practitioner-workload-stats__content">
          <span class="practitioner-workload-stats__label">实收合计</span>
          <span
            class="practitioner-workload-stats__value practitioner-workload-stats__value--amount"
          >
            {{ fmtReportNumber(totals.actualReceivedAmountTotal) }}
          </span>
        </div>
      </div>

      <!-- 与金额卡同一网格流排布，填满上行空位，避免进价单独掉到下一行 -->
      <div class="practitioner-workload-stats__card practitioner-workload-stats__card--activity">
        <span class="practitioner-workload-stats__icon">
          <IconifyIcon icon="lucide:activity" />
        </span>
        <div class="practitioner-workload-stats__content">
          <span class="practitioner-workload-stats__label">诊疗项目</span>
          <span class="practitioner-workload-stats__value">{{
            totals.activityItemCountTotal ?? 0
          }}</span>
        </div>
      </div>

      <div
        v-if="showPrescription"
        class="practitioner-workload-stats__card practitioner-workload-stats__card--prescription"
      >
        <span class="practitioner-workload-stats__icon">
          <IconifyIcon icon="lucide:file-text" />
        </span>
        <div class="practitioner-workload-stats__content">
          <span class="practitioner-workload-stats__label">处方数量</span>
          <span class="practitioner-workload-stats__value">{{
            totals.prescriptionCountTotal ?? 0
          }}</span>
        </div>
      </div>

      <div
        class="practitioner-workload-stats__card practitioner-workload-stats__card--amount-total"
      >
        <span class="practitioner-workload-stats__icon">
          <IconifyIcon icon="lucide:wallet" />
        </span>
        <div class="practitioner-workload-stats__content">
          <span class="practitioner-workload-stats__label">进价合计</span>
          <span
            class="practitioner-workload-stats__value practitioner-workload-stats__value--amount-total"
          >
            {{ fmtReportPurchaseMoney(totals.purchaseAmountTotal) }}
          </span>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.practitioner-workload-stats {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.practitioner-workload-stats__row {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.practitioner-workload-stats__card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 10px;
  background: #fff;
}

.practitioner-workload-stats__icon {
  display: flex;
  width: 36px;
  height: 36px;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  border-radius: 8px;
  font-size: 18px;
}

.practitioner-workload-stats__card--doctor .practitioner-workload-stats__icon {
  background: linear-gradient(135deg, #bfdbfe 0%, #93c5fd 100%);
  color: #1d4ed8;
}

.practitioner-workload-stats__card--encounter .practitioner-workload-stats__icon {
  background: linear-gradient(135deg, #a7f3d0 0%, #6ee7b7 100%);
  color: #047857;
}

.practitioner-workload-stats__card--prescription .practitioner-workload-stats__icon {
  background: linear-gradient(135deg, #fde68a 0%, #fcd34d 100%);
  color: #b45309;
}

.practitioner-workload-stats__card--activity .practitioner-workload-stats__icon {
  background: linear-gradient(135deg, #bfdbfe 0%, #93c5fd 100%);
  color: #1d4ed8;
}

.practitioner-workload-stats__card--amount .practitioner-workload-stats__icon,
.practitioner-workload-stats__card--amount-total .practitioner-workload-stats__icon {
  background: linear-gradient(135deg, #e9d5ff 0%, #d8b4fe 100%);
  color: #7e22ce;
}

.practitioner-workload-stats__card--amount-total {
  border-color: var(--el-color-primary-light-7);
  background: var(--el-color-primary-light-9);
}

.practitioner-workload-stats__content {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 4px;
}

.practitioner-workload-stats__label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.practitioner-workload-stats__value {
  font-size: 20px;
  font-weight: 700;
  line-height: 1.2;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
}

.practitioner-workload-stats__value--amount,
.practitioner-workload-stats__value--amount-total {
  font-size: 18px;
}

.practitioner-workload-stats__value--amount-total {
  color: var(--el-color-primary);
}
</style>

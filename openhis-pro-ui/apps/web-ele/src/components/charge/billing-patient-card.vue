<script setup lang="ts">
import type {
  BillingPatientCardPatient,
  BillingPatientFeeTone,
} from './billing-patient-card.types';

import { computed } from 'vue';

import { ElTag } from 'element-plus';

import InsutypeCashierTag from '#/chs/components/insutype-cashier-tag.vue';

import './billing-patient-card.css';

defineOptions({ name: 'BillingPatientCard' });

const props = withDefaults(
  defineProps<{
    patient: BillingPatientCardPatient;
    selected?: boolean;
  }>(),
  {
    selected: false,
  },
);

const emit = defineEmits<{
  select: [patient: BillingPatientCardPatient];
}>();

const isInpatient = computed(() => props.patient.visitType === 'inpatient');

const showChargeStatus = computed(() =>
  Boolean(props.patient.chargeStatusCode ?? props.patient.chargeStatus),
);

/** 待处理态（待收费 / 待退费）；已结为 settled */
const isPendingChargeLike = computed(() => {
  const code = props.patient.chargeStatusCode;
  return code === 'PLANNED' || code === 'REFUNDING';
});

const kindBadgeTagType = computed(() => (props.patient.kindBadge === '团' ? 'primary' : 'info'));

/** 性别·年龄一行 */
const genderAgeText = computed(() => {
  const gender = String(props.patient.gender ?? '').trim() || '—';
  const age =
    String(props.patient.ageText ?? '').trim() ||
    (props.patient.age != null ? `${props.patient.age}岁` : '—');
  return `${gender} · ${age}`;
});

/**
 * 次要信息：业务号 / 科室 / 医生（有则拼；时间挪到费用性质行）。
 */
const metaLineText = computed(() => {
  const parts: string[] = [];
  const busNo = String(props.patient.encounterBusNo ?? '').trim();
  if (busNo) {
    parts.push(busNo);
  }
  const inpatientNo = String(props.patient.inpatientNo ?? '').trim();
  if (inpatientNo && inpatientNo !== busNo) {
    parts.push(isInpatient.value ? `住院号 ${inpatientNo}` : inpatientNo);
  }
  const dept = String(props.patient.visitDepartment ?? '').trim();
  if (dept && dept !== '—') {
    parts.push(dept);
  }
  const doctor = String(props.patient.doctorName ?? '').trim();
  if (doctor) {
    parts.push(doctor);
  }
  return parts.join(' · ');
});

/** 就诊/入院时间：与费用性质同一行右端 */
const visitTimeText = computed(() => {
  const raw = String(props.patient.visitTime ?? '').trim();
  return raw && raw !== '—' ? raw : '';
});

const feeLines = computed(() => props.patient.feeLines ?? []);

const feeNatureText = computed(
  () => String(props.patient.insuranceType ?? '').trim() || '',
);

/** 费用性质行：有性质/险种/时间任一即展示；时间与性质两端布局 */
const showFeeNatureRow = computed(() =>
  Boolean(feeNatureText.value || props.patient.insutype || visitTimeText.value),
);

const showAccountBalance = computed(() => Boolean(props.patient.accountBalanceSummary));

/** 费用行金额色 class */
function feeToneClass(tone: BillingPatientFeeTone | undefined) {
  if (tone === 'pending') {
    return 'is-pending';
  }
  if (tone === 'refund') {
    return 'is-refund';
  }
  if (tone === 'settled') {
    return 'is-settled';
  }
  return 'is-muted';
}

/** 点击行选中患者 */
const handleClick = () => {
  emit('select', props.patient);
};
</script>

<template>
  <div
    class="billing-patient-card"
    :class="{ 'is-selected': selected }"
    role="button"
    tabindex="0"
    @click="handleClick"
    @keydown.enter.prevent="handleClick"
  >
    <!--
      两行网格：上行 姓名/状态 ↔ 待收|已收 label；
      下行 科室医生 ↔ 金额。费用状态仍在姓名行，不动。
    -->
    <div class="billing-patient-card__body">
      <div class="billing-patient-card__name-line">
        <ElTag
          v-if="patient.kindBadge"
          :type="kindBadgeTagType"
          effect="plain"
          class="!px-1 !text-[13px] !font-semibold !leading-5"
        >
          {{ patient.kindBadge }}
        </ElTag>
        <span class="billing-patient-card__name">{{ patient.patientName }}</span>
        <span class="billing-patient-card__ga">{{ genderAgeText }}</span>
        <span
          v-if="showChargeStatus"
          class="billing-patient-card__status"
          :class="{ 'is-settled': !isPendingChargeLike }"
        >
          {{ patient.chargeStatus }}
        </span>
      </div>

      <div
        v-if="feeLines.length > 0"
        class="billing-patient-card__amt"
      >
        <div
          v-for="(line, index) in feeLines"
          :key="`${line.label}-${index}`"
          class="billing-patient-card__fee"
        >
          <span class="billing-patient-card__fee-lab">{{ line.label }}</span>
          <span class="billing-patient-card__fee-amt" :class="feeToneClass(line.tone)">
            {{ line.amountText }}
          </span>
        </div>
      </div>
      <div
        v-else-if="showAccountBalance"
        class="billing-patient-card__amt"
      >
        <div class="billing-patient-card__balance">
          <span class="billing-patient-card__balance-lab">账户余额</span>
          <span
            class="billing-patient-card__balance-val"
            :class="{ 'is-low': patient.lowBalanceWarning }"
          >
            {{ patient.accountBalanceSummary }}
          </span>
          <span v-if="patient.accountBalanceSub" class="billing-patient-card__balance-sub">
            {{ patient.accountBalanceSub }}
          </span>
        </div>
      </div>

      <div
        v-if="metaLineText"
        class="billing-patient-card__meta"
        :title="metaLineText"
      >
        {{ metaLineText }}
      </div>
      <div v-else class="billing-patient-card__meta billing-patient-card__meta--empty" />
    </div>

    <!-- 通栏：费用性质左、时间右 -->
    <div v-if="showFeeNatureRow" class="billing-patient-card__ins">
      <div class="billing-patient-card__ins-left">
        <span class="billing-patient-card__ins-nature">
          {{ feeNatureText || '—' }}
        </span>
        <InsutypeCashierTag :insutype="patient.insutype" />
      </div>
      <span
        v-if="visitTimeText"
        class="billing-patient-card__ins-time"
        :title="visitTimeText"
      >
        {{ visitTimeText }}
      </span>
    </div>
  </div>
</template>

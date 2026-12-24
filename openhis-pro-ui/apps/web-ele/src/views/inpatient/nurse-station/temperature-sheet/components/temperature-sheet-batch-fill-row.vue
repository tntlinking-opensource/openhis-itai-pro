<script setup lang="ts">
import type { TemperatureSheetBatchFillRowDraft } from '../services/temperature-sheet-batch-fill';
import type { TemperatureSheetSpecialEventOption } from '../services/temperature-sheet-special-events';

import {
  TEMPERATURE_SHEET_EXTRA_INPUT_LABELS,
  TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES,
  TEMPERATURE_SHEET_SHOW_ALLERGY_DRUG_INPUT,
  TEMPERATURE_SHEET_SHOW_DRAINAGE_INPUT,
  TEMPERATURE_SHEET_SHOW_OTHER_INPUT,
  TEMPERATURE_SHEET_SHOW_OUTPUT_INPUT,
  TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT,
  TEMPERATURE_SHEET_SHOW_REMARK_INPUT,
  TEMPERATURE_SHEET_SHOW_URINE_VOL_INPUT,
  TEMPERATURE_SHEET_SHOW_WAIST_INPUT,
} from '#/views/inpatient/nurse-station/temperature-sheet/temperature-sheet-footer.config';

import { computed } from 'vue';

import { isBloodPressureInputDisabled } from '../services/map-nurse-station-temperature-sheet';
import TemperatureSheetFillSlotSpecial from './temperature-sheet-fill-slot-special.vue';

defineOptions({
  name: 'TemperatureSheetBatchFillRow',
});

const props = defineProps<{
  admissionDay: boolean;
  admissionHint: string;
  beforeAdmission: boolean;
  dailyFourLabel: string;
  dailyFourTitle: string;
  index: number;
  persisted: boolean;
  row: TemperatureSheetBatchFillRowDraft;
  specialEventSelectOptions: TemperatureSheetSpecialEventOption[];
}>();

const emit = defineEmits<{
  openSingle: [row: TemperatureSheetBatchFillRowDraft];
}>();

/** 日四短标签拆成多个徽标 */
const dailyFourTags = computed(() =>
  props.dailyFourLabel
    .split(/[·、]/)
    .map((item) => item.trim())
    .filter(Boolean),
);

/** 血压是否因当日其它槽已填而禁用 */
function isBloodPressureDisabled(): boolean {
  return isBloodPressureInputDisabled(props.row.slotRow, props.row.dayRows);
}

/** 姓名格悬停提示 */
function resolveNameCellTitle(): string {
  const parts = ['打开单人录入'];
  if (props.dailyFourTitle) {
    parts.push(props.dailyFourTitle);
  }
  if (props.admissionHint) {
    parts.push(props.admissionHint);
  }
  if (props.row.loadError) {
    parts.push(props.row.loadError);
  }
  return parts.join('；');
}
</script>

<template>
  <div
    class="batch-row"
    :class="{
      'is-persisted': persisted && !beforeAdmission,
      'is-load-error': Boolean(row.loadError),
      'is-before-admission': beforeAdmission,
      'is-daily-four': row.dailyFourReasons.length > 0,
    }"
  >
    <div class="batch-vital-row" :class="{ 'has-oxygen-pct': TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT }">
      <button
        class="batch-bed-cell batch-patient-link"
        title="打开单人录入"
        type="button"
        @click="emit('openSingle', row)"
      >
        {{ row.bedNo }}
      </button>
      <button
        class="batch-name-cell batch-patient-link"
        :title="resolveNameCellTitle()"
        type="button"
        @click="emit('openSingle', row)"
      >
        <span class="batch-name-line">
          <span class="batch-name">{{ row.name }}</span>
          <span v-if="row.gender" class="batch-gender">{{ row.gender }}</span>
        </span>
        <span
          v-if="dailyFourTags.length > 0 || beforeAdmission || row.loadError"
          class="batch-patient-tags"
        >
          <span
            v-for="tag in dailyFourTags"
            :key="tag"
            class="batch-daily-four-tag"
          >
            {{ tag }}
          </span>
          <span v-if="beforeAdmission" class="batch-admission-tag">早于入院</span>
          <span v-if="row.loadError" class="batch-load-error-tag">{{ row.loadError }}</span>
        </span>
      </button>
      <div class="nav-cell" :data-nav-col="0" :data-nav-row="index">
        <ElInput v-model="row.slotRow.temp" :disabled="beforeAdmission" placeholder="体温">
          <template #suffix>℃</template>
        </ElInput>
      </div>
      <div class="nav-cell" :data-nav-col="1" :data-nav-row="index">
        <ElInput v-model="row.slotRow.pulse" :disabled="beforeAdmission" placeholder="脉搏">
          <template #suffix>次/分</template>
        </ElInput>
      </div>
      <div class="nav-cell" :data-nav-col="2" :data-nav-row="index">
        <ElInput
          v-model="row.slotRow.respiratory"
          :disabled="beforeAdmission"
          placeholder="呼吸"
        >
          <template #suffix>次/分</template>
        </ElInput>
      </div>
      <div
        v-if="TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT"
        class="nav-cell"
        :data-nav-col="3"
        :data-nav-row="index"
      >
        <ElInput
          v-model="row.slotRow.oxygenPercent"
          :disabled="beforeAdmission"
          placeholder="摄氧"
        >
          <template #suffix>%</template>
        </ElInput>
      </div>
      <div
        class="nav-cell"
        :data-nav-col="TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT ? 4 : 3"
        :data-nav-row="index"
      >
        <ElInput
          v-model="row.slotRow.systolic"
          :disabled="isBloodPressureDisabled() || beforeAdmission"
          placeholder="收缩压"
        >
          <template #suffix>mmHg</template>
        </ElInput>
      </div>
      <div
        class="nav-cell"
        :data-nav-col="TEMPERATURE_SHEET_SHOW_OXYGEN_PCT_INPUT ? 5 : 4"
        :data-nav-row="index"
      >
        <ElInput
          v-model="row.slotRow.diastolic"
          :disabled="isBloodPressureDisabled() || beforeAdmission"
          placeholder="舒张压"
        >
          <template #suffix>mmHg</template>
        </ElInput>
      </div>
      <div class="batch-vital-special-wrap">
        <TemperatureSheetFillSlotSpecial
          :disabled="beforeAdmission"
          :row="row.slotRow"
          :special-event-select-options="specialEventSelectOptions"
        />
        <span
          v-if="admissionHint"
          class="batch-admission-hint"
          :title="admissionHint"
        >
          {{ admissionHint }}
        </span>
      </div>
    </div>

    <div class="batch-extra-row">
      <span class="batch-extra-bed-spacer" aria-hidden="true"></span>
      <span class="batch-extra-name-spacer" aria-hidden="true"></span>
      <div class="batch-extra-item">
        <span class="batch-extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.weight }}</span>
        <ElInput
          v-model="row.extraRecord.weight"
          :disabled="beforeAdmission"
          :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.weight"
          size="small"
        >
          <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.weight" #suffix>
            {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.weight }}
          </template>
        </ElInput>
      </div>
      <div v-if="!admissionDay" class="batch-extra-item">
        <span class="batch-extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.urineCount }}</span>
        <ElInput
          v-model="row.extraRecord.urineCount"
          :disabled="beforeAdmission"
          :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.urineCount"
          size="small"
        >
          <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.urineCount" #suffix>
            {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.urineCount }}
          </template>
        </ElInput>
      </div>
      <div v-if="TEMPERATURE_SHEET_SHOW_WAIST_INPUT" class="batch-extra-item">
        <span class="batch-extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.waist }}</span>
        <ElInput
          v-model="row.extraRecord.abdominalCircumference"
          :disabled="beforeAdmission"
          :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.waist"
          size="small"
        >
          <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.waist" #suffix>
            {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.waist }}
          </template>
        </ElInput>
      </div>
      <div v-if="!admissionDay" class="batch-extra-item">
        <span class="batch-extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.stoolCount }}</span>
        <ElInput
          v-model="row.extraRecord.stoolCount"
          :disabled="beforeAdmission"
          :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.stoolCount"
          size="small"
        >
          <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.stoolCount" #suffix>
            {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.stoolCount }}
          </template>
        </ElInput>
      </div>
      <div class="batch-extra-item">
        <span class="batch-extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.height }}</span>
        <ElInput
          v-model="row.extraRecord.height"
          :disabled="beforeAdmission"
          :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.height"
          size="small"
        >
          <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.height" #suffix>
            {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.height }}
          </template>
        </ElInput>
      </div>
      <div v-if="!admissionDay" class="batch-extra-item">
        <span class="batch-extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.intake }}</span>
        <ElInput
          v-model="row.extraRecord.intake"
          :disabled="beforeAdmission"
          :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.intake"
          size="small"
        >
          <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.intake" #suffix>
            {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.intake }}
          </template>
        </ElInput>
      </div>
      <div v-if="!admissionDay && TEMPERATURE_SHEET_SHOW_OUTPUT_INPUT" class="batch-extra-item">
        <span class="batch-extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.output }}</span>
        <ElInput
          v-model="row.extraRecord.output"
          :disabled="beforeAdmission"
          :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.output"
          size="small"
        >
          <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.output" #suffix>
            {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.output }}
          </template>
        </ElInput>
      </div>
      <div v-if="!admissionDay && TEMPERATURE_SHEET_SHOW_URINE_VOL_INPUT" class="batch-extra-item">
        <span class="batch-extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.urine }}</span>
        <ElInput
          v-model="row.extraRecord.urine"
          :disabled="beforeAdmission"
          :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.urine"
          size="small"
        >
          <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.urine" #suffix>
            {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.urine }}
          </template>
        </ElInput>
      </div>
      <div v-if="!admissionDay && TEMPERATURE_SHEET_SHOW_DRAINAGE_INPUT" class="batch-extra-item">
        <span class="batch-extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.drainage }}</span>
        <ElInput
          v-model="row.extraRecord.drainage"
          :disabled="beforeAdmission"
          :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.drainage"
          size="small"
        >
          <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.drainage" #suffix>
            {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.drainage }}
          </template>
        </ElInput>
      </div>
      <div v-if="TEMPERATURE_SHEET_SHOW_ALLERGY_DRUG_INPUT" class="batch-extra-item">
        <span class="batch-extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.allergyDrug }}</span>
        <ElInput
          v-model="row.extraRecord.allergyDrug"
          :disabled="beforeAdmission"
          :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.allergyDrug"
          size="small"
        />
      </div>
      <div v-if="TEMPERATURE_SHEET_SHOW_OTHER_INPUT" class="batch-extra-item">
        <span class="batch-extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.other }}</span>
        <ElInput
          v-model="row.extraRecord.other"
          :disabled="beforeAdmission"
          :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.other"
          size="small"
        >
          <template v-if="TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.other" #suffix>
            {{ TEMPERATURE_SHEET_EXTRA_INPUT_SUFFIXES.other }}
          </template>
        </ElInput>
      </div>
      <div v-if="TEMPERATURE_SHEET_SHOW_REMARK_INPUT" class="batch-extra-item">
        <span class="batch-extra-label">{{ TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.remark }}</span>
        <ElInput
          v-model="row.extraRecord.remark"
          :disabled="beforeAdmission"
          :placeholder="TEMPERATURE_SHEET_EXTRA_INPUT_LABELS.remark"
          size="small"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.batch-row {
  /* 离屏行跳过绘制，滚动更顺 */
  content-visibility: auto;
  contain-intrinsic-size: auto 122px;
  box-sizing: border-box;
  height: 100%;
  padding: 6px 10px;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  background: #f5f7fa;
  box-shadow: 0 1px 2px rgb(15 23 42 / 4%);
  display: flex;
  flex-direction: column;
  justify-content: flex-start;
  gap: 2px;
  overflow: hidden;
}
.batch-row.is-persisted {
  border-color: #86efac;
  background: #e8f8ee;
}
.batch-row.is-load-error {
  border-color: #fca5a5;
  background: #fee8e8;
}
.batch-row.is-before-admission {
  border-color: #fdba74;
  background: #fff1e0;
}
.batch-row.is-daily-four:not(.is-before-admission):not(.is-persisted) {
  border-color: #facc15;
  background: #fef6d0;
}

/* 与补充行同一套列宽，保证体温/体重等上下对齐 */
.batch-vital-row {
  display: grid;
  grid-template-columns: 72px 148px repeat(5, 160px) minmax(0, 1fr);
  gap: 8px;
  align-items: start;
}
.batch-vital-row.has-oxygen-pct {
  grid-template-columns: 72px 148px repeat(6, 160px) minmax(0, 1fr);
}
.batch-vital-special-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  min-height: 32px;
}
.batch-vital-special-wrap :deep(.fill-row-special) {
  flex: 0 1 auto;
  min-width: 0;
}
.batch-admission-hint {
  flex: 1 1 140px;
  min-width: 0;
  margin: 0;
  padding: 4px 8px;
  border: 1px solid #fdba74;
  border-radius: 4px;
  background: #fff7ed;
  color: #c2410c;
  font-size: 12px;
  font-weight: 600;
  line-height: 1.35;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.batch-patient-link {
  margin: 0;
  padding: 0;
  border: none;
  background: transparent;
  font: inherit;
  cursor: pointer;
  text-align: inherit;
}
.batch-bed-cell {
  padding-top: 6px;
  text-align: center;
  font-weight: 700;
  font-size: 14px;
  color: #000;
}
.batch-bed-cell:hover {
  color: #000;
}
.batch-name-cell {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 3px;
  min-width: 0;
  padding-top: 2px;
  overflow: hidden;
  text-align: left;
}
.batch-name-line {
  display: flex;
  flex-wrap: nowrap;
  align-items: baseline;
  gap: 4px;
  max-width: 100%;
  min-width: 0;
  line-height: 1.25;
}
.batch-name {
  flex: 0 1 auto;
  min-width: 0;
  font-weight: 700;
  font-size: 16px;
  color: #000;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.batch-name-cell:hover .batch-name {
  text-decoration: underline;
  text-underline-offset: 2px;
  color: #000;
}
.batch-gender {
  flex-shrink: 0;
  font-size: 12px;
  font-weight: 400;
  color: #334155;
}
.batch-patient-tags {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  gap: 4px;
  max-width: 100%;
  min-width: 0;
  overflow: hidden;
}
.batch-daily-four-tag,
.batch-admission-tag,
.batch-load-error-tag {
  flex-shrink: 0;
  padding: 0 4px;
  border-radius: 3px;
  font-size: 11px;
  font-weight: 600;
  line-height: 16px;
  white-space: nowrap;
}
.batch-daily-four-tag {
  background: #fef3c7;
  color: #b45309;
}
.batch-admission-tag {
  background: #ffedd5;
  color: #c2410c;
}
.batch-load-error-tag {
  background: #fee2e2;
  color: #b91c1c;
}
.batch-vital-row .nav-cell {
  min-height: 32px;
  display: flex;
  align-items: center;
}
.batch-vital-row .nav-cell :deep(.el-input) {
  width: 100%;
}
.batch-vital-row .nav-cell :deep(.el-input__suffix) {
  color: #475569;
  font-size: 11px;
}
.batch-row :deep(.el-input__wrapper) {
  box-shadow: 0 0 0 1px #64748b inset;
  transition: box-shadow 0.12s ease, background-color 0.12s ease;
}
.batch-row :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px #334155 inset;
}
.batch-row :deep(.el-input__wrapper.is-focus) {
  background: #eff6ff;
  box-shadow:
    0 0 0 2px var(--el-color-primary) inset,
    0 0 0 3px rgb(37 99 235 / 22%);
}
.batch-row :deep(.el-select__wrapper) {
  box-shadow: 0 0 0 1px #64748b inset;
  transition: box-shadow 0.12s ease, background-color 0.12s ease;
}
.batch-row :deep(.el-select__wrapper.is-focused),
.batch-row :deep(.el-select__wrapper.is-hovering:not(.is-focused):hover) {
  box-shadow: 0 0 0 1px #334155 inset;
}
.batch-row :deep(.el-select__wrapper.is-focused) {
  background: #eff6ff;
  box-shadow:
    0 0 0 2px var(--el-color-primary) inset,
    0 0 0 3px rgb(37 99 235 / 22%);
}
.batch-row :deep(.el-input__inner::placeholder),
.batch-row :deep(input::placeholder) {
  color: #64748b;
  opacity: 1;
}
.batch-extra-row {
  display: flex;
  flex-wrap: wrap;
  align-items: end;
  gap: 8px;
  margin-top: 0;
  min-width: 0;
}
.batch-extra-bed-spacer {
  flex: 0 0 72px;
  width: 72px;
}
.batch-extra-name-spacer {
  flex: 0 0 148px;
  width: 148px;
}
.batch-extra-item {
  display: flex;
  flex: 0 0 112px;
  flex-direction: column;
  gap: 1px;
  width: 112px;
  min-width: 0;
}
.batch-extra-label {
  font-size: 12px;
  font-weight: 600;
  color: #475569;
  line-height: 1.15;
}
.batch-extra-item :deep(.el-input--small .el-input__wrapper) {
  min-height: 26px;
  padding-top: 0;
  padding-bottom: 0;
}
</style>

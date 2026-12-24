<script setup lang="ts">
import type { DateRangeQuickSpec } from '#/utils/format/date-range-quick';

import type { PatientItemDto } from '../services';

import { computed, ref } from 'vue';

import type { PatientIdentitySource } from '../services/register-patient-identity.service';

import { CreditCard, Postcard, Grid, Avatar } from '@element-plus/icons-vue';
import { ElButton, ElDatePicker, ElIcon } from 'element-plus';

import SelectTable from '#/components/select-table.vue';
import { buildDefaultDateRangeShortcuts } from '#/utils/format/date-picker-shortcuts';
import { getDateRangeQuick } from '#/utils/format/date-range-quick';
import { IDENTITY_CARD_READER_ENABLED } from '#/views/outpatient/charge/register/constants/identity-card-reader.config';

defineOptions({
  name: 'RegisterTopToolbar',
});

type IdentitySourceKey = PatientIdentitySource;

interface Props {
  cardReadDisabled?: Partial<Record<IdentitySourceKey, boolean>>;
  cardReadLoading?: Partial<Record<IdentitySourceKey, boolean>>;
  dateRange?: [string, string];
  patientSelectColumns: Array<{ label: string; prop: string; width?: number }>;
  queryPatientOptions: (params: {
    keyword?: string;
    pageNo?: number;
    pageSize?: number;
  }) => Promise<{ content: PatientItemDto[]; totalElements: number }>;
  selectedPatientId: string;
  selectedPatientLabel: string;
  /** 是否展示日期筛选（历史区已独立时可关闭） */
  showDateFilter?: boolean;
  /**
   * bar/inline：旧顶栏；
   * patient：患者区检索行（仅搜索+清空）；
   * identity：患者标题右侧读卡/扫码（对齐参考图描边主色按钮）
   */
  variant?: 'bar' | 'identity' | 'inline' | 'patient';
}

const props = withDefaults(defineProps<Props>(), {
  cardReadDisabled: () => ({}),
  cardReadLoading: () => ({}),
  dateRange: undefined,
  showDateFilter: false,
  variant: 'inline',
});

const emit = defineEmits<{
  clear: [];
  dateRangeChange: [[string, string]];
  patientChange: [value: string | string[]];
  readIdentity: [source: IdentitySourceKey];
}>();

const selectedPatientIdModel = defineModel<string>('selectedPatientId', { required: true });

const activeQuick = ref<'calendar-day' | 'calendar-month' | 'calendar-week'>('calendar-day');

/** 区间查询：展开面板默认快捷时间范围 */
const dateRangeShortcuts = buildDefaultDateRangeShortcuts();

/** 顶栏日期快捷选择 */
function applyDateRangeQuick(spec: DateRangeQuickSpec) {
  activeQuick.value = spec.strategy;
  const range = getDateRangeQuick(spec) as [string, string];
  emit('dateRangeChange', range);
}

/** 日期范围手动变更 */
function handleDateRangeChange(value: [string, string] | null) {
  if (!value) {
    return;
  }
  activeQuick.value = 'calendar-day';
  emit('dateRangeChange', value);
}

/** 读卡/扫码按钮是否禁用 */
function isReadDisabled(source: IdentitySourceKey): boolean {
  return Boolean(props.cardReadDisabled?.[source]);
}

/** 读卡/扫码按钮是否加载中 */
function isReadLoading(source: IdentitySourceKey): boolean {
  return Boolean(props.cardReadLoading?.[source]);
}

/** 标题行：读取医保卡 / 读身份证 / 扫码 / 扫脸（描边主色+图标；院点可关读身份证） */
const identityActions = computed(() => {
  const all = [
    { key: 'yb-card' as const, label: '读取医保卡', icon: CreditCard },
    { key: 'id' as const, label: '读身份证', icon: Postcard },
    { key: 'yb-ec' as const, label: '扫码', icon: Grid },
    { key: 'yb-face' as const, label: '扫脸', icon: Avatar },
  ];
  if (IDENTITY_CARD_READER_ENABLED) {
    return all;
  }
  return all.filter((item) => item.key !== 'id');
});

/** 旧顶栏仍用短文案分段按钮（院点可关读身份证） */
const identityButtons = computed(() => {
  const all = [
    { key: 'yb-card' as const, label: '医保卡' },
    { key: 'id' as const, label: '身份证' },
    { key: 'yb-ec' as const, label: '医保码' },
    { key: 'yb-face' as const, label: '扫脸' },
  ];
  if (IDENTITY_CARD_READER_ENABLED) {
    return all;
  }
  return all.filter((item) => item.key !== 'id');
});
</script>

<template>
  <!-- 患者标题右侧：参考图描边主色读卡/扫码 -->
  <div
    v-if="variant === 'identity'"
    class="register-identity-actions"
    role="group"
    aria-label="读卡扫码"
  >
    <ElButton
      v-for="item in identityActions"
      :key="item.key"
      class="register-identity-actions__btn"
      type="primary"
      plain
      :loading="isReadLoading(item.key)"
      :disabled="isReadDisabled(item.key)"
      @click="emit('readIdentity', item.key)"
    >
      <ElIcon class="register-identity-actions__icon" :size="16">
        <component :is="item.icon" />
      </ElIcon>
      <span>{{ item.label }}</span>
    </ElButton>
  </div>

  <!-- 患者区检索行：仅搜索 + 清空 -->
  <div v-else-if="variant === 'patient'" class="register-top-bar register-top-bar--patient shrink-0">
    <div class="register-top-bar__search-wrap">
      <SelectTable
        v-model="selectedPatientIdModel"
        class="register-top-bar__search"
        placeholder="输入姓名/手机号/身份证号检索历史患者…"
        :columns="patientSelectColumns"
        :remote-method="queryPatientOptions"
        value-key="patientId"
        label-key="name"
        :selected-label="selectedPatientLabel"
        @change="(value) => emit('patientChange', value)"
      />
    </div>
    <div class="register-top-bar__actions">
      <ElButton class="register-top-bar__clear" @click="emit('clear')">清空</ElButton>
    </div>
  </div>

  <div
    v-else
    class="register-top-bar shrink-0"
    :class="{ 'register-top-bar--inline': variant === 'inline' }"
  >
    <div class="register-top-bar__search-wrap">
      <SelectTable
        v-model="selectedPatientIdModel"
        class="register-top-bar__search"
        placeholder="搜索患者（姓名/病历号/证件号）"
        :columns="patientSelectColumns"
        :remote-method="queryPatientOptions"
        value-key="patientId"
        label-key="name"
        :selected-label="selectedPatientLabel"
        @change="(value) => emit('patientChange', value)"
      />
    </div>

    <div class="register-top-bar__actions">
      <ElButton class="register-top-bar__clear" link type="info" @click="emit('clear')">
        清空
      </ElButton>

      <span class="register-top-bar__divider" aria-hidden="true" />

      <div class="register-top-bar__identity-group">
        <ElButton
          v-for="item in identityButtons"
          :key="item.key"
          class="register-top-bar__identity-btn"
          :loading="isReadLoading(item.key)"
          :disabled="isReadDisabled(item.key)"
          @click="emit('readIdentity', item.key)"
        >
          {{ item.label }}
        </ElButton>
      </div>
    </div>

    <div
      v-if="showDateFilter && dateRange"
      class="register-top-bar__date ml-auto flex flex-wrap items-center gap-2"
    >
      <ElDatePicker
        :model-value="dateRange"
        type="daterange"
        unlink-panels
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        value-format="YYYY-MM-DD"
        class="register-top-bar__date-picker"
        :shortcuts="dateRangeShortcuts"
        @update:model-value="handleDateRangeChange"
      />
      <div class="register-top-bar__quick">
        <button
          type="button"
          class="register-top-bar__quick-btn"
          :class="{ 'is-active': activeQuick === 'calendar-day' }"
          @click="applyDateRangeQuick({ strategy: 'calendar-day' })"
        >
          今天
        </button>
        <button
          type="button"
          class="register-top-bar__quick-btn"
          :class="{ 'is-active': activeQuick === 'calendar-week' }"
          @click="applyDateRangeQuick({ strategy: 'calendar-week' })"
        >
          本周
        </button>
        <button
          type="button"
          class="register-top-bar__quick-btn"
          :class="{ 'is-active': activeQuick === 'calendar-month' }"
          @click="applyDateRangeQuick({ strategy: 'calendar-month' })"
        >
          本月
        </button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.register-identity-actions {
  display: flex;
  flex-shrink: 0;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.register-identity-actions__btn {
  margin: 0;
  font-weight: 500;
}

.register-identity-actions__icon {
  margin-right: 4px;
  vertical-align: middle;
}

.register-top-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 12px;
  align-items: center;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.register-top-bar--inline {
  flex-wrap: nowrap;
  gap: 6px;
  align-items: center;
  width: 100%;
  min-height: 36px;
  padding-bottom: 0;
  border-bottom: none;
}

.register-top-bar--patient {
  display: flex;
  flex-wrap: nowrap;
  gap: 8px;
  align-items: center;
  width: 100%;
  min-height: 0;
  padding-bottom: 0;
  border-bottom: none;
}

.register-top-bar--patient .register-top-bar__search-wrap {
  flex: 1 1 auto;
  min-width: 0;
}

.register-top-bar--patient .register-top-bar__actions {
  flex-shrink: 0;
}

.register-top-bar--inline .register-top-bar__search-wrap {
  flex: 1 1 auto;
  min-width: 160px;
}

.register-top-bar__search-wrap {
  flex: 1 1 280px;
  min-width: 240px;
  background: transparent;
}

.register-top-bar__search {
  width: 100%;
}

.register-top-bar__search-wrap :deep(.el-input__wrapper),
.register-top-bar__search-wrap :deep(.vxe-input) {
  min-height: var(--form-control-height, var(--el-component-size));
  height: var(--form-control-height, var(--el-component-size));
  background: #fff;
  border: none;
  border-radius: var(--form-control-radius, 4px);
  box-shadow: 0 0 0 1px #b0b5bf inset;
}

.register-top-bar__search-wrap :deep(.el-input__wrapper:hover),
.register-top-bar__search-wrap :deep(.vxe-input:hover) {
  box-shadow: 0 0 0 1px var(--el-color-primary-light-5) inset;
}

.register-top-bar__search-wrap :deep(.el-input__wrapper.is-focus),
.register-top-bar__search-wrap :deep(.vxe-input.is--active),
.register-top-bar__search-wrap :deep(.vxe-input.is--focus) {
  box-shadow: 0 0 0 1px var(--el-color-primary) inset;
}

.register-top-bar__search-wrap :deep(.vxe-input--inner) {
  height: calc(var(--form-control-height, var(--el-component-size)) - 2px);
  line-height: calc(var(--form-control-height, var(--el-component-size)) - 2px);
  background: transparent;
  border: none;
  box-shadow: none;
}

.register-top-bar__actions {
  display: flex;
  flex-shrink: 0;
  gap: 6px;
  align-items: center;
}

.register-top-bar__clear {
  margin: 0;
}

.register-top-bar__divider {
  flex-shrink: 0;
  width: 1px;
  height: 16px;
  background: var(--el-border-color-lighter);
}

.register-top-bar__identity-group {
  display: flex;
  overflow: hidden;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}

.register-top-bar__identity-btn {
  height: 28px;
  padding: 0 10px;
  margin: 0;
  font-size: 12px;
  color: var(--el-text-color-regular);
  background: var(--el-fill-color-blank);
  border: none;
  border-radius: 0;
}

.register-top-bar__identity-btn + .register-top-bar__identity-btn {
  border-left: 1px solid var(--el-border-color);
}

.register-top-bar__identity-btn:hover,
.register-top-bar__identity-btn:focus {
  color: var(--el-color-primary);
  background: var(--el-fill-color-light);
}

.register-top-bar__date-picker {
  width: 260px;
  max-width: 260px;
}

.register-top-bar__quick {
  display: flex;
  gap: 6px;
}

.register-top-bar__quick-btn {
  padding: 6px 14px;
  font-size: 12px;
  font-weight: 500;
  color: var(--el-color-primary);
  cursor: pointer;
  background: var(--el-fill-color);
  border: none;
  border-radius: 20px;
  transition: background-color 0.2s ease;
}

.register-top-bar__quick-btn.is-active {
  color: #fff;
  background: var(--el-color-primary);
}

/* compact 下高度已走 --form-control-height，边框与表单同为 #b0b5bf */
</style>

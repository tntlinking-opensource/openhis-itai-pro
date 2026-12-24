<script setup lang="ts">
/**
 * 通用日期区间：单框 + 面板左侧快捷项（今天/昨天/本周…），不再外挂「自定义时间段」下拉。
 */
import type { QuickDateRangeProps } from '../types/QuickDateRange.d';

import { computed, ref, watch } from 'vue';

defineOptions({
  name: 'QuickDateRange',
});

const props = withDefaults(defineProps<QuickDateRangeProps>(), {
  modelValue: () => [],
  startPlaceholder: '',
  endPlaceholder: '',
  valueFormat: 'YYYY-MM-DD HH:mm:ss',
  clearable: true,
  datePickerStyle: () => ({}),
  attrs: () => ({}),
});

const emit = defineEmits<{
  change: [value: string[]];
  'update:modelValue': [value: string[]];
}>();

const innerValue = ref<string[]>(
  props.modelValue && props.modelValue.length > 0 ? [...props.modelValue] : [],
);

watch(
  () => props.modelValue,
  (val) => {
    if (!val || val.length === 0) {
      innerValue.value = [];
    } else {
      innerValue.value = [...val];
    }
  },
  { deep: true },
);

const datePickerStyle = computed(() => {
  return Object.assign({ width: '260px' }, props.datePickerStyle || {});
});

/** 是否需要时分秒（valueFormat 含 HH/mm/ss） */
const useDateTimeBounds = computed(() => /H{1,2}|m{1,2}|s{1,2}/.test(props.valueFormat || ''));

/** 本地日 0 点 */
function startOfDay(d: Date): Date {
  return new Date(d.getFullYear(), d.getMonth(), d.getDate(), 0, 0, 0);
}

/** 本地日末或当前时刻：含时分秒格式时取当天 23:59:59；纯日期格式取日起点即可 */
function endOfDay(d: Date): Date {
  if (useDateTimeBounds.value) {
    return new Date(d.getFullYear(), d.getMonth(), d.getDate(), 23, 59, 59);
  }
  return startOfDay(d);
}

/** 今天区间 */
function rangeToday(): [Date, Date] {
  const today = new Date();
  return [startOfDay(today), endOfDay(today)];
}

/** 昨天区间 */
function rangeYesterday(): [Date, Date] {
  const today = new Date();
  const y = new Date(today.getFullYear(), today.getMonth(), today.getDate() - 1);
  return [startOfDay(y), endOfDay(y)];
}

/** 本周（周一～周日） */
function rangeThisWeek(): [Date, Date] {
  const today = new Date();
  const day = today.getDay() || 7;
  const monday = new Date(today.getFullYear(), today.getMonth(), today.getDate() - day + 1);
  const sunday = new Date(monday.getFullYear(), monday.getMonth(), monday.getDate() + 6);
  return [startOfDay(monday), endOfDay(sunday)];
}

/** 上周（周一～周日） */
function rangeLastWeek(): [Date, Date] {
  const today = new Date();
  const day = today.getDay() || 7;
  const lastMonday = new Date(today.getFullYear(), today.getMonth(), today.getDate() - day - 6);
  const lastSunday = new Date(
    lastMonday.getFullYear(),
    lastMonday.getMonth(),
    lastMonday.getDate() + 6,
  );
  return [startOfDay(lastMonday), endOfDay(lastSunday)];
}

/** 本月 */
function rangeThisMonth(): [Date, Date] {
  const today = new Date();
  const start = new Date(today.getFullYear(), today.getMonth(), 1);
  const end = new Date(today.getFullYear(), today.getMonth() + 1, 0);
  return [startOfDay(start), endOfDay(end)];
}

/** 上月 */
function rangeLastMonth(): [Date, Date] {
  const today = new Date();
  const start = new Date(today.getFullYear(), today.getMonth() - 1, 1);
  const end = new Date(today.getFullYear(), today.getMonth(), 0);
  return [startOfDay(start), endOfDay(end)];
}

/** 近 N 个自然月：N 个月前 1 号～今天 */
function rangeRecentMonths(monthCount: number): [Date, Date] {
  const today = new Date();
  const start = new Date(today.getFullYear(), today.getMonth() - (monthCount - 1), 1);
  return [startOfDay(start), endOfDay(today)];
}

/** 面板快捷项（与业务页 buildDefaultDateRangeShortcuts 口径对齐） */
const shortcuts = computed(() => [
  { text: '今天', value: rangeToday },
  { text: '昨天', value: rangeYesterday },
  { text: '本周', value: rangeThisWeek },
  { text: '上周', value: rangeLastWeek },
  { text: '本月', value: rangeThisMonth },
  { text: '上月', value: rangeLastMonth },
  { text: '近三月', value: () => rangeRecentMonths(3) },
  { text: '近半年', value: () => rangeRecentMonths(6) },
  { text: '近一年', value: () => rangeRecentMonths(12) },
]);

function handleDateChange(val: null | string[]) {
  innerValue.value = val || [];
  emit('update:modelValue', innerValue.value);
  emit('change', innerValue.value);
}
</script>

<template>
  <el-date-picker
    v-model="innerValue"
    type="daterange"
    range-separator="-"
    :start-placeholder="startPlaceholder || '开始日期'"
    :end-placeholder="endPlaceholder || '结束日期'"
    :value-format="valueFormat"
    :clearable="clearable"
    :style="datePickerStyle"
    unlink-panels
    v-bind="attrs"
    :shortcuts="shortcuts"
    @change="handleDateChange"
  />
</template>

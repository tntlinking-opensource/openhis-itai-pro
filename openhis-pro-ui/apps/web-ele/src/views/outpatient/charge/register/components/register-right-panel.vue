<script setup lang="ts">
import type { RegisterHistoryExpose } from '../services';
import type { DateRangeQuickSpec } from '#/utils/format/date-range-quick';

import { ref, watch } from 'vue';

import { ArrowDown, ArrowUp, Refresh } from '@element-plus/icons-vue';
import { ElButton, ElDatePicker, ElIcon } from 'element-plus';

import SectionTitle from '#/components/layouts/section-title.vue';
import SelectFuzzyInput from '#/components/select-fuzzy-input.vue';
import { buildDefaultDateRangeShortcuts } from '#/utils/format/date-picker-shortcuts';
import { getDateRangeQuick } from '#/utils/format/date-range-quick';

import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import { loadTodayRegisterSummary } from '../services/register-stats.service';
import History from './history.vue';

defineOptions({
  name: 'RegisterRightPanel',
});

const props = withDefaults(
  defineProps<{
    dateRange: [string, string];
  }>(),
  {},
);

const emit = defineEmits<{
  collapsedChange: [boolean];
  dateRangeChange: [[string, string]];
  recordsChanged: [];
}>();

const statsLoading = ref(false);
const totalCount = ref(0);
const cancelledCount = ref(0);
const activeCount = ref(0);
const activeQuick = ref<'calendar-day' | 'calendar-month' | 'calendar-week'>('calendar-day');
const historyKeyword = ref('');
/** 收起后仅保留工具栏，上方挂号区占满剩余高度 */
const collapsed = ref(false);

/** 区间查询：展开面板默认快捷时间范围 */
const dateRangeShortcuts = buildDefaultDateRangeShortcuts();

const historyRef = ref<null | RegisterHistoryExpose>(null);

function toggleCollapsed() {
  collapsed.value = !collapsed.value;
  emit('collapsedChange', collapsed.value);
}

async function refreshStats() {
  statsLoading.value = true;
  try {
    const res = await loadTodayRegisterSummary();
    totalCount.value = Number(res.totalCount ?? 0);
    cancelledCount.value = Number(res.cancelledCount ?? 0);
    activeCount.value = Number(res.activeCount ?? 0);
  } finally {
    statsLoading.value = false;
  }
}

async function refresh() {
  await refreshStats();
  await historyRef.value?.refresh();
}

function handleRecordsChanged() {
  void refreshStats();
  emit('recordsChanged');
}

function applyDateRangeQuick(spec: DateRangeQuickSpec) {
  activeQuick.value = spec.strategy;
  const range = getDateRangeQuick(spec) as [string, string];
  emit('dateRangeChange', range);
}

/**
 * 挂号日期变更：同步父级区间并回到第一页查询（History 内 watch dateRange）。
 */
function handleDateRangeChange(value: [string, string] | null) {
  if (!value) {
    return;
  }
  activeQuick.value = 'calendar-day';
  emit('dateRangeChange', value);
}

async function handleKeywordSearch() {
  await historyRef.value?.search();
}

defineExpose({
  refresh,
});

watch(
  () => props.dateRange,
  () => {
    // 列表日期同步与重查由 History 内部 watch 负责；此处只刷新当日统计，避免与分页请求竞态
    void refreshStats();
  },
);

void refreshStats();
</script>

<template>
  <section
    class="register-history-section flex h-full min-h-0 flex-col overflow-hidden"
    :class="{ 'is-collapsed': collapsed }"
  >
    <div class="register-history-section__toolbar">
      <button
        type="button"
        class="register-history-section__collapse-btn"
        :title="collapsed ? '展开历史就诊' : '收起历史就诊'"
        :aria-label="collapsed ? '展开历史就诊' : '收起历史就诊'"
        :aria-expanded="!collapsed"
        @click="toggleCollapsed"
      >
        <SectionTitle class="register-history-section__title" title="今日已挂号" />
        <ElIcon class="register-history-section__collapse-icon">
          <ArrowDown v-if="collapsed" />
          <ArrowUp v-else />
        </ElIcon>
      </button>

      <template v-if="!collapsed">
        <div class="register-history-section__query-fields">
          <L2QueryField label="关键词">
            <SelectFuzzyInput
              v-model="historyKeyword"
              placeholder="姓名 / 就诊号"
              @search="handleKeywordSearch"
            />
          </L2QueryField>
          <L2QueryField label="挂号日期" wide>
            <ElDatePicker
              :model-value="dateRange"
              type="daterange"
              range-separator="至"
              start-placeholder="开始"
              end-placeholder="结束"
              value-format="YYYY-MM-DD"
              :shortcuts="dateRangeShortcuts"
              @update:model-value="handleDateRangeChange"
            />
          </L2QueryField>
        </div>

        <div class="register-history-section__quick">
          <button
            type="button"
            class="register-history-section__quick-btn"
            :class="{ 'is-active': activeQuick === 'calendar-day' }"
            @click="applyDateRangeQuick({ strategy: 'calendar-day' })"
          >
            今天
          </button>
          <button
            type="button"
            class="register-history-section__quick-btn"
            :class="{ 'is-active': activeQuick === 'calendar-week' }"
            @click="applyDateRangeQuick({ strategy: 'calendar-week' })"
          >
            本周
          </button>
          <button
            type="button"
            class="register-history-section__quick-btn"
            :class="{ 'is-active': activeQuick === 'calendar-month' }"
            @click="applyDateRangeQuick({ strategy: 'calendar-month' })"
          >
            本月
          </button>
        </div>
      </template>

      <div v-loading="statsLoading" class="register-history-section__stats">
        <span>当日挂号 {{ totalCount }}</span>
        <span>有效 {{ activeCount }}</span>
        <span>已退 {{ cancelledCount }}</span>
        <ElButton
          :icon="Refresh"
          circle
          text
          :loading="statsLoading"
          title="刷新"
          @click="refresh"
        />
      </div>
    </div>

    <History
      v-show="!collapsed"
      ref="historyRef"
      v-model:keyword="historyKeyword"
      class="min-h-0 flex-1"
      :date-range="dateRange"
      toolbar-mode="hidden"
      @records-changed="handleRecordsChanged"
    />
  </section>
</template>

<style scoped>
.register-history-section {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  padding: 8px 16px 0;
  background: #fff;
  border: none;
  border-radius: 0;
}

.register-history-section.is-collapsed {
  padding-bottom: 12px;
}

.register-history-section.is-collapsed .register-history-section__toolbar {
  margin-bottom: 0;
}

.register-history-section__toolbar {
  --l2-query-control-width: 168px;
  --l2-query-label-width: 64px;

  display: flex;
  flex-wrap: nowrap;
  gap: 8px;
  align-items: center;
  margin-bottom: 8px;
  overflow-x: auto;
}

@media (min-width: 1680px) {
  .register-history-section__toolbar {
    --l2-query-control-width: 200px;
  }
}

@media (max-width: 1366px) {
  .register-history-section__toolbar {
    --l2-query-control-width: 148px;
  }
}

.register-history-section__query-fields {
  display: flex;
  flex-shrink: 0;
  flex-wrap: nowrap;
  gap: 8px 12px;
  align-items: center;
}

.register-history-section__collapse-btn {
  display: inline-flex;
  flex-shrink: 0;
  gap: 4px;
  align-items: center;
  padding: 0;
  cursor: pointer;
  background: transparent;
  border: none;
}

.register-history-section__collapse-btn:hover .register-history-section__collapse-icon {
  color: var(--el-color-primary);
}

.register-history-section__title {
  flex-shrink: 0;
  margin: 0;
  font-size: 15px;
  white-space: nowrap;
}

.register-history-section__collapse-icon {
  font-size: 14px;
  color: var(--el-text-color-secondary);
  transition: color 0.2s ease;
}

.register-history-section__quick {
  display: flex;
  flex-shrink: 0;
  gap: 8px;
}

.register-history-section__quick-btn {
  height: 32px;
  padding: 0 12px;
  font-size: 13px;
  font-weight: 500;
  color: var(--el-text-color-regular);
  cursor: pointer;
  background: #fff;
  border: 1px solid #b0b5bf;
  border-radius: 4px;
  transition: border-color 0.15s ease, color 0.15s ease, background-color 0.15s ease;
  white-space: nowrap;
}

.register-history-section__quick-btn:hover {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary);
}

.register-history-section__quick-btn.is-active {
  color: var(--el-color-primary);
  background: color-mix(in srgb, var(--el-color-primary) 10%, #fff);
  border-color: var(--el-color-primary);
  font-weight: 600;
}

.register-history-section__stats {
  display: flex;
  flex-shrink: 0;
  gap: 12px;
  align-items: center;
  margin-left: auto;
  font-size: 13px;
  color: var(--el-text-color-regular);
  white-space: nowrap;
}
</style>

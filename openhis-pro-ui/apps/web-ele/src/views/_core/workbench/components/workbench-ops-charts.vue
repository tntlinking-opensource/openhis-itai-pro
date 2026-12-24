<script setup lang="ts">
import type { EchartsUIType } from '@zxplat/plugins/echarts';

import type { LoadWorkbenchOpsOverviewResponse } from '#/api/report/workbench-ops-overview';
import type {
  WorkbenchOpsChartBundle,
  WorkbenchOpsScope,
} from '../workbench-ops-charts.types';

import { computed, nextTick, ref, watch } from 'vue';
import { useRouter } from 'vue-router';

import { EchartsUI, useEcharts } from '@zxplat/plugins/echarts';
import { preferences } from '@zxplat/preferences';

import dayjs from 'dayjs';
import { ElDatePicker, ElMessage, ElRadioButton, ElRadioGroup } from 'element-plus';

import {
  loadWorkbenchOpsOverviewApi,
  WORKBENCH_OPS_MAX_RANGE_DAYS,
  WORKBENCH_OPS_SCOPE_INPATIENT,
  WORKBENCH_OPS_SCOPE_OUTPATIENT,
} from '#/api/report/workbench-ops-overview';
import { createEmptyWorkbenchOpsChartBundle } from '../workbench-ops-charts.types';
import {
  buildFeeDetailNavQuery,
  OPS_NAV_COMPOSITION,
  OPS_NAV_INCOME,
  OPS_NAV_VOLUME,
  resolveFeeDetailPath,
  type WorkbenchOpsNavKind,
} from '../workbench-ops-fee-detail-nav';

defineOptions({ name: 'WorkbenchOpsCharts' });

const CHART_ACCENT = '#d46b08';
/** 进页默认闭区间天数（含今日）；改展示窗走日期控件，不必改后端常量。 */
const DEFAULT_RANGE_DAYS = 7;

/**
 * 组装默认日窗：今日往前共 DEFAULT_RANGE_DAYS 个自然日。
 */
function buildDefaultDateWindow(): { dateFrom: string; dateTo: string } {
  const today = dayjs();
  return {
    dateFrom: today.subtract(DEFAULT_RANGE_DAYS - 1, 'day').format('YYYY-MM-DD'),
    dateTo: today.format('YYYY-MM-DD'),
  };
}

/**
 * YYYY-MM-DD → MM-DD；非法则空串。
 *
 * @param iso 日期
 */
function formatMonthDay(iso?: string): string {
  const text = String(iso ?? '').slice(0, 10);
  if (text.length < 10) {
    return '';
  }
  return text.slice(5);
}

/**
 * 闭区间自然日数（含起止）。
 *
 * @param dateFrom 起日
 * @param dateTo 止日
 */
function countInclusiveDays(dateFrom: string, dateTo: string): number {
  const from = dayjs(dateFrom).startOf('day');
  const to = dayjs(dateTo).startOf('day');
  if (!from.isValid() || !to.isValid()) {
    return 0;
  }
  return to.diff(from, 'day') + 1;
}

/**
 * 禁用未来日（工作台不预览未发生结算）。
 *
 * @param date 面板日期
 */
function disableFutureDate(date: Date): boolean {
  return dayjs(date).startOf('day').isAfter(dayjs().startOf('day'));
}

/**
 * 按日窗拼图表标题（不再写死「近 7 日」）。
 *
 * @param scope 门诊/住院
 * @param dateFrom 起日
 * @param dateTo 止日
 */
function buildChartTitles(
  scope: WorkbenchOpsScope,
  dateFrom?: string,
  dateTo?: string,
): Pick<
  WorkbenchOpsChartBundle,
  'compositionTitle' | 'incomeTitle' | 'volumeTitle'
> {
  const outpatient = scope === 'outpatient';
  const fromMd = formatMonthDay(dateFrom);
  const toMd = formatMonthDay(dateTo);
  let rangeText = '';
  if (fromMd && toMd) {
    rangeText = `${fromMd}~${toMd} `;
  }
  let endText = '今日';
  if (toMd) {
    const today = dayjs().format('YYYY-MM-DD');
    if (String(dateTo ?? '').slice(0, 10) !== today) {
      endText = toMd;
    }
  }
  if (outpatient) {
    return {
      volumeTitle: `${rangeText}门诊量`,
      incomeTitle: `${rangeText}门诊收入`,
      compositionTitle: `${endText}门诊收入构成`,
    };
  }
  return {
    volumeTitle: `${rangeText}住院人次`,
    incomeTitle: `${rangeText}住院收入`,
    compositionTitle: `${endText}住院收入构成`,
  };
}

/** 读当前主题 primary（已同步到 --el-color-primary），图表不能写死明青 */
function resolveThemePrimary(fallback = '#006d75') {
  const value = getComputedStyle(document.documentElement)
    .getPropertyValue('--el-color-primary')
    .trim();
  return value || fallback;
}

/** 主题 primary 浅色 */
function resolveThemePrimarySoft(fallback = '#36cfc9') {
  const value = getComputedStyle(document.documentElement)
    .getPropertyValue('--el-color-primary-light-3')
    .trim();
  return value || fallback;
}

/** 主题 primary 深色 */
function resolveThemePrimaryDeep(fallback = '#0f6168') {
  const value = getComputedStyle(document.documentElement)
    .getPropertyValue('--el-color-primary-dark-2')
    .trim();
  return value || fallback;
}

/**
 * 将接口元金额转为万元（展示 1 位小数）。
 *
 * @param yuan 元
 */
function yuanToWanDisplay(yuan: number): number {
  if (!Number.isFinite(yuan)) {
    return 0;
  }
  return Math.round((yuan / 10_000) * 10) / 10;
}

/**
 * 解析接口数值字段为 number。
 *
 * @param raw 接口值
 */
function toNumber(raw: number | string | undefined | null): number {
  if (raw === undefined || raw === null || raw === '') {
    return 0;
  }
  const n = typeof raw === 'number' ? raw : Number(raw);
  if (!Number.isFinite(n)) {
    return 0;
  }
  return n;
}

/**
 * 将接口响应映射为图表视图模型（收入趋势/构成按万元）。
 *
 * @param scope UI 门诊/住院
 * @param data 接口响应
 */
function mapOverviewToBundle(
  scope: WorkbenchOpsScope,
  data: LoadWorkbenchOpsOverviewResponse,
): WorkbenchOpsChartBundle {
  const base = createEmptyWorkbenchOpsChartBundle(scope);
  const volumeTrend = (data.volumeTrend ?? []).map((item) => ({
    label: item.label ?? '',
    value: toNumber(item.value),
    bizDate: String(item.bizDate ?? '').slice(0, 10) || undefined,
  }));
  // 收入轴展示万元
  const incomeTrend = (data.incomeTrend ?? []).map((item) => ({
    label: item.label ?? '',
    value: yuanToWanDisplay(toNumber(item.value)),
    bizDate: String(item.bizDate ?? '').slice(0, 10) || undefined,
  }));
  // 构成饼图：大类名 + 万元；保留 code 供扇区跳转
  const composition = (data.composition ?? []).map((item) => ({
    name: item.categoryName ?? item.categoryCode ?? '其他',
    value: yuanToWanDisplay(toNumber(item.saleAmount)),
    categoryCode: item.categoryCode,
  }));
  const dateFrom = String(data.dateFrom ?? '').slice(0, 10) || undefined;
  const dateTo = String(data.dateTo ?? '').slice(0, 10) || undefined;
  return {
    ...base,
    ...buildChartTitles(scope, dateFrom, dateTo),
    todayVolume: data.todayVolume ?? 0,
    todayIncome: yuanToWanDisplay(toNumber(data.todayIncome)),
    volumeTrend,
    incomeTrend,
    composition,
    dateFrom,
    dateTo,
  };
}

const router = useRouter();
const scope = ref<WorkbenchOpsScope>('outpatient');
const loading = ref(false);
const defaultWindow = buildDefaultDateWindow();
const dateRange = ref<[string, string]>([
  defaultWindow.dateFrom,
  defaultWindow.dateTo,
]);
const bundle = ref<WorkbenchOpsChartBundle>(
  createEmptyWorkbenchOpsChartBundle('outpatient'),
);

/** 日期快捷：近 7 日 / 近 14 日 / 本月至今，选完即查，不用改代码。 */
const dateShortcuts = [
  {
    text: '近7日',
    value: () => {
      const to = dayjs();
      return [to.subtract(6, 'day').toDate(), to.toDate()];
    },
  },
  {
    text: '近14日',
    value: () => {
      const to = dayjs();
      return [to.subtract(13, 'day').toDate(), to.toDate()];
    },
  },
  {
    text: '本月',
    value: () => {
      const to = dayjs();
      return [to.startOf('month').toDate(), to.toDate()];
    },
  },
];

const todayVolumeText = computed(() =>
  new Intl.NumberFormat('zh-CN').format(bundle.value.todayVolume),
);
const todayIncomeText = computed(() => `${bundle.value.todayIncome}万`);

/** 窗止日是否为系统今日，决定摘要卡文案。 */
const windowEndIsToday = computed(() => {
  const dateTo = String(bundle.value.dateTo ?? '').slice(0, 10);
  return dateTo !== '' && dateTo === dayjs().format('YYYY-MM-DD');
});

/** 摘要卡人次标签：今日或止日 MM-DD。 */
const volumeCardLabel = computed(() => {
  if (windowEndIsToday.value) {
    return '今日人次';
  }
  const monthDay = formatMonthDay(bundle.value.dateTo);
  if (monthDay) {
    return `${monthDay} 人次`;
  }
  return '人次';
});

/** 摘要卡收入标签：今日或止日 MM-DD。 */
const incomeCardLabel = computed(() => {
  if (windowEndIsToday.value) {
    return '今日收入';
  }
  const monthDay = formatMonthDay(bundle.value.dateTo);
  if (monthDay) {
    return `${monthDay} 收入`;
  }
  return '收入';
});

const volumeRef = ref<EchartsUIType>();
const incomeRef = ref<EchartsUIType>();
const mixRef = ref<EchartsUIType>();
const { renderEcharts: renderVolume } = useEcharts(volumeRef);
const { renderEcharts: renderIncome } = useEcharts(incomeRef);
const { renderEcharts: renderMix } = useEcharts(mixRef);

/**
 * 跳转门住费用明细，带回日期窗 / 汇总维 / 可选大类。
 *
 * @param kind 人次 / 收入 / 构成
 * @param dateFrom 起日；空则用趋势窗
 * @param dateTo 止日；空则用趋势窗
 * @param feeCategoryCode 构成扇区大类
 */
function navigateToFeeDetail(
  kind: WorkbenchOpsNavKind,
  dateFrom?: string,
  dateTo?: string,
  feeCategoryCode?: string,
) {
  // 加载中不跳，避免用空窗覆盖报表默认
  if (loading.value) {
    return;
  }
  const windowFrom = dateFrom || bundle.value.dateFrom;
  const windowTo = dateTo || bundle.value.dateTo;
  void router.push({
    path: resolveFeeDetailPath(scope.value),
    query: buildFeeDetailNavQuery({
      scope: scope.value,
      kind,
      dateFrom: windowFrom,
      dateTo: windowTo,
      feeCategoryCode,
    }),
  });
}

interface ChartClickHost {
  off: (event: string) => void;
  on: (event: string, cb: (params: { dataIndex?: number }) => void) => void;
}

/**
 * 绑定图表点击（重绘前先 off，避免重复监听）。
 *
 * @param instance ECharts 实例
 * @param onClick dataIndex 回调
 */
function bindChartClick(
  instance: ChartClickHost | null | undefined,
  onClick: (dataIndex: number) => void,
) {
  if (!instance) {
    return;
  }
  instance.off('click');
  instance.on('click', (params) => {
    const index = params.dataIndex;
    // 点空白处不跳
    if (typeof index !== 'number' || index < 0) {
      return;
    }
    onClick(index);
  });
}

/** 点击人次卡：窗止日 + 按科室结算人次 */
function handleTodayVolumeClick() {
  const endDay = bundle.value.dateTo;
  navigateToFeeDetail(OPS_NAV_VOLUME, endDay, endDay);
}

/** 点击收入卡：窗止日 + 按患者售价 */
function handleTodayIncomeClick() {
  const endDay = bundle.value.dateTo;
  navigateToFeeDetail(OPS_NAV_INCOME, endDay, endDay);
}

/** 点击量图标题：整窗人次 */
function handleVolumeWindowClick() {
  navigateToFeeDetail(OPS_NAV_VOLUME);
}

/** 点击收入图标题：整窗收入 */
function handleIncomeWindowClick() {
  navigateToFeeDetail(OPS_NAV_INCOME);
}

/** 点击构成图标题：窗止日全部大类 */
function handleCompositionWindowClick() {
  const endDay = bundle.value.dateTo;
  navigateToFeeDetail(OPS_NAV_COMPOSITION, endDay, endDay);
}

/** 绘制近 N 日量折线图 */
function paintVolume() {
  const data = bundle.value;
  void renderVolume({
    color: [resolveThemePrimary()],
    grid: { bottom: 8, containLabel: true, left: 8, right: 8, top: 24 },
    series: [
      {
        data: data.volumeTrend.map((item) => item.value),
        name: data.volumeUnit,
        smooth: true,
        symbolSize: 6,
        type: 'line',
      },
    ],
    tooltip: { trigger: 'axis' },
    xAxis: {
      axisLabel: { fontSize: 11 },
      data: data.volumeTrend.map((item) => item.label),
      type: 'category',
    },
    yAxis: {
      axisLabel: { fontSize: 11 },
      name: data.volumeUnit,
      nameTextStyle: { fontSize: 11, padding: [0, 0, 0, 8] },
      splitNumber: 3,
      type: 'value',
    },
  }).then((instance) => {
    bindChartClick(instance, (dataIndex) => {
      const point = bundle.value.volumeTrend[dataIndex];
      const day = point?.bizDate;
      navigateToFeeDetail(OPS_NAV_VOLUME, day, day);
    });
  });
}

/** 绘制近 N 日收入柱状图（万元） */
function paintIncome() {
  const data = bundle.value;
  void renderIncome({
    color: [CHART_ACCENT],
    grid: { bottom: 8, containLabel: true, left: 8, right: 8, top: 24 },
    series: [
      {
        barMaxWidth: 22,
        data: data.incomeTrend.map((item) => item.value),
        name: data.incomeUnit,
        type: 'bar',
      },
    ],
    tooltip: { trigger: 'axis' },
    xAxis: {
      axisLabel: { fontSize: 11 },
      data: data.incomeTrend.map((item) => item.label),
      type: 'category',
    },
    yAxis: {
      axisLabel: { fontSize: 11 },
      name: data.incomeUnit,
      nameTextStyle: { fontSize: 11, padding: [0, 0, 0, 8] },
      splitNumber: 3,
      type: 'value',
    },
  }).then((instance) => {
    bindChartClick(instance, (dataIndex) => {
      const point = bundle.value.incomeTrend[dataIndex];
      const day = point?.bizDate;
      navigateToFeeDetail(OPS_NAV_INCOME, day, day);
    });
  });
}

/** 绘制今日收入构成环形图（万元） */
function paintMix() {
  const data = bundle.value;
  const primary = resolveThemePrimary();
  void renderMix({
    color: [primary, resolveThemePrimaryDeep(), resolveThemePrimarySoft(), CHART_ACCENT],
    legend: {
      bottom: 2,
      itemGap: 10,
      itemHeight: 8,
      itemWidth: 8,
      textStyle: { color: '#62747e', fontSize: 11 },
    },
    series: [
      {
        avoidLabelOverlap: true,
        center: ['50%', '42%'],
        data: data.composition.map((item) => ({
          name: item.name,
          value: item.value,
        })),
        emphasis: {
          label: { show: false },
          scale: false,
        },
        itemStyle: { borderColor: '#f7fafb', borderWidth: 2 },
        label: { show: false },
        labelLine: { show: false },
        name: data.compositionTitle,
        radius: ['46%', '68%'],
        type: 'pie',
      },
    ],
    tooltip: {
      formatter: (params: { name?: string; percent?: number; value?: number }) => {
        const name = params.name ?? '';
        const value = params.value ?? 0;
        const percent = params.percent ?? 0;
        return `${name}<br/>${value} 万（${percent}%）`;
      },
      trigger: 'item',
    },
  }).then((instance) => {
    bindChartClick(instance, (dataIndex) => {
      const slice = bundle.value.composition[dataIndex];
      const today = bundle.value.dateTo;
      navigateToFeeDetail(OPS_NAV_COMPOSITION, today, today, slice?.categoryCode);
    });
  });
}

/** 三个图一起按当前 bundle 重绘 */
function paintAll() {
  paintVolume();
  paintIncome();
  paintMix();
}

/**
 * 拉取当前门住范围的经营概览并重绘。
 */
async function loadOverview() {
  const dateFrom = dateRange.value?.[0];
  const dateTo = dateRange.value?.[1];
  // 未选齐起止不查，避免半选触发空窗
  if (!dateFrom || !dateTo) {
    return;
  }
  const inclusiveDays = countInclusiveDays(dateFrom, dateTo);
  // 超安全闸先拦，避免后端才报
  if (inclusiveDays < 1 || inclusiveDays > WORKBENCH_OPS_MAX_RANGE_DAYS) {
    ElMessage.warning(`查询区间最多 ${WORKBENCH_OPS_MAX_RANGE_DAYS} 天`);
    return;
  }
  loading.value = true;
  try {
    const encounterScope =
      scope.value === 'inpatient'
        ? WORKBENCH_OPS_SCOPE_INPATIENT
        : WORKBENCH_OPS_SCOPE_OUTPATIENT;
    const data = await loadWorkbenchOpsOverviewApi({
      encounterScope,
      dateFrom,
      dateTo,
    });
    bundle.value = mapOverviewToBundle(scope.value, data ?? {});
  } catch {
    // 失败清空为 0 轴，避免继续展示过期数据
    bundle.value = createEmptyWorkbenchOpsChartBundle(scope.value);
    ElMessage.error('经营概览加载失败，请稍后重试');
  } finally {
    loading.value = false;
    await nextTick();
    paintAll();
  }
}

/** 主题色切换后重绘，保证经营概览跟头像菜单主题一致 */
watch(
  () => [preferences.theme.builtinType, preferences.theme.colorPrimary],
  async () => {
    await nextTick();
    paintAll();
  },
);

watch(
  [scope, dateRange],
  () => {
    void loadOverview();
  },
  { deep: true, immediate: true },
);
</script>

<template>
  <aside class="ops-charts" v-loading="loading">
    <header class="ops-charts__head">
      <div class="ops-charts__head-row">
        <h3 class="ops-charts__title">经营概览</h3>
        <ElRadioGroup v-model="scope" class="ops-charts__scope">
          <ElRadioButton value="outpatient">门诊</ElRadioButton>
          <ElRadioButton value="inpatient">住院</ElRadioButton>
        </ElRadioGroup>
      </div>
      <ElDatePicker
        v-model="dateRange"
        class="ops-charts__dates"
        end-placeholder="结束"
        :clearable="false"
        :disabled-date="disableFutureDate"
        :shortcuts="dateShortcuts"
        start-placeholder="开始"
        type="daterange"
        unlink-panels
        value-format="YYYY-MM-DD"
      />
    </header>

    <div class="ops-charts__body">
      <div class="ops-charts__sum">
        <div
          class="ops-charts__sum-item ops-charts__sum-item--link"
          title="查看该日费用明细（按科室结算人次）"
          @click="handleTodayVolumeClick"
        >
          <div class="ops-charts__sum-label">{{ volumeCardLabel }}</div>
          <div class="ops-charts__sum-value">{{ todayVolumeText }}</div>
        </div>
        <div
          class="ops-charts__sum-item ops-charts__sum-item--link"
          title="查看该日费用明细（按患者售价）"
          @click="handleTodayIncomeClick"
        >
          <div class="ops-charts__sum-label">{{ incomeCardLabel }}</div>
          <div class="ops-charts__sum-value">{{ todayIncomeText }}</div>
        </div>
      </div>

      <section class="ops-charts__card">
        <div
          class="ops-charts__card-title ops-charts__card-title--link"
          title="查看该区间费用明细（按科室结算人次）"
          @click="handleVolumeWindowClick"
        >
          {{ bundle.volumeTitle }}
          <span class="ops-charts__card-unit">{{ bundle.volumeUnit }}</span>
        </div>
        <div class="ops-charts__canvas">
          <EchartsUI ref="volumeRef" height="100%" />
        </div>
      </section>

      <section class="ops-charts__card">
        <div
          class="ops-charts__card-title ops-charts__card-title--link"
          title="查看该区间费用明细（按患者售价）"
          @click="handleIncomeWindowClick"
        >
          {{ bundle.incomeTitle }}
          <span class="ops-charts__card-unit">{{ bundle.incomeUnit }}</span>
        </div>
        <div class="ops-charts__canvas">
          <EchartsUI ref="incomeRef" height="100%" />
        </div>
      </section>

      <section class="ops-charts__card">
        <div
          class="ops-charts__card-title ops-charts__card-title--link"
          title="查看该日费用明细（按费用大类）"
          @click="handleCompositionWindowClick"
        >
          {{ bundle.compositionTitle }}
        </div>
        <div class="ops-charts__canvas ops-charts__canvas--pie">
          <EchartsUI ref="mixRef" height="100%" />
        </div>
      </section>
    </div>
  </aside>
</template>

<style scoped>
.ops-charts {
  display: flex;
  box-sizing: border-box;
  width: 100%;
  height: 100%;
  min-height: 0;
  flex-direction: column;
  overflow: hidden;
  padding: 12px 12px 8px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.ops-charts__head {
  display: flex;
  flex-shrink: 0;
  flex-direction: column;
  align-items: stretch;
  gap: 8px;
  margin-bottom: 10px;
}

.ops-charts__head-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.ops-charts__dates {
  width: 100%;
}

.ops-charts__dates :deep(.el-date-editor) {
  width: 100%;
}

.ops-charts__title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.ops-charts__scope {
  flex-shrink: 0;
}

.ops-charts__scope :deep(.el-radio-button__inner) {
  padding: 5px 12px;
  font-size: 12px;
}

.ops-charts__scope :deep(.el-radio-button__original-radio:checked + .el-radio-button__inner) {
  background-color: var(--el-color-primary);
  border-color: var(--el-color-primary);
  box-shadow: -1px 0 0 0 var(--el-color-primary);
}

.ops-charts__body {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 10px;
  min-height: 0;
  overflow: auto;
}

.ops-charts__sum {
  display: grid;
  flex-shrink: 0;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.ops-charts__sum-item {
  padding: 10px 12px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-extra-light);
  border-radius: 6px;
}

.ops-charts__sum-item--link {
  cursor: pointer;
}

.ops-charts__sum-item--link:hover {
  border-color: var(--el-color-primary-light-5);
}

.ops-charts__sum-label {
  margin-bottom: 4px;
  font-size: 12px;
  color: var(--el-text-color-regular);
}

.ops-charts__sum-value {
  font-size: 20px;
  font-weight: 600;
  line-height: 1.2;
  color: var(--el-text-color-primary);
}

.ops-charts__card {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 140px;
  padding: 8px 8px 4px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-extra-light);
  border-radius: 6px;
}

.ops-charts__card-title {
  display: flex;
  flex-shrink: 0;
  align-items: baseline;
  gap: 6px;
  margin-bottom: 4px;
  font-size: 13px;
  font-weight: 500;
  color: var(--el-text-color-primary);
}

.ops-charts__card-title--link {
  cursor: pointer;
}

.ops-charts__card-title--link:hover {
  color: var(--el-color-primary);
}

.ops-charts__card-unit {
  font-size: 11px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}

.ops-charts__canvas {
  flex: 1;
  min-height: 120px;
}

.ops-charts__canvas--pie {
  min-height: 160px;
}

.ops-charts__canvas :deep(.echarts) {
  width: 100% !important;
  height: 100% !important;
  cursor: pointer;
}
</style>

<script setup lang="ts">
import type { TagProps } from 'element-plus';

import type {
  NurseStationCostDetailFilterOptionDto,
  NurseStationCostDetailLineDto,
  NurseStationCostDetailPresentationMode,
  NurseStationCostDetailPresentationOptionDto,
  NurseStationCostDetailStatusFilter,
  NurseStationCostDetailTotalsDto,
  NurseStationCostSummaryActivityLineDto,
  NurseStationCostSummaryLineDto,
} from '#/api/inpatient/nurse-station/inpatient-nurse-station-cost-detail.types';

import { computed } from 'vue';

import { QuestionFilled } from '@element-plus/icons-vue';

import {
  buildDefaultDateRangeShortcuts,
  DATE_PICKER_SHORTCUTS_BOTTOM_POPPER_CLASS,
} from '#/utils/format/date-picker-shortcuts';
import {
  REPORT_TABLE_AMOUNT_CELL,
  REPORT_TABLE_NUM_CELL,
  ReportElTable,
  resolveReportRefundRowClassName,
} from '#/views/report/shared';

import {
  buildCostSummaryLineRowKey,
  formatCostDetailMoney,
  formatCostDetailQuantity,
  formatCostDetailUnitPrice,
  formatCostSummaryActivityQuantity,
  formatCostSummaryQuantity,
  resolveCostDetailDisplayDateTime,
} from '../services/map-nurse-station-cost-detail';

type CostDetailQuickDay = '' | 'today' | 'yesterday';

interface Props {
  dateRange?: string[];
  detailLines?: NurseStationCostDetailLineDto[];
  keyword?: string;
  /** 类型（产品实际分类）多选 */
  categoryCodes?: string[];
  /** 病案结算项多选 */
  mrSettlementTypeCodes?: string[];
  /** 类型筛选项 */
  categoryOptions?: NurseStationCostDetailFilterOptionDto[];
  /** 病案结算项筛选项 */
  mrSettlementTypeOptions?: NurseStationCostDetailFilterOptionDto[];
  loading?: boolean;
  /** 费用清单打印中 */
  printing?: boolean;
  /** 费用明细单打印中 */
  printingDetail?: boolean;
  presentationMode?: NurseStationCostDetailPresentationMode;
  presentationOptions?: NurseStationCostDetailPresentationOptionDto[];
  quickDay?: CostDetailQuickDay;
  statusEnum?: NurseStationCostDetailStatusFilter;
  statusFilterOptions?: NurseStationCostDetailPresentationOptionDto[];
  summaryLines?: NurseStationCostSummaryLineDto[];
  totals?: NurseStationCostDetailTotalsDto | null;
  /**
   * 住院就诊合计（未做手术/麻醉域过滤）；手术/麻醉费用清单并列展示。
   */
  encounterTotals?: NurseStationCostDetailTotalsDto | null;
  /**
   * 与行同口径「总合计」文案；手麻场景传「手术合计」「麻醉合计」，默认「总合计」。
   */
  domainGrandTotalLabel?: string;
  /** 展示完整预结算入口（病案只读等场景为 false） */
  showClinicalPreSettle?: boolean;
  clinicalPreSettleLoading?: boolean;
  clinicalPreSettleDisabled?: boolean;
  /** 预结算说明，挂在按钮旁 Tooltip */
  clinicalPreSettleHint?: string;
}

defineOptions({
  name: 'InpatientNurseStationCostDetailPanel',
});

const props = withDefaults(defineProps<Props>(), {
  dateRange: () => [],
  detailLines: () => [],
  keyword: '',
  categoryCodes: () => [],
  mrSettlementTypeCodes: () => [],
  categoryOptions: () => [],
  mrSettlementTypeOptions: () => [],
  loading: false,
  printing: false,
  printingDetail: false,
  presentationMode: 'DETAIL',
  presentationOptions: () => [],
  quickDay: '',
  statusEnum: 'PENDING_SETTLEMENT',
  statusFilterOptions: () => [],
  summaryLines: () => [],
  totals: null,
  encounterTotals: null,
  domainGrandTotalLabel: '总合计',
  showClinicalPreSettle: false,
  clinicalPreSettleLoading: false,
  clinicalPreSettleDisabled: false,
  clinicalPreSettleHint: '',
});

const emit = defineEmits<{
  onClinicalPreSettle: [];
  onPrint: [payload: { preview?: boolean }];
  onPrintDetail: [payload: { preview?: boolean }];
  onQuery: [];
  onQuickDayChange: [day: CostDetailQuickDay];
  onPresentationModeChange: [mode: NurseStationCostDetailPresentationMode];
  onReset: [];
  'update:dateRange': [value: string[]];
  'update:keyword': [value: string];
  'update:categoryCodes': [value: string[]];
  'update:mrSettlementTypeCodes': [value: string[]];
  'update:statusEnum': [value: NurseStationCostDetailStatusFilter];
}>();

const dateRangeModel = computed({
  get: () => props.dateRange,
  set: (value: string[]) => emit('update:dateRange', value),
});

const keywordModel = computed({
  get: () => props.keyword,
  set: (value: string) => emit('update:keyword', value),
});

const categoryCodesModel = computed({
  get: () => props.categoryCodes,
  set: (value: string[]) => emit('update:categoryCodes', Array.isArray(value) ? value : []),
});

const mrSettlementTypeCodesModel = computed({
  get: () => props.mrSettlementTypeCodes,
  set: (value: string[]) =>
    emit('update:mrSettlementTypeCodes', Array.isArray(value) ? value : []),
});

const statusEnumModel = computed({
  get: () => props.statusEnum,
  set: (value: NurseStationCostDetailStatusFilter) => emit('update:statusEnum', value),
});

const presentationModeModel = computed({
  get: () => props.presentationMode,
  set: (value: NurseStationCostDetailPresentationMode) => emit('onPresentationModeChange', value),
});

const isDetailMode = computed(() => props.presentationMode === 'DETAIL');

const activeLineCount = computed(() =>
  isDetailMode.value ? props.detailLines.length : props.summaryLines.length,
);

const showEmptyState = computed(() => !props.loading && activeLineCount.value === 0);

/** 细分类目合计（与主指标条分离展示）。 */
const categoryTotals = computed(() => props.totals?.categoryTotals ?? []);

/** 日期范围面板快捷项（今天/昨天/本周/本月等）。 */
const dateRangeShortcuts = buildDefaultDateRangeShortcuts();

/** 适配 RadioGroup change 事件参数并切换快捷日期。 */
function handleQuickDayChangeEvent(value: boolean | number | string) {
  if (value === 'today' || value === 'yesterday') {
    emit('onQuickDayChange', value);
  }
}

/** 数值是否为负（冲销留痕数量/金额）。 */
function isNegativeNumeric(value: number | string | undefined) {
  if (value == null || value === '') {
    return false;
  }
  const n = Number(value);
  return Number.isFinite(n) && n < 0;
}

/** 明细行是否应用退费高亮样式。 */
function isRefundHighlightRow(row: NurseStationCostDetailLineDto) {
  return row.refundHighlight === true;
}

/**
 * 护士站划价族冲销留痕行（BR-IP-CDT-018）：来源为 nurse-pricing / anesthesia-pricing，
 * 以退费态或数量/金额为负识别，整行标红（不可用冲销文案判断）。
 */
function isNurseOffsetHighlightRow(row: NurseStationCostDetailLineDto) {
  const source = String(row.generateSourceEnum ?? '').trim();
  if (source !== 'nurse-pricing' && source !== 'anesthesia-pricing') {
    return false;
  }
  const status = String(row.statusEnum ?? '')
    .trim()
    .toUpperCase();
  if (status.includes('REFUND')) {
    return true;
  }
  return isNegativeNumeric(row.quantityValue) || isNegativeNumeric(row.totalPrice);
}

/** 明细表行 class：退费底色 + 护士冲销走报表退行标红。 */
function resolveDetailRowClassName(row: NurseStationCostDetailLineDto) {
  const extra = isRefundHighlightRow(row) ? 'cost-detail-row--refund' : '';
  return resolveReportRefundRowClassName(isNurseOffsetHighlightRow(row), extra);
}

/** 费用状态 → Tag 类型。 */
function resolveStatusTagType(statusEnum: string | undefined): TagProps['type'] {
  const code = String(statusEnum ?? '')
    .trim()
    .toUpperCase();
  if (!code) {
    return 'info';
  }
  if (code.includes('REFUND')) {
    return 'danger';
  }
  if (code.includes('PENDING') || code === 'PLANNED') {
    return 'warning';
  }
  if (code.includes('SETTLED') || code.includes('CHARGED') || code === 'BILLED') {
    return 'success';
  }
  return 'info';
}

/** 汇总展开明细是否应用取消类标红样式。 */
function isSummaryActivityCancelRow(row: NurseStationCostSummaryActivityLineDto) {
  return row.cancelHighlight === true;
}

</script>

<template>
  <div class="cost-detail-page">
    <section class="cost-detail-card">
      <!-- 工具行：与列表同卡，避免上下两块白底割裂 -->
      <div class="cost-detail-toolbar">
        <div class="cost-detail-toolbar__left">
          <div v-if="showClinicalPreSettle" class="cost-detail-toolbar__pre-settle">
            <ElButton
              type="primary"
              :disabled="clinicalPreSettleDisabled"
              :loading="clinicalPreSettleLoading"
              @click="emit('onClinicalPreSettle')"
            >
              完整预结算
            </ElButton>
            <ElTooltip
              v-if="clinicalPreSettleHint"
              :content="clinicalPreSettleHint"
              placement="bottom"
              :show-after="200"
            >
              <ElIcon class="cost-detail-toolbar__hint-icon" :size="16">
                <QuestionFilled />
              </ElIcon>
            </ElTooltip>
            <span class="cost-detail-toolbar__divider" />
          </div>
          <ElRadioGroup :model-value="quickDay" @change="handleQuickDayChangeEvent">
            <ElRadioButton label="today">今日</ElRadioButton>
            <ElRadioButton label="yesterday">昨日</ElRadioButton>
          </ElRadioGroup>
          <ElDatePicker
            v-model="dateRangeModel"
            type="daterange"
            unlink-panels
            value-format="YYYY-MM-DD"
            format="YYYY-MM-DD"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            range-separator="至"
            :shortcuts="dateRangeShortcuts"
            :popper-class="DATE_PICKER_SHORTCUTS_BOTTOM_POPPER_CLASS"
            class="cost-detail-toolbar__date"
            style="width: 240px"
          />
          <ElInput
            v-model="keywordModel"
            clearable
            placeholder="项目名称/编码"
            class="cost-detail-toolbar__keyword"
            @keyup.enter="emit('onQuery')"
          />
          <ElSelect
            v-model="categoryCodesModel"
            class="cost-detail-toolbar__category"
            clearable
            collapse-tags
            collapse-tags-tooltip
            filterable
            multiple
            placeholder="类型"
            :reserve-keyword="false"
          >
            <ElOption
              v-for="option in categoryOptions"
              v-show="option.value"
              :key="String(option.value)"
              :label="option.label ?? option.value"
              :value="String(option.value)"
            />
          </ElSelect>
          <ElSelect
            v-model="mrSettlementTypeCodesModel"
            class="cost-detail-toolbar__mr-settle"
            clearable
            collapse-tags
            collapse-tags-tooltip
            filterable
            multiple
            placeholder="病案结算项"
            :reserve-keyword="false"
          >
            <ElOption
              v-for="option in mrSettlementTypeOptions"
              v-show="option.value"
              :key="String(option.value)"
              :label="option.label ?? option.value"
              :value="String(option.value)"
            />
          </ElSelect>
          <ElSelect
            v-model="statusEnumModel"
            class="cost-detail-toolbar__status"
            placeholder="费用状态"
          >
            <ElOption
              v-for="option in statusFilterOptions"
              :key="option.code"
              :label="option.display ?? option.code"
              :value="option.code"
            />
          </ElSelect>
        </div>
        <div class="cost-detail-toolbar__actions">
          <ElButton @click="emit('onReset')">重置</ElButton>
          <ElButton type="primary" :loading="loading" @click="emit('onQuery')">查询</ElButton>
        </div>
      </div>

      <!-- Tab + 打印：与金额分行，页签放大 -->
      <div class="cost-detail-viewbar">
        <ElTabs v-model="presentationModeModel" class="cost-detail-viewbar__tabs">
          <ElTabPane
            v-for="option in presentationOptions"
            :key="option.code"
            :label="option.display ?? option.code"
            :name="option.code"
          />
        </ElTabs>
        <div class="cost-detail-viewbar__print">
          <ElButtonGroup>
            <ElButton
              plain
              class="cost-detail-btn--preview"
              :loading="printing"
              @click="emit('onPrint', { preview: true })"
            >
              预览清单
            </ElButton>
            <ElButton plain :loading="printing" @click="emit('onPrint', { preview: false })">
              打印清单
            </ElButton>
          </ElButtonGroup>
          <ElButtonGroup>
            <ElButton
              plain
              class="cost-detail-btn--preview"
              :loading="printingDetail"
              @click="emit('onPrintDetail', { preview: true })"
            >
              预览明细
            </ElButton>
            <ElButton
              plain
              :loading="printingDetail"
              @click="emit('onPrintDetail', { preview: false })"
            >
              打印明细
            </ElButton>
          </ElButtonGroup>
        </div>
      </div>

      <!-- 金额单独一行：明细可裁切，总合计/项数固定右侧不折行 -->
      <header v-if="encounterTotals || totals" class="cost-detail-summary">
        <div class="cost-detail-summary__amounts">
          <template v-if="encounterTotals">
            <span class="cost-detail-summary__item">
              预交金
              <b>{{ formatCostDetailMoney(encounterTotals.prepayNetBalance) }}</b>
            </span>
            <span class="cost-detail-summary__item">
              住院药品
              <b>{{ formatCostDetailMoney(encounterTotals.medicationTotal) }}</b>
            </span>
            <span class="cost-detail-summary__item">
              住院诊疗
              <b>{{ formatCostDetailMoney(encounterTotals.serviceTotal) }}</b>
            </span>
            <span class="cost-detail-summary__item">
              住院耗材
              <b>{{ formatCostDetailMoney(encounterTotals.deviceTotal) }}</b>
            </span>
            <span v-if="totals" class="cost-detail-summary__split" />
          </template>

          <template v-if="totals">
            <span v-if="!encounterTotals" class="cost-detail-summary__item">
              预交金
              <b>{{ formatCostDetailMoney(totals.prepayNetBalance) }}</b>
            </span>
            <span class="cost-detail-summary__item">
              药品
              <b>{{ formatCostDetailMoney(totals.medicationTotal) }}</b>
            </span>
            <span class="cost-detail-summary__item">
              诊疗
              <b>{{ formatCostDetailMoney(totals.serviceTotal) }}</b>
            </span>
            <span class="cost-detail-summary__item">
              耗材
              <b>{{ formatCostDetailMoney(totals.deviceTotal) }}</b>
            </span>
            <span
              v-for="item in categoryTotals"
              :key="item.categoryCode ?? item.categoryDisplay"
              class="cost-detail-summary__item cost-detail-summary__item--sub"
            >
              {{ item.categoryDisplay ?? item.categoryCode }}
              <b>{{ formatCostDetailMoney(item.amount) }}</b>
            </span>
          </template>
        </div>

        <div class="cost-detail-summary__tail">
          <span v-if="encounterTotals" class="cost-detail-summary__grand">
            住院总合计
            <b>{{ formatCostDetailMoney(encounterTotals.grandTotal) }}</b>
          </span>
          <span v-if="totals" class="cost-detail-summary__grand">
            {{ domainGrandTotalLabel }}
            <b>{{ formatCostDetailMoney(totals.grandTotal) }}</b>
          </span>
          <span class="cost-detail-summary__count">
            {{ isDetailMode ? '明细' : '汇总' }} {{ activeLineCount }} 项
          </span>
        </div>
      </header>

      <div class="cost-detail-card__body">
        <ReportElTable
          v-if="isDetailMode"
          v-show="!showEmptyState"
          :loading="loading"
          :data="detailLines"
          height="100%"
          row-key="chargeItemId"
          class="cost-detail-table"
          :row-class-name="({ row }) => resolveDetailRowClassName(row)"
        >
          <ElTableColumn
            prop="itemName"
            label="项目名称"
            min-width="240"
            align="center"
            header-align="center"
            show-overflow-tooltip
          />
          <ElTableColumn
            prop="itemSpec"
            label="规格"
            min-width="140"
            align="center"
            header-align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.itemSpec || '—' }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            label="病案结算项"
            min-width="120"
            align="center"
            header-align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.mrSettlementTypeDisplay || '—' }}
            </template>
          </ElTableColumn>
          <ElTableColumn label="医保等级" min-width="64" align="center" header-align="center">
            <template #default="{ row }">
              {{ row.chrgitmLvText || '—' }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            label="数量"
            min-width="64"
            align="right"
            header-align="right"
            :class-name="REPORT_TABLE_NUM_CELL"
          >
            <template #default="{ row }">
              {{ formatCostDetailQuantity(row) }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            label="单价"
            min-width="72"
            align="right"
            header-align="right"
            :class-name="REPORT_TABLE_NUM_CELL"
          >
            <template #default="{ row }">
              {{ formatCostDetailUnitPrice(row.unitPrice) }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            label="金额"
            min-width="80"
            align="right"
            header-align="right"
            :class-name="`${REPORT_TABLE_NUM_CELL} ${REPORT_TABLE_AMOUNT_CELL}`"
          >
            <template #default="{ row }">
              {{ formatCostDetailMoney(row.totalPrice) }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            label="业务时间"
            min-width="148"
            align="center"
            header-align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ resolveCostDetailDisplayDateTime(row) }}
            </template>
          </ElTableColumn>
          <ElTableColumn label="费用状态" min-width="96" align="center" header-align="center">
            <template #default="{ row }">
              <ElTag
                v-if="row.statusDisplay"
                effect="light"
                :type="resolveStatusTagType(row.statusEnum)"
              >
                {{ row.statusDisplay }}
              </ElTag>
              <span v-else>—</span>
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="generateSourceDisplay"
            label="来源"
            min-width="88"
            align="center"
            header-align="center"
          >
            <template #default="{ row }">
              {{ row.generateSourceDisplay || '—' }}
            </template>
          </ElTableColumn>
        </ReportElTable>

        <ReportElTable
          v-else
          v-show="!showEmptyState"
          :loading="loading"
          :data="summaryLines"
          height="100%"
          class="cost-detail-table"
          :row-key="buildCostSummaryLineRowKey"
        >
          <ElTableColumn type="expand" width="40" align="center">
            <template #default="{ row }">
              <div class="cost-detail-summary-expand">
                <ReportElTable
                  :data="row.activityLines ?? []"
                  class="cost-detail-summary-expand__table"
                  :row-class-name="
                    ({ row: activityRow }) =>
                      resolveReportRefundRowClassName(isSummaryActivityCancelRow(activityRow))
                  "
                >
                  <ElTableColumn
                    label="业务时间"
                    min-width="148"
                    align="center"
                    header-align="center"
                    show-overflow-tooltip
                  >
                    <template #default="{ row: activityRow }">
                      {{ resolveCostDetailDisplayDateTime(activityRow) }}
                    </template>
                  </ElTableColumn>
                  <ElTableColumn label="操作" min-width="96" align="center">
                    <template #default="{ row: activityRow }">
                      {{ activityRow.activityTypeDisplay || '—' }}
                    </template>
                  </ElTableColumn>
                  <ElTableColumn
                    prop="operatorName"
                    label="操作人"
                    min-width="96"
                    show-overflow-tooltip
                  >
                    <template #default="{ row: activityRow }">
                      {{ activityRow.operatorName || '—' }}
                    </template>
                  </ElTableColumn>
                  <ElTableColumn
                    label="数量"
                    min-width="64"
                    align="right"
                    header-align="right"
                    :class-name="REPORT_TABLE_NUM_CELL"
                  >
                    <template #default="{ row: activityRow }">
                      {{ formatCostSummaryActivityQuantity(activityRow) }}
                    </template>
                  </ElTableColumn>
                  <ElTableColumn
                    label="总价"
                    min-width="80"
                    align="right"
                    header-align="right"
                    :class-name="`${REPORT_TABLE_NUM_CELL} ${REPORT_TABLE_AMOUNT_CELL}`"
                  >
                    <template #default="{ row: activityRow }">
                      {{ formatCostDetailMoney(activityRow.totalPrice) }}
                    </template>
                  </ElTableColumn>
                </ReportElTable>
                <div v-if="!row.activityLines?.length" class="cost-detail-summary-expand__empty">
                  暂无执行/划价明细
                </div>
              </div>
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="itemName"
            label="项目名称"
            min-width="240"
            align="center"
            header-align="center"
            show-overflow-tooltip
          />
          <ElTableColumn
            prop="itemSpec"
            label="规格"
            min-width="140"
            align="center"
            header-align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.itemSpec || '—' }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="categoryDisplay"
            label="类型"
            min-width="88"
            align="center"
            header-align="center"
            show-overflow-tooltip
          />
          <ElTableColumn
            label="病案结算项"
            min-width="120"
            align="center"
            header-align="center"
            show-overflow-tooltip
          >
            <template #default="{ row }">
              {{ row.mrSettlementTypeDisplay || '—' }}
            </template>
          </ElTableColumn>
          <ElTableColumn label="医保等级" min-width="64" align="center" header-align="center">
            <template #default="{ row }">
              {{ row.chrgitmLvText || '—' }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            label="单价"
            min-width="72"
            align="right"
            header-align="right"
            :class-name="REPORT_TABLE_NUM_CELL"
          >
            <template #default="{ row }">
              {{ formatCostDetailUnitPrice(row.unitPrice) }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            label="行合计"
            min-width="80"
            align="right"
            header-align="right"
            :class-name="`${REPORT_TABLE_NUM_CELL} ${REPORT_TABLE_AMOUNT_CELL}`"
          >
            <template #default="{ row }">
              {{ formatCostDetailMoney(row.lineTotalAmount) }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            label="数量"
            min-width="88"
            align="right"
            header-align="right"
            :class-name="REPORT_TABLE_NUM_CELL"
          >
            <template #default="{ row }">
              {{ formatCostSummaryQuantity(row) }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="expenseBlockDisplay"
            label="费用大类"
            min-width="96"
            align="center"
          />
        </ReportElTable>

        <div v-if="showEmptyState" class="cost-detail-empty">
          <ElEmpty description="当前查询条件下暂无费用数据" :image-size="88" />
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.cost-detail-page {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}

.cost-detail-card {
  background: #fff;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  box-shadow: 0 1px 2px rgb(15 23 42 / 4%);
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}

.cost-detail-toolbar {
  align-items: center;
  border-bottom: 1px solid var(--el-border-color-extra-light);
  display: flex;
  flex-shrink: 0;
  flex-wrap: wrap;
  gap: 8px 12px;
  justify-content: space-between;
  padding: 8px 12px;
}

.cost-detail-toolbar__left {
  align-items: center;
  display: flex;
  flex: 1 1 auto;
  flex-wrap: wrap;
  gap: 8px;
  min-width: 0;
}

.cost-detail-toolbar__pre-settle {
  align-items: center;
  display: inline-flex;
  flex-shrink: 0;
  gap: 6px;
}

.cost-detail-toolbar__hint-icon {
  color: var(--el-text-color-secondary);
  cursor: help;
  outline: none;
}

.cost-detail-toolbar__hint-icon:hover {
  color: var(--el-color-primary);
}

.cost-detail-toolbar__divider {
  background: var(--el-border-color);
  flex-shrink: 0;
  height: 20px;
  margin: 0 4px 0 2px;
  width: 1px;
}

.cost-detail-toolbar__actions {
  align-items: center;
  display: flex;
  flex: 0 0 auto;
  flex-wrap: nowrap;
  gap: 8px;
  margin-left: auto;
}

.cost-detail-toolbar__actions :deep(.el-button),
.cost-detail-toolbar__pre-settle :deep(.el-button) {
  height: 32px;
  margin: 0;
}

/* ElDatePicker 是子组件，scoped 须 :deep 才能压住 daterange 默认宽度 */
.cost-detail-toolbar__left :deep(.cost-detail-toolbar__date.el-date-editor) {
  --el-date-editor-daterange-width: 240px;
  box-sizing: border-box;
  flex: 0 0 240px;
  max-width: 240px;
  width: 240px;
}

.cost-detail-toolbar__left :deep(.cost-detail-toolbar__date .el-range-separator) {
  flex: none;
  padding: 0 4px;
  width: auto;
}

.cost-detail-toolbar__keyword {
  width: 168px;
}

.cost-detail-toolbar__category,
.cost-detail-toolbar__mr-settle {
  width: 168px;
}

.cost-detail-toolbar__status {
  width: 112px;
}

.cost-detail-viewbar {
  align-items: center;
  border-bottom: 1px solid var(--el-border-color-extra-light);
  display: flex;
  flex-shrink: 0;
  gap: 12px;
  justify-content: space-between;
  min-height: 40px;
  padding: 0 12px;
}

.cost-detail-viewbar__tabs {
  flex-shrink: 0;
}

.cost-detail-viewbar__tabs :deep(.el-tabs__header) {
  margin-bottom: 0;
}

.cost-detail-viewbar__tabs :deep(.el-tabs__nav-wrap::after) {
  display: none;
}

.cost-detail-viewbar__tabs :deep(.el-tabs__item) {
  font-size: 14px;
  height: 40px;
  line-height: 40px;
  min-width: 72px;
  padding: 0 16px;
}

.cost-detail-viewbar__tabs :deep(.el-tabs__active-bar) {
  height: 2px;
}

.cost-detail-viewbar__print {
  align-items: center;
  display: flex;
  flex-shrink: 0;
  gap: 8px;
}

.cost-detail-viewbar__print :deep(.el-button),
.cost-detail-viewbar__print :deep(.el-button-group .el-button) {
  height: 32px;
  margin: 0;
}

/* 预览：蓝色字/边，hover 保持浅底不填实色 */
.cost-detail-viewbar__print :deep(.cost-detail-btn--preview.el-button) {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary-light-5);
}

.cost-detail-viewbar__print :deep(.cost-detail-btn--preview.el-button:hover),
.cost-detail-viewbar__print :deep(.cost-detail-btn--preview.el-button:focus) {
  color: var(--el-color-primary);
  background-color: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary-light-3);
}

.cost-detail-viewbar__print :deep(.cost-detail-btn--preview.el-button:active) {
  color: var(--el-color-primary);
  background-color: var(--el-color-primary-light-8);
  border-color: var(--el-color-primary);
}

.cost-detail-summary {
  align-items: center;
  border-bottom: 1px solid var(--el-border-color-lighter);
  display: flex;
  flex-shrink: 0;
  flex-wrap: nowrap;
  gap: 12px;
  min-height: 36px;
  padding: 6px 12px;
}

.cost-detail-summary__amounts {
  align-items: center;
  display: flex;
  flex: 1 1 auto;
  flex-wrap: wrap;
  gap: 0;
  min-width: 0;
  overflow: visible;
}

.cost-detail-summary__item {
  align-items: baseline;
  color: var(--el-text-color-regular);
  display: inline-flex;
  flex-shrink: 0;
  font-size: 13px;
  gap: 4px;
  padding: 0 10px;
  position: relative;
  white-space: nowrap;
}

.cost-detail-summary__item:first-child {
  padding-left: 0;
}

.cost-detail-summary__item:not(:first-child)::before {
  background: var(--el-border-color);
  content: '';
  height: 12px;
  left: 0;
  position: absolute;
  top: 50%;
  transform: translateY(-50%);
  width: 1px;
}

.cost-detail-summary__item b {
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

.cost-detail-summary__item--sub {
  color: var(--el-text-color-secondary);
}

.cost-detail-summary__item--sub b {
  color: var(--el-text-color-primary);
  font-weight: 600;
}

.cost-detail-summary__split {
  background: var(--el-border-color);
  flex-shrink: 0;
  height: 14px;
  margin: 0 4px;
  width: 1px;
}

.cost-detail-summary__tail {
  align-items: baseline;
  display: flex;
  flex-shrink: 0;
  gap: 12px;
  white-space: nowrap;
}

.cost-detail-summary__grand {
  align-items: baseline;
  color: var(--el-color-primary);
  display: inline-flex;
  font-size: 13px;
  font-weight: 500;
  gap: 4px;
  white-space: nowrap;
}

.cost-detail-summary__grand b {
  font-size: 16px;
  font-variant-numeric: tabular-nums;
  font-weight: 700;
}

.cost-detail-summary__count {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  white-space: nowrap;
}

.cost-detail-card__body {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
  /* 与表头贴齐，减少卡片内边距造成的「浮层感」 */
  padding: 0;
}

.cost-detail-table {
  flex: 1;
  min-height: 0;
}

.cost-detail-empty {
  align-items: center;
  display: flex;
  flex: 1;
  justify-content: center;
  min-height: 240px;
}

/* 退费高亮底色（冲销标红由报表 REPORT_TABLE_REFUND_ROW 统一处理） */
.cost-detail-page :deep(.cost-detail-row--refund > td.el-table__cell),
.cost-detail-page :deep(.cost-detail-row--refund > td.el-table-fixed-column--left),
.cost-detail-page :deep(.cost-detail-row--refund > td.el-table-fixed-column--right) {
  background-color: var(--el-color-warning-light-9);
}

.cost-detail-summary-expand {
  padding: 4px 12px 8px 40px;
}

.cost-detail-summary-expand__table {
  width: 100%;
}

.cost-detail-summary-expand__empty {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  padding: 8px 0;
  text-align: center;
}
</style>

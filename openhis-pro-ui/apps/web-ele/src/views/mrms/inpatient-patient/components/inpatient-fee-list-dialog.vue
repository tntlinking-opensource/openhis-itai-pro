<script setup lang="ts">
/**
 * 住院患者 · 费用清单弹窗：优先展示病案首页费用结算（两列通用表格），明细汇总另页签保留。
 */
import type { HomepageListRow } from '../../homepage/homepage-list.types';
import type { HomepageFeeItemKey, HomepageFormModel } from '../../homepage/homepage-form.types';
import type { NurseStationModulePatient } from '#/views/inpatient/nurse-station/components/nurse-station-module-patient.types';
import type { NurseStationCostDetailStatusFilter } from '#/api/inpatient/nurse-station/inpatient-nurse-station-cost-detail.types';
import type { TableColumnCtx } from 'element-plus';

import { computed, defineAsyncComponent, ref, watch } from 'vue';

import {
  ElButton,
  ElEmpty,
  ElMessage,
  ElTable,
  ElTableColumn,
  ElTabPane,
  ElTabs,
  ElTag,
} from 'element-plus';

import { loadHomepagePageApi, refreshAutoFillApi } from '#/api/mrms';
import AppDialog from '#/components/app-dialog.vue';
import { formatMoneyDisplay } from '#/utils/format/money-scale';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { parseAgeTextToNumber } from '#/views/inpatient/nurse-station/services/map-inpatient-nurse-station-api';

import { HOMEPAGE_FEE_ITEM_OPTIONS } from '../../mrms.constants';
import {
  homepageToFormModel,
  mergeCaseRecordIntoFormModel,
  sectionsToRefreshCodes,
} from '../../homepage/homepage-form.util';

defineOptions({ name: 'MrmsInpatientFeeListDialog' });

const visible = defineModel<boolean>({ required: true });

const props = defineProps<{
  /** 当前列表行；关闭后由父级清空 */
  row: HomepageListRow | null;
}>();

type FeeListTab = 'detail' | 'settle';

/** 费用结算行（与首页 HOMEPAGE_FEE_ITEM_OPTIONS 同序） */
interface FeeSettleRow {
  key: HomepageFeeItemKey;
  category: string;
  label: string;
  /** 同大类首行展示类名 */
  showCategory: boolean;
  categoryRowspan: number;
}

const activeTab = ref<FeeListTab>('settle');
const loading = ref(false);
const refreshing = ref(false);
const feeModel = ref<HomepageFormModel | null>(null);
const caseRecordId = ref('');
/** 明细汇总页签挂载过再保留，避免反复销毁 */
const detailMounted = ref(false);

const CostDetails = defineAsyncComponent(
  () => import('#/views/inpatient/nurse-station/cost-details/index.vue'),
);

const feeRows = computed<FeeSettleRow[]>(() => {
  const rows: FeeSettleRow[] = [];
  let i = 0;
  const list = HOMEPAGE_FEE_ITEM_OPTIONS;
  while (i < list.length) {
    const start = list[i]!;
    let span = 1;
    while (i + span < list.length && list[i + span]!.category === start.category) {
      span += 1;
    }
    for (let j = 0; j < span; j += 1) {
      const item = list[i + j]!;
      rows.push({
        key: item.key as HomepageFeeItemKey,
        category: item.category,
        label: item.label,
        showCategory: j === 0,
        categoryRowspan: j === 0 ? span : 0,
      });
    }
    i += span;
  }
  return rows;
});

/**
 * 按大类切两列，尽量均分行数且不拆开同一费用类型。
 */
const feeColumnPair = computed(() => {
  const rows = feeRows.value;
  if (rows.length === 0) {
    return { left: [] as FeeSettleRow[], right: [] as FeeSettleRow[] };
  }
  const groups: FeeSettleRow[][] = [];
  let cursor = 0;
  while (cursor < rows.length) {
    const span = Math.max(1, rows[cursor]!.categoryRowspan);
    groups.push(rows.slice(cursor, cursor + span));
    cursor += span;
  }
  const total = rows.length;
  const target = Math.ceil(total / 2);
  let leftCount = 0;
  let splitAt = groups.length;
  for (let g = 0; g < groups.length; g += 1) {
    const next = leftCount + (groups[g]?.length ?? 0);
    if (next >= target) {
      splitAt = g + 1;
      break;
    }
    leftCount = next;
  }
  const left = groups.slice(0, splitAt).flat();
  const right = groups.slice(splitAt).flat();
  return { left, right };
});

const dialogTitle = computed(() => {
  const name = props.row?.patientName?.trim() || '患者';
  return `费用清单 · ${name}`;
});

const totalFeeText = computed(() => formatAmount(feeModel.value?.medfee_sumamt));
const selfPayText = computed(() => formatAmount(feeModel.value?.selfpay_amt));

const preferredDateFrom = computed(() => {
  const raw = props.row?.admTime?.trim();
  return raw ? raw.slice(0, 10) : undefined;
});

const preferredDateTo = computed(() => {
  const raw = props.row?.dscgTime?.trim();
  if (raw) {
    return raw.slice(0, 10);
  }
  const today = new Date();
  const y = today.getFullYear();
  const m = String(today.getMonth() + 1).padStart(2, '0');
  const d = String(today.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
});

const preferredStatusEnum = computed<NurseStationCostDetailStatusFilter | undefined>(() =>
  props.row?.settledCode === '1' ? 'SETTLED' : 'PENDING_SETTLEMENT',
);

const nursePatients = computed<NurseStationModulePatient[]>(() => {
  const current = props.row;
  if (!current?.encounterId) {
    return [];
  }
  const encId = preserveApiIdForRequest(current.encounterId);
  if (!encId) {
    return [];
  }
  const wardDisplay = (current.wardName ?? '').trim() || '-';
  return [
    {
      id: encId,
      patientId: preserveApiIdForRequest(current.patientId) || undefined,
      encounterBusNo: current.iptNo,
      admissionAt: current.admTime,
      dischargeAt: current.dscgTime,
      bedNo: (current.bedName ?? '').trim(),
      name: current.patientName || '',
      gender: '',
      age: parseAgeTextToNumber(current.ageText),
      nurseLevel: '',
      diagnosis: current.dischargeDiagnosisText,
      organizationName: current.admDeptName,
      regionName: wardDisplay,
      wardName: wardDisplay,
      pendingAudit: 0,
      pendingExecute: 0,
      riskTags: [],
    },
  ];
});

/** 金额展示；空值用 em dash */
function formatAmount(value?: number | null): string {
  if (value == null || Number.isNaN(Number(value))) {
    return '—';
  }
  return formatMoneyDisplay(value);
}

/** 原始数值 */
function feeRaw(key: HomepageFeeItemKey): number | null {
  const raw = feeModel.value?.[key];
  if (raw == null || Number.isNaN(Number(raw))) {
    return null;
  }
  return Number(raw);
}

/** 读取分项金额文案 */
function feeAmount(key: HomepageFeeItemKey): string {
  return formatAmount(feeRaw(key));
}

/** ElTable 费用类型列合并 */
function feeCategorySpanMethod({
  row,
  columnIndex,
}: {
  row: FeeSettleRow;
  column: TableColumnCtx<FeeSettleRow>;
  rowIndex: number;
  columnIndex: number;
}) {
  if (columnIndex !== 0) {
    return { rowspan: 1, colspan: 1 };
  }
  if (row.showCategory) {
    return { rowspan: row.categoryRowspan, colspan: 1 };
  }
  return { rowspan: 0, colspan: 0 };
}

/** 打开时加载首页费用快照；默认落在费用结算页签 */
async function loadFeeSettle() {
  const row = props.row;
  if (!row) {
    return;
  }
  const encounterId = preserveApiIdForRequest(row.encounterId);
  const recordId = preserveApiIdForRequest(row.caseRecordId);
  if (!encounterId && !recordId) {
    ElMessage.warning('缺少就诊主键，无法加载费用结算');
    return;
  }
  loading.value = true;
  feeModel.value = null;
  caseRecordId.value = '';
  try {
    const page = await loadHomepagePageApi({
      caseRecordId: recordId || undefined,
      encounterId: recordId ? undefined : encounterId,
    });
    let form = homepageToFormModel(page.homepage, encounterId);
    form = mergeCaseRecordIntoFormModel(form, page.caseRecord);
    feeModel.value = form;
    caseRecordId.value = preserveApiIdForRequest(form.caseRecordId || page.caseRecord?.caseRecordId) || '';
  } catch (error) {
    const message = error instanceof Error ? error.message : '加载费用结算失败';
    ElMessage.error(message);
  } finally {
    loading.value = false;
  }
}

/** 重新统计：与病案首页费用章同接口 */
async function handleRefreshFee() {
  const id = caseRecordId.value;
  if (!id) {
    ElMessage.warning('尚未建档，无法重新统计；请先打开病案首页保存');
    return;
  }
  refreshing.value = true;
  try {
    const data = await refreshAutoFillApi({
      caseRecordId: id,
      sections: sectionsToRefreshCodes('fee'),
      forceOverwrite: false,
    });
    const encounterId = preserveApiIdForRequest(props.row?.encounterId);
    feeModel.value = homepageToFormModel(data, encounterId);
    ElMessage.success('已重新统计费用');
  } catch (error) {
    const message = error instanceof Error ? error.message : '重新统计失败';
    ElMessage.error(message);
  } finally {
    refreshing.value = false;
  }
}

watch(visible, (open) => {
  if (!open) {
    activeTab.value = 'settle';
    feeModel.value = null;
    caseRecordId.value = '';
    detailMounted.value = false;
    return;
  }
  activeTab.value = 'settle';
  void loadFeeSettle();
});

watch(activeTab, (tab) => {
  if (tab === 'detail') {
    detailMounted.value = true;
  }
});
</script>

<template>
  <AppDialog
    v-model="visible"
    :title="dialogTitle"
    width="1280px"
    top="2vh"
    destroy-on-close
    class="mrms-fee-list-dialog"
  >
    <div v-loading="loading" class="fee-list-dlg">
      <div class="fee-list-dlg__meta">
        <span class="fee-list-dlg__meta-name">{{ row?.patientName || '—' }}</span>
        <span class="fee-list-dlg__meta-sep" aria-hidden="true" />
        <span class="fee-list-dlg__meta-item">
          住院号 <em>{{ row?.iptNo || '—' }}</em>
        </span>
        <span v-if="row?.admDeptName" class="fee-list-dlg__meta-item">{{ row.admDeptName }}</span>
        <ElTag
          size="small"
          effect="light"
          round
          :type="row?.settledCode === '1' ? 'success' : 'warning'"
        >
          {{ row?.settledCode === '1' ? '已结算' : '未结算' }}
        </ElTag>
      </div>

      <ElTabs v-model="activeTab" class="fee-list-dlg__tabs">
        <ElTabPane label="费用结算" name="settle" lazy>
          <div class="fee-settle">
            <div class="fee-settle__summary">
              <div class="fee-settle__summary-main">
                <div class="fee-settle__stat">
                  <span class="fee-settle__stat-label">总费用</span>
                  <span
                    class="fee-settle__stat-value"
                    :class="{ 'is-empty': totalFeeText === '—' }"
                  >
                    <template v-if="totalFeeText === '—'">暂无</template>
                    <template v-else><i>¥</i>{{ totalFeeText }}</template>
                  </span>
                </div>
                <div class="fee-settle__stat-divider" aria-hidden="true" />
                <div class="fee-settle__stat">
                  <span class="fee-settle__stat-label">自付金额</span>
                  <span
                    class="fee-settle__stat-value fee-settle__stat-value--muted"
                    :class="{ 'is-empty': selfPayText === '—' }"
                  >
                    <template v-if="selfPayText === '—'">暂无</template>
                    <template v-else><i>¥</i>{{ selfPayText }}</template>
                  </span>
                </div>
              </div>
              <ElButton
                text
                type="primary"
                size="small"
                :loading="refreshing"
                :disabled="!caseRecordId"
                @click="handleRefreshFee"
              >
                重新统计
              </ElButton>
            </div>

            <ElEmpty v-if="!loading && !feeModel" description="暂无费用结算数据" />
            <div v-else-if="feeModel" class="fee-settle__columns">
              <ElTable
                :data="feeColumnPair.left"
                border
                stripe
                :span-method="feeCategorySpanMethod"
              >
                <ElTableColumn prop="category" label="费用类型" width="136" show-overflow-tooltip />
                <ElTableColumn prop="label" label="费用项目" min-width="148" show-overflow-tooltip />
                <ElTableColumn label="金额（元）" width="116" align="right">
                  <template #default="{ row }">
                    {{ feeAmount(row.key) }}
                  </template>
                </ElTableColumn>
              </ElTable>
              <ElTable
                :data="feeColumnPair.right"
                border
                stripe
                :span-method="feeCategorySpanMethod"
              >
                <ElTableColumn prop="category" label="费用类型" width="136" show-overflow-tooltip />
                <ElTableColumn prop="label" label="费用项目" min-width="148" show-overflow-tooltip />
                <ElTableColumn label="金额（元）" width="116" align="right">
                  <template #default="{ row }">
                    {{ feeAmount(row.key) }}
                  </template>
                </ElTableColumn>
              </ElTable>
            </div>
          </div>
        </ElTabPane>

        <ElTabPane label="明细汇总" name="detail" lazy>
          <div v-if="detailMounted" class="fee-detail">
            <CostDetails
              :patients="nursePatients"
              hide-patient-header
              hide-clinical-pre-settle
              :preferred-date-from="preferredDateFrom"
              :preferred-date-to="preferredDateTo"
              :preferred-status-enum="preferredStatusEnum"
            />
          </div>
        </ElTabPane>
      </ElTabs>
    </div>
  </AppDialog>
</template>

<style scoped>
.fee-list-dlg {
  display: flex;
  flex-direction: column;
  height: min(88vh, 920px);
  min-height: 560px;
}

.fee-list-dlg__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 10px;
  flex-shrink: 0;
  margin-bottom: 4px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--el-border-color-extra-light);
}

.fee-list-dlg__meta-name {
  font-size: 16px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  letter-spacing: 0.02em;
}

.fee-list-dlg__meta-sep {
  width: 1px;
  height: 12px;
  background: var(--el-border-color);
}

.fee-list-dlg__meta-item {
  font-size: 14px;
  color: var(--el-text-color-regular);
}

.fee-list-dlg__meta-item em {
  font-style: normal;
  color: var(--el-text-color-primary);
  font-variant-numeric: tabular-nums;
}

.fee-list-dlg__tabs {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}

.fee-list-dlg__tabs :deep(.el-tabs__header) {
  flex-shrink: 0;
  margin-bottom: 10px;
}

.fee-list-dlg__tabs :deep(.el-tabs__nav-wrap::after) {
  height: 1px;
}

.fee-list-dlg__tabs :deep(.el-tabs__content) {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}

.fee-list-dlg__tabs :deep(.el-tab-pane) {
  height: 100%;
}

.fee-settle {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: auto;
}

.fee-settle__summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-shrink: 0;
  margin-bottom: 12px;
  padding: 10px 14px;
  background: var(--el-fill-color-lighter);
  border-radius: 6px;
}

.fee-settle__summary-main {
  display: flex;
  align-items: center;
  gap: 20px;
  min-width: 0;
}

.fee-settle__stat {
  display: flex;
  align-items: baseline;
  gap: 8px;
  min-width: 0;
}

.fee-settle__stat-label {
  font-size: 14px;
  color: var(--el-text-color-regular);
  white-space: nowrap;
}

.fee-settle__stat-value {
  font-size: 22px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-primary);
  letter-spacing: 0.01em;
  line-height: 1.2;
}

.fee-settle__stat-value.is-empty {
  font-size: 14px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}

.fee-settle__stat-value i {
  font-style: normal;
  font-size: 14px;
  font-weight: 500;
  margin-right: 2px;
  color: var(--el-text-color-regular);
}

.fee-settle__stat-value--muted {
  font-size: 20px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.fee-settle__stat-value--muted.is-empty {
  font-size: 14px;
  font-weight: 400;
  color: var(--el-text-color-secondary);
}

.fee-settle__columns :deep(.el-table) {
  font-size: 14px;
}

.fee-settle__columns :deep(.el-table__header th.el-table__cell) {
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.fee-settle__stat-divider {
  width: 1px;
  height: 22px;
  background: var(--el-border-color-light);
  flex-shrink: 0;
}

.fee-settle__columns {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  align-items: start;
}

.fee-detail {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.fee-detail :deep(.cost-details-page) {
  flex: 1;
  min-height: 0;
  height: 100%;
  padding: 0;
}
</style>

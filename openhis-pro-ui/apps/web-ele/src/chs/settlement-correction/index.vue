<script setup lang="ts">
/** 医保结算冲正台列表（L2）。 */
import type { CorrectableTxnRow } from '#/chs/api/settlement-correction';
import type { PageParams } from '#/types/api-response';

import { computed, onMounted, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  ElAlert,
  ElButton,
  ElDatePicker,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import {
  correctByInvokeLogIdsApi,
  pageCorrectableTxnApi,
} from '#/chs/api/settlement-correction';
import { useRequest } from '#/hooks/use-request';

defineOptions({ name: 'ChsSettlementCorrectionPage' });

interface CorrectionQuery extends PageParams {
  dateRange?: string[];
  oinfno?: string;
  successFlag?: string;
  msgid?: string;
  contractBusNo?: string;
  encounterBusNo?: string;
  patientName?: string;
  chrgBchno?: string;
  /** 'true' | 'false' */
  excludeCorrectedFlag?: string;
}

function pad2(n: number) {
  return String(n).padStart(2, '0');
}

function formatLocalDateTime(d: Date, endOfDay = false): string {
  const y = d.getFullYear();
  const m = pad2(d.getMonth() + 1);
  const day = pad2(d.getDate());
  if (endOfDay) {
    return `${y}-${m}-${day} 23:59:59`;
  }
  return `${y}-${m}-${day} 00:00:00`;
}

function defaultDateRange(): string[] {
  const end = new Date();
  const start = new Date();
  start.setDate(end.getDate() - 2);
  return [formatLocalDateTime(start, false), formatLocalDateTime(end, true)];
}

const queryParams = ref<CorrectionQuery>({
  pageNo: 1,
  pageSize: 20,
  dateRange: defaultDateRange(),
  excludeCorrectedFlag: 'true',
});

const tableData = ref<CorrectableTxnRow[]>([]);
const total = ref(0);
const selection = ref<CorrectableTxnRow[]>([]);
const correcting = ref(false);

/** 序号列（随分页偏移） */
function rowIndexMethod(index: number) {
  const pageNo = queryParams.value.pageNo ?? 1;
  const pageSize = queryParams.value.pageSize ?? 20;
  return (pageNo - 1) * pageSize + index + 1;
}

/** 空单元格占位 */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

function formatDisplayTime(value: unknown): string {
  const raw = String(value ?? '').trim();
  if (!raw) return '--';
  return raw.replace('T', ' ').slice(0, 19);
}

/** 行是否可勾选冲正 */
function rowSelectable(row: CorrectableTxnRow): boolean {
  return row.correctable === true;
}

function emptyToUndef(v?: string) {
  const t = String(v ?? '').trim();
  return t || undefined;
}

function buildPageParams(q: CorrectionQuery) {
  const range = q.dateRange;
  if (!range?.[0] || !range?.[1]) {
    throw new Error('请选择调用时间范围');
  }
  let success: boolean | undefined;
  if (q.successFlag === 'true') success = true;
  else if (q.successFlag === 'false') success = false;

  return {
    pageNo: q.pageNo ?? 1,
    pageSize: q.pageSize ?? 20,
    createdFrom: range[0],
    createdTo: range[1],
    oinfno: emptyToUndef(q.oinfno),
    success,
    msgid: emptyToUndef(q.msgid),
    contractBusNo: emptyToUndef(q.contractBusNo),
    encounterBusNo: emptyToUndef(q.encounterBusNo),
    patientName: emptyToUndef(q.patientName),
    chrgBchno: emptyToUndef(q.chrgBchno),
    excludeCorrected: q.excludeCorrectedFlag !== 'false',
  };
}

const { loading: pageLoading, run: runPageQuery } = useRequest(pageCorrectableTxnApi, {
  manual: true,
  onSuccess: (result) => {
    tableData.value = result.content;
    total.value = result.totalCount;
    selection.value = [];
  },
});

async function loadList(params?: CorrectionQuery) {
  const merged = { ...queryParams.value, ...(params ?? {}) };
  try {
    const apiParams = buildPageParams(merged);
    await runPageQuery(apiParams);
  } catch (e) {
    ElMessage.warning(e instanceof Error ? e.message : '查询参数无效');
  }
}

/** 触发查询（回第一页） */
function handleSearch() {
  queryParams.value.pageNo = 1;
  void loadList(queryParams.value);
}

function handleReset() {
  queryParams.value = {
    pageNo: 1,
    pageSize: queryParams.value.pageSize ?? 20,
    dateRange: defaultDateRange(),
    excludeCorrectedFlag: 'true',
  };
  void loadList(queryParams.value);
}

function handlePagination(pagination: { page: number; limit: number }) {
  queryParams.value.pageNo = pagination.page;
  queryParams.value.pageSize = pagination.limit;
  void loadList(queryParams.value);
}

function handleSelectionChange(rows: CorrectableTxnRow[]) {
  selection.value = rows;
}

const selectedCorrectable = computed(() =>
  selection.value.filter((row) => row.correctable === true && row.invokeLogId != null),
);

async function handleCorrectSelected() {
  const rows = selectedCorrectable.value;
  if (rows.length === 0) {
    ElMessage.warning('请先勾选可冲正的交易');
    return;
  }
  const risky = rows.filter((r) => String(r.riskHint ?? '').trim());
  const lines = [
    `即将对 ${rows.length} 笔原交易发起【2601】冲正。`,
    '冲正不可随意撤销，请确认平台侧确需取消该笔数据。',
  ];
  if (risky.length > 0) {
    lines.push(`其中 ${risky.length} 笔为平台成功交易，风险更高。`);
  }
  try {
    await ElMessageBox.confirm(lines.join('\n'), '确认冲正', {
      type: 'warning',
      confirmButtonText: '确认冲正',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }

  correcting.value = true;
  try {
    const result = await correctByInvokeLogIdsApi(
      rows.map((r) => r.invokeLogId!).filter((id) => id !== ''),
    );
    const ok = result.successCount ?? 0;
    const fail = result.failCount ?? 0;
    if (fail === 0) {
      ElMessage.success(`冲正完成：成功 ${ok} 笔`);
    } else {
      const failMsgs = (result.items ?? [])
        .filter((i) => i.success === false)
        .map((i) => `${i.oinfno || ''} ${i.omsgid || ''}: ${i.message || '失败'}`)
        .slice(0, 5);
      ElMessage.warning(
        `冲正结束：成功 ${ok}，失败 ${fail}${failMsgs.length ? `。${failMsgs.join('；')}` : ''}`,
      );
    }
    await loadList(queryParams.value);
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '冲正失败');
  } finally {
    correcting.value = false;
  }
}

onMounted(() => {
  void loadList();
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <L2ListShell
      class="h-full min-h-0 flex-1"
      :total="total"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar
          :searching="pageLoading || correcting"
          @search="handleSearch"
          @reset="handleReset"
        >
          <L2QueryField label="调用时间" wide>
            <ElDatePicker
              v-model="queryParams.dateRange"
              type="datetimerange"
              value-format="YYYY-MM-DD HH:mm:ss"
              range-separator="至"
              start-placeholder="开始"
              end-placeholder="结束"
              :clearable="false"
              @change="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="原交易">
            <ElSelect v-model="queryParams.oinfno" clearable placeholder="全部可冲正" @change="handleSearch">
              <ElOption label="2102 药店结算" value="2102" />
              <ElOption label="2207 门诊结算" value="2207" />
              <ElOption label="2208 门诊结算撤销" value="2208" />
              <ElOption label="2304 住院结算" value="2304" />
              <ElOption label="2305 住院结算撤销" value="2305" />
              <ElOption label="2401 入院办理" value="2401" />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="原结果">
            <ElSelect v-model="queryParams.successFlag" clearable placeholder="全部" @change="handleSearch">
              <ElOption label="成功" value="true" />
              <ElOption label="失败" value="false" />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="已冲正">
            <ElSelect v-model="queryParams.excludeCorrectedFlag" @change="handleSearch">
              <ElOption label="本页隐藏" value="true" />
              <ElOption label="显示" value="false" />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="原报文ID">
            <ElInput
              v-model="queryParams.msgid"
              clearable
              placeholder="omsgid"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="患者姓名">
            <ElInput
              v-model="queryParams.patientName"
              clearable
              placeholder="模糊匹配"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="就诊号">
            <ElInput
              v-model="queryParams.encounterBusNo"
              clearable
              placeholder="院内就诊号"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="契约号">
            <ElInput
              v-model="queryParams.contractBusNo"
              clearable
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="收费批次">
            <ElInput
              v-model="queryParams.chrgBchno"
              clearable
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>
      <template #toolbar>
        <div class="flex w-full flex-wrap items-start gap-3">
          <ElAlert
            class="min-w-0 flex-1"
            type="warning"
            :closable="false"
            show-icon
            title="运维冲正台：列出可被【2601】冲正的原交易（2102/2207/2208/2304/2305/2401）。默认隐藏本页已冲正记录；仅勾选「可冲正」行后发起。成功结算冲正会取消平台侧数据，请谨慎。"
          />
          <ElButton
            type="danger"
            :disabled="selectedCorrectable.length === 0"
            :loading="correcting"
            @click="handleCorrectSelected"
          >
            冲正所选（{{ selectedCorrectable.length }}）
          </ElButton>
        </div>
      </template>
      <ElTable
        v-loading="pageLoading || correcting"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="invokeLogId"
        :header-cell-style="{
          background: '#f5f7fa',
          color: '#303133',
          fontWeight: '600',
          borderColor: '#b0b5bf',
        }"
        :cell-style="{ borderColor: '#b0b5bf' }"
        @selection-change="handleSelectionChange"
      >
        <ElTableColumn
          type="selection"
          width="48"
          align="center"
          :selectable="rowSelectable"
        />
        <ElTableColumn type="index" label="序号" width="56" align="center" :index="rowIndexMethod" />
        <ElTableColumn prop="createdAt" label="时间" width="168" align="center">
          <template #default="{ row }">{{ formatDisplayTime(row.createdAt) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="oinfno" label="原交易" min-width="160" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            <span>
              {{ cellText(row.oinfno) }}
              <template v-if="row.oinfname"> · {{ row.oinfname }}</template>
            </span>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="success" label="原结果" width="88" align="center">
          <template #default="{ row }">
            <ElTag v-if="row.success === true" type="success" effect="light">成功</ElTag>
            <ElTag v-else-if="row.success === false" type="danger" effect="light">失败</ElTag>
            <span v-else>--</span>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="omsgid" label="原报文ID" width="160" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.omsgid) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="psnNo" label="人员编号" width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.psnNo) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="patientName" label="患者" width="100" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.patientName) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="encounterBusNo" label="就诊号" width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.encounterBusNo) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="contractBusNo" label="契约" width="120" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.contractBusNo) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="chrgBchno" label="批次号" width="120" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.chrgBchno) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="correctable" label="可冲正" width="120" align="center">
          <template #default="{ row }">
            <ElTag v-if="row.correctable" type="success" effect="light">可冲正</ElTag>
            <ElTag v-else type="info" effect="light">
              {{ row.uncorrectableReason || '不可冲正' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="riskHint" label="提示" min-width="180" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.riskHint) }}</template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>
  </Page>
</template>

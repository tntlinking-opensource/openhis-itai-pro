<script setup lang="ts">
/**
 * 医保网关调用日志（L2）：yb_invoke_log 分页查询与详情。
 */
import type { InvokeLogDetail, InvokeLogRow } from '#/chs/api/invoke-log';
import type { PageParams } from '#/types/api-response';

import { computed, onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  ElAlert,
  ElButton,
  ElDatePicker,
  ElDescriptions,
  ElDescriptionsItem,
  ElInput,
  ElMessage,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import { getInvokeLogDetailApi, pageInvokeLogApi } from '#/chs/api/invoke-log';
import AppDialog from '#/components/app-dialog.vue';
import { useRequest } from '#/hooks/use-request';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'ChsInvokeLogPage' });

interface InvokeLogQuery extends PageParams {
  /** QuickDateRange：YYYY-MM-DD HH:mm:ss */
  dateRange?: string[];
  infno?: string;
  /** 'true' | 'false' | undefined */
  successFlag?: string;
  msgid?: string;
  contractBusNo?: string;
  encounterBusNo?: string;
  patientName?: string;
  encounterId?: string;
  chrgBchno?: string;
  paymentDraftId?: string;
  settlementRecordId?: string;
  errMsgKeyword?: string;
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

/** 默认近 3 天（含今天） */
function defaultDateRange(): string[] {
  const end = new Date();
  const start = new Date();
  start.setDate(end.getDate() - 2);
  return [formatLocalDateTime(start, false), formatLocalDateTime(end, true)];
}

const queryParams = reactive<InvokeLogQuery>({
  pageNo: 1,
  pageSize: 20,
  dateRange: defaultDateRange(),
  infno: '',
  successFlag: '',
  msgid: '',
  contractBusNo: '',
  encounterBusNo: '',
  patientName: '',
  encounterId: '',
  chrgBchno: '',
  paymentDraftId: '',
  settlementRecordId: '',
  errMsgKeyword: '',
});

const tableData = ref<InvokeLogRow[]>([]);
const total = ref(0);

const detailVisible = ref(false);
const detail = ref<InvokeLogDetail | null>(null);

/** 报文全文弹窗（格式化后的请求/响应） */
const payloadVisible = ref(false);
const payloadTitle = ref('');
const payloadText = ref('');

const tableHeaderStyle = {
  background: '#f5f7fa',
  color: '#303133',
  fontWeight: '600',
  borderColor: '#b0b5bf',
} as const;

const tableCellStyle = { borderColor: '#b0b5bf' } as const;

/** 报文尽量格式化为可读 JSON；非 JSON 原文返回 */
function formatJsonText(raw?: string | null): string {
  const text = String(raw ?? '').trim();
  if (!text) return '';
  try {
    return JSON.stringify(JSON.parse(text), null, 2);
  } catch {
    return text;
  }
}

/** 详情内预览用的格式化请求/响应 */
const formattedRequestJson = computed(() => formatJsonText(detail.value?.requestJson));
const formattedResponseJson = computed(() => formatJsonText(detail.value?.responseJson));

/** 跨页连续序号 */
function rowIndexMethod(index: number) {
  return (queryParams.pageNo - 1) * (queryParams.pageSize || 20) + index + 1;
}

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 列表/详情时间展示：去掉 T，截到秒 */
function formatDisplayTime(value: unknown): string {
  const raw = String(value ?? '').trim();
  if (!raw) return '--';
  return raw.replace('T', ' ').slice(0, 19);
}

function emptyToUndef(v?: string) {
  const t = String(v ?? '').trim();
  return t || undefined;
}

function toOptionalId(v?: string) {
  const t = emptyToUndef(v);
  if (!t) return undefined;
  if (!/^\d+$/.test(t)) return undefined;
  return t;
}

function buildPageParams(q: InvokeLogQuery) {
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
    infno: emptyToUndef(q.infno),
    success,
    msgid: emptyToUndef(q.msgid),
    contractBusNo: emptyToUndef(q.contractBusNo),
    encounterBusNo: emptyToUndef(q.encounterBusNo),
    patientName: emptyToUndef(q.patientName),
    encounterId: toOptionalId(q.encounterId),
    chrgBchno: emptyToUndef(q.chrgBchno),
    paymentDraftId: toOptionalId(q.paymentDraftId),
    settlementRecordId: toOptionalId(q.settlementRecordId),
    errMsgKeyword: emptyToUndef(q.errMsgKeyword),
  };
}

const { loading: pageLoading, run: runPageQuery } = useRequest(pageInvokeLogApi, {
  manual: true,
  onSuccess: (result) => {
    tableData.value = result.content;
    total.value = result.totalCount;
  },
});

const { loading: detailLoading, run: runDetail } = useRequest(getInvokeLogDetailApi, {
  manual: true,
  onSuccess: (result) => {
    detail.value = result;
    detailVisible.value = true;
  },
});

/** 拉取分页列表 */
async function loadList() {
  try {
    const apiParams = buildPageParams(queryParams);
    await runPageQuery(apiParams);
  } catch (e) {
    ElMessage.warning(e instanceof Error ? e.message : '查询参数无效');
  }
}

/** 查询（回到第一页） */
function handleSearch() {
  queryParams.pageNo = 1;
  void loadList();
}

/** Input 回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 下拉变更即搜 */
function handleFilterChange() {
  handleSearch();
}

/** 调用时间变更即搜 */
function handleDateRangeChange() {
  handleSearch();
}

/** 重置筛选 */
function handleReset() {
  queryParams.pageNo = 1;
  queryParams.pageSize = queryParams.pageSize ?? 20;
  queryParams.dateRange = defaultDateRange();
  queryParams.infno = '';
  queryParams.successFlag = '';
  queryParams.msgid = '';
  queryParams.contractBusNo = '';
  queryParams.encounterBusNo = '';
  queryParams.patientName = '';
  queryParams.encounterId = '';
  queryParams.chrgBchno = '';
  queryParams.paymentDraftId = '';
  queryParams.settlementRecordId = '';
  queryParams.errMsgKeyword = '';
  void loadList();
}

/** 底栏分页 */
function handlePagination(pagination: { page: number; limit: number }) {
  queryParams.pageNo = pagination.page;
  queryParams.pageSize = pagination.limit;
  void loadList();
}

/** 打开日志详情 */
async function openDetail(row: InvokeLogRow) {
  const id = row.id;
  if (id === null || id === undefined || id === '') {
    ElMessage.warning('缺少日志主键');
    return;
  }
  await runDetail(id);
}

/** 复制文本到剪贴板 */
async function copyText(text?: string, label = '内容') {
  const raw = String(text ?? '').trim();
  if (!raw) {
    ElMessage.warning(`${label}为空`);
    return;
  }
  try {
    await navigator.clipboard.writeText(raw);
    ElMessage.success(`已复制${label}`);
  } catch {
    ElMessage.error('复制失败');
  }
}

/** 打开格式化后的请求/响应全文弹窗 */
function openPayload(kind: 'request' | 'response') {
  if (!detail.value) return;
  const title = kind === 'request' ? '请求报文' : '响应报文';
  const text = kind === 'request' ? formattedRequestJson.value : formattedResponseJson.value;
  if (!text) {
    ElMessage.warning(`${title}为空`);
    return;
  }
  payloadTitle.value = title;
  payloadText.value = text;
  payloadVisible.value = true;
}

/** 交易列展示 */
function formatInfnoCell(row: InvokeLogRow): string {
  const inf = cellText(row.infno);
  const name = String(row.infname ?? '').trim();
  if (name) return `${inf} · ${name}`;
  return inf;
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
      :total="total"
      :page-no="queryParams.pageNo"
      :page-size="queryParams.pageSize || 20"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="pageLoading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="调用时间" wide>
            <ElDatePicker
              v-model="queryParams.dateRange"
              type="datetimerange"
              value-format="YYYY-MM-DD HH:mm:ss"
              range-separator="至"
              start-placeholder="开始"
              end-placeholder="结束"
              :clearable="false"
              @change="handleDateRangeChange"
            />
          </L2QueryField>
          <L2QueryField label="交易编号">
            <ElInput
              v-model="queryParams.infno"
              clearable
              placeholder="如 2207"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="结果">
            <ElSelect
              v-model="queryParams.successFlag"
              clearable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption label="成功" value="true" />
              <ElOption label="失败" value="false" />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="报文ID">
            <ElInput
              v-model="queryParams.msgid"
              clearable
              placeholder="msgid"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="患者姓名">
            <ElInput
              v-model="queryParams.patientName"
              clearable
              placeholder="模糊匹配"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="就诊号">
            <ElInput
              v-model="queryParams.encounterBusNo"
              clearable
              placeholder="院内就诊号"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="就诊ID">
            <ElInput
              v-model="queryParams.encounterId"
              clearable
              placeholder="encounterId"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="契约号">
            <ElInput
              v-model="queryParams.contractBusNo"
              clearable
              placeholder="contractBusNo"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="收费批次">
            <ElInput
              v-model="queryParams.chrgBchno"
              clearable
              placeholder="chrgBchno"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="结算ID">
            <ElInput
              v-model="queryParams.settlementRecordId"
              clearable
              placeholder="settlementRecordId"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="支付单ID">
            <ElInput
              v-model="queryParams.paymentDraftId"
              clearable
              placeholder="paymentDraftId"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="错误关键字">
            <ElInput
              v-model="queryParams.errMsgKeyword"
              clearable
              placeholder="err_msg 模糊"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElAlert
          type="info"
          :closable="false"
          show-icon
          title="查询本地医保网关调用日志（yb_invoke_log）。时间跨度最长 31 天；列表为报文摘要，详情可看全文。就诊号/患者姓名筛选会先解析就诊再查日志；无就诊上下文的交易无法按姓名命中。"
        />
      </template>

      <ElTable
        v-loading="pageLoading"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="id"
        :header-cell-style="tableHeaderStyle"
        :cell-style="tableCellStyle"
      >
        <ElTableColumn type="index" label="序号" width="56" align="center" :index="rowIndexMethod" />
        <ElTableColumn label="时间" width="168" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ formatDisplayTime(row.createdAt) }}</template>
        </ElTableColumn>
        <ElTableColumn label="交易" min-width="160" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ formatInfnoCell(row) }}</template>
        </ElTableColumn>
        <ElTableColumn label="结果" width="80" align="center">
          <template #default="{ row }">
            <ElTag v-if="row.success === true" type="success" effect="light">成功</ElTag>
            <ElTag v-else-if="row.success === false" type="danger" effect="light">失败</ElTag>
            <span v-else>--</span>
          </template>
        </ElTableColumn>
        <ElTableColumn label="耗时(ms)" width="90" align="center">
          <template #default="{ row }">{{ cellText(row.durationMs) }}</template>
        </ElTableColumn>
        <ElTableColumn label="报文ID" width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.msgid) }}</template>
        </ElTableColumn>
        <ElTableColumn label="就诊号" width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.encounterBusNo) }}</template>
        </ElTableColumn>
        <ElTableColumn label="患者" width="100" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.patientName) }}</template>
        </ElTableColumn>
        <ElTableColumn label="契约" width="120" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.contractBusNo) }}</template>
        </ElTableColumn>
        <ElTableColumn label="批次号" width="120" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.chrgBchno) }}</template>
        </ElTableColumn>
        <ElTableColumn label="错误" min-width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.errMsg) }}</template>
        </ElTableColumn>
        <ElTableColumn label="请求摘要" min-width="180" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.requestPreview) }}</template>
        </ElTableColumn>
        <ElTableColumn label="响应摘要" min-width="180" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.responsePreview) }}</template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="88" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" :loading="detailLoading" @click="openDetail(row)">
              详情
            </ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <AppDialog v-model="detailVisible" title="调用日志详情" width="900px">
      <template v-if="detail">
        <ElDescriptions :column="2" border class="mb-3">
          <ElDescriptionsItem label="时间">
            {{ formatDisplayTime(detail.createdAt) }}
          </ElDescriptionsItem>
          <ElDescriptionsItem label="耗时"> {{ cellText(detail.durationMs) }} ms </ElDescriptionsItem>
          <ElDescriptionsItem label="交易">
            {{ formatInfnoCell(detail) }}
          </ElDescriptionsItem>
          <ElDescriptionsItem label="结果">
            <ElTag v-if="detail.success === true" type="success" effect="light">成功</ElTag>
            <ElTag v-else-if="detail.success === false" type="danger" effect="light">失败</ElTag>
            <span v-else>--</span>
            <span v-if="detail.infcode" class="ml-2 invoke-log-infcode"> infcode={{ detail.infcode }} </span>
          </ElDescriptionsItem>
          <ElDescriptionsItem label="报文ID">{{ cellText(detail.msgid) }}</ElDescriptionsItem>
          <ElDescriptionsItem label="契约">{{ cellText(detail.contractBusNo) }}</ElDescriptionsItem>
          <ElDescriptionsItem label="就诊号">{{ cellText(detail.encounterBusNo) }}</ElDescriptionsItem>
          <ElDescriptionsItem label="患者">{{ cellText(detail.patientName) }}</ElDescriptionsItem>
          <ElDescriptionsItem label="就诊ID">{{ cellText(detail.encounterId) }}</ElDescriptionsItem>
          <ElDescriptionsItem label="收费批次">{{ cellText(detail.chrgBchno) }}</ElDescriptionsItem>
          <ElDescriptionsItem label="结算ID">{{ cellText(detail.settlementRecordId) }}</ElDescriptionsItem>
          <ElDescriptionsItem label="支付单ID">{{ cellText(detail.paymentDraftId) }}</ElDescriptionsItem>
          <ElDescriptionsItem label="预结算ID">{{ cellText(detail.preSettleId) }}</ElDescriptionsItem>
          <ElDescriptionsItem label="错误信息" :span="2">
            {{ cellText(detail.errMsg) }}
          </ElDescriptionsItem>
        </ElDescriptions>

        <div class="mb-2 flex items-center justify-between">
          <span class="font-medium invoke-log-section-title">请求报文</span>
          <div class="flex gap-2">
            <ElButton @click="openPayload('request')">查看完整</ElButton>
            <ElButton @click="copyText(formattedRequestJson, '请求报文')">复制</ElButton>
          </div>
        </div>
        <ElInput
          :model-value="formattedRequestJson"
          type="textarea"
          :rows="10"
          readonly
          class="mb-4 font-mono text-xs"
        />

        <div class="mb-2 flex items-center justify-between">
          <span class="font-medium invoke-log-section-title">响应报文</span>
          <div class="flex gap-2">
            <ElButton @click="openPayload('response')">查看完整</ElButton>
            <ElButton @click="copyText(formattedResponseJson, '响应报文')">复制</ElButton>
          </div>
        </div>
        <ElInput
          :model-value="formattedResponseJson"
          type="textarea"
          :rows="10"
          readonly
          class="font-mono text-xs"
        />
      </template>
    </AppDialog>

    <AppDialog v-model="payloadVisible" :title="payloadTitle" width="80%" top="4vh">
      <div class="mb-2 flex justify-end">
        <ElButton @click="copyText(payloadText, payloadTitle)">复制</ElButton>
      </div>
      <pre class="invoke-log-payload-pre">{{ payloadText }}</pre>
    </AppDialog>
  </Page>
</template>

<style scoped>
.invoke-log-infcode {
  color: var(--el-text-color-secondary);
}

.invoke-log-section-title {
  color: var(--el-text-color-primary);
}

.invoke-log-payload-pre {
  margin: 0;
  max-height: calc(80vh - 120px);
  overflow: auto;
  padding: 12px;
  border: 1px solid var(--el-border-color);
  border-radius: var(--el-border-radius-base);
  background: var(--el-fill-color-light);
  color: var(--el-text-color-primary);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12px;
  line-height: 1.5;
  white-space: pre-wrap;
  word-break: break-word;
}
</style>

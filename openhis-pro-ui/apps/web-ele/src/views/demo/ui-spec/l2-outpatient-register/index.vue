<script lang="ts" setup>
/**
 * UI 样式典型 · L2 门诊挂号历史列表（自研 L2 壳，查询区金标对齐药品目录）。
 * 列表接口复用挂号历史；完整挂号台请走生产菜单。
 */
import type { RegisterHistoryTableRow } from '#/views/outpatient/charge/register/services';

import { onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';

import { Page } from '@zxplat/common-ui';

import {
  ElButton,
  ElDatePicker,
  ElInput,
  ElMessage,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import { getDateRangeQuick } from '#/utils/format/date-range-quick';
import { formatMoneyYuanWithSymbol } from '#/utils/format/money-scale';
import { tagTypeByCode } from '#/utils/format/status-tag';
import {
  ENCOUNTER_STATUS_CODE,
  ENCOUNTER_STATUS_EL_TAG_MAP,
  pageRegisterHistoryForTable,
} from '#/views/outpatient/charge/register/services';

import L2ListShell from '../l2-list/l2-list-shell.vue';
import L2QueryBar from '../l2-list/l2-query-bar.vue';
import L2QueryField from '../l2-list/l2-query-field.vue';

defineOptions({ name: 'DemoUiSpecL2OutpatientRegisterPage' });

const router = useRouter();

const queryParams = ref({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  dateRange: getDateRangeQuick({ strategy: 'calendar-day' }) as [string, string],
});

const tableData = ref<RegisterHistoryTableRow[]>([]);
const loading = ref(false);
const total = ref(0);

/** 序号跨页 */
function rowIndexMethod(index: number) {
  return (queryParams.value.pageNo - 1) * queryParams.value.pageSize + index + 1;
}

/** 患者信息：姓名/性别 */
function patientLabel(row: RegisterHistoryTableRow): string {
  const name = String(row.patientName ?? '').trim();
  const gender = String(row.patientGenderText ?? '').trim();
  const parts = [name, gender].filter(Boolean);
  return parts.length > 0 ? parts.join('/') : '--';
}

/** 拉列表 */
async function loadData() {
  loading.value = true;
  try {
    const [dateFrom, dateTo] = queryParams.value.dateRange;
    const res = await pageRegisterHistoryForTable({
      dateFrom,
      dateTo,
      keyword: queryParams.value.keyword,
      pageNo: queryParams.value.pageNo,
      pageSize: queryParams.value.pageSize,
    });
    tableData.value = res.list;
    total.value = res.total;
  } catch {
    ElMessage.error('查询失败，请稍后重试');
    tableData.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

/** 搜索 */
function handleSearch() {
  queryParams.value.pageNo = 1;
  void loadData();
}

/** 重置到当天 */
function handleReset() {
  queryParams.value = {
    pageNo: 1,
    pageSize: 20,
    keyword: '',
    dateRange: getDateRangeQuick({ strategy: 'calendar-day' }) as [string, string],
  };
  void loadData();
}

/** 分页 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.value.pageNo = payload.page;
  queryParams.value.pageSize = payload.limit;
  void loadData();
}

/** 回车搜 */
function handleKeywordEnter() {
  handleSearch();
}

/** 日期 change 即搜 */
function handleDateChange() {
  handleSearch();
}

/** 打开生产挂号台 */
function openProductionRegister() {
  void router.push('/outpatient/charge/register');
}

onMounted(() => {
  void loadData();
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
      :page-size="queryParams.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键词">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="患者姓名/就诊号"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="挂号日期" wide>
            <ElDatePicker
              v-model="queryParams.dateRange"
              clearable
              end-placeholder="结束"
              range-separator="至"
              start-placeholder="开始"
              type="daterange"
              value-format="YYYY-MM-DD"
              @change="handleDateChange"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="openProductionRegister">打开挂号台</ElButton>
        <span class="text-[13px] text-[var(--el-text-color-secondary)]">
          Demo 历史列表壳；收费/退号等请进生产挂号页
        </span>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="encounterId"
        highlight-current-row
        :header-cell-style="{
          background: '#f5f7fa',
          color: '#303133',
          fontWeight: '600',
          borderColor: '#b0b5bf',
        }"
        :cell-style="{ borderColor: '#b0b5bf' }"
      >
        <ElTableColumn
          type="index"
          label="序号"
          width="56"
          align="center"
          :index="rowIndexMethod"
        />
        <ElTableColumn
          prop="encounterBusNo"
          label="就诊号"
          min-width="150"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.encounterBusNo || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="患者信息" min-width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ patientLabel(row) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="patientAgeText" label="年龄" width="64" align="center">
          <template #default="{ row }">
            {{ row.patientAgeText || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="organizationName" label="科室" min-width="110" align="center">
          <template #default="{ row }">
            {{ row.organizationName || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="doctorName" label="医生" width="88" align="center">
          <template #default="{ row }">
            {{ row.doctorName || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="serviceTypeName" label="挂号类型" min-width="110" align="center">
          <template #default="{ row }">
            {{ row.serviceTypeName || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="amount" label="挂号费" width="100" align="right" header-align="right">
          <template #default="{ row }">
            {{ formatMoneyYuanWithSymbol(row.amount) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="startTime" label="挂号时间" width="170" align="center">
          <template #default="{ row }">
            {{ row.startTime || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="statusEnum" label="状态" width="88" align="center">
          <template #default="{ row }">
            <ElTag :type="tagTypeByCode(row.statusEnum, ENCOUNTER_STATUS_EL_TAG_MAP)" effect="light">
              {{
                row.statusEnum === ENCOUNTER_STATUS_CODE.CANCELLED
                  ? '退号'
                  : row.statusText || '--'
              }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="120" align="center" fixed="right">
          <template #default>
            <ElButton type="primary" link @click="openProductionRegister">去挂号台</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>
  </Page>
</template>

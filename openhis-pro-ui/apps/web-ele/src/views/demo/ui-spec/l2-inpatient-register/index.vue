<script lang="ts" setup>
/**
 * UI 样式典型 · L2 住院登记列表（自研 L2 壳，查询区金标对齐药品目录）。
 * 列表接口复用真实住院登记；完整登记弹窗请走生产菜单。
 */
import type { OptionDto, RegistrationListStatus, RegistrationQueueItemDto } from '#/api/inpatient-registration';

import { onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';

import { Page } from '@zxplat/common-ui';

import {
  ElButton,
  ElDatePicker,
  ElInput,
  ElMessage,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import {
  httpListWardsByDepartment,
  httpLoadInpatientRegistrationContext,
  httpPageInpatientRegistrationQueue,
} from '#/api/inpatient-registration';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { REGISTRATION_LIST_STATUS_OPTIONS } from '#/views/inpatient/charge/register/inpatient-register.constants';

import L2ListShell from '../l2-list/l2-list-shell.vue';
import L2QueryBar from '../l2-list/l2-query-bar.vue';
import L2QueryField from '../l2-list/l2-query-field.vue';

defineOptions({ name: 'DemoUiSpecL2InpatientRegisterPage' });

const router = useRouter();

const queryParams = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  idCard: '',
  organizationId: '',
  wardId: '',
  admissionDateFrom: '',
  admissionDateTo: '',
  registrationListStatuses: [] as RegistrationListStatus[],
});

const tableData = ref<RegistrationQueueItemDto[]>([]);
const loading = ref(false);
const total = ref(0);
const organizationOptions = ref<OptionDto[]>([]);
const filterWardOptions = ref<OptionDto[]>([]);

/** 入院日期区间 */
const admissionDateRange = ref<[string, string] | null>(null);

/** 序号跨页 */
function rowIndexMethod(index: number) {
  return (queryParams.pageNo - 1) * queryParams.pageSize + index + 1;
}

/** 状态 Tag */
function getStatusTagType(row: RegistrationQueueItemDto): 'success' | 'warning' | 'info' | 'danger' {
  const text = String(row.statusEnumText ?? '');
  if (text.includes('已') || text.includes('入科')) return 'success';
  if (text.includes('取消') || text.includes('错误')) return 'danger';
  if (text.includes('待')) return 'warning';
  return 'info';
}

/** 费用性质文案 */
function feeNatureLabel(row: RegistrationQueueItemDto): string {
  const raw = String((row as { contractDisplay?: string }).contractDisplay ?? '').trim();
  return raw || '--';
}

/** 拉列表 */
async function loadData() {
  loading.value = true;
  try {
    const statuses = queryParams.registrationListStatuses;
    const organizationId = preserveApiIdForRequest(queryParams.organizationId);
    const wardId = preserveApiIdForRequest(queryParams.wardId);
    const result = await httpPageInpatientRegistrationQueue({
      keyword: queryParams.keyword.trim() || undefined,
      idCard: queryParams.idCard.trim() || undefined,
      organizationId: organizationId || undefined,
      wardId: wardId || undefined,
      admissionDateFrom: queryParams.admissionDateFrom.trim() || undefined,
      admissionDateTo: queryParams.admissionDateTo.trim() || undefined,
      registrationListStatuses: statuses.length > 0 ? [...statuses] : undefined,
      registrationListStatus: statuses.length === 1 ? statuses[0] : undefined,
      pageNo: queryParams.pageNo,
      pageSize: queryParams.pageSize,
    });
    tableData.value = result.content ?? [];
    total.value = Number(result.totalCount ?? 0);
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
  queryParams.pageNo = 1;
  void loadData();
}

/** 重置 */
function handleReset() {
  queryParams.pageNo = 1;
  queryParams.pageSize = 20;
  queryParams.keyword = '';
  queryParams.idCard = '';
  queryParams.organizationId = '';
  queryParams.wardId = '';
  queryParams.admissionDateFrom = '';
  queryParams.admissionDateTo = '';
  queryParams.registrationListStatuses = [];
  admissionDateRange.value = null;
  filterWardOptions.value = [];
  void loadData();
}

/** 分页 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.pageNo = payload.page;
  queryParams.pageSize = payload.limit;
  void loadData();
}

/** 关键字回车 */
function handleKeywordEnter() {
  handleSearch();
}

/** 下拉 change 即搜 */
function handleFilterChange() {
  handleSearch();
}

/** 科室变更：清空病区并重载 */
async function handleOrganizationChange(value: string | null | undefined) {
  queryParams.organizationId = value ?? '';
  queryParams.wardId = '';
  await loadFilterWardOptions(queryParams.organizationId);
  handleSearch();
}

/** 病区选项 */
async function loadFilterWardOptions(organizationIdRaw?: string) {
  const organizationId = preserveApiIdForRequest(organizationIdRaw) ?? '';
  if (!organizationId) {
    filterWardOptions.value = [];
    return;
  }
  try {
    const result = await httpListWardsByDepartment({ organizationId });
    filterWardOptions.value = (result.wards ?? [])
      .map((item) => {
        const value = preserveApiIdForRequest(item.wardId) ?? '';
        const label = (item.wardName ?? '').trim();
        if (!value || !label) return null;
        return { label, value };
      })
      .filter((item): item is OptionDto => item !== null);
  } catch {
    filterWardOptions.value = [];
  }
}

/** 日期区间 */
function handleAdmissionDateChange(value: [string, string] | null) {
  admissionDateRange.value = value;
  queryParams.admissionDateFrom = value?.[0] ?? '';
  queryParams.admissionDateTo = value?.[1] ?? '';
  handleSearch();
}

/** 打开生产登记台（完整弹窗能力） */
function openProductionRegister() {
  void router.push('/inpatient/charge/register');
}

/** 初始化科室 */
async function loadOrganizationOptions() {
  try {
    const context = await httpLoadInpatientRegistrationContext({});
    organizationOptions.value = (context.organizationOptions ?? []).map((item) => ({
      label: item.label,
      value: String(item.value),
    }));
  } catch {
    organizationOptions.value = [];
  }
}

onMounted(async () => {
  await loadOrganizationOptions();
  await loadData();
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
              placeholder="姓名/住院号"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="身份证号">
            <ElInput
              v-model="queryParams.idCard"
              clearable
              placeholder="请输入"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="住院科室">
            <ElSelect
              :model-value="queryParams.organizationId || undefined"
              clearable
              filterable
              placeholder="全部"
              @update:model-value="handleOrganizationChange"
            >
              <ElOption
                v-for="opt in organizationOptions"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="入院病区">
            <ElSelect
              v-model="queryParams.wardId"
              :disabled="!queryParams.organizationId"
              clearable
              filterable
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="opt in filterWardOptions"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="登记状态">
            <ElSelect
              v-model="queryParams.registrationListStatuses"
              clearable
              collapse-tags
              collapse-tags-tooltip
              multiple
              placeholder="全部"
              @change="handleFilterChange"
            >
              <ElOption
                v-for="item in REGISTRATION_LIST_STATUS_OPTIONS"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="入院日期" wide>
            <ElDatePicker
              :model-value="admissionDateRange"
              clearable
              end-placeholder="结束"
              range-separator="至"
              start-placeholder="开始"
              type="daterange"
              value-format="YYYY-MM-DD"
              @update:model-value="handleAdmissionDateChange"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="openProductionRegister">住院登记</ElButton>
        <span class="text-[13px] text-[var(--el-text-color-secondary)]">
          Demo 列表壳；完整登记弹窗请点左侧按钮进生产页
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
          label="住院号"
          min-width="120"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.encounterBusNo || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="patientName" label="患者姓名" min-width="110" align="center">
          <template #default="{ row }">
            {{ row.patientName || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="费用性质" min-width="140" align="center">
          <template #default="{ row }">
            {{ feeNatureLabel(row) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="insutype" label="医保类别" min-width="100" align="center">
          <template #default="{ row }">
            {{ row.insutype || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="statusEnumText" label="登记状态" width="100" align="center">
          <template #default="{ row }">
            <ElTag :type="getStatusTagType(row)" effect="light">
              {{ row.statusEnumText || '--' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn
          prop="organizationName"
          label="住院科室"
          min-width="120"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">
            {{ row.organizationName || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="wardName" label="入院病区" width="120" align="center">
          <template #default="{ row }">
            {{ row.wardName || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="bedName" label="床位" width="90" align="center">
          <template #default="{ row }">
            {{ row.bedName || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="startTime" label="申请/入院时间" width="170" align="center">
          <template #default="{ row }">
            {{ row.startTime || '--' }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="120" align="center" fixed="right">
          <template #default>
            <ElButton type="primary" link @click="openProductionRegister">去登记台</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>
  </Page>
</template>

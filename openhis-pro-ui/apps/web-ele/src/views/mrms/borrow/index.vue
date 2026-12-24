<script setup lang="ts">
/**
 * 病案借阅列表（L2）。
 */
import type { BorrowRequestItemDto, QueryBorrowPageParams } from '#/api/mrms/types';

import { onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';
import { formatDateTime } from '@zxplat/utils';

import {
  ElButton,
  ElDialog,
  ElForm,
  ElFormItem,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import {
  approveBorrowApi,
  markBorrowedApi,
  markReturnedApi,
  queryBorrowPageApi,
  rejectBorrowApi,
} from '#/api/mrms';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'MrmsBorrowWorkbench' });

const BORROW_STATUS_LABEL: Record<string, string> = {
  pending: '待审',
  approved: '已批准',
  rejected: '已拒绝',
  borrowed: '已借',
  returned: '已还',
};

const tableData = ref<BorrowRequestItemDto[]>([]);
const total = ref(0);
const loading = ref(false);
const queryParams = reactive<QueryBorrowPageParams>({
  pageNo: 1,
  pageSize: 20,
});

const actionDialogVisible = ref(false);
const actionType = ref<'approve' | 'reject'>('approve');
const actionRow = ref<BorrowRequestItemDto | null>(null);
const actionComment = ref('');

function rowIndexMethod(index: number) {
  return (queryParams.pageNo - 1) * (queryParams.pageSize || 20) + index + 1;
}

function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

async function loadPage() {
  loading.value = true;
  try {
    const page = await queryBorrowPageApi(queryParams);
    tableData.value = page.rows;
    total.value = page.total;
  } finally {
    loading.value = false;
  }
}

function handleSearch() {
  queryParams.pageNo = 1;
  void loadPage();
}

function handleReset() {
  queryParams.pageNo = 1;
  queryParams.pageSize = 20;
  queryParams.statusCode = undefined;
  void loadPage();
}

function handlePagination(pagination: { limit: number; page: number }) {
  queryParams.pageNo = pagination.page;
  queryParams.pageSize = pagination.limit;
  void loadPage();
}

function openAction(row: BorrowRequestItemDto, type: 'approve' | 'reject') {
  actionRow.value = row;
  actionType.value = type;
  actionComment.value = '';
  actionDialogVisible.value = true;
}

async function submitAction() {
  if (!actionRow.value?.id) return;
  if (actionType.value === 'approve') {
    await approveBorrowApi({
      borrowRequestId: actionRow.value.id,
      comment: actionComment.value,
    });
    ElMessage.success('已批准');
  } else {
    await rejectBorrowApi({
      borrowRequestId: actionRow.value.id,
      comment: actionComment.value,
    });
    ElMessage.success('已拒绝');
  }
  actionDialogVisible.value = false;
  await loadPage();
}

async function handleMarkBorrowed(row: BorrowRequestItemDto) {
  if (!row.id) return;
  await markBorrowedApi({ borrowRequestId: row.id });
  ElMessage.success('已标记借出');
  await loadPage();
}

async function handleMarkReturned(row: BorrowRequestItemDto) {
  if (!row.id) return;
  await ElMessageBox.confirm('确认归还该借阅申请？', '归还确认');
  await markReturnedApi({ borrowRequestId: row.id });
  ElMessage.success('已归还');
  await loadPage();
}

onMounted(loadPage);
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
          <L2QueryField label="状态">
            <ElSelect
              v-model="queryParams.statusCode"
              clearable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="(label, code) in BORROW_STATUS_LABEL"
                :key="code"
                :label="label"
                :value="code"
              />
            </ElSelect>
          </L2QueryField>
        </L2QueryBar>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="id"
        :header-cell-style="{
          background: '#f5f7fa',
          color: '#303133',
          fontWeight: '600',
          borderColor: '#b0b5bf',
        }"
        :cell-style="{ borderColor: '#b0b5bf' }"
      >
        <ElTableColumn type="index" label="序号" width="56" align="center" :index="rowIndexMethod" />
        <ElTableColumn prop="medcasno" label="病案号" width="120" align="center">
          <template #default="{ row }">{{ cellText(row.medcasno) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="psnName" label="患者" width="100" align="center">
          <template #default="{ row }">{{ cellText(row.psnName) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="applicantName" label="申请人" width="100" align="center">
          <template #default="{ row }">{{ cellText(row.applicantName) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="applicantDeptName" label="科室" width="120" align="center">
          <template #default="{ row }">{{ cellText(row.applicantDeptName) }}</template>
        </ElTableColumn>
        <ElTableColumn
          prop="purpose"
          label="用途"
          min-width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.purpose) }}</template>
        </ElTableColumn>
        <ElTableColumn label="状态" width="90" align="center">
          <template #default="{ row }">
            <ElTag>{{ BORROW_STATUS_LABEL[row.statusCode] ?? row.statusCode }}</ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="申请时间" width="170" align="center">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="260" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton
              v-if="row.statusCode === 'pending'"
              link
              type="primary"
              @click="openAction(row, 'approve')"
            >
              批准
            </ElButton>
            <ElButton
              v-if="row.statusCode === 'pending'"
              link
              type="danger"
              @click="openAction(row, 'reject')"
            >
              拒绝
            </ElButton>
            <ElButton
              v-if="row.statusCode === 'approved'"
              link
              type="primary"
              @click="handleMarkBorrowed(row)"
            >
              借出
            </ElButton>
            <ElButton
              v-if="row.statusCode === 'borrowed'"
              link
              type="success"
              @click="handleMarkReturned(row)"
            >
              归还
            </ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDialog
      v-model="actionDialogVisible"
      :title="actionType === 'approve' ? '批准借阅' : '拒绝借阅'"
      width="480px"
    >
      <ElForm label-width="80px">
        <ElFormItem label="审批意见">
          <ElInput v-model="actionComment" :rows="3" type="textarea" />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="actionDialogVisible = false">取消</ElButton>
        <ElButton type="primary" @click="submitAction">确定</ElButton>
      </template>
    </ElDialog>
  </Page>
</template>

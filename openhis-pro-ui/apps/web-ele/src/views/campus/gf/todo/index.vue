<script setup lang="ts">

import type { GfRatioRequestDto } from '#/api/campus/campus-gf-record';
import type { GfChargeMode } from '#/api/campus/types';

import { onMounted, reactive, ref, watch } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  approveApi,
  pageFinishedApi,
  pageTodoApi,
  rejectApi,
} from '#/api/campus/campus-gf-approval';
import { gfChargeModeLabel, gfRequestStatusLabel, unwrapCampusPage } from '#/api/campus/types';
import { useRequest } from '#/hooks/use-request';
import ChargeModeSwitch from '#/views/campus/components/ChargeModeSwitch.vue';
import {
  ElButton,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElTabPane,
  ElTable,
  ElTableColumn,
  ElTabs,
  ElTag,
} from 'element-plus';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'CampusGfApprovalTodo' });

type ApprovalTab = 'todo' | 'finished';

const activeTab = ref<ApprovalTab>('todo');
const chargeMode = ref<GfChargeMode | ''>('');
const list = ref<GfRatioRequestDto[]>([]);
const total = ref(0);

const query = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
});

function rowIndexMethod(index: number) {
  return (query.pageNo - 1) * (query.pageSize || 20) + index + 1;
}

function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') return '--';
  return String(v);
}

function handleReset() {
  query.pageNo = 1;
  query.pageSize = 20;
  query.keyword = '';
  void runLoad();
}

async function loadList() {
  const params = {
    chargeModeEnum: chargeMode.value || undefined,
    keyword: String(query.keyword || '').trim() || undefined,
    pageNo: query.pageNo,
    pageSize: query.pageSize,
  };
  const res =
    activeTab.value === 'todo' ? await pageTodoApi(params) : await pageFinishedApi(params);
  const page = unwrapCampusPage(res);
  list.value = page.list;
  total.value = page.total;
}

const { run: runLoad, loading } = useRequest(loadList, { manual: true });

function handleSearch() {
  query.pageNo = 1;
  void runLoad();
}

function handlePagination(pagination: { limit: number; page: number }) {
  query.pageNo = pagination.page;
  query.pageSize = pagination.limit;
  void runLoad();
}

async function promptComment(title: string): Promise<string | undefined> {
  try {
    const { value } = await ElMessageBox.prompt('请输入审批意见（可选）', title, {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      inputType: 'textarea',
    });
    return value;
  } catch {
    return undefined;
  }
}

async function handleApprove(row: GfRatioRequestDto) {
  const comment = await promptComment('通过申请');
  if (comment === undefined) return;
  await approveApi({ requestId: row.id!, comment: comment || undefined });
  ElMessage.success('已通过');
  await runLoad();
}

async function handleReject(row: GfRatioRequestDto) {
  const comment = await promptComment('驳回申请');
  if (comment === undefined) return;
  await rejectApi({ requestId: row.id!, comment: comment || undefined });
  ElMessage.success('已驳回');
  await runLoad();
}

watch([activeTab, chargeMode], () => {
  query.pageNo = 1;
  void runLoad();
});

onMounted(() => {
  void runLoad();
});
</script>

<template>
  <Page
    title="比例审批"
    description="待办与已办审批；按收费模式筛选，通过/驳回需填写意见。"
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
    <ElTabs v-model="activeTab" class="mb-3">
      <ElTabPane label="待办" name="todo" />
      <ElTabPane label="已办" name="finished" />
    </ElTabs>

    <div class="mb-3">
      <ChargeModeSwitch v-model="chargeMode" allow-all />
    </div>

    <L2ListShell
      :total="total"
      :page-no="query.pageNo"
      :page-size="query.pageSize"
      :page-sizes="[10, 20, 50]"
      @pagination="handlePagination"
    >
      <template #query>
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键词">
            <ElInput
              v-model="query.keyword"
              clearable
              placeholder="单号/项目编码"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>
      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="list"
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
        <ElTableColumn prop="requestNo" label="申请单号" min-width="140" align="center">
          <template #default="{ row }">{{ cellText(row.requestNo) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="itemCode" label="项目编码" min-width="120" align="center">
          <template #default="{ row }">{{ cellText(row.itemCode) }}</template>
        </ElTableColumn>
        <ElTableColumn label="收费模式" width="110" align="center">
          <template #default="{ row }">
            <ElTag>{{ gfChargeModeLabel(row.chargeModeEnum) }}</ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="oldRatio" label="原比例" width="90" align="center">
          <template #default="{ row }">{{ cellText(row.oldRatio) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="newRatio" label="新比例" width="90" align="center">
          <template #default="{ row }">{{ cellText(row.newRatio) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="applicantName" label="申请人" width="100" align="center">
          <template #default="{ row }">{{ cellText(row.applicantName) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="applyTime" label="申请时间" min-width="150" align="center">
          <template #default="{ row }">{{ cellText(row.applyTime) }}</template>
        </ElTableColumn>
        <ElTableColumn label="状态" width="90" align="center">
          <template #default="{ row }">
            <ElTag
              :type="
                row.statusEnum === 'APPROVED'
                  ? 'success'
                  : row.statusEnum === 'REJECTED'
                    ? 'danger'
                    : 'warning'
              "
            >
              {{ gfRequestStatusLabel(row.statusEnum) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="140" align="center" fixed="right">
          <template #default="{ row }">
            <template v-if="activeTab === 'todo'">
              <ElButton link type="primary" @click="handleApprove(row)">通过</ElButton>
              <ElButton link type="danger" @click="handleReject(row)">驳回</ElButton>
            </template>
            <span v-else class="text-secondary">—</span>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>
  </Page>
</template>

<style scoped>
.text-secondary {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>

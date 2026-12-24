<script setup lang="ts">
/**
 * 预约渠道配置列表（L2）：L2ListShell + L2QueryBar。
 */
import type { ChannelConfigDto } from '#/api/booking/channel-booking';

import { onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  ElButton,
  ElDialog,
  ElForm,
  ElFormItem,
  ElInput,
  ElInputNumber,
  ElMessage,
  ElMessageBox,
  ElSwitch,
  ElTable,
  ElTableColumn,
} from 'element-plus';

import {
  deleteChannelConfigApi,
  loadChannelConfigApi,
  pageChannelConfigsApi,
  saveChannelConfigApi,
} from '#/api/booking/channel-booking';
import { useRequest } from '#/hooks/use-request';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'BookingChannel' });

const list = ref<ChannelConfigDto[]>([]);
const total = ref(0);
const editVisible = ref(false);
const editForm = ref<Partial<ChannelConfigDto>>({ enabledFlag: true });

const query = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
});

/** 跨页连续序号 */
function rowIndexMethod(index: number) {
  return (query.pageNo - 1) * (query.pageSize || 20) + index + 1;
}

/** 空单元格统一 -- */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

const { run: runPage, loading } = useRequest(pageChannelConfigsApi, {
  manual: true,
  onSuccess: (res) => {
    list.value = res.content ?? [];
    total.value = Number(res.totalCount ?? 0);
  },
});

async function loadData() {
  await runPage({
    keyword: String(query.keyword || '').trim() || undefined,
    pageNo: query.pageNo,
    pageSize: query.pageSize,
  });
}

function handleSearch() {
  query.pageNo = 1;
  void loadData();
}

function handleReset() {
  query.pageNo = 1;
  query.pageSize = 20;
  query.keyword = '';
  void loadData();
}

function handlePagination(pagination: { limit: number; page: number }) {
  query.pageNo = pagination.page;
  query.pageSize = pagination.limit;
  void loadData();
}

function openCreate() {
  editForm.value = { enabledFlag: true, quotaPercent: 100 };
  editVisible.value = true;
}

async function openEdit(row: ChannelConfigDto) {
  if (!row.id) return;
  const detail = await loadChannelConfigApi({ id: row.id });
  editForm.value = { ...detail };
  editVisible.value = true;
}

async function handleSave() {
  const form = editForm.value;
  if (!form.channelCode?.trim() || !form.channelName?.trim()) {
    ElMessage.warning('请填写渠道编码与名称');
    return;
  }
  await saveChannelConfigApi({
    id: form.id,
    channelCode: form.channelCode.trim(),
    channelName: form.channelName.trim(),
    enabledFlag: form.enabledFlag,
    quotaPercent: form.quotaPercent,
    remarkText: form.remarkText,
  });
  ElMessage.success('渠道配置已保存');
  editVisible.value = false;
  await loadData();
}

async function handleDelete(row: ChannelConfigDto) {
  if (!row.id) return;
  try {
    await ElMessageBox.confirm(`确认删除渠道「${row.channelName}」？`, '删除渠道');
    await deleteChannelConfigApi({ id: row.id });
    ElMessage.success('已删除');
    await loadData();
  } catch {
    // cancel
  }
}

onMounted(loadData);
</script>

<template>
  <Page
    auto-content-height
    content-class="relative flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
  >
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
              placeholder="渠道编码/名称"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="openCreate">新建渠道</ElButton>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="list"
        border
        stripe
        row-key="id"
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
          prop="channelCode"
          label="渠道编码"
          min-width="120"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.channelCode) }}</template>
        </ElTableColumn>
        <ElTableColumn
          prop="channelName"
          label="渠道名称"
          min-width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.channelName) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="enabledFlag" label="启用" width="80" align="center">
          <template #default="{ row }">{{ row.enabledFlag ? '是' : '否' }}</template>
        </ElTableColumn>
        <ElTableColumn prop="quotaPercent" label="配额(%)" width="90" align="center">
          <template #default="{ row }">{{ cellText(row.quotaPercent) }}</template>
        </ElTableColumn>
        <ElTableColumn
          prop="remarkText"
          label="备注"
          min-width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.remarkText) }}</template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="140" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" @click="openEdit(row)">编辑</ElButton>
            <ElButton link type="danger" @click="handleDelete(row)">删除</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDialog v-model="editVisible" :title="editForm.id ? '编辑渠道' : '新建渠道'" width="480px">
      <ElForm label-width="96px">
        <ElFormItem label="渠道编码" required>
          <ElInput v-model="editForm.channelCode" placeholder="WINDOW / MINIAPP" />
        </ElFormItem>
        <ElFormItem label="渠道名称" required>
          <ElInput v-model="editForm.channelName" placeholder="窗口 / 小程序" />
        </ElFormItem>
        <ElFormItem label="启用">
          <ElSwitch v-model="editForm.enabledFlag" />
        </ElFormItem>
        <ElFormItem label="配额比例">
          <ElInputNumber v-model="editForm.quotaPercent" :min="0" :max="100" />
        </ElFormItem>
        <ElFormItem label="备注">
          <ElInput v-model="editForm.remarkText" type="textarea" :rows="2" />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="editVisible = false">取消</ElButton>
        <ElButton type="primary" @click="handleSave">保存</ElButton>
      </template>
    </ElDialog>
  </Page>
</template>

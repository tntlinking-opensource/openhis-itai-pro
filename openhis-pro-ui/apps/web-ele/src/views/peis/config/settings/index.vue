<script setup lang="ts">
/**
 * PEIS 系统参数列表（L2）。
 */
import type { PeisConfigDto } from '#/api/peis/module-settings';

import { onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  PEIS_CONFIG_KEY_OPTIONS,
  saveConfigApi,
  searchConfigApi,
} from '#/api/peis/module-settings';
import { useRequest } from '#/hooks/use-request';
import {
  ElButton,
  ElDialog,
  ElForm,
  ElFormItem,
  ElInput,
  ElMessage,
  ElOption,
  ElSelect,
  ElTable,
  ElTableColumn,
} from 'element-plus';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

defineOptions({ name: 'PeisModuleSettings' });

const list = ref<PeisConfigDto[]>([]);
const total = ref(0);
const editVisible = ref(false);
const editForm = ref<Partial<PeisConfigDto>>({});

const query = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
});

function rowIndexMethod(index: number) {
  return (query.pageNo - 1) * (query.pageSize || 20) + index + 1;
}

function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

function handleReset() {
  query.pageNo = 1;
  query.pageSize = 20;
  query.keyword = '';
  void loadData();
}

const { run: runPage, loading } = useRequest(searchConfigApi, {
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

function handlePagination(pagination: { limit: number; page: number }) {
  query.pageNo = pagination.page;
  query.pageSize = pagination.limit;
  void loadData();
}

function openCreate() {
  editForm.value = {
    configKey: PEIS_CONFIG_KEY_OPTIONS[0]?.value,
    configValue: '',
  };
  editVisible.value = true;
}

function openEdit(row: PeisConfigDto) {
  editForm.value = { ...row };
  editVisible.value = true;
}

async function handleSave() {
  const form = editForm.value;
  if (!form.configKey?.trim()) {
    ElMessage.warning('请选择配置键');
    return;
  }
  if (form.configValue === undefined || form.configValue === null) {
    ElMessage.warning('请填写配置值');
    return;
  }
  await saveConfigApi({
    id: form.id ? Number(form.id) : undefined,
    configKey: form.configKey.trim(),
    configValue: String(form.configValue),
    orgId: form.orgId ? Number(form.orgId) : undefined,
  });
  ElMessage.success('参数已保存');
  editVisible.value = false;
  query.pageNo = 1;
  await loadData();
}

onMounted(() => {
  void loadData();
});
</script>

<template>
  <Page
    title="系统参数"
    description="PEIS 模块 KV 参数（AS-PEIS-CFG-003 · peis_config）"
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
              placeholder="配置键"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>
      <template #toolbar>
        <ElButton type="primary" @click="openCreate">新建/覆盖</ElButton>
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
        <ElTableColumn prop="configKey" label="配置键" min-width="220" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.configKey) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="configValue" label="配置值" min-width="200" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.configValue) }}</template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="100" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" @click="openEdit(row)">编辑</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDialog v-model="editVisible" title="编辑系统参数" width="520px" destroy-on-close>
      <ElForm label-width="100px">
        <ElFormItem label="配置键" required>
          <ElSelect v-model="editForm.configKey" class="w-full" filterable>
            <ElOption
              v-for="opt in PEIS_CONFIG_KEY_OPTIONS"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </ElSelect>
        </ElFormItem>
        <ElFormItem label="配置值" required>
          <ElInput
            v-model="editForm.configValue"
            type="textarea"
            :rows="3"
            placeholder="如 true / false / 模板编码"
          />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="editVisible = false">取消</ElButton>
        <ElButton type="primary" @click="handleSave">保存</ElButton>
      </template>
    </ElDialog>
  </Page>
</template>

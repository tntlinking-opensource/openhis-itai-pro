<script setup lang="ts">
/**
 * 校区管理列表（L2）：L2ListShell + L2QueryBar。
 */
import type { CampusSiteDto } from '#/api/campus/campus-site';

import { onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  changeCampusSiteActiveApi,
  createCampusSiteApi,
  pageCampusSitesApi,
  setPrimaryCampusSiteApi,
  updateCampusSiteApi,
} from '#/api/campus/campus-site';
import { unwrapCampusPage } from '#/api/campus/types';
import { useRequest } from '#/hooks/use-request';
import {
  ElButton,
  ElDialog,
  ElForm,
  ElFormItem,
  ElInput,
  ElInputNumber,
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

defineOptions({ name: 'CampusSiteManage' });

const list = ref<CampusSiteDto[]>([]);
const total = ref(0);
const editVisible = ref(false);
const editForm = ref<Record<string, unknown>>({});
const isCreate = ref(true);

const query = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  activeFlag: undefined as boolean | undefined,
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

function handleReset() {
  query.pageNo = 1;
  query.pageSize = 20;
  query.keyword = '';
  query.activeFlag = undefined;
  void runLoad();
}

async function loadList() {
  const res = await pageCampusSitesApi({
    keyword: String(query.keyword || '').trim() || undefined,
    activeFlag: query.activeFlag ?? null,
    pageNo: query.pageNo,
    pageSize: query.pageSize,
  });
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

function openCreate() {
  isCreate.value = true;
  editForm.value = { sortOrder: 0 };
  editVisible.value = true;
}

function openEdit(row: CampusSiteDto) {
  isCreate.value = false;
  editForm.value = { ...row };
  editVisible.value = true;
}

async function handleSave() {
  const form = editForm.value;
  if (!String(form.campusCode || '').trim() && isCreate.value) {
    ElMessage.warning('请填写校区编码');
    return;
  }
  if (!String(form.campusName || '').trim()) {
    ElMessage.warning('请填写校区名称');
    return;
  }
  if (isCreate.value) {
    await createCampusSiteApi({
      campusCode: String(form.campusCode).trim(),
      campusName: String(form.campusName).trim(),
      shortName: String(form.shortName || '').trim() || undefined,
      address: String(form.address || '').trim() || undefined,
      sortOrder: Number(form.sortOrder ?? 0),
      remark: String(form.remark || '').trim() || undefined,
    });
  } else {
    await updateCampusSiteApi({
      id: form.id as string,
      campusName: String(form.campusName).trim(),
      shortName: String(form.shortName || '').trim() || undefined,
      address: String(form.address || '').trim() || undefined,
      sortOrder: Number(form.sortOrder ?? 0),
      remark: String(form.remark || '').trim() || undefined,
    });
  }
  ElMessage.success('已保存');
  editVisible.value = false;
  query.pageNo = 1;
  await runLoad();
}

async function toggleActive(row: CampusSiteDto) {
  if (row.activeFlag) {
    try {
      await ElMessageBox.confirm(`确认停用校区「${row.campusName}」？`, '停用校区', {
        type: 'warning',
      });
    } catch {
      return;
    }
    await changeCampusSiteActiveApi({ id: row.id!, activeFlag: false });
  } else {
    await changeCampusSiteActiveApi({ id: row.id!, activeFlag: true });
  }
  ElMessage.success('状态已更新');
  await runLoad();
}

async function handleSetPrimary(row: CampusSiteDto) {
  if (row.isPrimary) return;
  try {
    await ElMessageBox.confirm(`确认将「${row.campusName}」设为主校区？`, '设为主校区', {
      type: 'warning',
    });
  } catch {
    return;
  }
  await setPrimaryCampusSiteApi({ id: row.id! });
  ElMessage.success('已设为主校区');
  await runLoad();
}

onMounted(() => {
  void runLoad();
});
</script>

<template>
  <Page
    title="校区管理"
    description="维护多校区编码、名称与启用状态；可指定主校区。"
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
              placeholder="编码/名称"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="状态">
            <ElSelect
              v-model="query.activeFlag"
              clearable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption label="启用" :value="true" />
              <ElOption label="停用" :value="false" />
            </ElSelect>
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="openCreate">新建</ElButton>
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
          prop="campusName"
          label="校区名称"
          min-width="140"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.campusName) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="campusCode" label="编码" min-width="100" align="center">
          <template #default="{ row }">{{ cellText(row.campusCode) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="shortName" label="简称" min-width="90" align="center">
          <template #default="{ row }">{{ cellText(row.shortName) }}</template>
        </ElTableColumn>
        <ElTableColumn
          prop="address"
          label="地址"
          min-width="160"
          align="center"
          show-overflow-tooltip
        >
          <template #default="{ row }">{{ cellText(row.address) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="isPrimary" label="主校区" width="90" align="center">
          <template #default="{ row }">
            <ElTag v-if="row.isPrimary" type="warning">主校区</ElTag>
            <span v-else>—</span>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="activeFlag" label="状态" width="90" align="center">
          <template #default="{ row }">
            <ElTag :type="row.activeFlag ? 'success' : 'warning'">
              {{ row.activeFlag ? '启用' : '停用' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="200" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" @click="openEdit(row)">编辑</ElButton>
            <ElButton link type="primary" @click="toggleActive(row)">
              {{ row.activeFlag ? '停用' : '启用' }}
            </ElButton>
            <ElButton v-if="!row.isPrimary" link type="primary" @click="handleSetPrimary(row)">
              设为主校区
            </ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDialog
      v-model="editVisible"
      :title="isCreate ? '新建校区' : '编辑校区'"
      width="520px"
      destroy-on-close
    >
      <ElForm label-width="90px">
        <ElFormItem label="编码" required>
          <ElInput v-model="editForm.campusCode" :disabled="!isCreate" placeholder="如 BENBU" />
        </ElFormItem>
        <ElFormItem label="名称" required>
          <ElInput v-model="editForm.campusName" />
        </ElFormItem>
        <ElFormItem label="简称">
          <ElInput v-model="editForm.shortName" />
        </ElFormItem>
        <ElFormItem label="地址">
          <ElInput v-model="editForm.address" />
        </ElFormItem>
        <ElFormItem label="排序">
          <ElInputNumber v-model="editForm.sortOrder" :min="0" class="w-full" />
        </ElFormItem>
        <ElFormItem label="备注">
          <ElInput v-model="editForm.remark" type="textarea" :rows="2" />
        </ElFormItem>
      </ElForm>
      <template #footer>
        <ElButton @click="editVisible = false">取消</ElButton>
        <ElButton type="primary" @click="handleSave">保存</ElButton>
      </template>
    </ElDialog>
  </Page>
</template>

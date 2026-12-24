<script setup lang="ts">
/** 学院管理列表（L2）。 */
import type { CampusCollegeDto } from '#/api/campus/campus-college';
import type { CampusSiteDto } from '#/api/campus/campus-site';

import { onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import {
  changeCollegeActiveApi,
  createCollegeApi,
  pageCollegesApi,
  updateCollegeApi,
} from '#/api/campus/campus-college';
import { listActiveCampusSitesApi } from '#/api/campus/campus-site';
import { toIdString, unwrapCampusPage, unwrapRecords } from '#/api/campus/types';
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

defineOptions({ name: 'CampusCollegeManage' });

const list = ref<CampusCollegeDto[]>([]);
const total = ref(0);
const campusSites = ref<CampusSiteDto[]>([]);
const editVisible = ref(false);
const editForm = ref<Record<string, unknown>>({});
const isCreate = ref(true);

const query = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  campusSiteId: undefined as string | undefined,
  activeFlag: undefined as boolean | undefined,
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
  query.campusSiteId = undefined;
  query.activeFlag = undefined;
  void runLoad();
}

async function loadCampusSites() {
  const res = await listActiveCampusSitesApi();
  campusSites.value = unwrapRecords(res);
}

async function loadList() {
  const res = await pageCollegesApi({
    keyword: String(query.keyword || '').trim() || undefined,
    campusSiteId: query.campusSiteId || null,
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

function openEdit(row: CampusCollegeDto) {
  isCreate.value = false;
  editForm.value = {
    ...row,
    campusSiteId: row.campusSiteId ? toIdString(row.campusSiteId) : undefined,
  };
  editVisible.value = true;
}

async function handleSave() {
  const form = editForm.value;
  if (!String(form.collegeCode || '').trim() && isCreate.value) {
    ElMessage.warning('请填写学院编码');
    return;
  }
  if (!String(form.collegeName || '').trim()) {
    ElMessage.warning('请填写学院名称');
    return;
  }
  const campusSiteId = form.campusSiteId ? toIdString(form.campusSiteId) : null;
  if (isCreate.value) {
    await createCollegeApi({
      collegeCode: String(form.collegeCode).trim(),
      collegeName: String(form.collegeName).trim(),
      campusSiteId,
      sortOrder: Number(form.sortOrder ?? 0),
      remark: String(form.remark || '').trim() || undefined,
    });
  } else {
    await updateCollegeApi({
      id: form.id as string,
      collegeName: String(form.collegeName).trim(),
      campusSiteId,
      sortOrder: Number(form.sortOrder ?? 0),
      remark: String(form.remark || '').trim() || undefined,
    });
  }
  ElMessage.success('已保存');
  editVisible.value = false;
  query.pageNo = 1;
  await runLoad();
}

async function toggleActive(row: CampusCollegeDto) {
  if (row.activeFlag) {
    try {
      await ElMessageBox.confirm(`确认停用学院「${row.collegeName}」？`, '停用学院', {
        type: 'warning',
      });
    } catch {
      return;
    }
    await changeCollegeActiveApi({ id: row.id!, activeFlag: false });
  } else {
    await changeCollegeActiveApi({ id: row.id!, activeFlag: true });
  }
  ElMessage.success('状态已更新');
  await runLoad();
}

onMounted(async () => {
  await loadCampusSites();
  await runLoad();
});
</script>

<template>
  <Page
    title="学院管理"
    description="维护教学院系/部，可绑定所属校区。"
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
          <L2QueryField label="校区">
            <ElSelect
              v-model="query.campusSiteId"
              clearable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="s in campusSites"
                :key="toIdString(s.id)"
                :label="s.campusName || s.campusCode"
                :value="toIdString(s.id)"
              />
            </ElSelect>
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
        :header-cell-style="{
          background: '#f5f7fa',
          color: '#303133',
          fontWeight: '600',
          borderColor: '#b0b5bf',
        }"
        :cell-style="{ borderColor: '#b0b5bf' }"
      >
        <ElTableColumn type="index" label="序号" width="56" align="center" :index="rowIndexMethod" />
        <ElTableColumn prop="collegeName" label="学院名称" min-width="140" align="center">
          <template #default="{ row }">{{ cellText(row.collegeName) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="collegeCode" label="编码" min-width="100" align="center">
          <template #default="{ row }">{{ cellText(row.collegeCode) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="campusName" label="所属校区" min-width="120" align="center">
          <template #default="{ row }">{{ cellText(row.campusName) }}</template>
        </ElTableColumn>
        <ElTableColumn label="状态" width="90" align="center">
          <template #default="{ row }">
            <ElTag :type="row.activeFlag ? 'success' : 'warning'">
              {{ row.activeFlag ? '启用' : '停用' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="140" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" @click="openEdit(row)">编辑</ElButton>
            <ElButton link type="primary" @click="toggleActive(row)">
              {{ row.activeFlag ? '停用' : '启用' }}
            </ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDialog
      v-model="editVisible"
      :title="isCreate ? '新建学院' : '编辑学院'"
      width="520px"
      destroy-on-close
    >
      <ElForm label-width="90px">
        <ElFormItem label="编码" required>
          <ElInput v-model="editForm.collegeCode" :disabled="!isCreate" />
        </ElFormItem>
        <ElFormItem label="名称" required>
          <ElInput v-model="editForm.collegeName" />
        </ElFormItem>
        <ElFormItem label="所属校区">
          <ElSelect
            v-model="editForm.campusSiteId"
            clearable
            class="w-full"
            placeholder="可空=全校"
          >
            <ElOption
              v-for="s in campusSites"
              :key="toIdString(s.id)"
              :label="s.campusName"
              :value="toIdString(s.id)"
            />
          </ElSelect>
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

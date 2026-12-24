<script setup lang="ts">
/** 部门管理列表（L2）。 */
import type { CampusCollegeDto } from '#/api/campus/campus-college';
import type { CampusDepartmentDto } from '#/api/campus/campus-department';
import type { CampusSiteDto } from '#/api/campus/campus-site';

import { onMounted, reactive, ref, watch } from 'vue';

import { Page } from '@zxplat/common-ui';

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import {
  changeDepartmentActiveApi,
  createDepartmentApi,
  pageDepartmentsApi,
  updateDepartmentApi,
} from '#/api/campus/campus-department';
import { listActiveCollegesApi } from '#/api/campus/campus-college';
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

defineOptions({ name: 'CampusDepartmentManage' });

const list = ref<CampusDepartmentDto[]>([]);
const total = ref(0);
const campusSites = ref<CampusSiteDto[]>([]);
const collegeOptions = ref<CampusCollegeDto[]>([]);
const editVisible = ref(false);
const editForm = ref<Record<string, unknown>>({});
const isCreate = ref(true);

const query = reactive({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  campusSiteId: undefined as string | undefined,
  collegeId: undefined as string | undefined,
  activeFlag: undefined as boolean | undefined,
});

async function loadCampusSites() {
  const res = await listActiveCampusSitesApi();
  campusSites.value = unwrapRecords(res);
}

async function loadCollegesForFilter(campusSiteId?: string) {
  const site = campusSites.value.find((s) => toIdString(s.id) === campusSiteId);
  const res = await listActiveCollegesApi({ campusCode: site?.campusCode ?? null });
  collegeOptions.value = unwrapRecords(res);
}

async function loadEditColleges(campusSiteId: string) {
  const site = campusSites.value.find((s) => toIdString(s.id) === campusSiteId);
  const res = await listActiveCollegesApi({ campusCode: site?.campusCode ?? null });
  return unwrapRecords(res);
}

async function loadList() {
  const res = await pageDepartmentsApi({
    keyword: String(query.keyword || '').trim() || undefined,
    campusSiteId: query.campusSiteId || null,
    collegeId: query.collegeId || null,
    activeFlag: query.activeFlag ?? null,
    pageNo: query.pageNo,
    pageSize: query.pageSize,
  });
  const page = unwrapCampusPage(res);
  list.value = page.list;
  total.value = page.total;
}

const { run: runLoad, loading } = useRequest(loadList, { manual: true });

const editColleges = ref<CampusCollegeDto[]>([]);

watch(
  () => query.campusSiteId,
  (id) => {
    query.collegeId = undefined;
    void loadCollegesForFilter(id);
  },
);

watch(
  () => editForm.value.campusSiteId,
  async (id) => {
    if (id) {
      editColleges.value = await loadEditColleges(String(id));
    } else {
      editColleges.value = [];
    }
  },
);

/** 序号列（随分页偏移） */
function rowIndexMethod(index: number) {
  return (query.pageNo - 1) * (query.pageSize || 20) + index + 1;
}

/** 空单元格占位 */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 重置筛选并回到第一页 */
function handleReset() {
  query.pageNo = 1;
  query.pageSize = 20;
  query.keyword = '';
  query.campusSiteId = undefined;
  query.collegeId = undefined;
  query.activeFlag = undefined;
  void loadCollegesForFilter();
  void runLoad();
}

/** 校区筛选变更：联动学院下拉 */
function handleCampusFilterChange() {
  query.collegeId = undefined;
  void loadCollegesForFilter(query.campusSiteId);
  handleSearch();
}

/** 触发查询（回第一页） */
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

function openEdit(row: CampusDepartmentDto) {
  isCreate.value = false;
  editForm.value = {
    ...row,
    campusSiteId: toIdString(row.campusSiteId),
    collegeId: row.collegeId ? toIdString(row.collegeId) : undefined,
  };
  editVisible.value = true;
}

async function handleSave() {
  const form = editForm.value;
  if (!String(form.departmentCode || '').trim() && isCreate.value) {
    ElMessage.warning('请填写部门编码');
    return;
  }
  if (!String(form.departmentName || '').trim()) {
    ElMessage.warning('请填写部门名称');
    return;
  }
  if (!form.campusSiteId) {
    ElMessage.warning('请选择所属校区');
    return;
  }
  const payload = {
    departmentName: String(form.departmentName).trim(),
    campusSiteId: toIdString(form.campusSiteId),
    collegeId: form.collegeId ? toIdString(form.collegeId) : null,
    deptTypeEnum: String(form.deptTypeEnum || '').trim() || undefined,
    sortOrder: Number(form.sortOrder ?? 0),
    remark: String(form.remark || '').trim() || undefined,
  };
  if (isCreate.value) {
    await createDepartmentApi({
      departmentCode: String(form.departmentCode).trim(),
      ...payload,
    });
  } else {
    await updateDepartmentApi({
      id: form.id as string,
      ...payload,
    });
  }
  ElMessage.success('已保存');
  editVisible.value = false;
  query.pageNo = 1;
  await runLoad();
}

async function toggleActive(row: CampusDepartmentDto) {
  if (row.activeFlag) {
    try {
      await ElMessageBox.confirm(`确认停用部门「${row.departmentName}」？`, '停用部门', {
        type: 'warning',
      });
    } catch {
      return;
    }
    await changeDepartmentActiveApi({ id: row.id!, activeFlag: false });
  } else {
    await changeDepartmentActiveApi({ id: row.id!, activeFlag: true });
  }
  ElMessage.success('状态已更新');
  await runLoad();
}

onMounted(async () => {
  await loadCampusSites();
  await loadCollegesForFilter();
  await runLoad();
});
</script>

<template>
  <Page
    title="部门管理"
    description="维护教职工所在单位/人事部门；校区必填，学院可选。"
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
              @change="handleCampusFilterChange"
            >
              <ElOption
                v-for="s in campusSites"
                :key="toIdString(s.id)"
                :label="s.campusName || s.campusCode"
                :value="toIdString(s.id)"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="学院">
            <ElSelect
              v-model="query.collegeId"
              clearable
              filterable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="c in collegeOptions"
                :key="toIdString(c.id)"
                :label="c.collegeName || c.collegeCode"
                :value="toIdString(c.id)"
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
        <ElTableColumn prop="departmentName" label="部门名称" min-width="140" align="center">
          <template #default="{ row }">{{ cellText(row.departmentName) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="departmentCode" label="编码" min-width="100" align="center">
          <template #default="{ row }">{{ cellText(row.departmentCode) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="deptTypeEnum" label="类型" width="100" align="center">
          <template #default="{ row }">{{ cellText(row.deptTypeEnum) }}</template>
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
      :title="isCreate ? '新建部门' : '编辑部门'"
      width="520px"
      destroy-on-close
    >
      <ElForm label-width="90px">
        <ElFormItem label="编码" required>
          <ElInput v-model="editForm.departmentCode" :disabled="!isCreate" />
        </ElFormItem>
        <ElFormItem label="名称" required>
          <ElInput v-model="editForm.departmentName" />
        </ElFormItem>
        <ElFormItem label="所属校区" required>
          <ElSelect v-model="editForm.campusSiteId" class="w-full" placeholder="请选择校区">
            <ElOption
              v-for="s in campusSites"
              :key="toIdString(s.id)"
              :label="s.campusName"
              :value="toIdString(s.id)"
            />
          </ElSelect>
        </ElFormItem>
        <ElFormItem label="所属学院">
          <ElSelect v-model="editForm.collegeId" clearable class="w-full" placeholder="可选">
            <ElOption
              v-for="c in editColleges"
              :key="toIdString(c.id)"
              :label="c.collegeName"
              :value="toIdString(c.id)"
            />
          </ElSelect>
        </ElFormItem>
        <ElFormItem label="部门类型">
          <ElInput v-model="editForm.deptTypeEnum" placeholder="如 admin / teaching" />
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

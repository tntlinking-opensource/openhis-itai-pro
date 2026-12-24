<script setup lang="ts">
/**
 * 患者列表（L2）：L2ListShell + 分页查询。
 */
import type { GetPatientPageParams, Patient } from '#/api/basic/patient';
import type { ApiOptionItem } from '#/types/api-response';

import { onMounted, reactive, ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import { ElButton, ElInput, ElMessage, ElMessageBox, ElTable, ElTableColumn } from 'element-plus';

import {
  deletePatientApi,
  getPatientApi,
  getPatientListApi,
  patientInitApi,
} from '#/api/basic/patient';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import EditDialog from './edit-dialog.vue';

defineOptions({
  name: 'PatientList',
});

const tableData = ref<Patient[]>([]);
const loading = ref(false);
const total = ref(0);

const initQueryParams: GetPatientPageParams = {
  pageNo: 1,
  pageSize: 20,
  keyword: '',
};

const queryParams = reactive<GetPatientPageParams>({ ...initQueryParams });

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

/** 防止连续查询竞态：仅最后一次请求结果写回表格 */
let loadPatientListSeq = 0;

/** 分页拉取患者列表 */
async function loadPatientList() {
  const seq = ++loadPatientListSeq;
  loading.value = true;
  try {
    const response = await getPatientListApi({ ...queryParams });
    if (seq !== loadPatientListSeq) {
      return;
    }
    tableData.value = response.content;
    total.value = Number(response.totalCount) || 0;
  } catch (error) {
    if (seq !== loadPatientListSeq) {
      return;
    }
    console.error('加载数据失败:', error);
    ElMessage.error('加载数据失败，请稍后重试');
    tableData.value = [];
    total.value = 0;
  } finally {
    if (seq === loadPatientListSeq) {
      loading.value = false;
    }
  }
}

/** 查询（回到第一页） */
function handleSearch() {
  queryParams.pageNo = 1;
  void loadPatientList();
}

/** 关键词回车搜索 */
function handleKeywordEnter() {
  handleSearch();
}

/** 重置查询条件 */
function handleReset() {
  Object.assign(queryParams, initQueryParams);
  void loadPatientList();
}

/** 底栏分页 */
function handlePagination(payload: { page: number; limit: number }) {
  queryParams.pageNo = payload.page;
  queryParams.pageSize = payload.limit;
  void loadPatientList();
}

/** 证件类型下拉选项（来自 init 的 identityDocumentType，排除身份证后供「其他证件」使用） */
const certTypeOptions = ref<ApiOptionItem[]>([]);
/** 编辑弹窗用：婚姻状况、血型 ABO、Rh 血型、性别（来自 patient/init） */
const maritalStatusOptions = ref<ApiOptionItem[]>([]);
const bloodTypeAboOptions = ref<ApiOptionItem[]>([]);
const bloodTypeRhOptions = ref<ApiOptionItem[]>([]);
const sexOptions = ref<ApiOptionItem[]>([]);
const educationLevelOptions = ref<ApiOptionItem[]>([]);

const dialogVisible = ref(false);
const dialogFormData = ref<null | Partial<Patient>>(null);

/** 新增：打开弹窗，不传表单数据 */
const handleAdd = () => {
  dialogFormData.value = null;
  dialogVisible.value = true;
};

/** 编辑：先拉取患者详情（含其他证件列表 patientIdInfoList），再打开弹窗回显 */
const handleEdit = async (row: Patient) => {
  if (!row.id) {
    ElMessage.warning('缺少患者ID');
    return;
  }
  try {
    const detail = await getPatientApi(String(row.id));
    dialogFormData.value = detail ?? { ...row };
    dialogVisible.value = true;
  } catch (error) {
    console.error('获取患者详情失败:', error);
    ElMessage.error('获取患者详情失败，请稍后重试');
  }
};

/** 删除患者 */
const handleDelete = async (row: Patient) => {
  if (!row.id) {
    ElMessage.warning('缺少患者ID');
    return;
  }

  try {
    await ElMessageBox.confirm('确定要删除该患者吗？删除后无法恢复！', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    });
    await deletePatientApi(row.id);
    ElMessage.success('删除成功');
    await loadPatientList();
  } catch (error: unknown) {
    if (error !== 'cancel') {
      const err = error as { msg?: string };
      ElMessage.error(err?.msg || '删除失败，请稍后重试');
    }
  }
};

/** 弹窗保存后刷新列表 */
function handleDialogSuccess() {
  queryParams.pageNo = 1;
  void loadPatientList();
}

/** 页面加载时拉取患者管理初始化数据（含证件类型等），供编辑弹窗「其他证件」下拉使用 */
onMounted(async () => {
  try {
    const initRes = await patientInitApi();
    const allCertTypes = initRes?.identityDocumentType ?? [];
    certTypeOptions.value = allCertTypes.filter(
      (opt) => opt.value !== null && String(opt.value) !== '1',
    );
    maritalStatusOptions.value = initRes?.maritalStatus ?? [];
    bloodTypeAboOptions.value = initRes?.bloodTypeABO ?? [];
    bloodTypeRhOptions.value = initRes?.bloodTypeRH ?? [];
    sexOptions.value = initRes?.sex ?? [];
    educationLevelOptions.value = initRes?.educationLevelOptions ?? [];
  } catch (error) {
    console.error('患者管理初始化失败:', error);
  }
  void loadPatientList();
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
        <L2QueryBar :searching="loading" @search="handleSearch" @reset="handleReset">
          <L2QueryField label="关键字">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="请输入姓名或证件号"
              @keyup.enter="handleKeywordEnter"
              @clear="handleSearch"
            />
          </L2QueryField>
        </L2QueryBar>
      </template>

      <template #toolbar>
        <ElButton type="primary" @click="handleAdd">新增</ElButton>
      </template>

      <ElTable
        v-loading="loading"
        class="h-full"
        height="100%"
        :data="tableData"
        border
        stripe
        row-key="id"
        highlight-current-row
        empty-text="--"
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
        <ElTableColumn prop="name" label="姓名" min-width="120" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.name) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="age" label="年龄" width="80" align="center">
          <template #default="{ row }">
            {{ cellText(row.age) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="genderEnumText" label="性别" width="80" align="center">
          <template #default="{ row }">
            {{ cellText(row.genderEnumText) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="phone" label="电话" min-width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.phone) }}
          </template>
        </ElTableColumn>
        <ElTableColumn prop="idCard" label="证件号" min-width="180" align="center" show-overflow-tooltip>
          <template #default="{ row }">
            {{ cellText(row.idCard) }}
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="160" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton type="primary" link @click.stop="handleEdit(row)">编辑</ElButton>
            <ElButton type="danger" link @click.stop="handleDelete(row)">删除</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <EditDialog
      v-model:visible="dialogVisible"
      :cert-type-options="certTypeOptions"
      :marital-status-options="maritalStatusOptions"
      :blood-type-abo-options="bloodTypeAboOptions"
      :blood-type-rh-options="bloodTypeRhOptions"
      :sex-options="sexOptions"
      :education-level-options="educationLevelOptions"
      :form-data="dialogFormData || undefined"
      @success="handleDialogSuccess"
    />
  </Page>
</template>

<script setup lang="ts">
/** 门诊病历查询列表（L2）。 */
import type { OptionDto } from '#/api/outpatient-registration';
import type { OutpatientEmrListItemDto, QueryOutpatientEmrParams } from '#/api/mrms/types';

import { computed, onActivated, onMounted, provide, reactive, ref, watch } from 'vue';

import { Page } from '@zxplat/common-ui';
import { useUserStore } from '@zxplat/stores';
import { formatDateTime } from '@zxplat/utils';

import {
  ElButton,
  ElDatePicker,
  ElDialog,
  ElInput,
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

import {
  archiveOutpatientClinicalCaseApi,
  queryOutpatientEmrPageApi,
  submitOutpatientDocumentArchiveApi,
  unarchiveOutpatientClinicalCaseApi,
} from '#/api/mrms';
import { httpListDepartments, httpListPractitioners } from '#/api/outpatient-registration';
import { ENSURE_CLINICAL_RECEPTION_KEY } from '#/components/doctor-station';
import MedicalRecordForm from '#/components/outpatient/medical-record-form.vue';
import { useRequest } from '#/hooks/use-request';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import {
  preserveApiIdForRequest,
  resolveLoginPractitionerIdForRequest,
} from '#/utils/format/preserve-api-id';
import { EMR_TEMPLATE_STATION_KIND } from '#/views/basic/emr-template/emr-template-scope.constants';

import OutpatientEmrPrescriptionDialog from './components/outpatient-emr-prescription-dialog.vue';
import { isOutpatientClinicalEditable } from '../mrms-clinical-edit-gate';

defineOptions({ name: 'MrmsOutpatientEmrQuery' });

/**
 * T3：门诊病历查询（独立菜单）
 * 列表与编辑均以就诊 encounter 为锚点；侧栏仅本就诊文书，不展示患者跨就诊历史。
 * 本人接诊可编辑；非接诊/已归档只读。「归档病例」由后端 ROLE_MRMS_ADMIN 校验。
 */

const userStore = useUserStore();
const tableData = ref<OutpatientEmrListItemDto[]>([]);
const total = ref(0);
const loading = ref(false);

const departmentOptions = ref<OptionDto[]>([]);
const doctorOptions = ref<OptionDto[]>([]);

const queryParams = reactive<QueryOutpatientEmrParams & { encounterRange?: string[] }>({
  pageNo: 1,
  pageSize: 20,
});


/** 病历编辑弹层 */
const editVisible = ref(false);
const editReadonly = ref(true);
const editEncounterId = ref('');
const editPatientId = ref('');
const editDocumentId = ref('');
const editTitle = ref('门诊病历');

/** 处方查看弹层（已签发药品列表） */
const prescriptionVisible = ref(false);
const prescriptionEncounterId = ref('');
const prescriptionPatientId = ref('');
const prescriptionPatientName = ref('');

/** 当前登录医务人员主键 */
const loginPractitionerId = computed(() =>
  resolveLoginPractitionerIdForRequest(userStore.userInfo as Record<string, unknown> | null),
);

const DOCUMENT_STATUS_LABEL: Record<string, string> = {
  DRAFT: '草稿',
  PENDING_ARCHIVE: '待归档审批',
  ARCHIVED: '已归档',
};

const DOCUMENT_STATUS_TAG: Record<string, 'info' | 'success' | 'warning' | 'danger'> = {
  DRAFT: 'info',
  PENDING_ARCHIVE: 'warning',
  ARCHIVED: 'success',
};

const DOCUMENT_STATUS_OPTIONS = [
  { label: '草稿', value: 'DRAFT' },
  { label: '待归档审批', value: 'PENDING_ARCHIVE' },
  { label: '已归档', value: 'ARCHIVED' },
];

const { run: runPage, loading: pageLoading } = useRequest(queryOutpatientEmrPageApi, {
  manual: true,
  onSuccess: (data) => {
    const parsed = parsePagedRowsFromApiData<OutpatientEmrListItemDto>(data);
    tableData.value = parsed.content;
    total.value = parsed.totalCount;
  },
});

watch(pageLoading, (v) => {
  loading.value = v ?? false;
});

/** 病案弹层内：已绑定就诊即可继续 */
provide(ENSURE_CLINICAL_RECEPTION_KEY, async () => {
  if (!editEncounterId.value || !editPatientId.value) {
    ElMessage.warning('缺少就诊或患者主键');
    return false;
  }
  return true;
});

/** 下拉选项：保证 value 为 string */
function toSelectOptions(rows: OptionDto[] | undefined): OptionDto[] {
  if (!rows?.length) {
    return [];
  }
  // 过滤无主键项，并统一 value 为 string
  const options: OptionDto[] = [];
  for (const row of rows) {
    const value = preserveApiIdForRequest(row.value);
    if (!value) {
      continue;
    }
    options.push({
      value,
      label: row.label ?? value,
      disabled: row.disabled,
    });
  }
  return options;
}

/** 序号列（随分页偏移） */
function rowIndexMethod(index: number) {
  return (queryParams.pageNo - 1) * (queryParams.pageSize || 20) + index + 1;
}

/** 空单元格占位 */
function cellText(v: unknown): string {
  if (v === null || v === undefined || String(v).trim() === '') {
    return '--';
  }
  return String(v);
}

/** 格式化日期时间展示 */
function fmtTime(v?: string): string {
  if (!v) {
    return '';
  }
  return formatDateTime(v);
}

/** 日期截成 yyyy-MM-dd（兼容快捷区间带时分秒） */
function toDateOnly(v?: string): string | undefined {
  if (!v) {
    return undefined;
  }
  return v.slice(0, 10);
}

/** 组装分页查询参数 */
function buildQuery(): QueryOutpatientEmrParams {
  const range = queryParams.encounterRange;
  const statusRaw = queryParams.statusCode;
  const statusCode = Array.isArray(statusRaw)
    ? String(statusRaw[0] ?? '').trim() || undefined
    : statusRaw?.trim() || undefined;
  return {
    pageNo: queryParams.pageNo,
    pageSize: queryParams.pageSize,
    keyword: queryParams.keyword?.trim() || undefined,
    organizationId: preserveApiIdForRequest(
      Array.isArray(queryParams.organizationId)
        ? queryParams.organizationId[0]
        : queryParams.organizationId,
    ),
    admitterPractitionerId: preserveApiIdForRequest(
      Array.isArray(queryParams.admitterPractitionerId)
        ? queryParams.admitterPractitionerId[0]
        : queryParams.admitterPractitionerId,
    ),
    statusCode,
    encounterDateFrom: toDateOnly(range?.[0]),
    encounterDateTo: toDateOnly(range?.[1]),
  };
}

/** 拉取列表 */
async function getList() {
  await runPage(buildQuery());
}

/** 搜索：回第一页再查 */
function handleSearch() {
  queryParams.pageNo = 1;
  getList();
}

/** 重置筛选（病案跨患者查询：接诊医生默认不限） */
function handleReset() {
  queryParams.pageNo = 1;
  queryParams.pageSize = 20;
  queryParams.keyword = undefined;
  queryParams.organizationId = undefined;
  queryParams.admitterPractitionerId = undefined;
  queryParams.statusCode = undefined;
  queryParams.encounterRange = undefined;
  getList();
}

/** 分页变更（L2ListShell 契约为 page/limit） */
function handlePagination(pagination: { page: number; limit: number }) {
  queryParams.pageNo = pagination.page;
  queryParams.pageSize = pagination.limit;
  getList();
}

/** 状态 code → 展示文案 */
function statusText(row: OutpatientEmrListItemDto): string {
  return DOCUMENT_STATUS_LABEL[row.statusCode ?? ''] || row.statusCode || '';
}

/**
 * 打开处方查看弹层（本次就诊已签发药品列表）。
 *
 * @param row 列表行
 */
function openPrescription(row: OutpatientEmrListItemDto) {
  const encounterId = preserveApiIdForRequest(row.encounterId);
  const patientId = preserveApiIdForRequest(row.patientId);
  if (!encounterId) {
    ElMessage.warning('缺少就诊主键，无法查看处方');
    return;
  }
  if (!patientId) {
    ElMessage.warning('缺少患者主键，无法查看处方');
    return;
  }
  prescriptionEncounterId.value = encounterId;
  prescriptionPatientId.value = patientId;
  prescriptionPatientName.value = String(row.patientName ?? '').trim();
  prescriptionVisible.value = true;
}

/**
 * 打开门诊病历编辑/只读弹层（仅本就诊；侧栏不拉患者历史）。
 *
 * @param row 列表行
 */
function openEdit(row: OutpatientEmrListItemDto) {
  const encounterId = preserveApiIdForRequest(row.encounterId);
  const patientId = preserveApiIdForRequest(row.patientId);
  if (!encounterId) {
    ElMessage.warning('缺少就诊主键，无法打开病历');
    return;
  }
  if (!patientId) {
    ElMessage.warning('缺少患者主键，无法打开病历');
    return;
  }
  const editable = isOutpatientClinicalEditable(loginPractitionerId.value, row);
  editEncounterId.value = encounterId;
  editPatientId.value = patientId;
  editDocumentId.value = preserveApiIdForRequest(row.documentId) ?? '';
  editReadonly.value = !editable;
  editTitle.value = row.title || `${row.patientName || ''}门诊病历`;
  editVisible.value = true;
}

/**
 * 单份文书提交归档：DRAFT → PENDING_ARCHIVE（进审批，非管理员一键锁定）。
 *
 * @param row 列表行
 */
async function handleSubmitDocumentArchive(row: OutpatientEmrListItemDto) {
  const documentId = preserveApiIdForRequest(row.documentId);
  if (!documentId) {
    ElMessage.warning('文书主键缺失，无法提交归档');
    return;
  }
  if ((row.statusCode ?? '').trim() !== 'DRAFT') {
    ElMessage.warning('仅草稿文书可提交归档');
    return;
  }
  try {
    await ElMessageBox.confirm(
      '提交后文书将进入待归档审批且不可编辑，确认提交归档？',
      '提交归档',
      {
        type: 'warning',
        confirmButtonText: '确认提交',
        cancelButtonText: '取消',
      },
    );
  } catch {
    return;
  }
  try {
    loading.value = true;
    await submitOutpatientDocumentArchiveApi({ documentId });
    ElMessage.success('已提交归档审批');
    await getList();
  } catch {
    // 错误由全局拦截器提示
  } finally {
    loading.value = false;
  }
}

/**
 * 归档病例：确认后锁定该就诊下 EMR 文书。
 *
 * @param row 列表行
 */
async function handleArchiveClinicalCase(row: OutpatientEmrListItemDto) {
  const encounterId = preserveApiIdForRequest(row.encounterId);
  if (!encounterId) {
    ElMessage.warning('缺少就诊主键，无法归档病例');
    return;
  }
  try {
    await ElMessageBox.confirm('归档后该次就诊的病历将不可编辑，确认归档病例？', '归档病例', {
      type: 'warning',
      confirmButtonText: '确认归档',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  try {
    loading.value = true;
    await archiveOutpatientClinicalCaseApi({ encounterId });
    ElMessage.success('病例已归档');
    await getList();
  } catch {
    // 错误由全局拦截器提示
  } finally {
    loading.value = false;
  }
}

/**
 * 解档病例：确认后将 ARCHIVED 文书恢复为 DRAFT（病案主档已归档时后端拒绝）。
 *
 * @param row 列表行
 */
async function handleUnarchiveClinicalCase(row: OutpatientEmrListItemDto) {
  const encounterId = preserveApiIdForRequest(row.encounterId);
  if (!encounterId) {
    ElMessage.warning('缺少就诊主键，无法解档病例');
    return;
  }
  try {
    await ElMessageBox.confirm('解档后接诊医生可再次编辑病历，确认解档病例？', '解档病例', {
      type: 'warning',
      confirmButtonText: '确认解档',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  try {
    loading.value = true;
    await unarchiveOutpatientClinicalCaseApi({ encounterId });
    ElMessage.success('病例已解档');
    await getList();
  } catch {
    // 错误由全局拦截器提示
  } finally {
    loading.value = false;
  }
}

/** 加载可挂号科室与全部医生下拉 */
async function loadFilterOptions() {
  const [deptRes, doctorRes] = await Promise.all([
    httpListDepartments({}),
    httpListPractitioners({}),
  ]);
  departmentOptions.value = toSelectOptions(deptRes?.departmentOptions);
  doctorOptions.value = toSelectOptions(doctorRes?.practitionerOptions);
}

onMounted(async () => {
  await loadFilterOptions();
  getList();
});

onActivated(() => {
  getList();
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
              placeholder="姓名/门诊号/病案号"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="科室">
            <ElSelect
              v-model="queryParams.organizationId"
              clearable
              filterable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="opt in departmentOptions"
                :key="String(opt.value)"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="接诊医生">
            <ElSelect
              v-model="queryParams.admitterPractitionerId"
              clearable
              filterable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="opt in doctorOptions"
                :key="String(opt.value)"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="状态">
            <ElSelect
              v-model="queryParams.statusCode"
              clearable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="opt in DOCUMENT_STATUS_OPTIONS"
                :key="opt.value"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="就诊日期" wide>
            <ElDatePicker
              v-model="queryParams.encounterRange"
              type="daterange"
              value-format="YYYY-MM-DD"
              range-separator="至"
              start-placeholder="开始"
              end-placeholder="结束"
              clearable
              @change="handleSearch"
            />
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
        row-key="documentId"
        :header-cell-style="{
          background: '#f5f7fa',
          color: '#303133',
          fontWeight: '600',
          borderColor: '#b0b5bf',
        }"
        :cell-style="{ borderColor: '#b0b5bf' }"
      >
        <ElTableColumn type="index" label="序号" width="56" align="center" :index="rowIndexMethod" />
        <ElTableColumn prop="patientName" label="姓名" width="90" align="center">
          <template #default="{ row }">{{ cellText(row.patientName) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="outpatientNo" label="门诊号" width="130" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.outpatientNo) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="deptName" label="科室" width="120" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.deptName) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="doctorName" label="接诊医生" width="100" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.doctorName) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="encounterTime" label="就诊时间" width="168" align="center">
          <template #default="{ row }">{{ fmtTime(row.encounterTime) || '--' }}</template>
        </ElTableColumn>
        <ElTableColumn prop="title" label="文书标题" min-width="160" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.title) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="statusCode" label="状态" width="100" align="center">
          <template #default="{ row }">
            <ElTag :type="DOCUMENT_STATUS_TAG[row.statusCode ?? ''] ?? 'info'">
              {{ statusText(row) }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="updatedAt" label="更新时间" width="168" align="center">
          <template #default="{ row }">{{ fmtTime(row.updatedAt) || '--' }}</template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="460" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton link type="primary" @click="openEdit(row)">病历</ElButton>
            <ElButton link type="primary" @click="openPrescription(row)">处方</ElButton>
            <ElButton
              v-if="row.statusCode === 'DRAFT'"
              link
              type="success"
              @click="handleSubmitDocumentArchive(row)"
            >
              提交归档
            </ElButton>
            <ElButton
              v-if="!row.clinicalArchived"
              link
              type="warning"
              @click="handleArchiveClinicalCase(row)"
            >
              归档病例
            </ElButton>
            <ElButton
              v-if="row.clinicalArchived"
              link
              type="warning"
              @click="handleUnarchiveClinicalCase(row)"
            >
              解档病例
            </ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <ElDialog
      v-model="editVisible"
      :title="editTitle"
      width="96%"
      top="2vh"
      destroy-on-close
      append-to-body
      class="mrms-outpatient-emr-edit-dialog"
    >
      <div v-if="editVisible" class="mrms-outpatient-emr-edit-dialog__body">
        <MedicalRecordForm
          :station-kind="EMR_TEMPLATE_STATION_KIND.OUTPATIENT"
          :encounter-id="editEncounterId"
          :patient-id="editPatientId"
          :initial-document-id="editDocumentId"
          encounter-scoped
          :force-read-only="editReadonly"
        />
      </div>
    </ElDialog>

    <OutpatientEmrPrescriptionDialog
      v-model:visible="prescriptionVisible"
      :encounter-id="prescriptionEncounterId"
      :patient-id="prescriptionPatientId"
      :patient-name="prescriptionPatientName"
    />

  </Page>
</template>

<style scoped>
.mrms-outpatient-emr-edit-dialog__body {
  height: min(82vh, 900px);
  min-height: 480px;
  overflow: hidden;
}
</style>

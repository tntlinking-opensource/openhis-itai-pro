<script setup lang="ts">
/**
 * 病案管理 · 住院患者：展示全部住院患者与诊断，支持预结算 / 费用清单 / 住院信息 / 修改病案首页。
 */
/** 住院患者列表（L2）。 */
import type { HomepageListQuery, HomepageListRow } from '../homepage/homepage-list.types';
import type { HomepageSelectOption } from '../homepage/homepage.constants';
import type {
  InpatientSettleChargeLineDto,
  PreSettleInpatientChargesResponse,
} from '#/api/inpatient-settle';
import type { AuditViolation } from '#/chs/api/detail-audit-try';
import type { DetailAuditRemindDialogExpose } from '#/chs/composables/use-detail-audit-gate';

import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue';
import { useRouter } from 'vue-router';

import { Page } from '@zxplat/common-ui';
import { formatDateTime } from '@zxplat/utils';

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

import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import { httpLoadInpatientRegistrationContext } from '#/api/inpatient-registration';
import {
  httpLoadInpatientSettleSummary,
  httpPageInpatientSettleQueue,
} from '#/api/inpatient-settle';
import { httpGetPatientDetail } from '#/api/inpatient/nurse-station/inpatient-nurse-station.http';
import { queryCaseRecordPageApi } from '#/api/mrms';
import DetailAuditRemindDialog from '#/chs/components/detail-audit-remind-dialog.vue';
import InpatientClinicalPreSettlePreviewDialog from '#/chs/components/inpatient-clinical-pre-settle-preview-dialog.vue';
import InsuranceProgressDialog from '#/chs/components/insurance-progress-dialog.vue';
import {
  buildClinicalPreSettleInsuranceBreakdown,
  resolveClinicalPreSettleHeroPayable,
  resolveClinicalPreSettlePrepayOffset,
  runInpatientClinicalPreSettle,
  type InpatientClinicalPreSettleParams,
} from '#/chs/composables/use-inpatient-clinical-pre-settle';
import { useInsuranceProgressDialog } from '#/chs/composables/use-insurance-progress-dialog';
import { useRequest } from '#/hooks/use-request';
import { parsePagedRowsFromApiData } from '#/utils/api/unwrap-paged-response';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import { SETTLE_QUEUE_TAB } from '#/views/inpatient/charge/settle/inpatient-settle.constants';

import {
  ALL_OPTION_VALUE,
  DEPT_ALL_OPTION,
  YES_NO_DISCHARGE_OPTIONS,
  YES_NO_SETTLE_OPTIONS,
} from '../homepage/homepage.constants';
import { mapListItemToRow } from '../homepage/homepage-form.util';
import InpatientFeeListDialog from './components/inpatient-fee-list-dialog.vue';
import InpatientInfoDialog from './components/inpatient-info-dialog.vue';

defineOptions({ name: 'MrmsInpatientPatient' });

const router = useRouter();
const tableData = ref<HomepageListRow[]>([]);
const total = ref(0);
const loading = ref(false);
/** 费用清单弹窗 */
const feeListVisible = ref(false);
const feeListRow = ref<HomepageListRow | null>(null);
/** 住院信息（体征卡上半）弹窗 */
const infoVisible = ref(false);
const infoRow = ref<HomepageListRow | null>(null);

/** 科室下拉：全部 + 住院登记 organizationOptions */
const deptOptions = ref<HomepageSelectOption[]>([DEPT_ALL_OPTION]);

const queryParams = reactive<HomepageListQuery>({
  pageNo: 1,
  pageSize: 20,
  keyword: undefined,
  admCatyName: ALL_OPTION_VALUE,
  admTimeRange: undefined,
  dscgTimeRange: undefined,
  dischargedCode: ALL_OPTION_VALUE,
  settledCode: ALL_OPTION_VALUE,
});

const { run: runPage, loading: pageLoading } = useRequest(queryCaseRecordPageApi, {
  manual: true,
  onSuccess: (data) => {
    const parsed = parsePagedRowsFromApiData(data);
    tableData.value = parsed.content.map(mapListItemToRow);
    total.value = parsed.totalCount;
  },
});

watch(pageLoading, (v) => {
  loading.value = v ?? false;
});

/** 完整预结算进度弹窗 */
const detailAuditDialogRef = ref<DetailAuditRemindDialogExpose | null>(null);
/** 正在预结算的行 id（避免整列按钮一起转圈） */
const clinicalPreSettleActingRowId = ref('');
const {
  activeIndex: clinicalPreSettleProgressActiveIndex,
  countCurrent: clinicalPreSettleProgressCountCurrent,
  countTotal: clinicalPreSettleProgressCountTotal,
  detail: clinicalPreSettleProgressDetail,
  progress: clinicalPreSettleProgress,
  steps: clinicalPreSettleProgressSteps,
  title: clinicalPreSettleProgressTitle,
  visible: clinicalPreSettleProgressVisible,
} = useInsuranceProgressDialog();
const clinicalPreSettleVisible = ref(false);
const clinicalPreSettleSnapshot = ref<PreSettleInpatientChargesResponse | null>(null);
const clinicalPreSettleChargeLines = ref<InpatientSettleChargeLineDto[]>([]);
const clinicalPreSettleAuditViolations = ref<AuditViolation[]>([]);
const clinicalPreSettleAuditNote = ref('');

const clinicalPreSettleInsuranceBreakdown = computed(() =>
  buildClinicalPreSettleInsuranceBreakdown(clinicalPreSettleSnapshot.value),
);

const clinicalPreSettlePrepayOffset = computed(() =>
  resolveClinicalPreSettlePrepayOffset(clinicalPreSettleSnapshot.value),
);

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

/** 格式化时间 */
function fmtTime(v?: string): string {
  if (!v) {
    return '—';
  }
  return formatDateTime(v) || '—';
}

/** 时间范围截成 yyyy-MM-dd */
function toDateOnly(v?: string): string | undefined {
  if (!v) {
    return undefined;
  }
  return v.slice(0, 10);
}

/** 组装列表查询入参（复用病案首页列表接口，覆盖全部住院就诊） */
function buildQueryPayload() {
  const admRange = queryParams.admTimeRange ?? [];
  const dscgRange = queryParams.dscgTimeRange ?? [];
  const admCaty =
    queryParams.admCatyName && queryParams.admCatyName !== ALL_OPTION_VALUE
      ? queryParams.admCatyName
      : undefined;
  const discharged =
    queryParams.dischargedCode && queryParams.dischargedCode !== ALL_OPTION_VALUE
      ? queryParams.dischargedCode
      : undefined;
  const settled =
    queryParams.settledCode && queryParams.settledCode !== ALL_OPTION_VALUE
      ? queryParams.settledCode
      : undefined;
  return {
    pageNo: queryParams.pageNo,
    pageSize: queryParams.pageSize,
    keyword: queryParams.keyword?.trim() || undefined,
    admCatyName: admCaty,
    admFrom: toDateOnly(admRange[0]),
    admTo: toDateOnly(admRange[1]),
    dscgFrom: toDateOnly(dscgRange[0]),
    dscgTo: toDateOnly(dscgRange[1]),
    dischargedCode: discharged,
    settledCode: settled,
  };
}

/** 拉取列表 */
async function getList() {
  await runPage(buildQueryPayload());
}

/** 搜索 */
function handleSearch() {
  queryParams.pageNo = 1;
  getList();
}

/** 重置 */
function handleReset() {
  queryParams.pageNo = 1;
  queryParams.pageSize = 20;
  queryParams.keyword = undefined;
  queryParams.admCatyName = ALL_OPTION_VALUE;
  queryParams.admTimeRange = undefined;
  queryParams.dscgTimeRange = undefined;
  queryParams.dischargedCode = ALL_OPTION_VALUE;
  queryParams.settledCode = ALL_OPTION_VALUE;
  getList();
}

/** 分页 */
function handlePagination(pagination: { page: number; limit: number }) {
  queryParams.pageNo = pagination.page;
  queryParams.pageSize = pagination.limit;
  getList();
}

/**
 * 打开病案首页详情编辑：有案号走 params，未建档按 encounterId。
 *
 * @param row 列表行
 */
function openHomepage(row: HomepageListRow) {
  const caseRecordId = preserveApiIdForRequest(row.caseRecordId);
  const encounterId = preserveApiIdForRequest(row.encounterId);
  if (!caseRecordId && !encounterId) {
    ElMessage.warning('缺少就诊主键，无法打开病案首页');
    return;
  }
  void router.push({
    name: 'MrmsCaseRecordHomepageDetail',
    params: caseRecordId ? { caseRecordId } : {},
    query: caseRecordId ? undefined : { encounterId },
  });
}

/**
 * 查看费用清单：优先病案首页费用结算，明细汇总另页签。
 *
 * @param row 列表行
 */
function openFeeList(row: HomepageListRow) {
  const encounterId = preserveApiIdForRequest(row.encounterId);
  if (!encounterId) {
    ElMessage.warning('缺少就诊主键，无法打开费用清单');
    return;
  }
  feeListRow.value = row;
  feeListVisible.value = true;
}

/**
 * 查看住院信息：只读展示护士站患者体征卡上半部分。
 *
 * @param row 列表行
 */
function openInpatientInfo(row: HomepageListRow) {
  const encounterId = preserveApiIdForRequest(row.encounterId);
  if (!encounterId) {
    ElMessage.warning('缺少就诊主键，无法打开住院信息');
    return;
  }
  infoRow.value = row;
  infoVisible.value = true;
}

/**
 * 组装与护士站费用明细「完整预结算」同口径入参。
 * 优先护士站患者详情（feeType/insutype/statusEnum）；失败再回落结算摘要/待结队列。
 * 禁止把列表 insuranceTypeText（如「市医保·职工」）当合同名。
 *
 * @param row 列表行
 */
async function resolveNurseAlignedPreSettleParams(
  row: HomepageListRow,
): Promise<InpatientClinicalPreSettleParams | null> {
  const encounterId = preserveApiIdForRequest(row.encounterId);
  const patientId = preserveApiIdForRequest(row.patientId);
  if (!encounterId || !patientId) {
    return null;
  }

  let encounterBusNo = (row.iptNo ?? '').trim() || undefined;
  let statusEnum: string | undefined;
  let contractDisplay: string | undefined;
  let insutype: string | undefined;

  // 护士站同源：getPatientDetail 含 contractDisplay / insutype / statusEnum / encounterBusNo
  try {
    const detailRes = await httpGetPatientDetail({ encounterId });
    const detail = detailRes.detail;
    if (detail) {
      encounterBusNo =
        String(detail.encounterBusNo ?? '').trim() || encounterBusNo;
      statusEnum = String(detail.statusEnum ?? '').trim() || undefined;
      contractDisplay = String(detail.contractDisplay ?? '').trim() || undefined;
      insutype = String(detail.insutype ?? '').trim() || undefined;
    }
  } catch {
    // 无护士站读权限时回落结算摘要/队列
  }

  // 结算摘要：补 statusEnum / 住院号
  if (!statusEnum || !encounterBusNo) {
    try {
      const summary = await httpLoadInpatientSettleSummary({ encounterId, patientId });
      encounterBusNo = String(summary.encounterBusNo ?? '').trim() || encounterBusNo;
      statusEnum = String(summary.statusEnum ?? '').trim() || statusEnum;
    } catch {
      // 摘要失败不阻断；runInpatientClinicalPreSettle 内部仍可按队列回落
    }
  }

  // 待结队列：补合同名 / 险种（与 composable 内部解析同口径）
  if (!contractDisplay || !insutype) {
    try {
      const queueRes = await httpPageInpatientSettleQueue({
        keyword: encounterBusNo,
        settleQueueTab: SETTLE_QUEUE_TAB.PENDING_SETTLE,
        pageNo: 1,
        pageSize: 50,
      });
      const rows = parsePagedRowsFromApiData(queueRes).content as Array<{
        contractDisplay?: string;
        encounterBusNo?: string;
        encounterId?: string;
        insutype?: string;
        statusEnum?: string;
      }>;
      const hit =
        rows.find((r) => preserveApiIdForRequest(r.encounterId) === encounterId) ??
        rows.find((r) => String(r.encounterBusNo ?? '').trim() === encounterBusNo);
      if (hit) {
        contractDisplay =
          String(hit.contractDisplay ?? '').trim() || contractDisplay;
        insutype = String(hit.insutype ?? '').trim() || insutype;
        statusEnum = String(hit.statusEnum ?? '').trim() || statusEnum;
        encounterBusNo =
          String(hit.encounterBusNo ?? '').trim() || encounterBusNo;
      }
    } catch {
      // 队列失败不阻断
    }
  }

  return {
    encounterId,
    patientId,
    encounterBusNo,
    statusEnum,
    contractDisplay,
    insutype,
  };
}

/**
 * 完整预结算：与护士站费用明细同入口（不读卡，3101→2301→2303 仅展示金额，不落账）。
 *
 * @param row 列表行
 */
async function handleClinicalPreSettle(row: HomepageListRow) {
  clinicalPreSettleActingRowId.value = row.id;
  let openPreviewAfterProgress = false;
  try {
    const params = await resolveNurseAlignedPreSettleParams(row);
    if (!params) {
      ElMessage.warning('患者就诊信息不完整');
      return;
    }
    const result = await runInpatientClinicalPreSettle({
      params,
      dialogRef: detailAuditDialogRef,
      progress: clinicalPreSettleProgress,
    });
    if (!result) {
      return;
    }
    clinicalPreSettleSnapshot.value = result.snapshot;
    clinicalPreSettleChargeLines.value = result.chargeLines;
    clinicalPreSettleAuditViolations.value = result.auditViolations;
    clinicalPreSettleAuditNote.value = result.auditRemindNote;
    openPreviewAfterProgress = true;
  } catch (error) {
    const message = error instanceof Error ? error.message : '完整预结算失败';
    ElMessage.error(message);
  } finally {
    clinicalPreSettleActingRowId.value = '';
  }
  if (openPreviewAfterProgress) {
    await nextTick();
    clinicalPreSettleVisible.value = true;
  }
}

/** 拉取住院科室下拉（登记上下文；失败不阻塞列表） */
async function loadDeptOptions() {
  try {
    const context = await httpLoadInpatientRegistrationContext({});
    const fromApi: HomepageSelectOption[] = (context.organizationOptions ?? []).map((item) => ({
      label: item.label,
      value: item.label,
    }));
    deptOptions.value = [DEPT_ALL_OPTION, ...fromApi];
  } catch {
    deptOptions.value = [DEPT_ALL_OPTION];
  }
}

onMounted(() => {
  void loadDeptOptions();
  getList();
});
</script>

<template>
  <Page
    auto-content-height
    content-class="relative mrms-inpatient-patient-page flex h-full min-h-0 flex-col overflow-hidden !bg-white !p-0"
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
          <L2QueryField label="条件">
            <ElInput
              v-model="queryParams.keyword"
              clearable
              placeholder="住院号 / 姓名 / 身份证 / 疾病"
              @keyup.enter="handleSearch"
              @clear="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="科室">
            <ElSelect
              v-model="queryParams.admCatyName"
              clearable
              filterable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="opt in deptOptions"
                :key="String(opt.value)"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="是否出院">
            <ElSelect
              v-model="queryParams.dischargedCode"
              clearable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="opt in YES_NO_DISCHARGE_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <L2QueryField label="是否结算">
            <ElSelect
              v-model="queryParams.settledCode"
              clearable
              placeholder="全部"
              @change="handleSearch"
            >
              <ElOption
                v-for="opt in YES_NO_SETTLE_OPTIONS"
                :key="String(opt.value)"
                :label="opt.label"
                :value="opt.value"
              />
            </ElSelect>
          </L2QueryField>
          <!-- 宽日期沉 fields 末尾（08 §5 / §12.2） -->
          <L2QueryField label="入院时间" wide>
            <ElDatePicker
              v-model="queryParams.admTimeRange"
              type="daterange"
              value-format="YYYY-MM-DD"
              range-separator="至"
              start-placeholder="开始"
              end-placeholder="结束"
              clearable
              @change="handleSearch"
            />
          </L2QueryField>
          <L2QueryField label="出院时间" wide>
            <ElDatePicker
              v-model="queryParams.dscgTimeRange"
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
        <ElTableColumn prop="iptNo" label="住院号" width="140" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.iptNo) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="patientName" label="患者" min-width="100" align="left">
          <template #default="{ row }">
            <span class="ip-patient__name">{{ cellText(row.patientName) }}</span>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="dischargeDiagnosisText" label="诊断" min-width="200" align="left" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="ip-patient__diagnosis">{{ row.dischargeDiagnosisText || '--' }}</span>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="medcasno" label="病案号" width="130" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.medcasno) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="admDeptName" label="科室" width="100" align="center" show-overflow-tooltip>
          <template #default="{ row }">{{ cellText(row.admDeptName) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="insuranceTypeText" label="医保" width="140" align="center">
          <template #default="{ row }">{{ cellText(row.insuranceTypeText) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="admTime" label="入院" width="160" align="center">
          <template #default="{ row }">{{ fmtTime(row.admTime) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="dscgTime" label="出院" width="160" align="center">
          <template #default="{ row }">{{ fmtTime(row.dscgTime) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="dischargedCode" label="出院" width="84" align="center">
          <template #default="{ row }">
            <ElTag effect="light" :type="row.dischargedCode === '1' ? 'success' : 'info'">
              {{ row.dischargedCode === '1' ? '已出院' : '未出院' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="settledCode" label="结算" width="84" align="center">
          <template #default="{ row }">
            <ElTag effect="light" :type="row.settledCode === '1' ? 'success' : 'warning'">
              {{ row.settledCode === '1' ? '已结算' : '未结算' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn label="操作" width="340" align="center" fixed="right">
          <template #default="{ row }">
            <ElButton
              link
              type="primary"
              :loading="clinicalPreSettleActingRowId === row.id"
              :disabled="Boolean(clinicalPreSettleActingRowId) && clinicalPreSettleActingRowId !== row.id"
              @click="handleClinicalPreSettle(row)"
            >
              预结算
            </ElButton>
            <ElButton link type="primary" @click="openFeeList(row)">费用清单</ElButton>
            <ElButton link type="primary" @click="openInpatientInfo(row)">住院信息</ElButton>
            <ElButton link type="primary" @click="openHomepage(row)">病案首页</ElButton>
          </template>
        </ElTableColumn>
      </ElTable>
    </L2ListShell>

    <InpatientFeeListDialog v-model="feeListVisible" :row="feeListRow" />
    <InpatientInfoDialog v-model="infoVisible" :row="infoRow" />

    <DetailAuditRemindDialog ref="detailAuditDialogRef" warn-type="1" />
    <InsuranceProgressDialog
      v-model="clinicalPreSettleProgressVisible"
      :title="clinicalPreSettleProgressTitle"
      :steps="clinicalPreSettleProgressSteps"
      :active-index="clinicalPreSettleProgressActiveIndex"
      :detail="clinicalPreSettleProgressDetail"
      :count-current="clinicalPreSettleProgressCountCurrent"
      :count-total="clinicalPreSettleProgressCountTotal"
    />
    <InpatientClinicalPreSettlePreviewDialog
      v-model="clinicalPreSettleVisible"
      :display-amount="resolveClinicalPreSettleHeroPayable(clinicalPreSettleSnapshot)"
      :receivable-total="clinicalPreSettleSnapshot?.receivableTotal ?? 0"
      :prepay-net-balance="clinicalPreSettleSnapshot?.prepayNetBalance"
      :prepay-offset-amount="clinicalPreSettlePrepayOffset"
      :prepay-refund-amount="clinicalPreSettleSnapshot?.prepayRefundAmount"
      :prepay-full-refund="Boolean(clinicalPreSettleSnapshot?.prepayFullRefund)"
      :preview-text="clinicalPreSettleSnapshot?.previewText"
      :insurance-pre-settled="clinicalPreSettleSnapshot?.insurancePreSettled"
      :insurance-breakdown-items="clinicalPreSettleInsuranceBreakdown"
      :charge-lines="clinicalPreSettleChargeLines"
      :audit-violations="clinicalPreSettleAuditViolations"
      :audit-remind-note="clinicalPreSettleAuditNote"
    />
  </Page>
</template>

<style scoped>
.ip-patient__name {
  color: var(--el-color-primary);
  font-size: 16px;
  font-weight: 600;
}

.ip-patient__diagnosis {
  font-size: 15px;
}
</style>

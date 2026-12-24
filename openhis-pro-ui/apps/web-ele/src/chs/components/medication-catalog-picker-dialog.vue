<script setup lang="ts">
import type { CatalogMatchCandidate, NationalCatalogItem } from '#/chs/api';
import type { ChargeType } from '#/api/core/common';

import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';

import {
  ElAlert,
  ElButton,
  ElDialog,
  ElInput,
  ElMessage,
  ElMessageBox,
  ElOption,
  ElPagination,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import { getChargeTypeListApi } from '#/api/core/common';
import {
  pageNationalCatalogApi,
  refreshFromPlatform1312Api,
  suggestMedicationCatalogMappingApi,
} from '#/chs/api';
import { ensureInsuranceSignIn } from '#/chs/utils/ensure-insurance-sign-in';
import {
  formatCatalogListType,
  formatChrgitmLv,
  formatValiFlag,
  resolveCatalogDetailSourceInfno,
  YB_CATALOG_LIST_TYPE_OPTIONS,
} from '#/chs/constants/catalog-list-type';
import {
  filterInsuranceChargeTypes,
  resolveDefaultInsuranceBusNo,
} from '#/chs/constants/insurance-contract';
import { useRequest } from '#/hooks/use-request';

export interface MedicationPickerContext {
  name?: string;
  approvalNumber?: string;
  nationalDrugCode?: string;
  totalVolume?: string;
  listType?: string;
  /** 打开时优先填入检索框（如 1312 后的医保编码）；空则回落 name */
  keyword?: string;
  /**
   * 打开并装载契约后自动查询。
   * <p>{@code live1312}：直连医保 1312（不查本地镜像）；
   * {@code page}：本地镜像分页；{@code suggest}：智能推荐；未传则不自动查。</p>
   */
  autoSearch?: 'live1312' | 'page' | 'suggest' | boolean;
}

const props = defineProps<{
  modelValue: boolean;
  context: MedicationPickerContext;
}>();

const emit = defineEmits<{
  'update:modelValue': [boolean];
  confirm: [NationalCatalogItem];
}>();

const visible = computed({
  get: () => props.modelValue,
  set: (v: boolean) => emit('update:modelValue', v),
});

const contractBusNo = ref<string>();
const listType = ref(props.context.listType ?? '101');
const keyword = ref('');
const aprvno = ref(props.context.approvalNumber ?? '');
const tableData = ref<CatalogMatchCandidate[]>([]);
const total = ref(0);
const pageNo = ref(1);
const pageSize = ref(20);
/** suggest=推荐；page=本地镜像；live1312=直连医保本页 */
const resultMode = ref<'suggest' | 'page' | 'live1312'>('suggest');
/** page 模式下实际查询的来源：优先 1312，空结果再按目录类型回退 1301/1302/1305/1306 */
const pageSourceInfno = ref<string>('1312');
/** live1312：平台是否可能还有下一页 */
const liveHasMore = ref(false);
const liveLoading = ref(false);
const recommendLevel = ref<string>();
const recommendHint = ref<string>();
const selectedRow = ref<CatalogMatchCandidate | null>(null);
/** 选码说明默认折叠，把垂直空间留给表格 */
const guideExpanded = ref(false);

const chargeTypeOptions = ref<ChargeType[]>([]);

/** 接近全屏宽度，上限 1480px */
const dialogWidth = 'min(96vw, 1680px)';

const viewportHeight = ref(typeof window === 'undefined' ? 900 : window.innerHeight);

/** 仅西药中成药(101)有批准文号维度；饮片/诊疗/耗材不展示 */
const showAprvnoFilter = computed(() => listType.value === '101');

const showDrugColumns = computed(
  () => listType.value === '101' || listType.value === '102',
);
const showServiceColumns = computed(() => listType.value === '201');

/** 按目录类型解析 1312 空结果时的明细回退接口号 */
function resolveDetailSourceInfno(type: string | undefined): string {
  return resolveCatalogDetailSourceInfno(type);
}

const guideDescription = computed(() => {
  const detail = resolveDetailSourceInfno(listType.value);
  const detailLabelMap: Record<string, string> = {
    '1301': '1301 西药中成药明细',
    '1302': '1302 中药饮片明细',
    '1305': '1305 医疗服务明细',
    '1306': '1306 耗材明细',
  };
  const detailLabel = detailLabelMap[detail] ?? detail;
  const aprvHint = showAprvnoFilter.value ? '；填写批准文号时查 1301 明细' : '';
  return `仅查询本地已下载的国家目录镜像，不出站调用医保。结果已按已应用局文合成：停用码不可选；甲乙类/限价优先取局文补丁。默认 1312 去重，无结果时回退 ${detailLabel}${aprvHint}。无数据请先到「国家目录」页下载/导入（饮片请先下 1302；若仅有 1301/1312，饮片关键字会放宽检索）。`;
});

function syncViewportHeight() {
  viewportHeight.value = window.innerHeight;
}

/**
 * 表格可视高度：约 100vh - 320px，下限 420、上限 70vh，
 * 保证筛选区 / 页脚仍可见。
 */
const tableMaxHeight = computed(() => {
  const byOffset = viewportHeight.value - 320;
  const byCap = Math.floor(viewportHeight.value * 0.7);
  return Math.max(420, Math.min(byOffset, byCap));
});

onMounted(() => {
  syncViewportHeight();
  window.addEventListener('resize', syncViewportHeight);
});

onBeforeUnmount(() => {
  window.removeEventListener('resize', syncViewportHeight);
});

const levelTagType = computed(() => {
  if (recommendLevel.value === 'UNIQUE_SUGGEST') return 'success';
  if (recommendLevel.value === 'NO_MATCH') return 'warning';
  return 'info';
});

/** 本地 page 模式展示 ElPagination；live1312 用上一页/下一页 */
const showPager = computed(() => resultMode.value === 'page');
const showLivePager = computed(() => resultMode.value === 'live1312');
const isLive1312Mode = computed(() => resultMode.value === 'live1312');

function isRowSelectable(row: CatalogMatchCandidate | null | undefined): boolean {
  if (!row?.hilistCode) return false;
  return row.isSelectable !== false;
}

function firstSelectable(rows: CatalogMatchCandidate[] | undefined): CatalogMatchCandidate | null {
  if (!rows?.length) return null;
  return rows.find((r) => isRowSelectable(r)) ?? null;
}

const canConfirm = computed(() => isRowSelectable(selectedRow.value));

function buildPageParams(page: number, sourceInfno: string = pageSourceInfno.value) {
  const useDrugDetail =
    showAprvnoFilter.value && Boolean(aprvno.value?.trim()) && sourceInfno === '1301';
  const searchName = (keyword.value || props.context.name || '').trim();
  return {
    contractBusNo: contractBusNo.value!,
    listType: listType.value,
    keyword: searchName || undefined,
    aprvno: showAprvnoFilter.value ? aprvno.value?.trim() || undefined : undefined,
    valiFlag: '1',
    sourceInfno,
    // 无批准文号明细模式时按 hilist_code 去重
    dedupeByHilistCode: !useDrugDetail,
    excludePlatformExpired: true,
    pageNo: page,
    pageSize: pageSize.value,
  };
}

const { run: runSuggest, loading: suggestLoading } = useRequest(
  suggestMedicationCatalogMappingApi,
  {
    manual: true,
    onSuccess: (data) => {
      recommendLevel.value = data.recommendLevel;
      recommendHint.value = data.hint;
      if (data.candidates?.length) {
        resultMode.value = 'suggest';
        tableData.value = data.candidates;
        total.value = data.candidates.length;
        pageNo.value = 1;
        if (data.recommendLevel === 'UNIQUE_SUGGEST') {
          selectedRow.value = firstSelectable(data.candidates);
        }
      }
    },
  },
);

const { run: runPage, loading: pageLoading } = useRequest(pageNationalCatalogApi, {
  manual: true,
  onSuccess: (page) => {
    resultMode.value = 'page';
    tableData.value = page.content ?? [];
    total.value = page.totalCount ?? 0;
    if (!selectedRow.value) {
      selectedRow.value = firstSelectable(page.content);
    }
  },
});

const loading = computed(
  () => suggestLoading.value || pageLoading.value || liveLoading.value,
);

/**
 * 直连医保 1312：出站查本页并展示平台行（仍会 upsert 镜像，但 UI 不读本地）。
 */
async function runLive1312(page: number) {
  if (!contractBusNo.value) {
    ElMessage.warning('请选择医保契约');
    return;
  }
  const signedIn = await ensureInsuranceSignIn(contractBusNo.value);
  if (!signedIn) return;

  const searchName = trimOrUndef(keyword.value) || trimOrUndef(props.context.keyword);
  const codeLike =
    searchName && /^[A-Za-z0-9]{6,50}$/.test(searchName) ? searchName : undefined;

  liveLoading.value = true;
  try {
    const result = await refreshFromPlatform1312Api({
      contractBusNo: contractBusNo.value,
      listType: listType.value,
      hilistCode: codeLike,
      hilistName: codeLike ? undefined : searchName,
      valiFlag: '1',
      updtTime: '2020-01-01',
      platformPageNum: page,
      platformPageSize: pageSize.value,
    });
    resultMode.value = 'live1312';
    pageNo.value = result.platformPageNum || page;
    pageSize.value = result.platformPageSize || pageSize.value;
    tableData.value = (result.items ?? []).map((row) => ({
      ...row,
      isSelectable: row.isSelectable !== false,
    }));
    total.value = tableData.value.length;
    liveHasMore.value = Boolean(result.hasMore);
    selectedRow.value = firstSelectable(tableData.value);
    recommendLevel.value = undefined;
    recommendHint.value =
      tableData.value.length === 0
        ? '医保 1312 本页无数据，可改关键字或翻页重试'
        : `直连医保 1312：本页 ${tableData.value.length} 条（已同步本地镜像 ${result.upsertCount} 行）`;
  } finally {
    liveLoading.value = false;
  }
}

async function handleLivePageChange(p: number) {
  if (p < 1) return;
  selectedRow.value = null;
  await runLive1312(p);
}

async function handleLivePageSizeChange(size: number) {
  pageSize.value = Number(size) || 50;
  selectedRow.value = null;
  await runLive1312(1);
}

function trimOrUndef(v: string | undefined | null): string | undefined {
  const t = v?.trim();
  return t ? t : undefined;
}

async function loadContracts() {
  const list = await getChargeTypeListApi();
  const eligible = filterInsuranceChargeTypes(list ?? []);
  chargeTypeOptions.value = eligible;
  contractBusNo.value = resolveDefaultInsuranceBusNo(eligible, contractBusNo.value);
}

async function runPageBrowse(page: number) {
  const hasAprvno = showAprvnoFilter.value && Boolean(aprvno.value?.trim());
  const detailSource = resolveDetailSourceInfno(listType.value);
  // 有批准文号时直查明细源；否则先 1312，空再回退明细
  pageSourceInfno.value = hasAprvno ? detailSource : '1312';
  await runPage(buildPageParams(page, pageSourceInfno.value));
  // 无批准文号且 1312 无结果时，按目录类型回退本地明细（去重）
  if (!hasAprvno && !tableData.value.length) {
    pageSourceInfno.value = detailSource;
    await runPage(buildPageParams(page, detailSource));
  }
}

async function runSearch(resetPage = true) {
  if (!contractBusNo.value) {
    ElMessage.warning('请选择医保契约');
    return;
  }
  // 仅查本地国家目录镜像，不签到、不触发 1312 平台补库
  if (resetPage) pageNo.value = 1;
  selectedRow.value = null;
  tableData.value = [];
  total.value = 0;
  resultMode.value = 'suggest';
  pageSourceInfno.value = '1312';
  recommendLevel.value = undefined;
  recommendHint.value = undefined;
  const searchName = trimOrUndef(keyword.value) || trimOrUndef(props.context.name);
  const approvalNumber = showAprvnoFilter.value
    ? trimOrUndef(aprvno.value) || trimOrUndef(props.context.approvalNumber)
    : undefined;
  // 输入框像医保码时同时走 nationalDrugCode，便于精确命中
  const codeLike = searchName && /^[A-Za-z0-9]{6,50}$/.test(searchName) ? searchName : undefined;
  await runSuggest({
    contractBusNo: contractBusNo.value,
    listType: listType.value,
    name: searchName,
    approvalNumber,
    nationalDrugCode:
      codeLike ||
      (showAprvnoFilter.value ? trimOrUndef(props.context.nationalDrugCode) : undefined),
    totalVolume: showAprvnoFilter.value ? trimOrUndef(props.context.totalVolume) : undefined,
    queryPlatformIfMiss: false,
    maxCandidates: 30,
  });
  // suggest 无结果时再走分页浏览（含 1302/1301 明细回退），避免有关键字时跳过本地文件镜像
  if (recommendLevel.value === 'NO_MATCH' || !tableData.value.length) {
    await runPageBrowse(pageNo.value);
  }
}

function handlePageChange(p: number) {
  if (resultMode.value !== 'page') return;
  pageNo.value = p;
  selectedRow.value = null;
  void runPage(buildPageParams(pageNo.value, pageSourceInfno.value));
}

function handlePageSizeChange(size: number) {
  pageSize.value = size;
  pageNo.value = 1;
  selectedRow.value = null;
  if (resultMode.value !== 'page') {
    void runPageBrowse(1);
    return;
  }
  void runPage(buildPageParams(1, pageSourceInfno.value));
}

/** 从推荐列表切到本地镜像分页浏览 */
async function handleSwitchToPageBrowse() {
  if (!contractBusNo.value) {
    ElMessage.warning('请选择医保契约');
    return;
  }
  selectedRow.value = null;
  await runPageBrowse(1);
}

function handleCurrentChange(row: CatalogMatchCandidate | undefined) {
  if (!row) {
    selectedRow.value = null;
    return;
  }
  if (!isRowSelectable(row)) {
    ElMessage.warning(row.unselectableReason || '该编码当前不可选（局文/平台停用）');
    selectedRow.value = null;
    return;
  }
  selectedRow.value = row;
}

function rowClassName({ row }: { row: CatalogMatchCandidate }) {
  return isRowSelectable(row) ? '' : 'catalog-picker-row--disabled';
}

/** 目录包装/计价单位提示（选码确认用） */
function formatPackHint(row: CatalogMatchCandidate): string {
  const cnt = String(row.minPacCnt ?? '').trim();
  const pacunt = String(row.minPacunt ?? '').trim();
  const prcunt = String(row.minPrcunt ?? '').trim();
  const prepunt = String(row.minPrepunt ?? '').trim();
  const pack = cnt || pacunt ? `目录包装：${cnt || '-'}${pacunt}` : '';
  const priceUnit = prcunt ? `计价单位：${prcunt}` : '';
  const prep = prepunt ? `制剂单位：${prepunt}` : '';
  return [pack, priceUnit, prep].filter(Boolean).join('；');
}

function formatServiceHint(row: CatalogMatchCandidate): string {
  const unit = [row.medServPricUnit, row.medServPricUnitName].filter(Boolean).join('/');
  const unitText = unit ? `计价：${unit}` : '';
  const cat = row.medServCategory ? `类别：${row.medServCategory}` : '';
  const inner = row.medServConnotation ? `内涵：${row.medServConnotation}` : '';
  return [unitText, cat, inner].filter(Boolean).join('；');
}

async function handleConfirm() {
  if (!selectedRow.value?.hilistCode) {
    ElMessage.warning('请先选择一条国家目录记录');
    return;
  }
  if (!isRowSelectable(selectedRow.value)) {
    ElMessage.warning(selectedRow.value.unselectableReason || '该编码当前不可选');
    return;
  }
  const level = recommendLevel.value;
  const lvText = formatChrgitmLv(selectedRow.value.chrgitmLv);
  const priceText = selectedRow.value.priceUplmtAmt
    ? `\n限价上限：${selectedRow.value.priceUplmtAmt}`
    : '';
  const packHint = showServiceColumns.value
    ? formatServiceHint(selectedRow.value)
    : formatPackHint(selectedRow.value);
  const packText = packHint ? `\n${packHint}` : '';
  const msg =
    level === 'UNIQUE_SUGGEST'
      ? `确认选用医保编码 ${selectedRow.value.hilistCode}？\n${selectedRow.value.hilistName ?? ''}\n支付等级：${lvText}${priceText}${packText}`
      : `当前为多条候选，请确认选用：\n${selectedRow.value.hilistCode} — ${selectedRow.value.hilistName ?? ''}\n支付等级：${lvText}${priceText}${packText}`;
  try {
    await ElMessageBox.confirm(msg, '确认医保目录对码', {
      type: level === 'MULTI_CHOICE' ? 'warning' : 'info',
      confirmButtonText: '确认选用',
      cancelButtonText: '取消',
    });
  } catch {
    return;
  }
  emit('confirm', selectedRow.value);
  visible.value = false;
}

watch(listType, (t) => {
  if (t !== '101') {
    aprvno.value = '';
  }
});

watch(
  () => props.modelValue,
  async (open) => {
    if (!open) return;
    keyword.value = props.context.keyword?.trim() || props.context.name || '';
    listType.value = props.context.listType ?? '101';
    aprvno.value = listType.value === '101' ? (props.context.approvalNumber ?? '') : '';
    selectedRow.value = null;
    tableData.value = [];
    total.value = 0;
    pageNo.value = 1;
    recommendLevel.value = undefined;
    recommendHint.value = undefined;
    resultMode.value = 'suggest';
    pageSourceInfno.value = '1312';
    guideExpanded.value = false;
    syncViewportHeight();
    await loadContracts();
    const auto = props.context.autoSearch;
    if (auto === 'live1312') {
      // 药品编辑 1312：直连医保，不查本地镜像
      pageSize.value = 50;
      await runLive1312(1);
    } else if (auto === 'page' || auto === true) {
      await runPageBrowse(1);
    } else if (auto === 'suggest') {
      await runSearch(true);
    }
  },
);
</script>

<template>
  <ElDialog
    v-model="visible"
    title="从国家医保目录选择"
    :width="dialogWidth"
    class="medication-catalog-picker-dialog"
    append-to-body
    destroy-on-close
    align-center
    :close-on-click-modal="false"
  >
    <div v-loading="loading" class="catalog-picker-body flex flex-col gap-3">
      <ElAlert type="info" :closable="false" show-icon class="catalog-picker-guide">
        <template #title>
          <div class="flex items-center justify-between gap-2">
            <span>选码说明</span>
            <ElButton link type="primary" @click="guideExpanded = !guideExpanded">
              {{ guideExpanded ? '收起' : '展开' }}
            </ElButton>
          </div>
        </template>
        <p v-if="guideExpanded" class="catalog-picker-guide__desc m-0 text-sm leading-5">
          {{ guideDescription }}
        </p>
      </ElAlert>
      <div class="flex flex-wrap items-center gap-2">
        <span class="text-sm text-gray-600">医保契约</span>
        <ElSelect v-model="contractBusNo" style="width: 220px" placeholder="契约">
          <ElOption
            v-for="item in chargeTypeOptions"
            :key="item.busNo"
            :label="item.busNo ? `${item.label}（${item.busNo}）` : item.label"
            :value="item.busNo"
          />
        </ElSelect>
        <span class="text-sm text-gray-600">目录类型</span>
        <ElSelect v-model="listType" style="width: 140px">
          <ElOption
            v-for="opt in YB_CATALOG_LIST_TYPE_OPTIONS"
            :key="opt.value"
            :label="opt.label"
            :value="opt.value"
          />
        </ElSelect>
        <ElInput
          v-model="keyword"
          placeholder="名称 / 医保码"
          clearable
          style="width: 200px"
          @keyup.enter="runSearch(true)"
        />
        <ElInput
          v-if="showAprvnoFilter"
          v-model="aprvno"
          placeholder="批准文号"
          clearable
          style="width: 160px"
        />
        <ElButton
          v-if="isLive1312Mode || context.autoSearch === 'live1312'"
          type="primary"
          @click="runLive1312(1)"
        >
          查询医保(1312)
        </ElButton>
        <template v-else>
          <ElButton type="primary" @click="runSearch(true)">搜索 / 推荐</ElButton>
          <ElButton @click="handleSwitchToPageBrowse">本地分页</ElButton>
          <ElButton @click="runLive1312(1)">查询医保(1312)</ElButton>
        </template>
      </div>
      <ElAlert
        v-if="recommendHint"
        :type="isLive1312Mode ? 'success' : levelTagType"
        :closable="false"
        show-icon
        :title="
          isLive1312Mode
            ? '医保 1312 直连'
            : recommendLevel === 'UNIQUE_SUGGEST'
              ? '高置信推荐'
              : recommendLevel === 'NO_MATCH'
                ? '无匹配'
                : '需人工选择'
        "
        :description="recommendHint"
      />
      <ElTable
        :data="tableData"
        highlight-current-row
        :max-height="tableMaxHeight"
        :row-class-name="rowClassName"
        @current-change="handleCurrentChange"
      >
        <ElTableColumn prop="matchScore" label="得分" width="56" />
        <ElTableColumn prop="hilistCode" label="医保编码" min-width="200" show-overflow-tooltip />
        <ElTableColumn prop="hilistName" label="名称" min-width="220" show-overflow-tooltip />
        <ElTableColumn prop="chrgitmLv" label="医保等级" width="80" align="center">
          <template #default="{ row }">{{ formatChrgitmLv(row.chrgitmLv) }}</template>
        </ElTableColumn>
        <ElTableColumn label="可选" width="72">
          <template #default="{ row }">
            <ElTag v-if="isRowSelectable(row)" type="success" size="small">可选</ElTag>
            <ElTag v-else type="danger" size="small" :title="row.unselectableReason">
              {{ row.unselectableReason || '不可选' }}
            </ElTag>
          </template>
        </ElTableColumn>
        <ElTableColumn prop="priceUplmtAmt" label="限价" width="72" show-overflow-tooltip />
        <template v-if="showDrugColumns">
          <ElTableColumn label="拆零比" width="72" align="center" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.minPacCnt?.trim() || '-' }}
            </template>
          </ElTableColumn>
          <ElTableColumn label="目录包装" width="88" show-overflow-tooltip>
            <template #default="{ row }">
              {{ [row.minPacCnt, row.minPacunt].filter(Boolean).join('') || '-' }}
            </template>
          </ElTableColumn>
          <ElTableColumn prop="minPrcunt" label="计价单位" width="72" show-overflow-tooltip />
          <ElTableColumn prop="minPrepunt" label="制剂单位" width="72" show-overflow-tooltip />
          <ElTableColumn prop="dosform" label="剂型" width="72" show-overflow-tooltip />
          <ElTableColumn prop="aprvno" label="批准文号" min-width="160" show-overflow-tooltip />
          <ElTableColumn prop="prodentpName" label="生产企业" min-width="200" show-overflow-tooltip />
          <ElTableColumn prop="spec" label="规格" min-width="160" show-overflow-tooltip />
        </template>
        <template v-if="showServiceColumns">
          <ElTableColumn label="计价单位" width="88" show-overflow-tooltip>
            <template #default="{ row }">
              {{
                [row.medServPricUnit, row.medServPricUnitName].filter(Boolean).join('/') || '-'
              }}
            </template>
          </ElTableColumn>
          <ElTableColumn
            prop="medServCategory"
            label="服务类别"
            width="88"
            show-overflow-tooltip
          />
          <ElTableColumn
            prop="medServConnotation"
            label="项目内涵"
            min-width="200"
            show-overflow-tooltip
          />
          <ElTableColumn
            prop="medServItemDesc"
            label="项目说明"
            min-width="160"
            show-overflow-tooltip
          />
          <ElTableColumn
            prop="medServExcluded"
            label="除外内容"
            min-width="140"
            show-overflow-tooltip
          />
          <ElTableColumn
            prop="medServProjNote"
            label="备注"
            min-width="120"
            show-overflow-tooltip
          />
        </template>
        <ElTableColumn prop="listType" label="类型" width="64">
          <template #default="{ row }">{{ formatCatalogListType(row.listType) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="valiFlag" label="有效" width="56">
          <template #default="{ row }">{{ formatValiFlag(row.valiFlag) }}</template>
        </ElTableColumn>
        <ElTableColumn prop="matchReason" label="命中" min-width="120" show-overflow-tooltip />
        <ElTableColumn prop="sourceInfno" label="来源" width="56" />
      </ElTable>
      <div v-if="showPager" class="flex flex-wrap items-center justify-end gap-2">
        <ElPagination
          background
          layout="total, sizes, prev, pager, next"
          :current-page="pageNo"
          :page-size="pageSize"
          :page-sizes="[10, 20, 50, 100]"
          :total="total"
          @current-change="handlePageChange"
          @size-change="handlePageSizeChange"
        />
      </div>
      <div
        v-else-if="showLivePager"
        class="flex flex-wrap items-center justify-end gap-2 text-sm"
      >
        <span class="text-gray-600">
          第 {{ pageNo }} 页 · 本页 {{ tableData.length }} 条（直连医保）
        </span>
        <ElSelect
          :model-value="pageSize"
          style="width: 110px"
          @change="handleLivePageSizeChange"
        >
          <ElOption :value="20" label="20 条/页" />
          <ElOption :value="50" label="50 条/页" />
          <ElOption :value="100" label="100 条/页" />
        </ElSelect>
        <ElButton :disabled="pageNo <= 1 || liveLoading" @click="handleLivePageChange(pageNo - 1)">
          上一页
        </ElButton>
        <ElButton :disabled="!liveHasMore || liveLoading" @click="handleLivePageChange(pageNo + 1)">
          下一页
        </ElButton>
      </div>
    </div>
    <template #footer>
      <ElButton @click="visible = false">取消</ElButton>
      <ElButton type="primary" :disabled="!canConfirm" @click="handleConfirm">确认选用</ElButton>
    </template>
  </ElDialog>
</template>

<style scoped>
.catalog-picker-body {
  overflow: hidden;
}

.catalog-picker-guide :deep(.el-alert__content) {
  width: 100%;
}

.catalog-picker-guide__desc {
  color: var(--el-text-color-regular);
}

:deep(.catalog-picker-row--disabled) {
  color: var(--el-text-color-disabled);
  cursor: not-allowed;
  opacity: 0.65;
}
</style>

<style>
/* append-to-body 后需非 scoped 才能作用到 dialog 本体 */
.medication-catalog-picker-dialog.el-dialog {
  max-width: 1680px;
}

.medication-catalog-picker-dialog .el-dialog__body {
  overflow: hidden;
  padding-top: 12px;
  padding-bottom: 8px;
}
</style>

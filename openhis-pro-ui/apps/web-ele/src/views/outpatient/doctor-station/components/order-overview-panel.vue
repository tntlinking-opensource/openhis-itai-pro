<script setup lang="ts">
/**
 * 顶栏「总览」：患者简报 + 本诊开立列表 + 右栏快捷开立/日志/近次就诊。
 */
import type { OutpatientLogDetailDto } from '#/api/doctor-station/outpatient-log.types';
import type { EncounterDiagnosisRowDto } from '#/api/doctor-station/diagnosis.types';

import type { HistoryAdviceEncounterItem } from '../advice/services/history-advice.types';
import type {
  OrderOverviewLineItem,
  OrderOverviewRow,
} from '../services/order-overview.service';
import type { OrderHubFlatCommand, OverviewDrillTab } from '../services/order-panel-tabs';
import type { PatientSkinTestHistorySummary } from '../services/patient-skin-test-history.types';

import { computed, ref, watch } from 'vue';

import {
  ElButton,
  ElDialog,
  ElDrawer,
  ElEmpty,
  ElInput,
  ElMessage,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

import { httpGetOutpatientLog } from '#/api/doctor-station/outpatient-log.http';
import { fetchEncounterDiagnosisDisplayList } from '#/components/doctor-station/diagnosis/services/encounter-diagnosis.service';
import { openLisPacsReportForEncounter } from '#/components/doctor-station/report-query/open-lis-pacs-report';
import {
  formatInsutypeCashierLabel,
  formatInsutypeShort,
} from '#/chs/constants/reconciliation';
import { IconifyIcon } from '@zxplat/icons';
import {
  resolveAdviceStatusTagClassFromCode,
  resolveAdviceStatusTagTypeFromCode,
} from '#/utils/advice/advice-status-display';
import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';

import {
  fetchPatientHistoryDoctorStationAdvice,
  sortHistoryEncounterList,
} from '../advice/services/history-advice.service';
import OutpatientLogTab from '../outpatient-log/index.vue';
import {
  OUTPATIENT_LOG_FIRST_VISIT,
  OUTPATIENT_LOG_FOLLOW_UP,
} from '../outpatient-log/outpatient-log.types';
import { fetchOrderOverview } from '../services/order-overview.service';
import { ORDER_HUB_FLAT_ENTRIES, OVERVIEW_DRILL_TABS } from '../services/order-panel-tabs';
import { fetchPatientSkinTestHistorySummary } from '../services/patient-skin-test-history.service';

defineOptions({ name: 'OrderOverviewPanel' });

const props = withDefaults(
  defineProps<{
    encounterId?: string;
    patientId?: string;
    /** 队列行姓名（简报优先） */
    patientName?: string;
    /** 性别展示文案 */
    genderText?: string;
    /** 性别枚举（头像） */
    genderEnum?: null | number | string;
    ageText?: string;
    /** 费用性质 / 合同展示 */
    contractDisplay?: string;
    /** 险种码 → 职工医保等短标 */
    insutype?: string;
    /** 初诊/复诊文案 */
    firstEnumText?: string;
    /** 就诊状态码 */
    statusEnum?: string;
    /** 本诊费用合计（队列行） */
    totalAmount?: null | number | string;
    /** 联系电话 */
    phone?: string;
    /** 证件号 */
    idCard?: string;
    /** 就诊/病历业务号 */
    encounterBusNo?: string;
    /** 挂号科室 */
    organizationName?: string;
  }>(),
  {
    encounterId: '',
    patientId: '',
    patientName: '',
    genderText: '',
    genderEnum: null,
    ageText: '',
    contractDisplay: '',
    insutype: '',
    firstEnumText: '',
    statusEnum: '',
    totalAmount: null,
    phone: '',
    idCard: '',
    encounterBusNo: '',
    organizationName: '',
  },
);

const emit = defineEmits<{
  drill: [tab: OverviewDrillTab];
  hub: [command: OrderHubFlatCommand];
}>();

const loading = ref(false);
const rows = ref<OrderOverviewRow[]>([]);
/** 查询草稿（回车/点搜索后写入 appliedKeyword） */
const keywordDraft = ref('');
/** 已应用关键字 */
const appliedKeyword = ref('');
const draftCount = ref(0);
const westernCount = ref(0);
const infusionCount = ref(0);
const applyCount = ref(0);
const deviceCount = ref(0);
const serviceCount = ref(0);
const tcmCount = ref(0);
const elepCount = ref(0);
const diagnosisRows = ref<EncounterDiagnosisRowDto[]>([]);
const logDetail = ref<OutpatientLogDetailDto | null>(null);
const logDrawerVisible = ref(false);
const allergyDialogVisible = ref(false);
const allergySummary = ref<PatientSkinTestHistorySummary>({
  records: [],
  positiveRecords: [],
  positiveMedicationNames: [],
  hasPositive: false,
});
const historyEncounters = ref<HistoryAdviceEncounterItem[]>([]);

const logPanelRef = ref<null | { reload?: () => Promise<void> | void }>(null);

const contextReady = computed(
  () =>
    Boolean(String(props.encounterId ?? '').trim()) &&
    Boolean(String(props.patientId ?? '').trim()),
);

/** 证件号中间打码 */
function maskIdCard(raw: string): string {
  const s = String(raw ?? '').trim();
  if (!s) return '';
  if (s.length < 8) return s;
  return `${s.slice(0, 4)}********${s.slice(-4)}`;
}

/** 简报姓名：队列 > 日志 */
const briefName = computed(
  () =>
    String(props.patientName ?? '').trim() ||
    String(logDetail.value?.patientName ?? '').trim() ||
    '—',
);

/** 简报性别文案：优先队列/日志文本字段 */
const briefGender = computed(
  () =>
    String(props.genderText ?? '').trim() ||
    String(logDetail.value?.genderEnumText ?? '').trim(),
);

const briefAge = computed(
  () => String(props.ageText ?? '').trim() || String(logDetail.value?.ageText ?? '').trim(),
);

/** 费用性质（合同名，如市医保） */
const briefInsurance = computed(() => {
  const contract = String(props.contractDisplay ?? '').trim();
  if (contract) return contract;
  return (
    formatInsutypeCashierLabel(props.insutype) ||
    formatInsutypeCashierLabel(logDetail.value?.insutype) ||
    String(logDetail.value?.populationCategoryText ?? '').trim() ||
    ''
  );
});

/** 职工 / 居民（310 / 390） */
const briefInsutypeKind = computed(() => {
  return (
    formatInsutypeShort(props.insutype) ||
    formatInsutypeShort(logDetail.value?.insutype) ||
    ''
  );
});

/** 初/复诊：文案优先，否则看日志码 */
const briefVisitKind = computed(() => {
  const text =
    String(props.firstEnumText ?? '').trim() ||
    String(logDetail.value?.firstEnumText ?? '').trim();
  if (text.includes('复诊')) return '复诊';
  if (text.includes('初诊')) return '初诊';
  const code = String(logDetail.value?.firstEnum ?? '').trim();
  if (code === OUTPATIENT_LOG_FOLLOW_UP) return '复诊';
  if (code === OUTPATIENT_LOG_FIRST_VISIT) return '初诊';
  return '';
});

/** 病历/就诊号：队列业务号 > 就诊 ID */
const briefBusNo = computed(() => {
  const bus = String(props.encounterBusNo ?? '').trim();
  if (bus) return bus;
  return String(props.encounterId ?? '').trim();
});

const briefPhone = computed(
  () =>
    String(props.phone ?? '').trim() || String(logDetail.value?.phone ?? '').trim() || '',
);

/** 证件号脱敏展示 */
const briefIdCard = computed(() => {
  const raw =
    String(props.idCard ?? '').trim() || String(logDetail.value?.idCard ?? '').trim();
  return maskIdCard(raw);
});

const briefOrgName = computed(
  () =>
    String(props.organizationName ?? '').trim() ||
    String(logDetail.value?.organizationName ?? '').trim() ||
    '',
);

const mainDiagnosisName = computed(() => {
  const main = diagnosisRows.value.find((r) => Number(r.mainDiagnosisFlag) === 1);
  return String(
    main?.conditionDefinitionName ?? diagnosisRows.value[0]?.conditionDefinitionName ?? '',
  ).trim();
});

const secondaryDiagnosisNames = computed(() => {
  const mainName = mainDiagnosisName.value;
  return diagnosisRows.value
    .map((r) => String(r.conditionDefinitionName ?? '').trim())
    .filter((n) => n && n !== mainName)
    .slice(0, 3);
});

const reportRows = computed(() => rows.value.filter((r) => r.canViewReport));

const feeSummaryText = computed(() => {
  const raw = props.totalAmount;
  if (raw != null && String(raw).trim() !== '') {
    const n = Number(raw);
    if (Number.isFinite(n)) return `¥${n.toFixed(n % 1 === 0 ? 0 : 2)}`;
    return String(raw);
  }
  let sum = 0;
  let hit = false;
  for (const row of rows.value) {
    const m = String(row.amountText ?? '').replace(/,/g, '').match(/(\d+(?:\.\d+)?)/);
    if (!m?.[1]) continue;
    const n = Number(m[1]);
    if (!Number.isFinite(n)) continue;
    sum += n;
    hit = true;
  }
  if (!hit) return '—';
  return `¥${sum.toFixed(sum % 1 === 0 ? 0 : 2)}`;
});

const summaryText = computed(() => {
  const parts = [
    `西药 ${westernCount.value}`,
    `输液 ${infusionCount.value}`,
    `申请 ${applyCount.value}`,
    `耗材 ${deviceCount.value}`,
    `诊疗 ${serviceCount.value}`,
    `中药饮片 ${tcmCount.value}`,
  ];
  if (elepCount.value > 0 || rows.value.some((r) => r.kind === 'elep')) {
    parts.push(`电子处方 ${elepCount.value}`);
  }
  if (draftCount.value > 0) {
    parts.push(`待签 ${draftCount.value}`);
  }
  return parts.join(' · ');
});

/** 近次就诊多露几条，吃掉右栏剩余高度 */
const recentHistory = computed(() => historyEncounters.value.slice(0, 8));

const logVisitDate = computed(() => String(logDetail.value?.visitDate ?? '').trim() || '—');
const logVisitKind = computed(() => briefVisitKind.value || '—');
const logPopulation = computed(
  () => String(logDetail.value?.populationCategoryText ?? '').trim() || '—',
);
const logProfession = computed(() => String(logDetail.value?.prfsEnumText ?? '').trim() || '—');
const logPhone = computed(
  () => briefPhone.value || String(logDetail.value?.phone ?? '').trim() || '—',
);
const logAddress = computed(() => String(logDetail.value?.address ?? '').trim() || '—');
const logOnsetText = computed(() => String(logDetail.value?.onsetText ?? '').trim() || '—');
const logDoctor = computed(() => String(logDetail.value?.doctorName ?? '').trim() || '—');
const logOrg = computed(
  () =>
    String(logDetail.value?.organizationName ?? '').trim() || briefOrgName.value || '—',
);
/** 日志初步诊断（换行展示文案，摘要里压成一行） */
const logDiagnosis = computed(() => {
  const raw = String(logDetail.value?.preliminaryDiagnosis ?? '').trim();
  if (!raw) return '—';
  return raw.replace(/\s*\n+\s*/g, '；');
});

/** 拉取本诊诊断展示行 */
async function reloadDiagnosis() {
  const encounterId = String(props.encounterId ?? '').trim();
  const patientId = String(props.patientId ?? '').trim();
  if (!encounterId || !patientId) {
    diagnosisRows.value = [];
    return;
  }
  try {
    diagnosisRows.value = await fetchEncounterDiagnosisDisplayList({
      encounterId,
      patientId,
    });
  } catch {
    diagnosisRows.value = [];
  }
}

/** 拉取门诊日志摘要（右栏精简卡） */
async function reloadLogSummary() {
  const encounterId = preserveApiIdForRequest(props.encounterId) ?? '';
  const patientId = preserveApiIdForRequest(props.patientId) ?? '';
  if (!encounterId || !patientId) {
    logDetail.value = null;
    return;
  }
  try {
    const res = await httpGetOutpatientLog({ encounterId, patientId });
    logDetail.value = res.detail ?? null;
  } catch {
    logDetail.value = null;
  }
}

/** 拉取过敏/皮试阳性摘要 */
async function reloadAllergy() {
  const patientId = String(props.patientId ?? '').trim();
  const encounterId = String(props.encounterId ?? '').trim();
  if (!patientId || !encounterId) {
    allergySummary.value = {
      records: [],
      positiveRecords: [],
      positiveMedicationNames: [],
      hasPositive: false,
    };
    return;
  }
  try {
    allergySummary.value = await fetchPatientSkinTestHistorySummary(patientId, encounterId);
  } catch {
    allergySummary.value = {
      records: [],
      positiveRecords: [],
      positiveMedicationNames: [],
      hasPositive: false,
    };
  }
}

/** 拉取近次就诊（排除本次） */
async function reloadHistory() {
  const patientId = String(props.patientId ?? '').trim();
  const encounterId = String(props.encounterId ?? '').trim();
  if (!patientId || !encounterId) {
    historyEncounters.value = [];
    return;
  }
  try {
    const bundles = await fetchPatientHistoryDoctorStationAdvice(patientId, encounterId);
    historyEncounters.value = sortHistoryEncounterList(bundles.map((b) => b.encounter)).filter(
      (e) => !e.isCurrentEncounter,
    );
  } catch {
    historyEncounters.value = [];
  }
}

/** 总览主数据 + 侧栏上下文并行刷新 */
async function reload() {
  if (!contextReady.value) {
    rows.value = [];
    draftCount.value = 0;
    westernCount.value = 0;
    infusionCount.value = 0;
    applyCount.value = 0;
    deviceCount.value = 0;
    serviceCount.value = 0;
    tcmCount.value = 0;
    elepCount.value = 0;
    diagnosisRows.value = [];
    logDetail.value = null;
    historyEncounters.value = [];
    return;
  }
  loading.value = true;
  try {
    const [result] = await Promise.all([
      fetchOrderOverview({
        encounterId: props.encounterId,
        patientId: props.patientId,
      }),
      reloadDiagnosis(),
      reloadLogSummary(),
      reloadAllergy(),
      reloadHistory(),
    ]);
    rows.value = result.rows;
    draftCount.value = result.draftCount;
    westernCount.value = result.westernCount;
    infusionCount.value = result.infusionCount;
    applyCount.value = result.applyCount;
    deviceCount.value = result.deviceCount;
    serviceCount.value = result.serviceCount;
    tcmCount.value = result.tcmCount;
    elepCount.value = result.elepCount;
  } catch {
    rows.value = [];
  } finally {
    loading.value = false;
  }
}

/** 总览激活/换患者时顺带刷新内嵌日志抽屉 */
async function reloadLog() {
  await reloadLogSummary();
  await logPanelRef.value?.reload?.();
}

async function reloadDiagnosisHint() {
  await reloadDiagnosis();
}

defineExpose({ reload, reloadDiagnosisHint, reloadLog });

watch(
  () => [props.encounterId, props.patientId] as const,
  () => {
    logDrawerVisible.value = false;
    allergyDialogVisible.value = false;
    keywordDraft.value = '';
    appliedKeyword.value = '';
    void reload();
  },
  { immediate: true },
);

/** 日志抽屉关闭后回刷右栏摘要（可能刚保存） */
watch(logDrawerVisible, (open, wasOpen) => {
  if (wasOpen && !open) {
    void reloadLogSummary();
  }
});

/** 打开对应检验/检查报告 */
async function handleViewReport(row: OrderOverviewRow) {
  await openLisPacsReportForEncounter({
    encounterId: props.encounterId,
    applyNo: row.applyFormNo || row.prescriptionNo,
    serviceRequestId: row.serviceRequestId,
  });
}

/** 操作「详情」：跳转对应顶栏 Tab（不用行点击） */
function handleOpenDetail(row: OrderOverviewRow) {
  emit('drill', row.drillTab);
}

/** 本诊开立列表检索（L2：回车/搜索按钮应用关键字） */
const filteredRows = computed(() => {
  const kw = String(appliedKeyword.value ?? '').trim().toLowerCase();
  if (!kw) return rows.value;
  return rows.value.filter((row) => {
    const hay = [
      row.kindLabel,
      row.title,
      row.name,
      listContentPreview(row),
      row.timeText,
      row.feeNatureText,
      row.diagnosisText,
      ...(row.lines ?? []).map((l) => lineSearchText(l)),
    ]
      .join(' ')
      .toLowerCase();
    return hay.includes(kw);
  });
});

function handleListSearch() {
  appliedKeyword.value = String(keywordDraft.value ?? '').trim();
}

function handleListReset() {
  keywordDraft.value = '';
  appliedKeyword.value = '';
}

function dashText(raw?: null | string): string {
  const s = String(raw ?? '').trim();
  return s || '--';
}

function goHub(command: OrderHubFlatCommand) {
  emit('hub', command);
}

function goOrderTab() {
  emit('drill', OVERVIEW_DRILL_TABS.ORDER);
}

function openLogDrawer() {
  logDrawerVisible.value = true;
}

function openAllergyDialog() {
  if (!allergySummary.value.hasPositive) return;
  allergyDialogVisible.value = true;
}

/** 近次就诊 → 开立医嘱（历史复用在开立页） */
function goHistoryReuse() {
  goOrderTab();
  ElMessage.info('已切换到开立医嘱，可在「历史医嘱」中复用');
}

/** 明细检索串：名称 + 剂量 + 用法 */
function lineSearchText(line: OrderOverviewLineItem): string {
  return [line.name, line.dosageText, line.rateText, line.methodText, line.daysText]
    .map((s) => String(s ?? '').trim())
    .filter(Boolean)
    .join(' ');
}

/** 用法段：频次 · 途径 · 天数 */
function lineUsageText(line: OrderOverviewLineItem): string {
  return [line.rateText, line.methodText, line.daysText]
    .map((s) => String(s ?? '').trim())
    .filter(Boolean)
    .join(' · ');
}

/** 内容列要画的明细（无 lines 时回落名称） */
function contentLines(row: OrderOverviewRow): OrderOverviewLineItem[] {
  const lines: OrderOverviewLineItem[] = [];
  for (const line of row.lines ?? []) {
    const name = String(line.name ?? '').trim();
    if (!name || name === '—') continue;
    lines.push(line);
  }
  if (lines.length > 0) return lines;
  const fallback = String(row.name ?? '').trim();
  return fallback ? [{ key: row.key, name: fallback }] : [];
}

/** 列表内容摘要（检索 / hover） */
function listContentPreview(row: OrderOverviewRow): string {
  const lines = contentLines(row);
  if (lines.length === 0) return row.name;
  const parts = lines.map((l) => lineSearchText(l)).filter(Boolean);
  if (parts.length === 0) return row.name;
  if (row.kind === 'tcm') {
    const herbs = parts.join('、');
    const header = String(row.headerSummary ?? '').trim();
    return header ? `${herbs}（${header}）` : herbs;
  }
  const joiner = row.medicationGrouped ? ' + ' : '；';
  if (parts.length <= 4) return parts.join(joiner);
  return `${parts.slice(0, 4).join(joiner)} 等${parts.length}项`;
}

/** 历史就诊日期短展示 */
function historyDateShort(visitTime: string): string {
  const s = String(visitTime ?? '').trim();
  const m = s.match(/(\d{2})-(\d{2})(?=\s|$)/) || s.match(/(\d{4})-(\d{2})-(\d{2})/);
  if (m && m.length >= 3) {
    if (m[0]?.includes('-') && m[0].length === 5) return m[0];
    return `${m[2]}-${m[3]}`;
  }
  return s.slice(5, 10) || s || '—';
}
</script>

<template>
  <div class="order-overview" v-loading="loading">
    <!-- 患者条：身份/诊断 + 档案/指标（无头像，与左侧队列信息互补） -->
    <section class="ov-brief" aria-label="本诊简报">
      <div class="ov-brief__body">
        <div class="ov-brief__row ov-brief__row--who">
          <strong class="ov-brief__name">{{ briefName }}</strong>
          <span v-if="briefGender || briefAge" class="ov-brief__meta">
            <template v-if="briefGender">{{ briefGender }}</template>
            <template v-if="briefGender && briefAge"> · </template>
            <template v-if="briefAge">{{ briefAge }}</template>
          </span>
          <span v-if="briefVisitKind" class="ov-brief__sep">{{ briefVisitKind }}</span>
          <span v-if="briefInsurance || briefInsutypeKind" class="ov-brief__sep">
            <template v-if="briefInsurance">{{ briefInsurance }}</template>
            <template v-if="briefInsurance && briefInsutypeKind"> · </template>
            <template v-if="briefInsutypeKind">{{ briefInsutypeKind }}</template>
          </span>
          <button
            v-if="allergySummary.hasPositive"
            type="button"
            class="ov-allergy"
            @click="openAllergyDialog"
          >
            过敏 · {{ allergySummary.positiveMedicationNames[0] || '阳性' }}
            <template v-if="allergySummary.positiveMedicationNames.length > 1">
              等{{ allergySummary.positiveMedicationNames.length }}项
            </template>
          </button>
          <span class="ov-brief__dx">
            <i>本诊诊断</i>
            <template v-if="mainDiagnosisName">
              <strong>{{ mainDiagnosisName }}</strong>
              <span
                v-for="name in secondaryDiagnosisNames"
                :key="name"
                class="ov-brief__dx-sub"
              >
                {{ name }}
              </span>
            </template>
            <span v-else class="ov-brief__dx-empty">暂无诊断</span>
          </span>
        </div>
        <div class="ov-brief__row ov-brief__row--facts">
          <div class="ov-brief__facts">
            <span v-if="briefBusNo"><i>病历号</i>{{ briefBusNo }}</span>
            <span v-if="briefPhone"><i>电话</i>{{ briefPhone }}</span>
            <span v-if="briefIdCard"><i>证件</i>{{ briefIdCard }}</span>
            <span v-if="briefOrgName"><i>科室</i>{{ briefOrgName }}</span>
          </div>
          <div class="ov-metrics" aria-label="本诊指标">
            <span class="ov-metric" :class="{ 'is-warn': draftCount > 0 }">
              <span class="ov-metric__k">待签</span>
              <span class="ov-metric__v">{{ draftCount }}</span>
            </span>
            <span class="ov-metric">
              <span class="ov-metric__k">本诊费用</span>
              <span class="ov-metric__v">{{ feeSummaryText }}</span>
            </span>
            <span class="ov-metric" :class="{ 'is-accent': reportRows.length > 0 }">
              <span class="ov-metric__k">可看报告</span>
              <span class="ov-metric__v">{{ reportRows.length }}</span>
            </span>
          </div>
        </div>
      </div>
    </section>

    <div class="ov-body">
      <section class="ov-main ov-main--l2" aria-label="本诊开立">
        <L2ListShell :show-pagination="false" class="ov-l2-shell">
          <template #query>
            <div class="ov-l2-query-row">
              <div class="ov-l2-query-row__summary">
                <span class="ov-l2-query-row__name">本诊开立</span>
                <span class="ov-l2-query-row__sum">{{ summaryText || '暂无开立' }}</span>
              </div>
              <div class="ov-l2-query-row__bar">
                <L2QueryBar :searching="loading" @search="handleListSearch" @reset="handleListReset">
                  <L2QueryField label="关键词">
                    <ElInput
                      v-model="keywordDraft"
                      clearable
                      placeholder="类型 / 内容"
                      @keyup.enter="handleListSearch"
                    />
                  </L2QueryField>
                </L2QueryBar>
              </div>
              <ElButton :loading="loading" @click="reload">刷新</ElButton>
            </div>
          </template>

          <ElEmpty v-if="!contextReady" description="请先选择患者" :image-size="72" />
          <ElEmpty
            v-else-if="!loading && rows.length === 0"
            description="本诊尚未开立医嘱或申请"
            :image-size="72"
          >
            <div class="ov-empty-actions">
              <ElButton type="primary" @click="goHub('western')">去开西药</ElButton>
              <ElButton @click="goHub('lab')">去开检验</ElButton>
            </div>
          </ElEmpty>
          <ElEmpty
            v-else-if="!loading && filteredRows.length === 0"
            description="无匹配开立"
            :image-size="72"
          />
          <ElTable
            v-else
            v-loading="loading"
            :data="filteredRows"
            height="100%"
            table-layout="fixed"
            border
            stripe
            class="ov-l2-table"
            row-key="key"
          >
            <!-- 短列定宽；剩余宽度全部给内容 -->
            <ElTableColumn
              type="index"
              label="序号"
              width="56"
              align="center"
              header-align="center"
            />
            <ElTableColumn label="类型" width="80" align="center" show-overflow-tooltip>
              <template #default="{ row }">
                {{ dashText(row.kindLabel) }}
              </template>
            </ElTableColumn>
            <ElTableColumn
              label="内容"
              min-width="280"
              align="left"
              header-align="left"
              class-name="ov-content-col"
            >
              <template #default="{ row }">
                <div class="ov-content" :title="listContentPreview(row)">
                  <span
                    v-if="row.medicationGrouped"
                    class="ov-group-mark"
                    title="成组药品"
                  >
                    组
                  </span>
                  <div class="ov-content__body">
                    <div
                      v-for="line in contentLines(row)"
                      :key="line.key"
                      class="ov-content__line"
                    >
                      <span class="ov-content__name">{{ line.name }}</span>
                      <span
                        v-if="line.dosageText || lineUsageText(line)"
                        class="ov-content__meta"
                      >
                        <span v-if="line.dosageText" class="ov-content__dose">
                          {{ line.dosageText }}
                        </span>
                        <span v-if="lineUsageText(line)" class="ov-content__usage">
                          {{ lineUsageText(line) }}
                        </span>
                      </span>
                    </div>
                    <div v-if="row.headerSummary" class="ov-content__header">
                      {{ row.headerSummary }}
                    </div>
                  </div>
                </div>
              </template>
            </ElTableColumn>
            <ElTableColumn label="诊断" width="128" align="center" show-overflow-tooltip>
              <template #default="{ row }">
                {{ dashText(row.diagnosisText) }}
              </template>
            </ElTableColumn>
            <ElTableColumn
              label="费用性质"
              width="88"
              align="center"
              show-overflow-tooltip
            >
              <template #default="{ row }">
                {{ dashText(row.feeNatureText) }}
              </template>
            </ElTableColumn>
            <ElTableColumn label="时间" width="152" align="center" show-overflow-tooltip>
              <template #default="{ row }">
                {{ dashText(row.timeText) }}
              </template>
            </ElTableColumn>
            <ElTableColumn label="状态" width="88" align="center">
              <template #default="{ row }">
                <ElTag
                  :type="resolveAdviceStatusTagTypeFromCode(row.statusCode)"
                  :class="resolveAdviceStatusTagClassFromCode(row.statusCode)"
                  effect="light"
                >
                  {{ dashText(row.statusText) }}
                </ElTag>
              </template>
            </ElTableColumn>
            <ElTableColumn label="费用" width="104" align="right" header-align="right">
              <template #default="{ row }">
                <span class="ov-amt">{{ dashText(row.amountText) }}</span>
              </template>
            </ElTableColumn>
            <ElTableColumn
              label="操作"
              width="136"
              align="center"
              class-name="ov-action-col"
            >
              <template #default="{ row }">
                <div class="ov-action">
                  <ElButton
                    v-if="row.canViewReport"
                    link
                    type="primary"
                    @click.stop="handleViewReport(row)"
                  >
                    报告
                  </ElButton>
                  <ElButton link type="primary" @click.stop="handleOpenDetail(row)">
                    详情
                  </ElButton>
                </div>
              </template>
            </ElTableColumn>
          </ElTable>
        </L2ListShell>
      </section>

      <aside class="ov-side" aria-label="临床上下文">
        <section class="ov-panel ov-panel--hub">
          <h3 class="ov-panel__title">快捷开立</h3>
          <div class="ov-hub">
            <button
              v-for="entry in ORDER_HUB_FLAT_ENTRIES"
              :key="entry.command"
              type="button"
              class="ov-hub__btn"
              @click="goHub(entry.command)"
            >
              <IconifyIcon :icon="entry.icon" class="ov-hub__ico" />
              <span>{{ entry.label }}</span>
            </button>
          </div>
        </section>

        <section class="ov-panel ov-panel--log">
          <div class="ov-panel__hd">
            <h3 class="ov-panel__title">门诊日志</h3>
            <button type="button" class="ov-link" @click="openLogDrawer">展开编辑</button>
          </div>
          <dl class="ov-kv">
            <div>
              <dt>就诊日</dt>
              <dd>{{ logVisitDate }}</dd>
            </div>
            <div>
              <dt>初复诊</dt>
              <dd>{{ logVisitKind }}</dd>
            </div>
            <div>
              <dt>人群</dt>
              <dd :title="logPopulation">{{ logPopulation }}</dd>
            </div>
            <div>
              <dt>职业</dt>
              <dd :title="logProfession">{{ logProfession }}</dd>
            </div>
            <div>
              <dt>电话</dt>
              <dd>{{ logPhone }}</dd>
            </div>
            <div>
              <dt>医生</dt>
              <dd>{{ logDoctor }}</dd>
            </div>
            <div>
              <dt>科室</dt>
              <dd :title="logOrg">{{ logOrg }}</dd>
            </div>
            <div>
              <dt>发病</dt>
              <dd :title="logOnsetText">{{ logOnsetText }}</dd>
            </div>
            <div class="ov-kv__full">
              <dt>地址</dt>
              <dd :title="logAddress">{{ logAddress }}</dd>
            </div>
            <div class="ov-kv__full">
              <dt>诊断</dt>
              <dd :title="logDiagnosis">{{ logDiagnosis }}</dd>
            </div>
          </dl>
        </section>

        <section class="ov-panel ov-panel--hist">
          <div class="ov-panel__hd">
            <h3 class="ov-panel__title">近次就诊</h3>
            <button type="button" class="ov-link" @click="goHistoryReuse">全部历史</button>
          </div>
          <div v-if="recentHistory.length === 0" class="ov-side-empty">暂无历史就诊</div>
          <div v-else class="ov-hist">
            <button
              v-for="item in recentHistory"
              :key="item.encounterId"
              type="button"
              class="ov-hist__row"
              @click="goHistoryReuse"
            >
              <span class="ov-hist__d">{{ historyDateShort(item.visitTime) }}</span>
              <span class="ov-hist__dx" :title="item.primaryDiagnosis">
                {{ item.primaryDiagnosis || '—' }}
              </span>
              <span class="ov-hist__a">复用</span>
            </button>
          </div>
        </section>
      </aside>
    </div>

    <ElDrawer
      v-model="logDrawerVisible"
      class="outpatient-log-drawer"
      title="门诊日志"
      size="720px"
      destroy-on-close
      append-to-body
    >
      <OutpatientLogTab
        v-if="logDrawerVisible"
        ref="logPanelRef"
        embedded
        :encounter-id="encounterId"
        :patient-id="patientId"
      />
    </ElDrawer>

    <ElDialog
      v-model="allergyDialogVisible"
      title="过敏药品"
      width="420px"
      append-to-body
      destroy-on-close
    >
      <div class="ov-allergy-list">
        <div
          v-for="record in allergySummary.positiveRecords"
          :key="record.key"
          class="ov-allergy-item"
        >
          <div class="ov-allergy-item__main">
            <span class="ov-allergy-item__drug">{{ record.medicationName }}</span>
            <span class="ov-allergy-item__result">{{ record.clinicalStatusText }}</span>
          </div>
          <div v-if="record.recordedAt" class="ov-allergy-item__meta">
            {{ record.recordedAt }}
          </div>
        </div>
      </div>
    </ElDialog>
  </div>
</template>

<style scoped>
.order-overview {
  --ov-fs-title: 15px;
  --ov-fs-body: 14px;
  --ov-fs-sub: 13px;
  /* 分区/表统一用规范线框色 */
  --ov-line: #b0b5bf;
  --ov-table-line: #b0b5bf;
  --ov-soft: #f5f7fa;
  --ov-card: #ffffff;
  --ov-ink: var(--el-text-color-primary);
  --ov-muted: var(--el-text-color-regular);
  --ov-teal: var(--el-color-primary);
  --ov-ok: var(--el-color-success);
  --ov-warn: var(--el-color-warning);
  --ov-danger: var(--el-color-danger);
  display: flex;
  flex-direction: column;
  gap: 0;
  height: 100%;
  min-height: 0;
  padding: 0;
  background: var(--ov-card);
  overflow: hidden;
  box-sizing: border-box;
  color: var(--ov-ink);
  font-size: var(--ov-fs-body);
}

/* 基线按 1600×900 可用密度；≥1680（含 1920×1080）见文末放宽 */
.ov-brief {
  display: flex;
  align-items: center;
  flex-shrink: 0;
  /* 与左侧接诊患者卡带同高（.doctor-station-shell --doctor-align-brief-h） */
  box-sizing: border-box;
  height: var(--doctor-align-brief-h, 88px);
  min-height: var(--doctor-align-brief-h, 88px);
  max-height: var(--doctor-align-brief-h, 88px);
  overflow: hidden;
  padding: 10px 12px;
  background: var(--ov-card);
  border-bottom: 1px solid var(--ov-line);
}

.ov-brief__body {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  flex: 1 1 auto;
}

.ov-brief__row {
  display: flex;
  align-items: center;
  min-width: 0;
}

.ov-brief__row--who {
  flex-wrap: wrap;
  gap: 6px 10px;
}

.ov-brief__row--facts {
  justify-content: space-between;
  gap: 16px;
}

.ov-brief__name {
  font-size: 18px;
  font-weight: 600;
  line-height: 26px;
  color: var(--ov-ink);
}

.ov-brief__meta {
  font-size: var(--ov-fs-body);
  line-height: 22px;
  color: var(--ov-ink);
}

.ov-brief__sep {
  position: relative;
  padding-left: 10px;
  font-size: var(--ov-fs-body);
  line-height: 22px;
  color: var(--ov-muted);
}

.ov-brief__sep::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  width: 3px;
  height: 3px;
  margin-top: -1.5px;
  border-radius: 50%;
  background: #c0c4cc;
}

.ov-allergy {
  appearance: none;
  border: 0;
  background: color-mix(in srgb, var(--ov-danger) 10%, #fff);
  color: var(--ov-danger);
  font: inherit;
  font-size: var(--ov-fs-sub);
  font-weight: 600;
  line-height: 20px;
  padding: 1px 8px;
  border-radius: 4px;
  cursor: pointer;
}

.ov-brief__facts {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 16px;
  min-width: 0;
  font-size: var(--ov-fs-body);
  line-height: 22px;
  color: var(--ov-ink);
}

.ov-brief__facts i,
.ov-brief__dx i {
  font-style: normal;
  color: var(--ov-muted);
  margin-right: 4px;
  font-weight: 400;
}

.ov-brief__dx {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 6px;
  margin-left: 6px;
  padding-left: 12px;
  border-left: 1px solid var(--ov-line);
  font-size: var(--ov-fs-body);
  line-height: 22px;
}

.ov-brief__dx strong {
  font-weight: 600;
  color: var(--ov-ink);
}

.ov-brief__dx-sub,
.ov-brief__dx-empty {
  color: var(--ov-muted);
}

.ov-metrics {
  display: flex;
  align-items: center;
  flex-shrink: 0;
  margin-left: auto;
  gap: 16px;
}

.ov-metric {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
  font-size: var(--ov-fs-body);
  line-height: 22px;
  color: var(--ov-muted);
  white-space: nowrap;
}

.ov-metric__k {
  color: var(--ov-muted);
}

.ov-metric__v {
  font-style: normal;
  font-weight: 600;
  font-size: var(--ov-fs-body);
  line-height: 22px;
  color: var(--ov-ink);
  font-variant-numeric: tabular-nums;
  text-decoration: none;
}

.ov-metric.is-warn .ov-metric__v {
  color: var(--ov-warn);
}

.ov-metric.is-accent .ov-metric__v {
  color: var(--ov-teal);
}

.ov-body {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 280px;
  gap: 0;
  min-height: 0;
  flex: 1 1 auto;
}

.ov-main,
.ov-side {
  min-width: 0;
  min-height: 0;
  background: var(--ov-card);
  border: 0;
  border-radius: 0;
}

.ov-main {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  padding: 8px 10px 10px;
  overflow: hidden;
  border-right: 1px solid var(--ov-line);
}

.ov-main--l2 {
  padding: 8px;
}

.ov-panel__title {
  margin: 0;
  font-size: var(--ov-fs-title);
  font-weight: 600;
  line-height: 24px;
  color: var(--ov-ink);
}

.ov-l2-shell {
  flex: 1 1 auto;
  min-height: 0;
  height: 100%;
}

.ov-l2-query-row {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  min-width: 0;
}

.ov-l2-query-row__summary {
  display: flex;
  flex-shrink: 0;
  align-items: baseline;
  gap: 10px;
  max-width: 42%;
  min-width: 0;
}

.ov-l2-query-row__name {
  color: var(--ov-ink);
  font-size: 14px;
  font-weight: 600;
  line-height: 22px;
  white-space: nowrap;
}

.ov-l2-query-row__sum {
  overflow: hidden;
  color: var(--ov-muted);
  font-size: 13px;
  line-height: 20px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ov-l2-query-row__bar {
  flex: 1 1 auto;
  min-width: 0;
}

.ov-l2-query-row__bar :deep(.l2-query-bar__row) {
  flex-wrap: nowrap;
}

.ov-empty-actions {
  display: flex;
  gap: 8px;
  justify-content: center;
}

.ov-l2-table :deep(.el-table__body tr) {
  cursor: default;
}

.ov-l2-table :deep(.el-table td.el-table__cell),
.ov-l2-table :deep(.el-table th.el-table__cell) {
  border-right: 1px solid var(--ov-line);
}

.ov-l2-table :deep(td.ov-content-col .cell) {
  overflow: hidden;
}

.ov-l2-table :deep(td.ov-action-col .cell) {
  white-space: nowrap;
}

.ov-action {
  display: inline-flex;
  flex-wrap: nowrap;
  align-items: center;
  justify-content: center;
  gap: 8px;
  white-space: nowrap;
}

.ov-action :deep(.el-button + .el-button) {
  margin-left: 0;
}

.ov-content {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  min-width: 0;
  width: 100%;
}

.ov-content__body {
  flex: 1;
  min-width: 0;
}

.ov-content__line {
  display: flex;
  align-items: baseline;
  gap: 8px;
  width: 100%;
  min-width: 0;
  line-height: 22px;
}

.ov-content__line + .ov-content__line {
  margin-top: 4px;
}

.ov-content__name {
  flex: 1 1 0;
  min-width: 6em;
  overflow: hidden;
  font-weight: 600;
  color: var(--el-text-color-primary);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ov-content__meta {
  display: inline-flex;
  flex: 0 1 auto;
  align-items: baseline;
  justify-content: flex-end;
  gap: 8px;
  max-width: 58%;
  min-width: 0;
  margin-left: auto;
  overflow: hidden;
  color: var(--el-text-color-primary);
  text-align: right;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ov-content__dose {
  font-variant-numeric: tabular-nums;
}

.ov-content__header {
  margin-top: 4px;
  line-height: 22px;
  color: var(--el-text-color-primary);
  text-align: right;
}

.ov-group-mark {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: center;
  margin-top: 1px;
  padding: 0 6px;
  border-radius: 3px;
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
  font-size: 13px;
  font-weight: 600;
  line-height: 20px;
}

.ov-amt {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  font-size: var(--ov-fs-body);
}

.ov-link {
  appearance: none;
  border: 0;
  background: transparent;
  color: var(--ov-teal);
  font: inherit;
  font-size: var(--ov-fs-body);
  font-weight: 500;
  line-height: 22px;
  padding: 0 4px;
  cursor: pointer;
}

.ov-link:hover {
  opacity: 0.85;
}

.ov-side {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.ov-panel {
  padding: 6px 8px;
  flex-shrink: 0;
  border-bottom: 1px solid var(--ov-line);
}

.ov-panel:last-child {
  border-bottom: 0;
}

.ov-panel__hd {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 4px;
}

.ov-panel > .ov-panel__title {
  margin-bottom: 4px;
}

.ov-panel--hub {
  flex: 0 0 auto;
}

.ov-panel--log {
  /* 日志按内容高度，不再吞掉整块空白 */
  flex: 0 1 auto;
  min-height: 0;
  max-height: 46%;
  overflow: auto;
  display: flex;
  flex-direction: column;
}

.ov-panel--log .ov-kv {
  flex: 0 0 auto;
  align-content: start;
  gap: 8px 12px;
}

.ov-panel--hist {
  /* 近次就诊吃剩余高度 */
  flex: 1 1 0;
  min-height: 160px;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.ov-hub {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 4px;
}

.ov-hub__btn {
  appearance: none;
  display: flex;
  flex-direction: row;
  align-items: center;
  justify-content: center;
  gap: 4px;
  border: 1px solid color-mix(in srgb, var(--ov-teal) 40%, #fff);
  background: color-mix(in srgb, var(--ov-teal) 10%, #fff);
  border-radius: 6px;
  padding: 5px 2px;
  color: var(--ov-teal);
  font: inherit;
  font-size: var(--ov-fs-sub);
  font-weight: 600;
  line-height: 20px;
  cursor: pointer;
  box-shadow: 0 1px 0 color-mix(in srgb, var(--ov-teal) 12%, transparent);
  transition:
    background 0.15s ease,
    border-color 0.15s ease,
    box-shadow 0.15s ease;
}

.ov-hub__ico {
  width: 15px;
  height: 15px;
  flex-shrink: 0;
}

.ov-hub__btn:hover {
  background: color-mix(in srgb, var(--ov-teal) 18%, #fff);
  border-color: var(--ov-teal);
  box-shadow: 0 1px 2px color-mix(in srgb, var(--ov-teal) 18%, transparent);
}

.ov-hub__btn:active {
  background: color-mix(in srgb, var(--ov-teal) 24%, #fff);
  box-shadow: none;
}

.ov-kv {
  margin: 0;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px 12px;
}

.ov-kv > div {
  display: grid;
  grid-template-columns: 42px minmax(0, 1fr);
  gap: 6px;
  align-items: start;
  min-width: 0;
}

.ov-kv__full {
  grid-column: 1 / -1;
}

.ov-kv dt {
  margin: 0;
  color: var(--ov-muted);
  font-size: var(--ov-fs-body);
  line-height: 22px;
}

.ov-kv dd {
  margin: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--ov-ink);
  font-size: var(--ov-fs-body);
  line-height: 22px;
}

.ov-kv__full dd {
  white-space: normal;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.ov-side-empty {
  color: var(--ov-muted);
  font-size: var(--ov-fs-sub);
  padding: 4px 0;
}

.ov-hist {
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: auto;
  border: 1px solid var(--ov-line);
  border-radius: 6px;
  background: #fff;
}

.ov-hist__row {
  appearance: none;
  box-sizing: border-box;
  width: 100%;
  height: 34px;
  min-height: 34px;
  max-height: 34px;
  text-align: left;
  border: 0;
  border-bottom: 1px solid var(--ov-line);
  background: transparent;
  padding: 0 8px;
  display: grid;
  grid-template-columns: 44px minmax(0, 1fr) auto;
  gap: 6px;
  align-items: center;
  color: inherit;
  cursor: pointer;
  font: inherit;
  flex: 0 0 34px;
}

.ov-hist__row:last-child {
  border-bottom: 0;
}

.ov-hist__row:hover {
  background: color-mix(in srgb, var(--ov-teal) 6%, #fff);
}

.ov-hist__d {
  color: var(--ov-muted);
  font-size: var(--ov-fs-sub);
  line-height: 20px;
}

.ov-hist__dx {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--ov-ink);
  font-size: var(--ov-fs-sub);
  line-height: 20px;
}

.ov-hist__a {
  color: var(--ov-teal);
  font-size: var(--ov-fs-sub);
  font-weight: 500;
  line-height: 20px;
}

.ov-allergy-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.ov-allergy-item {
  padding: 10px 12px;
  border: 1px solid var(--ov-line);
  border-radius: 6px;
  background: var(--ov-soft);
}

.ov-allergy-item__main {
  display: flex;
  justify-content: space-between;
  gap: 8px;
}

.ov-allergy-item__drug {
  font-weight: 600;
  color: var(--ov-ink);
}

.ov-allergy-item__result {
  color: var(--ov-danger);
}

.ov-allergy-item__meta {
  margin-top: 4px;
  color: var(--ov-muted);
  font-size: var(--ov-fs-sub);
}

/* default 档（≥1680，含 1920×1080）：间距略放宽，字号角色不变 */
@media (min-width: 1680px) {
  .ov-brief {
    gap: 12px;
    padding: 10px 16px;
    /* 高度仍锁 80px，与左接诊卡齐线 */
  }

  .ov-brief__body {
    gap: 6px;
  }

  .ov-body {
    grid-template-columns: minmax(0, 1fr) 300px;
  }

  .ov-main {
    padding: 10px 12px 12px;
  }

  .ov-panel {
    padding: 8px 10px;
  }

  .ov-panel__hd,
  .ov-panel > .ov-panel__title {
    margin-bottom: 6px;
  }

  .ov-hub {
    gap: 6px;
  }

  .ov-hub__btn {
    padding: 6px 4px;
  }

  .ov-kv {
    gap: 10px 14px;
  }

  .ov-panel--log {
    max-height: 42%;
  }

  .ov-panel--log .ov-kv {
    gap: 10px 14px;
  }

  .ov-panel--hist {
    min-height: 200px;
  }

  .ov-hist__row {
    height: 36px;
    min-height: 36px;
    max-height: 36px;
    flex-basis: 36px;
  }
}

/* 极窄兜底（非验收目标）：侧栏下沉，避免主表被挤没 */
@media (max-width: 1100px) {
  .ov-brief__row--facts {
    flex-direction: column;
    align-items: flex-start;
  }

  .ov-metrics {
    margin-left: 0;
  }

  .ov-body {
    grid-template-columns: 1fr;
  }

  .ov-main {
    border-right: 0;
    border-bottom: 1px solid var(--ov-line);
  }

  .ov-side {
    max-height: 420px;
  }
}
</style>

<style>
/* append-to-body：抽屉挂到 body，须非 scoped 才能铺满高度 */
.outpatient-log-drawer.el-drawer {
  height: 100%;
}

.outpatient-log-drawer .el-drawer__body {
  display: flex;
  flex: 1 1 auto;
  flex-direction: column;
  min-height: 0;
  padding: 16px;
  overflow: hidden;
}

.outpatient-log-drawer .outpatient-log-tab {
  flex: 1 1 auto;
  min-height: 0;
  height: 100%;
  max-height: none;
}
</style>

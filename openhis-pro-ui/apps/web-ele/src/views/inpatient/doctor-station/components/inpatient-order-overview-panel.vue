<script setup lang="ts">
/**
 * 住院顶栏「总览」：患者简报 + 本诊开立列表 + 右栏快捷开立 / 在院信息。
 */
import type { EncounterDiagnosisRowDto } from '#/api/doctor-station/diagnosis.types';

import type {
  OrderOverviewLineItem,
  OrderOverviewRow,
} from '../services/inpatient-order-overview.service';
import type { OrderHubFlatCommand, OverviewDrillTab } from '../services/inpatient-order-panel-tabs';
import type { PatientSkinTestHistorySummary } from '#/views/outpatient/doctor-station/services/patient-skin-test-history.types';

import { computed, ref, watch } from 'vue';

import {
  ElButton,
  ElDialog,
  ElEmpty,
  ElInput,
  ElTable,
  ElTableColumn,
  ElTag,
} from 'element-plus';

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
import L2ListShell from '#/views/demo/ui-spec/l2-list/l2-list-shell.vue';
import L2QueryBar from '#/views/demo/ui-spec/l2-list/l2-query-bar.vue';
import L2QueryField from '#/views/demo/ui-spec/l2-list/l2-query-field.vue';
import { fetchPatientSkinTestHistorySummary } from '#/views/outpatient/doctor-station/services/patient-skin-test-history.service';

import {
  fetchInpatientOrderOverview,
  formatOverviewTime,
} from '../services/inpatient-order-overview.service';
import { ORDER_HUB_FLAT_ENTRIES, OVERVIEW_DRILL_TABS } from '../services/inpatient-order-panel-tabs';

defineOptions({ name: 'InpatientOrderOverviewPanel' });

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
    /** 就诊状态码 */
    statusEnum?: string;
    /** 病区/病房 */
    wardName?: string;
    houseName?: string;
    /** 床号 */
    bedName?: string;
    /** 入院时间 */
    admissionTime?: string;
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
    statusEnum: '',
    totalAmount: null,
    phone: '',
    idCard: '',
    encounterBusNo: '',
    organizationName: '',
    wardName: '',
    houseName: '',
    bedName: '',
    admissionTime: '',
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
/** 已应用关键字（类型/内容/状态/长临） */
const appliedKeyword = ref('');
const draftCount = ref(0);
const westernCount = ref(0);
const infusionCount = ref(0);
const applyCount = ref(0);
const deviceCount = ref(0);
const serviceCount = ref(0);
const tcmCount = ref(0);
const diagnosisRows = ref<EncounterDiagnosisRowDto[]>([]);
const allergyDialogVisible = ref(false);
const allergySummary = ref<PatientSkinTestHistorySummary>({
  records: [],
  positiveRecords: [],
  positiveMedicationNames: [],
  hasPositive: false,
});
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

const briefName = computed(() => String(props.patientName ?? '').trim() || '—');

const briefGender = computed(() => String(props.genderText ?? '').trim());

const briefAge = computed(() => String(props.ageText ?? '').trim());

/** 费用性质（合同名，如市医保） */
const briefInsurance = computed(() => {
  const contract = String(props.contractDisplay ?? '').trim();
  if (contract) return contract;
  return formatInsutypeCashierLabel(props.insutype) || '';
});

/** 职工 / 居民（310 / 390） */
const briefInsutypeKind = computed(() => formatInsutypeShort(props.insutype) || '');

const briefWardBed = computed(() => {
  const ward = String(props.wardName ?? '').trim() || String(props.houseName ?? '').trim();
  const bed = String(props.bedName ?? '').trim();
  if (ward && bed) return `${ward} · ${bed}`;
  return ward || bed;
});

const briefAdmissionTime = computed(() => formatOverviewTime(props.admissionTime) || '—');

/** 病历/就诊号：队列业务号 > 就诊 ID */
const briefBusNo = computed(() => {
  const bus = String(props.encounterBusNo ?? '').trim();
  if (bus) return bus;
  return String(props.encounterId ?? '').trim();
});

const briefPhone = computed(() => String(props.phone ?? '').trim());

const briefIdCard = computed(() => maskIdCard(String(props.idCard ?? '').trim()));

const briefOrgName = computed(() => String(props.organizationName ?? '').trim());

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
  if (draftCount.value > 0) {
    parts.push(`待签 ${draftCount.value}`);
  }
  return parts.join(' · ');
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
    diagnosisRows.value = await fetchEncounterDiagnosisDisplayList(
      {
        encounterId,
        patientId,
      },
      'inpatient',
    );
  } catch {
    diagnosisRows.value = [];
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
    allergySummary.value = await fetchPatientSkinTestHistorySummary(
      patientId,
      encounterId,
      'inpatient',
    );
  } catch {
    allergySummary.value = {
      records: [],
      positiveRecords: [],
      positiveMedicationNames: [],
      hasPositive: false,
    };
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
    diagnosisRows.value = [];
    return;
  }
  loading.value = true;
  try {
    const [result] = await Promise.all([
      fetchInpatientOrderOverview({
        encounterId: props.encounterId,
        patientId: props.patientId,
      }),
      reloadDiagnosis(),
      reloadAllergy(),
    ]);
    rows.value = result.rows;
    draftCount.value = result.draftCount;
    westernCount.value = result.westernCount;
    infusionCount.value = result.infusionCount;
    applyCount.value = result.applyCount;
    deviceCount.value = result.deviceCount;
    serviceCount.value = result.serviceCount;
    tcmCount.value = result.tcmCount;
  } catch {
    rows.value = [];
  } finally {
    loading.value = false;
  }
}

async function reloadDiagnosisHint() {
  await reloadDiagnosis();
}

defineExpose({ reload, reloadDiagnosisHint });

watch(
  () => [props.encounterId, props.patientId] as const,
  () => {
    allergyDialogVisible.value = false;
    keywordDraft.value = '';
    appliedKeyword.value = '';
    void reload();
  },
  { immediate: true },
);

/** 长临列色调 */
function therapyToneClass(code?: string): string {
  const c = String(code ?? '')
    .trim()
    .toUpperCase();
  if (c === 'LONG_TERM') return 'is-long';
  if (c === 'TEMPORARY') return 'is-temp';
  if (c === 'DISCHARGE_MEDICATION') return 'is-discharge';
  return '';
}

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
      row.therapyTypeText,
      row.diagnosisText,
      row.feeNatureText,
      row.statusText,
      listContentPreview(row),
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

function openAllergyDialog() {
  if (!allergySummary.value.hasPositive) return;
  allergyDialogVisible.value = true;
}

function goReportTab() {
  emit('drill', OVERVIEW_DRILL_TABS.REPORT);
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
            <i>入院诊断</i>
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
            <span v-if="briefWardBed"><i>病房床号</i>{{ briefWardBed }}</span>
            <span v-if="briefAdmissionTime && briefAdmissionTime !== '—'">
              <i>入院</i>{{ briefAdmissionTime }}
            </span>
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
            <!-- 短列定宽；剩余宽度全部给内容；长临为住院专有列 -->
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
            <ElTableColumn label="长临" width="88" align="center">
              <template #default="{ row }">
                <span
                  v-if="row.therapyTypeText"
                  class="ov-therapy"
                  :class="therapyToneClass(row.therapyTypeCode)"
                >
                  {{ row.therapyTypeText }}
                </span>
                <span v-else>--</span>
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

        <section class="ov-panel ov-panel--stay">
          <h3 class="ov-panel__title">在院信息</h3>
          <dl class="ov-kv">
            <div>
              <dt>病房床号</dt>
              <dd :title="briefWardBed">{{ briefWardBed || '—' }}</dd>
            </div>
            <div>
              <dt>入院</dt>
              <dd>{{ briefAdmissionTime }}</dd>
            </div>
            <div>
              <dt>科室</dt>
              <dd :title="briefOrgName">{{ briefOrgName || '—' }}</dd>
            </div>
            <div>
              <dt>病历号</dt>
              <dd>{{ briefBusNo || '—' }}</dd>
            </div>
            <div>
              <dt>电话</dt>
              <dd>{{ briefPhone || '—' }}</dd>
            </div>
          </dl>
          <div class="ov-stay-actions">
            <button type="button" class="ov-link" @click="goReportTab">报告查询</button>
            <button type="button" class="ov-link" @click="goOrderTab">开立医嘱</button>
          </div>
        </section>
      </aside>
    </div>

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

.ov-therapy {
  font-weight: 500;
  color: var(--ov-ink);
}

.ov-therapy.is-long {
  color: var(--el-color-primary);
}

.ov-therapy.is-temp {
  color: var(--el-color-warning);
}

.ov-therapy.is-discharge {
  color: var(--el-color-success);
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

.ov-panel--stay {
  flex: 1 1 auto;
  min-height: 0;
  overflow: auto;
  display: flex;
  flex-direction: column;
}

.ov-stay-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 12px;
  margin-top: 8px;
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
  grid-template-columns: 1fr;
  gap: 8px;
}

.ov-kv > div {
  display: grid;
  grid-template-columns: 64px minmax(0, 1fr);
  gap: 8px;
  align-items: start;
  min-width: 0;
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
    padding: 10px;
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

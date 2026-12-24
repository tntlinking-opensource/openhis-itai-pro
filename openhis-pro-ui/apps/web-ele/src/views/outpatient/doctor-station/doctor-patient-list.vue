<script setup lang="ts">
import type { DoctorStationPatient } from './doctorPatientStore';

import type {
  OutpatientPatientCardPayload,
  PatientCardPatient,
} from '#/components/outpatient/patient-card.types';

import { computed, onBeforeUnmount, ref, watch } from 'vue';

import { RotateCw, Search } from '@zxplat/icons';

import { ArrowLeft, ArrowRight } from '@element-plus/icons-vue';
import dayjs from 'dayjs';
import { ElDatePickerPanel, ElIcon, ElInput, ElPopover } from 'element-plus';

import PatientCard from '#/components/outpatient/patient-card.vue';

/* eslint-disable vue/define-macros-order -- defineModel 未列入团队 eslint 顺序表，与 defineEmits 交叉时误报 */

defineOptions({
  name: 'DoctorPatientList',
});

/** 患者队列：全部 / 待诊 / 在诊（本地筛，不改接口；完诊不进顶栏） */
export type DoctorWaitingQueueStatusFilter = 'all' | 'completed' | 'in-progress' | 'waiting';

interface Props {
  patients?: DoctorStationPatient[];
  selectedPatientId?: string;
  loading?: boolean;
  /** 当前结果集全部患者数，用于「全部」旁人数 */
  waitingCount?: number;
  /** 筛选统计：待诊人数 */
  waitingStatusStatCount?: number;
  /** 筛选统计：已接诊（在诊/暂离）人数 */
  receivedStatusStatCount?: number;
  /** 父级正在提交接诊，忽略队列内重复点击避免重复请求 */
  receptionLocked?: boolean;
  /** 正在接诊的 encounterId，用于卡片 loading */
  acceptingEncounterId?: null | string;
  /**
   * 当前接诊患者（仅接诊流程写入，0～1 人）。
   * 固定钉在侧栏顶部；侧栏单击即接诊/切换，无预览态。
   */
  currentReceptionPatient?: DoctorStationPatient | null;
  /** 上一个接诊患者：供快速切回（保留 prop，导航现走队列相邻） */
  previousReceptionPatient?: DoctorStationPatient | null;
}

const props = withDefaults(defineProps<Props>(), {
  patients: () => [],
  selectedPatientId: '',
  loading: false,
  waitingCount: 0,
  waitingStatusStatCount: 0,
  receivedStatusStatCount: 0,
  receptionLocked: false,
  acceptingEncounterId: null,
  currentReceptionPatient: null,
  previousReceptionPatient: null,
});

const filterDate = defineModel<string>('filterDate', { required: true });
const queueStatusFilter = defineModel<DoctorWaitingQueueStatusFilter>('queueStatusFilter', {
  default: 'all',
});

const emit = defineEmits<{
  accept: [patient: DoctorStationPatient];
  dateChange: [date: string];
  queueStatusFilterChange: [filter: DoctorWaitingQueueStatusFilter];
  refresh: [];
  search: [keyword: string];
  select: [patient: DoctorStationPatient];
}>();

const searchKeyword = ref('');
const isRefreshing = ref(false);
/** 顶栏日期面板显隐 */
const datePanelVisible = ref(false);

/** 已见过的就诊 id（用于识别新号） */
const knownEncounterIds = ref<Set<string>>(new Set());
/** 新号短时高亮 */
const newArrivalIds = ref<Set<string>>(new Set());
const newArrivalTimers = new Map<string, ReturnType<typeof setTimeout>>();
let knownSeeded = false;

/** 列表变化：首屏只记已知；之后新出现的标「新」约 30s */
watch(
  () => props.patients.map((p) => String(p.encounterId ?? '')).filter(Boolean),
  (ids) => {
    if (!knownSeeded) {
      knownEncounterIds.value = new Set(ids);
      knownSeeded = true;
      return;
    }
    const known = knownEncounterIds.value;
    const nextKnown = new Set(known);
    for (const id of ids) {
      if (known.has(id)) continue;
      nextKnown.add(id);
      newArrivalIds.value = new Set([...newArrivalIds.value, id]);
      const prevTimer = newArrivalTimers.get(id);
      if (prevTimer) clearTimeout(prevTimer);
      newArrivalTimers.set(
        id,
        setTimeout(() => {
          const next = new Set(newArrivalIds.value);
          next.delete(id);
          newArrivalIds.value = next;
          newArrivalTimers.delete(id);
        }, 30_000),
      );
    }
    knownEncounterIds.value = nextKnown;
  },
);

onBeforeUnmount(() => {
  for (const timer of newArrivalTimers.values()) clearTimeout(timer);
  newArrivalTimers.clear();
});

/** 关键字回车/清空后通知父级拉列表 */
const handleSearch = () => {
  emit('search', searchKeyword.value);
};

/** 解析卡片为门诊队列行（含钉住快照） */
const resolveQueuePatient = (card: PatientCardPatient): DoctorStationPatient | null => {
  if ('patientType' in card && card.patientType === 'inpatient') return null;
  const id = (card as OutpatientPatientCardPayload).encounterId;
  const row = props.patients.find((p) => p.encounterId === id);
  if (row) return row;
  const pinned = props.currentReceptionPatient;
  if (pinned && String(pinned.encounterId) === String(id)) return pinned;
  return null;
};

/** 侧栏唯一接诊操作：双击接诊 / 切换（接诊锁时忽略） */
const handleAccept = (patient: DoctorStationPatient) => {
  if (props.receptionLocked) return;
  emit('accept', patient);
};

/** 双击队列卡：接诊或切换当前接诊 */
const handleQueueCardDblClick = (patient: DoctorStationPatient) => {
  handleAccept(patient);
};

/** 单击不改开立目标（防误切）；保留事件以免父级误绑旧逻辑 */
const handlePatientCardSelect = (_card: PatientCardPatient) => {
  // no-op
};

/** 兼容旧 accept 字链：与双击同源 */
const handleQueueCardAccept = (card: PatientCardPatient) => {
  const row = resolveQueuePatient(card);
  if (row) handleAccept(row);
};

/** 紧凑顶栏日期展示 */
const filterDateShortLabel = computed(() => {
  const d = dayjs(filterDate.value || undefined);
  return (d.isValid() ? d : dayjs()).format('MM-DD');
});

/** 状态筛选项（定稿仅三项）：全部带总人数；待诊/在诊附统计 */
const queueStatusTabs = computed(() => [
  {
    label: '全部',
    value: 'all' as const,
    count: props.waitingCount > 0 ? props.waitingCount : (null as null | number),
  },
  {
    label: '待诊',
    value: 'waiting' as const,
    count: props.waitingStatusStatCount > 0 ? props.waitingStatusStatCount : null,
  },
  {
    label: '在诊',
    value: 'in-progress' as const,
    count: props.receivedStatusStatCount > 0 ? props.receivedStatusStatCount : null,
  },
]);

/** 面板选日：写回并关闭（无日期输入框） */
const handlePanelDatePick = (date: Date | number | string | undefined) => {
  const next =
    date === null || date === undefined || date === ''
      ? dayjs().format('YYYY-MM-DD')
      : typeof date === 'string'
        ? date
        : dayjs(date).format('YYYY-MM-DD');
  filterDate.value = next;
  emit('dateChange', next);
  datePanelVisible.value = false;
};

/** 切换全部 / 待诊 / 在诊（仅本地筛） */
const handleQueueStatusFilterPick = (filter: DoctorWaitingQueueStatusFilter | string) => {
  const next = filter as DoctorWaitingQueueStatusFilter;
  if (queueStatusFilter.value === next) return;
  queueStatusFilter.value = next;
  emit('queueStatusFilterChange', next);
};

/** 空态文案随状态筛选变化 */
const waitingQueueEmptyHint = computed(() => {
  if (queueStatusFilter.value === 'all') return '当前无患者';
  if (queueStatusFilter.value === 'in-progress') return '当前无在诊患者';
  return '当前无待诊患者';
});

/** 相对当前查询日偏移 N 天 */
const shiftFilterDate = (dayOffset: number) => {
  const base = dayjs(filterDate.value || undefined);
  const next = (base.isValid() ? base : dayjs()).add(dayOffset, 'day').format('YYYY-MM-DD');
  filterDate.value = next;
  emit('dateChange', next);
};

/** 切到上一天 */
const handlePrevDay = () => {
  shiftFilterDate(-1);
};

/** 切到下一天 */
const handleNextDay = () => {
  shiftFilterDate(1);
};

/** 刷新队列 */
const handleRefresh = () => {
  isRefreshing.value = true;
  emit('refresh');
  setTimeout(() => {
    isRefreshing.value = false;
  }, 600);
};

/** 是否新号 */
const isNewArrival = (patient: DoctorStationPatient) =>
  newArrivalIds.value.has(String(patient.encounterId ?? ''));

/** 钉住展示用：优先用队列里的新鲜行，否则用父级快照 */
const pinnedReceptionPatient = computed(() => {
  const pinned = props.currentReceptionPatient;
  if (!pinned) return null;
  const id = String(pinned.encounterId ?? '').trim();
  if (!id) return null;
  const fresh = props.patients.find((p) => String(p.encounterId ?? '').trim() === id);
  return fresh ?? pinned;
});

const pinnedReceptionId = computed(() =>
  String(pinnedReceptionPatient.value?.encounterId ?? '').trim(),
);

/** 当前接诊在完整队列中的下标（用于上一个/下一个） */
const pinnedIndexInPatients = computed(() => {
  const id = pinnedReceptionId.value;
  if (!id) return -1;
  return props.patients.findIndex((p) => String(p.encounterId ?? '').trim() === id);
});

/** 上一个：队列相邻上一位 */
const prevNavPatient = computed(() => {
  const idx = pinnedIndexInPatients.value;
  if (idx <= 0) return null;
  return props.patients[idx - 1] ?? null;
});

/** 下一个：队列相邻下一位；无当前时接第一人 */
const nextNavPatient = computed(() => {
  if (!pinnedReceptionId.value) {
    return props.patients[0] ?? null;
  }
  const idx = pinnedIndexInPatients.value;
  if (idx < 0 || idx >= props.patients.length - 1) return null;
  return props.patients[idx + 1] ?? null;
});

const prevNavDisabled = computed(() => props.receptionLocked || !prevNavPatient.value);
const nextNavDisabled = computed(() => props.receptionLocked || !nextNavPatient.value);

const prevNavTitle = computed(() => {
  const p = prevNavPatient.value;
  if (!p) return '没有上一个患者';
  const name = String(p.patientName ?? '').trim() || '无档登记';
  return `上一个：${name}`;
});

const nextNavTitle = computed(() => {
  const p = nextNavPatient.value;
  if (!p) return '没有下一个患者';
  const name = String(p.patientName ?? '').trim() || '无档登记';
  return `下一个：${name}`;
});

/** 上一个：切到队列相邻上一位（走父级接诊闸门） */
const handlePrevNavClick = () => {
  const prev = prevNavPatient.value;
  if (!prev || props.receptionLocked) return;
  handleAccept(prev);
};

/** 下一个：切到队列相邻下一位 / 无当前时接第一人 */
const handleNextNavClick = () => {
  const next = nextNavPatient.value;
  if (!next || props.receptionLocked) return;
  handleAccept(next);
};

/** 下方队列：排除已钉住的当前接诊，避免重复 */
const queuePatients = computed(() => {
  const pinnedId = pinnedReceptionId.value;
  if (!pinnedId) return props.patients;
  return props.patients.filter((p) => String(p.encounterId ?? '').trim() !== pinnedId);
});

/** 整栏空：无钉住且无队列 */
const isListEmpty = computed(
  () => !props.loading && !pinnedReceptionPatient.value && props.patients.length === 0,
);
</script>

<template>
  <div
    class="doctor-patient-list doctor-patient-list--skin-f flex h-full flex-shrink-0 flex-col rounded-none transition-all duration-300"
  >
    <!-- ① 当前接诊行 -->
    <div class="doctor-patient-list__pin-row">
      <span class="doctor-patient-list__pin-label">当前接诊</span>
      <div class="doctor-patient-list__nav" aria-label="切换接诊患者">
        <button
          type="button"
          class="doctor-patient-list__nav-btn"
          :title="prevNavTitle"
          :disabled="prevNavDisabled"
          @click="handlePrevNavClick"
        >
          上一个
        </button>
        <button
          type="button"
          class="doctor-patient-list__nav-btn"
          :title="nextNavTitle"
          :disabled="nextNavDisabled"
          @click="handleNextNavClick"
        >
          下一个
        </button>
      </div>
    </div>

    <!-- ② 钉住卡 / E3 幽灵空态 -->
    <div
      class="doctor-patient-list__pin-card"
      :class="{ 'is-empty': !pinnedReceptionPatient }"
    >
      <div
        v-if="pinnedReceptionPatient"
        class="patient-card-queue-wrap patient-card-queue-wrap--pin"
      >
        <PatientCard
          variant="doctor"
          :patient="pinnedReceptionPatient"
          :selected="false"
          :accepting="acceptingEncounterId === pinnedReceptionPatient.encounterId"
          :is-new-arrival="isNewArrival(pinnedReceptionPatient)"
          focus-mode
          @select="handlePatientCardSelect"
          @accept="handleQueueCardAccept"
        />
      </div>
      <div v-else class="doctor-patient-list__pin-empty" aria-live="polite">
        <div class="doctor-patient-list__pin-empty-box">
          <div class="doctor-patient-list__pin-empty-title">尚未接诊</div>
          <div class="doctor-patient-list__pin-empty-sub">双击队列患者，或点「下一个」</div>
        </div>
      </div>
    </div>

    <!-- ③ 状态铺开 + 日期 -->
    <div class="doctor-patient-list__filter" aria-label="队列筛选">
      <div class="doctor-queue-status-tabs" role="tablist" aria-label="状态筛选">
        <button
          v-for="tab in queueStatusTabs"
          :key="tab.value"
          type="button"
          role="tab"
          class="doctor-queue-status-tab"
          :aria-selected="queueStatusFilter === tab.value"
          :class="{ 'is-active': queueStatusFilter === tab.value }"
          @click="handleQueueStatusFilterPick(tab.value)"
        >
          <span>{{ tab.label }}</span>
          <em v-if="tab.count !== null">{{ tab.count > 99 ? '99+' : tab.count }}</em>
        </button>
      </div>
      <div class="doctor-queue-day" aria-label="切换查询日">
        <button
          type="button"
          class="doctor-queue-day__nav"
          title="上一天"
          aria-label="上一天"
          @click="handlePrevDay"
        >
          <ElIcon :size="16"><ArrowLeft /></ElIcon>
        </button>
        <ElPopover
          v-model:visible="datePanelVisible"
          placement="bottom"
          trigger="click"
          :width="322"
          popper-class="doctor-queue-date-popper"
        >
          <template #reference>
            <button
              type="button"
              class="doctor-queue-day__date"
              :title="`选择查询日 ${filterDate}`"
              aria-label="打开日期面板"
            >
              {{ filterDateShortLabel }}
            </button>
          </template>
          <ElDatePickerPanel
            :model-value="filterDate"
            type="date"
            format="YYYY-MM-DD"
            value-format="YYYY-MM-DD"
            :border="false"
            @update:model-value="handlePanelDatePick"
          />
        </ElPopover>
        <button
          type="button"
          class="doctor-queue-day__nav"
          title="下一天"
          aria-label="下一天"
          @click="handleNextDay"
        >
          <ElIcon :size="16"><ArrowRight /></ElIcon>
        </button>
      </div>
    </div>

    <!-- ④ 搜索满宽 + 刷新 -->
    <div class="doctor-queue-search-row">
      <ElInput
        v-model="searchKeyword"
        placeholder="姓名 / 病历号"
        clearable
        class="doctor-queue-ctrl doctor-queue-search"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      >
        <template #prefix>
          <Search class="h-4 w-4" />
        </template>
      </ElInput>
      <button
        type="button"
        class="doctor-queue-icon-btn"
        title="刷新队列"
        aria-label="刷新队列"
        @click="handleRefresh"
      >
        <RotateCw class="doctor-queue-icon-btn__svg" :class="{ 'animate-spin': isRefreshing }" />
      </button>
    </div>

    <div
      class="doctor-patient-list__scroll min-h-0 flex-1 overflow-y-auto"
      title="双击患者接诊或切换"
    >
      <div v-if="loading" class="text-text-sub px-3 py-8 text-center text-sm">加载中...</div>
      <div v-else-if="isListEmpty" class="text-text-sub px-3 py-8 text-center text-sm">
        {{ waitingQueueEmptyHint }}
      </div>
      <template v-else>
        <div v-if="queuePatients.length === 0" class="doctor-patient-list__queue-empty">
          {{ pinnedReceptionPatient ? '队列中暂无其他患者' : waitingQueueEmptyHint }}
        </div>
        <div v-else class="doctor-patient-list__card-list">
          <div
            v-for="patient in queuePatients"
            :key="patient.encounterId"
            class="patient-card-queue-wrap"
            @dblclick="handleQueueCardDblClick(patient)"
          >
            <PatientCard
              variant="doctor"
              :patient="patient"
              :selected="patient.encounterId === selectedPatientId"
              :accepting="acceptingEncounterId === patient.encounterId"
              :is-new-arrival="isNewArrival(patient)"
              @select="handlePatientCardSelect"
              @accept="handleQueueCardAccept"
            />
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.doctor-patient-list {
  --doctor-queue-width: 280px;
  --doctor-queue-gap: 8px;
  --doctor-queue-pad-x: 8px;
  --doctor-queue-line: #b0b5bf;
  --doctor-pin-row-h: var(--doctor-align-tab-h, 40px);
  --doctor-pin-card-h: var(--doctor-align-brief-h, 88px);
  width: var(--doctor-queue-width);
  min-width: var(--doctor-queue-width);
  max-width: var(--doctor-queue-width);
  flex-shrink: 0;
  border-right: 1px solid var(--el-border-color);
  background: var(--el-bg-color);
  font-size: 14px;
}

@media (max-width: 1679px) {
  .doctor-patient-list {
    --doctor-queue-width: 252px;
    --doctor-queue-gap: 6px;
    --doctor-queue-pad-x: 6px;
    font-size: 13px;
  }

  .doctor-patient-list__filter {
    gap: 4px;
    padding: 4px 2px 2px;
  }

  .doctor-queue-status-tabs {
    gap: 2px;
    padding-right: 2px;
  }

  .doctor-queue-status-tab {
    padding: 0 2px;
  }

  .doctor-queue-day__nav {
    width: 22px;
    height: 28px;
  }

  .doctor-queue-day__date {
    min-width: 44px;
    padding: 0 2px;
    font-size: 13px;
  }

  .doctor-queue-search-row {
    padding: 4px 2px 6px;
  }
}

.doctor-patient-list__pin-row {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 8px;
  box-sizing: border-box;
  height: var(--doctor-pin-row-h);
  min-height: var(--doctor-pin-row-h);
  max-height: var(--doctor-pin-row-h);
  padding: 0 var(--doctor-queue-pad-x);
  border-bottom: 1px solid color-mix(in srgb, var(--el-color-primary) 22%, var(--el-border-color));
  background: color-mix(in srgb, var(--el-color-primary) 6%, var(--el-bg-color));
}

.doctor-patient-list__pin-label {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  gap: 6px;
  color: var(--el-color-primary);
  font-size: 14px;
  font-weight: 700;
  line-height: 1.2;
  letter-spacing: 0.02em;
}

.doctor-patient-list__pin-label::before {
  content: '';
  display: block;
  width: 3px;
  height: 14px;
  border-radius: 2px;
  background: var(--el-color-primary);
  flex-shrink: 0;
}

.doctor-patient-list__nav {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-left: auto;
  flex-shrink: 0;
}

.doctor-patient-list__nav-btn {
  padding: 0;
  border: none;
  background: transparent;
  color: var(--el-color-primary);
  font-size: 12px;
  font-weight: 600;
  line-height: 1.2;
  cursor: pointer;
}

.doctor-patient-list__nav-btn:hover:not(:disabled) {
  opacity: 0.85;
}

.doctor-patient-list__nav-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.doctor-patient-list__pin-card {
  display: flex;
  flex-shrink: 0;
  align-items: stretch;
  box-sizing: border-box;
  height: var(--doctor-pin-card-h);
  min-height: var(--doctor-pin-card-h);
  max-height: var(--doctor-pin-card-h);
  overflow: hidden;
  padding: 0;
  border-bottom: 1px solid color-mix(in srgb, var(--el-color-primary) 28%, var(--el-border-color));
  border-left: 3px solid var(--el-color-primary);
  background: color-mix(in srgb, var(--el-color-primary) 7%, var(--el-bg-color));
}

.doctor-patient-list__pin-card.is-empty {
  border-left-color: color-mix(in srgb, var(--el-color-primary) 45%, var(--el-border-color));
}

.doctor-patient-list__pin-empty {
  display: flex;
  flex: 1 1 auto;
  align-items: stretch;
  min-width: 0;
  padding: 8px 10px;
}

.doctor-patient-list__pin-empty-box {
  display: flex;
  flex: 1 1 auto;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  min-width: 0;
  padding: 10px 12px;
  border: 1px dashed color-mix(in srgb, var(--el-color-primary) 35%, var(--el-border-color));
  border-radius: 6px;
  background: color-mix(in srgb, var(--el-color-primary) 4%, var(--el-bg-color));
  text-align: center;
}

.doctor-patient-list__pin-empty-title {
  color: var(--el-color-primary);
  font-size: 13px;
  font-weight: 650;
  line-height: 1.3;
}

.doctor-patient-list__pin-empty-sub {
  color: var(--el-text-color-regular);
  font-size: 12px;
  font-weight: 500;
  line-height: 1.35;
}

.doctor-patient-list__filter {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 6px;
  box-sizing: border-box;
  min-height: 36px;
  padding: 6px 4px 2px;
  background: var(--el-bg-color);
}

.doctor-queue-status-tabs {
  display: flex;
  flex: 1 1 auto;
  align-items: center;
  justify-content: space-between;
  gap: 4px;
  min-width: 0;
  padding-right: 4px;
}

.doctor-queue-status-tab {
  appearance: none;
  display: inline-flex;
  flex: 1 1 0;
  align-items: center;
  justify-content: center;
  gap: 3px;
  height: 28px;
  padding: 0 4px;
  border: 0;
  border-radius: 4px;
  background: transparent;
  color: var(--el-text-color-regular);
  font: inherit;
  font-size: 14px;
  font-weight: 500;
  line-height: 20px;
  white-space: nowrap;
  cursor: pointer;
}

.doctor-queue-status-tab em {
  font-style: normal;
  font-size: 12px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-secondary);
}

.doctor-queue-status-tab:hover {
  color: var(--el-color-primary);
  background: color-mix(in srgb, var(--el-color-primary) 8%, #fff);
}

.doctor-queue-status-tab.is-active {
  color: var(--el-color-primary);
  font-weight: 600;
}

.doctor-queue-status-tab.is-active em {
  color: var(--el-color-primary);
}

.doctor-queue-day {
  display: inline-flex;
  flex-shrink: 0;
  align-items: center;
  gap: 0;
}

.doctor-queue-day__nav,
.doctor-queue-day__date,
.doctor-queue-icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 28px;
  border: 1px solid transparent;
  border-radius: 4px;
  background: transparent;
  color: var(--el-text-color-regular);
  cursor: pointer;
}

.doctor-queue-day__nav {
  width: 22px;
  padding: 0;
}

.doctor-queue-day__date {
  min-width: 48px;
  padding: 0 4px;
  font-size: 14px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  line-height: 1;
}

.doctor-queue-day__nav:hover,
.doctor-queue-day__date:hover,
.doctor-queue-icon-btn:hover {
  color: var(--el-color-primary);
  background: color-mix(in srgb, var(--el-color-primary) 6%, var(--el-bg-color));
}

.doctor-queue-search-row {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: var(--doctor-queue-gap);
  padding: 4px var(--doctor-queue-pad-x) 8px;
}

.doctor-queue-ctrl {
  flex: 1 1 auto;
  min-width: 0;
  width: auto;
}

.doctor-queue-search :deep(.el-input) {
  width: 100%;
}

.doctor-queue-search-row :deep(.el-input__wrapper) {
  box-shadow: 0 0 0 1px var(--doctor-queue-line) inset !important;
}

.doctor-queue-search-row :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px var(--el-color-primary-light-5) inset !important;
}

.doctor-queue-search-row :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px var(--el-color-primary) inset !important;
}

.doctor-queue-icon-btn {
  width: 28px;
  flex-shrink: 0;
}

.doctor-queue-icon-btn__svg {
  width: 16px;
  height: 16px;
}

.doctor-patient-list__queue-empty {
  padding: 12px var(--doctor-queue-pad-x);
  color: var(--el-text-color-regular);
  font-size: 12px;
}

.doctor-patient-list__card-list {
  display: flex;
  flex-direction: column;
  gap: 0;
  padding: 0;
}

.doctor-patient-list__scroll {
  background: var(--el-bg-color);
  overflow-x: hidden;
}

.doctor-patient-list__scroll :deep(.patient-card--doctor-id) {
  background: var(--el-bg-color);
  border-radius: 0;
  border-left: 0;
  border-right: 0;
  border-top: 1px solid var(--doctor-queue-line, #b0b5bf);
  border-bottom: 1px solid var(--doctor-queue-line, #b0b5bf);
  box-shadow: none;
}

.doctor-patient-list__scroll
  .patient-card-queue-wrap
  + .patient-card-queue-wrap
  :deep(.patient-card--doctor-id) {
  border-top: 0;
}

.doctor-patient-list__scroll :deep(.patient-card--doctor-id:hover) {
  border-left-color: transparent;
  border-right-color: transparent;
  background: color-mix(in srgb, var(--el-color-primary) 4%, #fff);
}

.doctor-patient-list__scroll :deep(.patient-card--doctor-id-selected),
.doctor-patient-list__scroll :deep(.patient-card--doctor-id-selected:hover) {
  border-left-color: transparent;
  border-right-color: transparent;
  background: color-mix(in srgb, var(--el-color-primary) 11%, #fff);
  box-shadow: none;
}

.patient-card-queue-wrap {
  display: block;
  width: 100%;
}

.patient-card-queue-wrap--pin {
  display: flex;
  flex: 1 1 auto;
  align-self: stretch;
  width: 100%;
  min-height: 0;
  height: 100% !important;
}

.patient-card-queue-wrap--pin :deep(.patient-card-root),
.patient-card-queue-wrap--pin :deep(.patient-card--doctor-id),
.patient-card-queue-wrap--pin :deep(.patient-card--doctor-focus) {
  box-sizing: border-box !important;
  display: flex !important;
  flex: 1 1 auto;
  width: 100%;
  height: 100% !important;
  min-height: 100% !important;
  max-height: 100% !important;
  border-radius: 0 !important;
  border: 0 !important;
  box-shadow: none !important;
  background: color-mix(in srgb, var(--el-color-primary) 12%, var(--el-bg-color)) !important;
}

.patient-card-queue-wrap--pin :deep(.patient-card__body--doctor-id) {
  box-sizing: border-box;
  display: flex;
  flex: 1 1 auto;
  align-items: center;
  width: 100%;
  height: 100% !important;
  min-height: 0;
  padding: 0 !important;
}

.patient-card-queue-wrap--pin :deep(.patient-card__doctor-queue) {
  width: 100%;
  padding: 10px 12px;
}
</style>

<!-- popover 挂到 body，需非 scoped -->
<style>
.doctor-queue-date-popper.el-popper {
  box-sizing: border-box;
  width: auto !important;
  min-width: 0;
  padding: 4px !important;
  overflow: visible;
}

.doctor-queue-date-popper .el-picker-panel,
.doctor-queue-date-popper .el-date-picker {
  width: 322px;
  box-sizing: border-box;
}

.doctor-queue-date-popper .el-picker-panel {
  border: none;
  box-shadow: none;
}
</style>

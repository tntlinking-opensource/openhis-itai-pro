<script setup lang="ts">
import type { PatientInfoBarPayload } from './patient-card.types';

import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';

defineOptions({
  name: 'DoctorHeader',
});

const props = withDefaults(defineProps<Props>(), {
  patient: () => ({
    patientName: '',
    genderEnum: undefined,
    ageText: '',
    phone: '',
    medicalRecordNo: '',
    address: '',
    serviceTypeName: '',
    startTime: '',
  }),
  doctorName: '',
  activeTab: 'outpatient',
  tabs: () => ['门诊病历', '诊断', '医嘱', '中医', '报告查询'],
});

const emit = defineEmits<{
  action: [action: string];
  tabChange: [tab: string];
}>();

interface Props {
  /** 与 `PatientInfoBar` 同构，供后续在表头区扩展展示 */
  patient?: PatientInfoBarPayload;
  doctorName?: string;
  activeTab?: string;
  tabs?: string[];
}

/** 文字底边到选中条顶边的间距（px）；条仍落在固定高度的页签行内 */
const INDICATOR_GAP_PX = 6;
const INDICATOR_HEIGHT_PX = 2;

const tabsEl = ref<HTMLElement | null>(null);
const indicatorStyle = ref<Record<string, string>>({
  width: '0px',
  opacity: '0',
  transform: 'translateX(0)',
  top: '0px',
});

let resizeObserver: null | ResizeObserver = null;

/** 按活动页签文字量宽，并把选中条放在文字下方固定间距处 */
function updateIndicator() {
  const root = tabsEl.value;
  if (!root) return;
  const activeBtn = root.querySelector(
    '.doctor-header__tab.is-active',
  ) as HTMLElement | null;
  if (!activeBtn) {
    indicatorStyle.value = {
      width: '0px',
      opacity: '0',
      transform: 'translateX(0)',
      top: '0px',
    };
    return;
  }
  const label = activeBtn.querySelector(
    '.doctor-header__tab-label',
  ) as HTMLElement | null;
  const target = label ?? activeBtn;
  const rootRect = root.getBoundingClientRect();
  const rect = target.getBoundingClientRect();
  const maxTop = Math.max(rootRect.height - INDICATOR_HEIGHT_PX, 0);
  const top = Math.min(rect.bottom - rootRect.top + INDICATOR_GAP_PX, maxTop);
  indicatorStyle.value = {
    width: `${Math.max(rect.width, 12)}px`,
    opacity: '1',
    transform: `translateX(${rect.left - rootRect.left}px)`,
    top: `${Math.max(top, 0)}px`,
  };
}

async function scheduleIndicatorUpdate() {
  await nextTick();
  updateIndicator();
}

watch(
  () => [props.activeTab, props.tabs] as const,
  () => {
    void scheduleIndicatorUpdate();
  },
  { deep: true },
);

onMounted(() => {
  void scheduleIndicatorUpdate();
  if (typeof ResizeObserver !== 'undefined' && tabsEl.value) {
    resizeObserver = new ResizeObserver(() => updateIndicator());
    resizeObserver.observe(tabsEl.value);
  }
  window.addEventListener('resize', updateIndicator);
});

onBeforeUnmount(() => {
  resizeObserver?.disconnect();
  resizeObserver = null;
  window.removeEventListener('resize', updateIndicator);
});
</script>

<template>
  <div class="doctor-header__tab-strip">
    <div ref="tabsEl" class="doctor-header__tabs" role="tablist">
      <button
        v-for="tab in tabs"
        :key="tab"
        type="button"
        role="tab"
        class="doctor-header__tab"
        :aria-selected="activeTab === tab"
        :class="{ 'is-active': activeTab === tab }"
        @click="emit('tabChange', tab)"
      >
        <span class="doctor-header__tab-label">{{ tab }}</span>
      </button>
      <span class="doctor-header__indicator" :style="indicatorStyle" aria-hidden="true" />
    </div>
    <div class="doctor-header__actions">
      <slot name="actions"></slot>
    </div>
  </div>
</template>

<style scoped>
.doctor-header__tab-strip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  box-sizing: border-box;
  height: var(--doctor-align-tab-h, 40px);
  min-height: var(--doctor-align-tab-h, 40px);
  max-height: var(--doctor-align-tab-h, 40px);
  padding: 0 10px 0 4px;
  background: transparent;
  border-bottom: 1px solid var(--el-border-color);
}

.doctor-header__tabs {
  position: relative;
  display: flex;
  align-items: stretch;
  align-self: stretch;
  min-width: 0;
  height: 100%;
  gap: 0;
}

.doctor-header__tab {
  appearance: none;
  box-sizing: border-box;
  height: 100%;
  min-width: 0;
  margin: 0;
  padding: 0 14px;
  border: 0;
  border-radius: 0;
  background: transparent;
  color: #4a4c50;
  font: inherit;
  font-size: 15px;
  font-weight: 500;
  letter-spacing: 0.02em;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  white-space: nowrap;
  cursor: pointer;
  transition:
    color 0.18s ease,
    background-color 0.18s ease;
  position: relative;
}

/* 页签间短竖线分割（末项不加；指示条是 span，用 last-of-type 对准最后一个 button） */
.doctor-header__tab:not(:last-of-type)::before {
  content: '';
  position: absolute;
  right: 0;
  top: 50%;
  width: 1px;
  height: 14px;
  margin-top: -7px;
  background: var(--el-border-color);
  pointer-events: none;
}

.doctor-header__tab-label {
  position: relative;
  display: inline-block;
  line-height: 22px;
}

.doctor-header__tab:hover {
  color: var(--el-color-primary);
}

.doctor-header__tab:active {
  background: color-mix(in srgb, var(--el-color-primary) 6%, transparent);
}

.doctor-header__tab.is-active {
  color: var(--el-color-primary);
  font-weight: 600;
}

/* 选中条：top 由 JS 按「文字底边 + 间距」写入，不再死贴容器底 */
.doctor-header__indicator {
  position: absolute;
  left: 0;
  top: 0;
  z-index: 1;
  height: 2px;
  border-radius: 999px 999px 0 0;
  background: var(--el-color-primary);
  pointer-events: none;
  will-change: transform, width, top;
  transition:
    transform 0.28s ease,
    width 0.28s ease,
    top 0.28s ease,
    opacity 0.2s ease;
}

.doctor-header__actions {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 4px;
}
</style>

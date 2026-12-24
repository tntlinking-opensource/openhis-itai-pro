<script setup lang="ts">
import type { RegisterRightPanelExpose } from './services';

import { ref } from 'vue';

import { Page } from '@zxplat/common-ui';

import { getDateRangeQuick } from '#/utils/format/date-range-quick';

import RegisterLeftPanel from './components/register-left-panel.vue';
import RegisterRightPanel from './components/register-right-panel.vue';

defineOptions({
  name: 'ChargeOpRegister',
});

const historyRef = ref<null | RegisterRightPanelExpose>(null);
const historyDateRange = ref(getDateRangeQuick({ strategy: 'calendar-day' }) as [string, string]);
const historyCollapsed = ref(false);

/** 挂号结算成功或取消核对后，刷新底部历史与统计 */
async function handleRegisterSuccess() {
  await historyRef.value?.refresh();
}

/** 顶栏日期范围变更：同步底部历史查询 */
function handleDateRangeChange(range: [string, string]) {
  historyDateRange.value = range;
}

/** 历史区收起：底栏通栏收成工具条，上区录入 + 右栏吃满高度 */
function handleHistoryCollapsedChange(collapsed: boolean) {
  historyCollapsed.value = collapsed;
}
</script>

<template>
  <Page content-class="register-page-content">
    <div class="register-page" :class="{ 'register-page--history-collapsed': historyCollapsed }">
      <RegisterLeftPanel
        class="register-page__workspace"
        @register-success="handleRegisterSuccess"
        @register-cancelled="handleRegisterSuccess"
      />
      <!-- 右栏：号源 / 待遇 / 慢特病 / 费用累计；由 RegisterFormArea Teleport 挂入 -->
      <aside id="register-page-aside" class="register-page__aside" aria-label="挂号辅助信息" />
      <RegisterRightPanel
        ref="historyRef"
        class="register-page__history"
        :date-range="historyDateRange"
        @date-range-change="handleDateRangeChange"
        @collapsed-change="handleHistoryCollapsedChange"
      />
    </div>
  </Page>
</template>

<style scoped>
.register-page {
  /* 上半区定高：切 Tab 不撑开；底表下限约六行并吃剩余 */
  --register-upper-band: 400px;
  --register-history-band: 360px;

  display: grid;
  grid-template-areas:
    'workspace aside'
    'history history';
  grid-template-columns: minmax(0, 1.05fr) minmax(360px, 0.95fr);
  grid-template-rows: var(--register-upper-band) minmax(var(--register-history-band), 1fr);
  height: 100%;
  min-height: 0;
  padding: 0;
  overflow: hidden;
  background: #fff;
}

.register-page--history-collapsed {
  --register-history-band: auto;
  grid-template-rows: minmax(0, 1fr) auto;
}

.register-page__workspace {
  display: block;
  grid-area: workspace;
  align-self: stretch;
  width: 100%;
  min-width: 0;
  min-height: 0;
  height: 100%;
  overflow: auto;
  background: #fff;
  border-right: 1px solid #b0b5bf;
}

.register-page__aside {
  grid-area: aside;
  align-self: stretch;
  width: 100%;
  min-width: 0;
  min-height: 0;
  height: 100%;
  overflow: hidden;
  background: #fff;
  border-left: 1px solid #b0b5bf;
  margin-left: -1px;
}

.register-page__history {
  grid-area: history;
  align-self: stretch;
  width: 100%;
  min-width: 0;
  min-height: 0;
  height: 100%;
  overflow: hidden;
  border-top: 1px solid #b0b5bf;
}

.register-page--history-collapsed .register-page__history {
  height: auto;
  overflow: visible;
}

@media (max-width: 1679px) {
  .register-page {
    --register-upper-band: 380px;
    --register-history-band: 340px;
    grid-template-columns: minmax(0, 1.15fr) minmax(280px, 0.85fr);
  }
}
</style>

<style>
/* 挂号页贴边：去掉 Page 默认内边距，避免外圈白边套框感 */
.register-page-content {
  padding: 0 !important;
}

/* Teleport 右栏贴满 aside 盒；四 Tab 内容区内滚 */
#register-page-aside {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

#register-page-aside > .register-aside-stack {
  flex: 1 1 auto;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}
</style>

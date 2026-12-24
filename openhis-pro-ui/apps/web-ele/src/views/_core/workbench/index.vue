<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';

import { Page } from '@zxplat/common-ui';

import { Search } from '@element-plus/icons-vue';
import { ElEmpty, ElInput, ElMessage } from 'element-plus';

import WorkbenchCustomSection from './components/workbench-custom-section.vue';
import WorkbenchGroupSection from './components/workbench-group-section.vue';
import WorkbenchInventoryWarningSection from './components/workbench-inventory-warning-section.vue';
import WorkbenchOpsCharts from './components/workbench-ops-charts.vue';
import WorkbenchWorkloadReportSection from './components/workbench-workload-report-section.vue';
import { useWorkbenchCustomShortcuts } from './use-workbench-custom-shortcuts';
import { useWorkbenchShortcuts } from './use-workbench-shortcuts';

defineOptions({
  name: 'WorkbenchHome',
});

/** 自定义快捷入口（暂隐藏，改 true 可恢复） */
const showCustomShortcuts = false;

/**
 * 经营概览是否展示：后续按报表/收费等权限闸；当前默认展示并接 IF-RPT-WBO-01。
 */
const showOpsCharts = true;

const router = useRouter();

const searchKeyword = ref('');

const searchKeywordComputed = computed(() => searchKeyword.value);
const { filteredGroups, shortcutCandidates, totalShortcutCount } =
  useWorkbenchShortcuts(searchKeywordComputed);

const {
  addableCandidates,
  addCustomShortcut,
  canAddMore,
  customItems,
  emptySlotCount,
  removeCustomShortcut,
} = useWorkbenchCustomShortcuts(shortcutCandidates);

/** 点击快捷入口跳转对应业务页面 */
function handleNavigate(path: string) {
  void router.push(path);
}

/** 将所选菜单写入本地自定义快捷入口 */
function handleAddCustomShortcut(routeName: string) {
  const added = addCustomShortcut(routeName);
  if (added) {
    ElMessage.success('已添加快捷入口');
    return;
  }
  ElMessage.warning('无法添加该菜单');
}

/** 从本地自定义快捷入口移除菜单 */
function handleRemoveCustomShortcut(routeName: string) {
  removeCustomShortcut(routeName);
  ElMessage.success('已移除快捷入口');
}
</script>

<template>
  <Page auto-content-height content-class="workbench-home__content" header-class="!hidden">
    <div class="workbench-home">
      <div class="workbench-home__top">
        <div class="workbench-home__stats">
          <WorkbenchInventoryWarningSection />
          <WorkbenchWorkloadReportSection />
        </div>

        <WorkbenchCustomSection
          v-if="showCustomShortcuts"
          class="workbench-home__custom"
          :addable-candidates="addableCandidates"
          :can-add-more="canAddMore"
          :custom-items="customItems"
          :empty-slot-count="emptySlotCount"
          @add="handleAddCustomShortcut"
          @navigate="handleNavigate"
          @remove="handleRemoveCustomShortcut"
        />
      </div>

      <div
        class="workbench-home__main"
        :class="{ 'workbench-home__main--solo': !showOpsCharts }"
      >
        <section class="workbench-home__left">
          <header class="workbench-home__left-head">
            <h3 class="workbench-home__left-title">业务导航</h3>
            <ElInput
              v-model="searchKeyword"
              class="workbench-home__search"
              clearable
              placeholder="搜索菜单"
              :prefix-icon="Search"
            />
          </header>

          <div class="workbench-home__left-body">
            <div v-if="(filteredGroups?.length ?? 0) > 0" class="workbench-home__groups">
              <WorkbenchGroupSection
                v-for="group in filteredGroups"
                :key="group.config.id"
                :group="group"
                @navigate="handleNavigate"
              />
            </div>

            <ElEmpty
              v-else
              class="workbench-home__empty"
              :description="
                (totalShortcutCount ?? 0) > 0 ? '未找到匹配的菜单' : '暂无可用快捷入口'
              "
            />
          </div>
        </section>

        <div v-if="showOpsCharts" class="workbench-home__right">
          <WorkbenchOpsCharts />
        </div>
      </div>
    </div>
  </Page>
</template>

<style scoped>
.workbench-home {
  display: flex;
  height: 100%;
  min-height: 0;
  flex-direction: column;
  padding: 10px 12px;
  overflow: hidden;
  background: #e8eef1;
}

.workbench-home__top {
  flex-shrink: 0;
}

.workbench-home__stats {
  display: grid;
  /* 效期 + 库存 + 医生/护士/医技工作量共 5 卡，单行不折 */
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 8px;
  margin-bottom: 10px;
}

/* 卡片扁平进栅格；弹窗容器不占列 */
.workbench-home__stats :deep(.workbench-stats-chunk) {
  display: contents;
}

.workbench-home__stats :deep(.workbench-stats-dialogs) {
  display: none;
}

@media (max-width: 1280px) {
  .workbench-home__stats {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 900px) {
  .workbench-home__stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .workbench-home__stats {
    grid-template-columns: minmax(0, 1fr);
  }
}

.workbench-home__custom {
  margin-bottom: 8px;
}

.workbench-home__search {
  width: min(220px, 46%);
  margin-left: auto;
}

.workbench-home__search :deep(.el-input__wrapper) {
  border: none;
  border-radius: 6px;
  background: #fff;
  box-shadow: none;
}

/* 剩余视口高度由左右两栏均分拉齐，避免右栏随内容变矮 */
.workbench-home__main {
  display: grid;
  flex: 1 1 0;
  grid-template-columns: minmax(0, 1fr) 300px;
  grid-template-rows: minmax(0, 1fr);
  gap: 10px;
  align-items: stretch;
  min-height: 0;
}

.workbench-home__main--solo {
  grid-template-columns: minmax(0, 1fr);
}

.workbench-home__left,
.workbench-home__right {
  height: 100%;
  max-height: 100%;
  min-height: 0;
  overflow: hidden;
}

.workbench-home__left {
  display: flex;
  flex-direction: column;
  background: #fff;
  border: 1px solid #d0d9de;
  border-radius: 8px;
}

.workbench-home__left-head {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 10px;
  min-height: 42px;
  padding: 0 12px;
  background: var(--el-color-primary);
}

.workbench-home__left-title {
  margin: 0;
  font-size: 13px;
  font-weight: 700;
  line-height: 20px;
  color: #fff;
  white-space: nowrap;
}

.workbench-home__left-body {
  flex: 1 1 auto;
  min-height: 0;
  padding: 12px;
  overflow: auto;
  background: #fafcfc;
}

.workbench-home__groups {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.workbench-home__right {
  display: flex;
  flex-direction: column;
}

.workbench-home__right :deep(.ops-charts) {
  flex: 1 1 auto;
  height: 100%;
  min-height: 0;
}

.workbench-home__empty {
  flex: 1;
  padding: 48px 0;
}

@media (max-width: 1100px) {
  .workbench-home {
    overflow: auto;
  }

  .workbench-home__main {
    flex: none;
    grid-template-columns: 1fr;
    grid-template-rows: none;
    height: auto;
  }

  .workbench-home__left,
  .workbench-home__right {
    height: auto;
    max-height: none;
    min-height: 420px;
  }
}
</style>

<style>
/* 首页贴边：去掉 Page 卡片底/顶距，沿用布局 content 区背景 */
.bg-background-card:has(.workbench-home__content) {
  margin-top: 0 !important;
  background: transparent !important;
}

.workbench-home__content {
  height: 100%;
  padding: 0 !important;
  overflow: hidden !important;
  background: transparent !important;
}
</style>

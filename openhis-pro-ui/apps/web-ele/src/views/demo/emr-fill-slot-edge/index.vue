<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue';

import { ElMessage } from 'element-plus';

import CanvasEmrEditor from '#/emr-canvas/components/CanvasEmrEditor.vue';
import {
  buildFillSlotDemoDocument,
  DEMO_SLOT_123_KEY,
  listFillSlotJumps,
  readLiveFillSlot,
  type FillSlotJump,
  type LiveFillSlotView,
} from '#/emr-canvas/debug/emr-fill-slot-demo';
import type { FillSlotElement } from '#/emr-canvas/utils/emr-fill-slot-edge';

defineOptions({ name: 'EmrFillSlotEdgePage' });

interface RangeApi {
  getRange?: () => { startIndex?: number; endIndex?: number };
  getIsCollapsed?: () => boolean;
}

interface DrawApi {
  getElementList?: () => FillSlotElement[];
  getRange?: () => RangeApi;
}

interface DemoEditor {
  getDraw?: () => DrawApi;
  command?: {
    executeSetRange?: (start: number, end: number) => void;
    executeFocus?: (payload?: { range?: { startIndex: number; endIndex: number } }) => void;
  };
}

const editorRef = ref<InstanceType<typeof CanvasEmrEditor> | null>(null);
const demoDoc = buildFillSlotDemoDocument();
const jumps = ref<FillSlotJump[]>([]);
const live = ref<LiveFillSlotView | null>(null);
const hint = ref(
  '冷启 Vite 后打开本页。点 |123| 末字仍写元数据；点右竖线外侧才写正文。槽后不要大块空白。',
);

let tickTimer = 0;

/** 展开后的元素表 */
function readList(): FillSlotElement[] {
  const editor = editorRef.value?.getEditor?.() as DemoEditor | null | undefined;
  const draw = editor?.getDraw?.();
  return draw?.getElementList?.() ?? [];
}

/** 折叠光标 index */
function readIndex(list: FillSlotElement[]): number {
  const editor = editorRef.value?.getEditor?.() as DemoEditor | null | undefined;
  const range = editor?.getDraw?.()?.getRange?.();
  const cur = range?.getRange?.();
  if (cur?.startIndex == null || cur.startIndex < 0) return -1;
  if (list.length && cur.startIndex >= list.length) return -1;
  return cur.startIndex;
}

/** 刷右侧档位和 |123| 跳转按钮 */
function flushLive(): void {
  const list = readList();
  if (!list.length) return;
  jumps.value = listFillSlotJumps(list, DEMO_SLOT_123_KEY);
  const index = readIndex(list);
  live.value = index < 0 ? null : readLiveFillSlot(list, index);
}

/** 把折叠光标钉到指定档 */
function jumpTo(index: number, title: string): void {
  const editor = editorRef.value?.getEditor?.() as DemoEditor | null | undefined;
  const cmd = editor?.command;
  if (!cmd?.executeSetRange) {
    ElMessage.warning('编辑器还没就绪');
    return;
  }
  cmd.executeSetRange(index, index);
  cmd.executeFocus?.({ range: { startIndex: index, endIndex: index } });
  hint.value = `已跳到「${title}」。打一个字，看它进元数据还是正文。`;
  window.setTimeout(() => {
    flushLive();
  }, 50);
}

onMounted(() => {
  void nextTick(() => {
    flushLive();
  });
  window.setTimeout(() => {
    flushLive();
  }, 400);
  tickTimer = window.setInterval(() => {
    flushLive();
  }, 250);
});

onBeforeUnmount(() => {
  if (tickTimer) window.clearInterval(tickTimer);
});
</script>

<template>
  <div class="emr-fill-slot-page">
    <header class="emr-fill-slot-page__bar">
      <strong>填写槽边界尺子</strong>
      <el-button
        v-for="item in jumps"
        :key="`${item.title}-${item.index}`"
        @click="jumpTo(item.index, item.title)"
      >
        {{ item.title }}
      </el-button>
    </header>
    <p class="emr-fill-slot-page__hint">{{ hint }}</p>
    <div class="emr-fill-slot-page__body">
      <CanvasEmrEditor
        ref="editorRef"
        class="emr-fill-slot-page__editor"
        :model-value="demoDoc"
        :auto-apply-metadata="false"
        :show-metadata-sidebar="false"
        :show-apply-patient="false"
      />
      <aside class="emr-fill-slot-page__log" aria-label="当前档位">
        <p v-if="!live">点纸面或上面的档位按钮。</p>
        <template v-else>
          <div>档位 {{ live.label }}（{{ live.stop }}）</div>
          <div>打字进 {{ live.typing }}</div>
          <div>index {{ live.index }} · {{ live.component || '无组件' }}</div>
          <div>editing {{ live.editing ? '是' : '否' }}</div>
          <div>补丁 classify {{ live.patched ? '已挂' : '未挂，用 TS 副本' }}</div>
          <p class="emr-fill-slot-page__note">
            槽内末必须 editing=是、打字=元数据；槽外右必须 editing=否、打字=正文。槽后不要大块空白。
          </p>
        </template>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.emr-fill-slot-page {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  padding: 8px 12px 12px;
  background: var(--el-bg-color);
}

.emr-fill-slot-page__bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.emr-fill-slot-page__hint,
.emr-fill-slot-page__note {
  margin: 8px 0;
  color: var(--el-text-color-regular);
}

.emr-fill-slot-page__body {
  display: flex;
  flex: 1;
  min-height: 0;
  gap: 8px;
}

.emr-fill-slot-page__editor {
  flex: 1;
  min-width: 0;
  min-height: 0;
  border: 1px solid var(--el-border-color);
}

.emr-fill-slot-page__log {
  flex: 0 0 280px;
  overflow: auto;
  padding: 8px;
  font-size: 14px;
  line-height: 1.6;
  color: var(--el-text-color-primary);
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color);
}
</style>

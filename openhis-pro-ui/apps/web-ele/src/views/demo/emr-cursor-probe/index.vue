<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue';

import { ElMessage } from 'element-plus';

import CanvasEmrEditor from '#/emr-canvas/components/CanvasEmrEditor.vue';
import {
  attachEmrCursorProbe,
  buildCursorProbeDocument,
  type EmrProbeEditor,
  type ProbeHandle,
  type ProbeLogItem,
} from '#/emr-canvas/debug/emr-cursor-probe';

defineOptions({ name: 'EmrCursorProbePage' });

type ProbeMode = 'idle' | 'scrollOnly' | 'scrollSweep' | 'yankCursor';

const editorRef = ref<InstanceType<typeof CanvasEmrEditor> | null>(null);
const probeDoc = buildCursorProbeDocument();
const probe = shallowRef<ProbeHandle | null>(null);
const mode = ref<ProbeMode>('idle');
const logs = ref<ProbeLogItem[]>([]);
const yankCount = ref(0);
const cursorPage = ref<number | null>(null);
const scrollTop = ref(0);
const drawFocusTrue = ref(0);
const drawFocusFalse = ref(0);
const hint = ref('先点「钉光标到第2页」，再开一种自动压测。跳回去时看右侧 YANK 行。');

let tickTimer = 0;
let runTimer = 0;
let scrollDir = 1;

/** 把探针环形日志刷到界面 */
function flushProbeView(): void {
  const handle = probe.value;
  if (!handle) return;
  logs.value = handle.logs.slice(0, 40);
  yankCount.value = handle.yankCount;
  cursorPage.value = handle.getCursorPage();
  scrollTop.value = handle.getScrollTop();
  drawFocusTrue.value = handle.drawCursorFocusTrue;
  drawFocusFalse.value = handle.drawCursorFocusFalse;
}

/** 找到纸面滚动容器 */
function resolveHost(): HTMLElement | null {
  return editorRef.value?.getHost?.() ?? null;
}

/** 挂探针；编辑器晚一帧才有 getDraw */
function tryAttachProbe(): boolean {
  if (probe.value) return true;
  const host = resolveHost();
  const editor = editorRef.value?.getEditor?.() as EmrProbeEditor | null | undefined;
  if (!host || !editor?.getDraw) return false;
  probe.value = attachEmrCursorProbe(editor, host);
  flushProbeView();
  return true;
}

/** 停掉自动压测定时器 */
function stopRun(): void {
  if (runTimer) {
    window.clearInterval(runTimer);
    runTimer = 0;
  }
  mode.value = 'idle';
}

/** 自动来回滚纸面（探针会把这次滚动标成 expected） */
function stepAutoScroll(): void {
  const host = resolveHost();
  const handle = probe.value;
  if (!host || !handle) return;
  const max = Math.max(0, host.scrollHeight - host.clientHeight);
  if (max < 80) return;
  const next = host.scrollTop + scrollDir * 96;
  if (next >= max) {
    scrollDir = -1;
    host.scrollTop = max;
  } else if (next <= 0) {
    scrollDir = 1;
    host.scrollTop = 0;
  } else {
    host.scrollTop = next;
  }
  // 先改 scrollTop 再打标，避免把随后的 drawCursor 拽回也吞掉
  handle.markExpectedScroll();
}

/** 按当前模式跑一轮：纯滚 / 扫槽 / 主动 drawCursor */
function runModeTick(): void {
  stepAutoScroll();
  const handle = probe.value;
  if (!handle) return;
  if (mode.value === 'scrollSweep') {
    handle.sweepFillHover();
  }
  if (mode.value === 'yankCursor') {
    handle.yankDrawCursor();
  }
  flushProbeView();
}

/** 启动一种自动压测 */
function startMode(next: ProbeMode): void {
  if (!tryAttachProbe()) {
    ElMessage.warning('编辑器还没就绪，等纸面出来再点');
    return;
  }
  stopRun();
  mode.value = next;
  scrollDir = 1;
  if (next === 'scrollOnly') {
    hint.value = '纯滚动：不派发鼠标、不主动 drawCursor。若仍 YANK，就不是悬停补光标。';
  } else if (next === 'scrollSweep') {
    hint.value = '滚动 + 扫填写槽。若只有这种会 YANK，就是悬停补光标。';
  } else if (next === 'yankCursor') {
    hint.value = '阳性对照：滚动同时主动 drawCursor()。若机制成立，应稳定跳回光标页。';
  }
  runTimer = window.setInterval(runModeTick, 160);
}

/** 把折叠光标钉到大约第 2 页，方便对照「跳回去」 */
function pinCursorToPage2(): void {
  const editor = editorRef.value?.getEditor?.() as EmrProbeEditor | null | undefined;
  const cmd = editor?.command;
  if (!cmd?.executeSetRange) {
    ElMessage.warning('命令还没就绪');
    return;
  }
  tryAttachProbe();
  // 约第 50 个元素，压测稿里落在第 2 页附近
  cmd.executeSetRange(50, 50);
  cmd.executeFocus?.({ range: { startIndex: 50, endIndex: 50 } });
  hint.value = '光标应在第 2 页。再开自动压测，或你自己滚轮滚走。';
  window.setTimeout(() => {
    probe.value?.markExpectedScroll();
    flushProbeView();
  }, 200);
}

/** 清空右侧日志（不卸探针） */
function clearLogs(): void {
  const handle = probe.value;
  if (!handle) return;
  handle.logs.splice(0, handle.logs.length);
  flushProbeView();
}

onMounted(() => {
  void nextTick(() => {
    tryAttachProbe();
  });
  window.setTimeout(() => {
    tryAttachProbe();
  }, 400);
  tickTimer = window.setInterval(() => {
    if (!probe.value) tryAttachProbe();
    flushProbeView();
  }, 400);
});

onBeforeUnmount(() => {
  stopRun();
  if (tickTimer) window.clearInterval(tickTimer);
  probe.value?.dispose();
  probe.value = null;
});
</script>

<template>
  <div class="emr-cursor-probe-page">
    <header class="emr-cursor-probe-page__bar">
      <strong>光标跳页探针</strong>
      <el-button type="primary" @click="pinCursorToPage2">钉光标到第2页</el-button>
      <el-button :type="mode === 'scrollOnly' ? 'primary' : 'default'" @click="startMode('scrollOnly')">
        纯滚动压测
      </el-button>
      <el-button
        :type="mode === 'scrollSweep' ? 'primary' : 'default'"
        @click="startMode('scrollSweep')"
      >
        滚动+扫填写槽
      </el-button>
      <el-button :type="mode === 'yankCursor' ? 'primary' : 'default'" @click="startMode('yankCursor')">
        主动拽光标
      </el-button>
      <el-button @click="stopRun">停止</el-button>
      <el-button @click="clearLogs">清日志</el-button>
      <span class="emr-cursor-probe-page__stat">
        模式 {{ mode }} · 光标页 {{ cursorPage == null ? '-' : cursorPage + 1 }} · scrollTop
        {{ Math.round(scrollTop) }} · YANK {{ yankCount }} · drawCursor isFocus true/false
        {{ drawFocusTrue }}/{{ drawFocusFalse }}
      </span>
    </header>
    <p class="emr-cursor-probe-page__hint">{{ hint }}</p>
    <div class="emr-cursor-probe-page__body">
      <CanvasEmrEditor
        ref="editorRef"
        class="emr-cursor-probe-page__editor"
        :model-value="probeDoc"
        :auto-apply-metadata="false"
        :show-metadata-sidebar="false"
        :show-apply-patient="false"
      />
      <aside class="emr-cursor-probe-page__log" aria-label="探针日志">
        <div
          v-for="(item, index) in logs"
          :key="`${item.at}-${index}`"
          class="emr-cursor-probe-page__row"
          :class="{ 'is-yank': item.kind === 'unexpected-yank' }"
        >
          <div>
            {{ item.at }} · {{ item.kind }}
            <template v-if="item.isFocus != null"> · isFocus={{ item.isFocus }}</template>
          </div>
          <div>{{ item.detail }} · 页{{ item.cursorPage }} · {{ item.fromTop }}→{{ item.toTop }}</div>
          <div class="emr-cursor-probe-page__stack">{{ item.stackHit }}</div>
        </div>
        <p v-if="!logs.length" class="emr-cursor-probe-page__empty">还没有事件</p>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.emr-cursor-probe-page {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  padding: 8px 12px 12px;
  background: var(--el-bg-color);
}

.emr-cursor-probe-page__bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.emr-cursor-probe-page__stat,
.emr-cursor-probe-page__hint {
  color: var(--el-text-color-regular);
}

.emr-cursor-probe-page__hint {
  margin: 8px 0;
}

.emr-cursor-probe-page__body {
  display: flex;
  flex: 1;
  min-height: 0;
  gap: 8px;
}

.emr-cursor-probe-page__editor {
  flex: 1;
  min-width: 0;
  min-height: 0;
  border: 1px solid var(--el-border-color);
}

.emr-cursor-probe-page__log {
  flex: 0 0 360px;
  overflow: auto;
  padding: 8px;
  font-family: ui-monospace, Consolas, monospace;
  font-size: 12px;
  line-height: 1.45;
  color: var(--el-text-color-primary);
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color);
}

.emr-cursor-probe-page__row {
  margin-bottom: 8px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.emr-cursor-probe-page__row.is-yank {
  color: var(--el-color-danger);
}

.emr-cursor-probe-page__stack {
  color: var(--el-text-color-regular);
  word-break: break-all;
}

.emr-cursor-probe-page__empty {
  margin: 12px 0;
  color: var(--el-text-color-regular);
}
</style>

/**
 * @hufe921/canvas-editor@1.2.0 字符串补丁（Vite pre transform）。
 *
 * 权威登记（族 / 标记 / 禁令 / 验收）：
 *   apps/web-ele/docs/product/ui-spec/病历/canvas-editor补丁清单.md
 * 改前必读 Skill：.cursor/skills/emr-canvas-editor-patch/SKILL.md
 * 门禁：.cursor/rules/emr-canvas-patch-gate.mdc
 *
 * 现行族入口：
 *   FILL   → patchFillControlHoverEdge + NEEDLE
 *   BORDER → BORDER_ATTR_*
 *   TABLE  → patchTableRowMetrics
 *   CHOICE → patchChoiceControls
 *   FILL-text-drag → patchFillTextDragDelete（填写槽拖选删，勿塞回 CHOICE）
 *   TYPE   → patchTypingCost
 *   SHARP  → patchTextSharpness（fillText 钉设备像素，避免宋体发灰）
 *   CLIP   → patchClipboardPaste
 *   MENU   → patchContextMenuFeel
 *   SELECT → patchSelectSkipAwakeOnRightClick（仅左键 awake）
 *   SEP    → patchSeparatorSpacing（横线行认 spacingBefore，才能拖动调位）
 *
 * 禁止：对同一问题叠 CSS/capture/rAF 事后关 DOM；新族必须先登清单。
 */
import { fileURLToPath } from 'node:url';

import type { Plugin } from 'vite';

const NEEDLE =
  'this.highlight.recordFillInfo(e, i - f, d + a - o, n.metrics.width + f, c - 2 * a + 2 * o, u);';

/** 序列化白名单缺这两项，改了线宽也会在 getValue / updateElementById 时被丢掉 */
const BORDER_ATTR_NEEDLE = 'borderType.borderColor.translateX';
const BORDER_ATTR_REPLACEMENT = 'borderType.borderColor.borderWidth.borderExternalWidth.translateX';

/** 与 FILL_CONTROL_CHROME 一致；含历史色，打印去底 / 换色都认。v17：悬停/编辑无底色 */
const FILL_STYLE_TAG = '/*__EMR_FILL_STYLE_V17__*/';
/** 纸质填空：空槽 idle 底。对齐 Word 填空 aliceblue，α=1 纸面才是这个色 */
const FILL_CHROME_HEX = '#f0f8ff';
/** 纸质填空：已填 idle 底（默认与空槽同色，认槽不靠深浅） */
const FILL_FILLED_HEX = '#f0f8ff';
/** idle 铺底透明度：图面色就是 #f0f8ff，必须 1；半透明会冲成几乎白 */
const FILL_IDLE_ALPHA = '1';
/** 曾试 / 更淡的 idle 底，旧稿认色 / 打印去底仍要认 */
const FILL_CHROME_PALE_PREV_HEX = '#eff6ff';
const FILL_FILLED_PALE_PREV_HEX = '#f5f9ff';
const FILL_CHROME_DEEP_PREV_HEX = '#e0ecf8';
const FILL_FILLED_DEEP_PREV_HEX = '#ecf2fa';
const FILL_CHROME_VISIBLE_PREV_HEX = '#c5dcf0';
const FILL_FILLED_VISIBLE_PREV_HEX = '#d4e6f4';
/** v12 灰底，旧稿认色 / 打印去底仍要认 */
const FILL_CHROME_GRAY_PREV_HEX = '#e4e6ea';
const FILL_FILLED_GRAY_PREV_HEX = '#eef0f3';
const FILL_EDIT_GRAY_PREV_HEX = '#d4d7de';
/** v13 淡冷灰蓝，旧稿认色 */
const FILL_CHROME_V13_HEX = '#f0f2f5';
const FILL_FILLED_V13_HEX = '#f7f8fa';
const FILL_EDIT_V13_HEX = '#e6edf6';
/** v14 近纸面极淡，旧稿认色 */
const FILL_CHROME_V14_HEX = '#f5f6f8';
const FILL_FILLED_V14_HEX = '#fafbfc';
const FILL_EDIT_V14_HEX = '#f0f3f7';
/** v15 几乎无底灰，旧稿认色 */
const FILL_CHROME_V15_HEX = '#f8f9fa';
const FILL_FILLED_V15_HEX = '#fcfcfd';
const FILL_EDIT_V15_HEX = '#f7f8fa';
/** v16 浅蓝编辑底，旧稿认色 */
const FILL_EDIT_V16_HEX = '#dbeafe';
/** 历史默认底，旧稿认色 / 打印去底仍要认 */
const FILL_CHROME_PREV_HEX = '#b7d6fc';
const FILL_CHROME_SOFT_HEX = '#dbeafe';
const FILL_CHROME_SOFT2_HEX = '#bfdbfe';
const FILL_CHROME_LEGACY_HEX = '#eff6ff';
const FILL_CHROME_MID_HEX = '#93c5fd';
const FILL_CHROME_DEEP_HEX = '#60a5fa';
const FILL_CHROME_BLUE_HEX = '#e2edfa';
/** 纸质填空：悬停 / 编辑无底色（仍画下划线；竖线认 _emrDrawEdge） */
const FILL_EDIT_HEX = 'transparent';
const FILL_HOVER_HINT_HEX = 'transparent';
/** 历史编辑 / hover，旧稿认色 */
const FILL_EDIT_PREV_HEX = '#9ecaf8';
const FILL_HOVER_PREV_HEX = '#a5c8fc';
const FILL_HOVER_LEGACY_HEX = '#93c5fd';
const FILL_EDIT_BLUE_HEX = '#7eb8f7';
/** 编辑态：只在整段槽头/槽尾画小竖线，颜色加深才认得出两端 */
const FILL_EDGE_HEX = '#2563eb';
/** 下划线减淡，避免抢过正文 */
const FILL_RULE_EMPTY_HEX = '#d4e2f2';
const FILL_RULE_FILLED_HEX = '#dde6f0';
const FILL_RULE_ACTIVE_HEX = '#c5d6ea';

const FILL_CHROME_COLOR_CHECK = `(fill === '${FILL_CHROME_HEX}' || fill === '${FILL_FILLED_HEX}' || fill === '${FILL_CHROME_PALE_PREV_HEX}' || fill === '${FILL_FILLED_PALE_PREV_HEX}' || fill === '${FILL_CHROME_DEEP_PREV_HEX}' || fill === '${FILL_FILLED_DEEP_PREV_HEX}' || fill === '${FILL_CHROME_VISIBLE_PREV_HEX}' || fill === '${FILL_FILLED_VISIBLE_PREV_HEX}' || fill === '${FILL_CHROME_V15_HEX}' || fill === '${FILL_FILLED_V15_HEX}' || fill === '${FILL_EDIT_V15_HEX}' || fill === '${FILL_CHROME_V14_HEX}' || fill === '${FILL_FILLED_V14_HEX}' || fill === '${FILL_EDIT_V14_HEX}' || fill === '${FILL_CHROME_V13_HEX}' || fill === '${FILL_FILLED_V13_HEX}' || fill === '${FILL_EDIT_V13_HEX}' || fill === '${FILL_CHROME_GRAY_PREV_HEX}' || fill === '${FILL_FILLED_GRAY_PREV_HEX}' || fill === '${FILL_EDIT_GRAY_PREV_HEX}' || fill === '${FILL_CHROME_BLUE_HEX}' || fill === '${FILL_CHROME_PREV_HEX}' || fill === '${FILL_CHROME_SOFT_HEX}' || fill === '${FILL_CHROME_SOFT2_HEX}' || fill === '${FILL_CHROME_LEGACY_HEX}' || fill === '${FILL_CHROME_MID_HEX}' || fill === '${FILL_CHROME_DEEP_HEX}' || fill === '${FILL_EDIT_HEX}' || fill === '${FILL_EDIT_BLUE_HEX}' || fill === '${FILL_EDIT_PREV_HEX}' || fill === '${FILL_HOVER_HINT_HEX}' || fill === '${FILL_HOVER_PREV_HEX}' || fill === '${FILL_HOVER_LEGACY_HEX}' || fill === 'rgb(239, 246, 255)' || fill === 'rgba(239, 246, 255, 1)' || fill === 'rgb(245, 249, 255)' || fill === 'rgba(245, 249, 255, 1)' || fill === 'rgb(219, 234, 254)' || fill === 'rgba(219, 234, 254, 1)' || fill === 'rgb(248, 249, 250)' || fill === 'rgba(248, 249, 250, 1)' || fill === 'rgb(252, 252, 253)' || fill === 'rgba(252, 252, 253, 1)' || fill === 'rgb(247, 248, 250)' || fill === 'rgba(247, 248, 250, 1)' || fill === 'rgb(245, 246, 248)' || fill === 'rgba(245, 246, 248, 1)' || fill === 'rgb(250, 251, 252)' || fill === 'rgba(250, 251, 252, 1)' || fill === 'rgb(240, 243, 247)' || fill === 'rgba(240, 243, 247, 1)' || fill === 'rgb(240, 242, 245)' || fill === 'rgba(240, 242, 245, 1)' || fill === 'rgb(230, 237, 246)' || fill === 'rgba(230, 237, 246, 1)' || fill === 'rgb(228, 230, 234)' || fill === 'rgba(228, 230, 234, 1)' || fill === 'rgb(238, 240, 243)' || fill === 'rgba(238, 240, 243, 1)' || fill === 'rgb(212, 215, 222)' || fill === 'rgba(212, 215, 222, 1)' || fill === 'rgb(226, 237, 250)' || fill === 'rgba(226, 237, 250, 1)' || fill === 'rgb(126, 184, 247)' || fill === 'rgba(126, 184, 247, 1)' || fill === 'rgb(183, 214, 252)' || fill === 'rgba(183, 214, 252, 1)' || fill === 'rgb(191, 219, 254)' || fill === 'rgba(191, 219, 254, 1)' || fill === 'rgb(158, 202, 248)' || fill === 'rgba(158, 202, 248, 1)' || fill === 'rgb(165, 200, 252)' || fill === 'rgba(165, 200, 252, 1)' || fill === 'rgb(147, 197, 253)' || fill === 'rgba(147, 197, 253, 1)' || fill === 'rgb(96, 165, 250)' || fill === 'rgba(96, 165, 250, 1)' || fill === 'rgb(59, 130, 246)' || fill === 'rgba(59, 130, 246, 1)' || fill === 'rgb(224, 236, 248)' || fill === 'rgba(224, 236, 248, 1)' || fill === 'rgb(236, 242, 250)' || fill === 'rgba(236, 242, 250, 1)' || fill === 'rgb(197, 220, 240)' || fill === 'rgba(197, 220, 240, 1)' || fill === 'rgb(212, 230, 244)' || fill === 'rgba(212, 230, 244, 1)' || fill === 'rgb(240, 248, 255)' || fill === 'rgba(240, 248, 255, 1)' || fill === 'aliceblue')`;

/**
 * 纸质填空：idle 空槽/已填淡蓝底；悬停与编辑无底色（transparent）；
 * 竖线在 editing 或 hover 时画，且只在整段槽的第一个/最后一个内容字（不要每行两端都立柱）。
 * 禁止再在 PREFIX/POSTFIX 上描一遍（会叠成两条）。
 */
const FILL_PAINT_TRI_STATE =
  'const editId = typeof resolveEmrFillEditingControlId === "function" ? resolveEmrFillEditingControlId(this) : "";\n' +
  '      const hoverId = this._emrHoverControlId;\n' +
  '      const isActive = n.controlId === editId || n.controlId === hoverId;\n' +
  '      const isPh = n.controlComponent === k.PLACEHOLDER || n.controlComponent === "placeholder";\n' +
  `      paint = isActive ? '${FILL_EDIT_HEX}' : (isPh ? '${FILL_CHROME_HEX}' : '${FILL_FILLED_HEX}'); /*__EMR_FILL_ACTIVE_NONE__*/\n` +
  '      const edgeId = (editId && n.controlId === editId) ? editId : ((hoverId && n.controlId === hoverId) ? hoverId : ""); /*__EMR_FILL_HOVER_EDGE__*/\n' +
  '      if (edgeId) {/*__EMR_FILL_EDGE_ENDS__*/\n' +
  '        const elList = this.getElementList && this.getElementList();\n' +
  '        const elIdx = s.startIndex + t;\n' +
  '        let isFirst = true, isLast = true;\n' +
  '        if (elList && elIdx >= 0) {\n' +
  '          for (let p = elIdx - 1; p >= 0; p--) {\n' +
  '            const pe = elList[p];\n' +
  '            if (!pe || pe.controlId !== edgeId) break;\n' +
  '            if (pe.controlComponent === k.PLACEHOLDER || pe.controlComponent === k.VALUE) { isFirst = false; break; }\n' +
  '            if (pe.controlComponent === k.PREFIX || pe.controlComponent === k.PRE_TEXT) break;\n' +
  '          }\n' +
  '          for (let p = elIdx + 1; p < elList.length; p++) {\n' +
  '            const ne = elList[p];\n' +
  '            if (!ne || ne.controlId !== edgeId) break;\n' +
  '            if (ne.controlComponent === k.PLACEHOLDER || ne.controlComponent === k.VALUE) { isLast = false; break; }\n' +
  '            if (ne.controlComponent === k.POSTFIX || ne.controlComponent === k.POST_TEXT) break;\n' +
  '          }\n' +
  '        }\n' +
  '        if (isFirst) this.highlight._emrDrawEdgeLeft = true;\n' +
  '        if (isLast) this.highlight._emrDrawEdgeRight = true;\n' +
  '      }';

// 控件纸质填空：idle 空/已填；悬停/编辑无底；打印去底。
// 槽底必须贴字形（baseline=d+ascent），不能用行距公式的 d+a-o。
// 填写槽 PREFIX/POSTFIX 已有 4px，必须进框，右竖线才在后缀外侧，槽内末光标才看起来还在格子里。
// 单选等仍零宽的前后缀不进框。
const REPLACEMENT = `{
  const fill = String(u || '').trim().toLowerCase();
  const ctrlChrome = n.control && n.control.highlight ? String(n.control.highlight).trim().toLowerCase() : '';
  const fillType = n.control && n.control.type;
  const isFillType = fillType === O.TEXT || fillType === O.NUMBER || fillType === O.DATE || fillType === 'text' || fillType === 'number' || fillType === 'date';
  const isFillChrome = ${FILL_CHROME_COLOR_CHECK};
  const isChromeColor = isFillChrome || (!!ctrlChrome && fill === ctrlChrome) || (!!isFillType && !!fill && !!n.controlId);
  const isFillBoundary = n.controlComponent === k.PREFIX || n.controlComponent === k.POSTFIX || n.controlComponent === k.PRE_TEXT || n.controlComponent === k.POST_TEXT;
  if (this.isPrintMode() && !!n.controlId && isChromeColor) {
    // 打印不画填写槽底
  } else if (!(isChromeColor && n.controlId && isFillBoundary && !isFillType)) {/*__EMR_FILL_PAD_IN_BOX_V6__*/
    let paint = u;
    let hx = i - f;
    let hy = d + a - o;
    let hw = n.metrics.width + f;
    let hh = c - 2 * a + 2 * o;
    if (isChromeColor && n.controlId && !this.isPrintMode()) {
      ${FILL_PAINT_TRI_STATE}
      const posMeta = s.fragmentPosition || r[s.startIndex + t];
      const boxAscent = n.metrics.boundingBoxAscent || 0;
      const boxDescent = n.metrics.boundingBoxDescent || 0;
      const posAscent = posMeta && posMeta.ascent != null ? posMeta.ascent : boxAscent;
      hy = d + posAscent - boxAscent;
      hh = boxAscent + boxDescent || n.metrics.height || hh;
      const pageNo = posMeta && posMeta.pageNo != null ? posMeta.pageNo : 0;
      if (typeof pushEmrFillHitRect === "function") pushEmrFillHitRect(this, n.controlId, hx, hy, hw, hh, pageNo);
      else {
        if (!this._emrFillHitRects) this._emrFillHitRects = [];
        this._emrFillHitRects.push({ id: n.controlId, x: hx, y: hy, w: Math.max(hw, 1), h: Math.max(hh, 1), pageNo: pageNo });
      }
    }
    this.highlight.recordFillInfo(e, hx, hy, hw, hh, paint);
  }
}`;

/**
 * 填写类：竖线仅 hover/edit 画。
 * 五档口径（与 emr-fill-slot-edge.ts 同步）：槽外左 / 槽内起 / 槽内 / 槽内末 / 槽外右。
 * PREFIX/POSTFIX 各占 4px（打印仍 0）；禁止给 VALUE 加宽、禁止改 recordFillInfo、禁止 idle 竖线。
 * 库 minWidth 会在 POSTFIX 后塞空位，填写槽跳过。
 * resolveEmrFillEditingControlId：PLACEHOLDER/VALUE 都算编辑（含槽内末）。
 * skipEmrFillBoundary：只合并连续前后缀，一次方向键一档，不把末字当成已出槽。
 * hitEmrFillControl / pushEmrFillHitRect / restoreEmrCursorAfterHover：悬停命中与补光标。
 */
const FILL_SLOT_CURSOR_GAP = 2;
const FILL_SLOT_CLICK_CORRIDOR = 6;
const FILL_SLOT_BOUNDARY_GAP = 4;

const FILL_SLOT_EDGE_FNS = `
function isEmrFillPrefixComp(c) { return c === k.PREFIX || c === k.PRE_TEXT || c === "prefix" || c === "pre_text"; }
function isEmrFillPostfixComp(c) { return c === k.POSTFIX || c === k.POST_TEXT || c === "postfix" || c === "post_text"; }
function isEmrFillContentComp(c) { return c === k.PLACEHOLDER || c === k.VALUE || c === "placeholder" || c === "value"; }
function findEmrFillSpan(list, index) {/*__EMR_FILL_SLOT_EDGE_V6__*/
  if (!list || index == null || index < 0 || index >= list.length) return null;
  let el = list[index];
  if (!el || !el.controlId || !isEmrFillEdgeControl(el)) return null;
  let id = el.controlId, start = index, end = index;
  while (start > 0 && list[start - 1] && list[start - 1].controlId === id) start--;
  while (end < list.length - 1 && list[end + 1] && list[end + 1].controlId === id) end++;
  let prefixStart = -1, firstContent = -1, lastContent = -1, postfixStart = -1;
  for (let i = start; i <= end; i++) {
    let c = list[i] && list[i].controlComponent;
    if (isEmrFillPrefixComp(c)) { if (prefixStart < 0) prefixStart = i; }
    else if (isEmrFillContentComp(c)) { if (firstContent < 0) firstContent = i; lastContent = i; }
    else if (isEmrFillPostfixComp(c)) { if (postfixStart < 0) postfixStart = i; }
  }
  return { id: id, start: start, end: end, prefixStart: prefixStart, firstContent: firstContent, lastContent: lastContent, postfixStart: postfixStart };
}
function classifyEmrFillSlot(list, index) {
  let el = list[index], next = list[index + 1];
  if (el && el.controlId && isEmrFillEdgeControl(el)) {
    let span = findEmrFillSpan(list, index), comp = el.controlComponent;
    if (isEmrFillPrefixComp(comp)) return { stop: "innerStart", typing: "metadata", controlId: el.controlId, index: index, component: comp };
    if (isEmrFillPostfixComp(comp)) return { stop: "outsideRight", typing: "body", controlId: el.controlId, index: index, component: comp };
    if (isEmrFillContentComp(comp) && span) {
      if (index === span.lastContent) return { stop: "innerEnd", typing: "metadata", controlId: el.controlId, index: index, component: comp };
      return { stop: "inner", typing: "metadata", controlId: el.controlId, index: index, component: comp };
    }
    return { stop: "plain", typing: "body", controlId: el.controlId || "", index: index, component: comp || "" };
  }
  if (next && next.controlId && isEmrFillEdgeControl(next) && isEmrFillPrefixComp(next.controlComponent) && (!el || el.controlId !== next.controlId)) {
    return { stop: "outsideLeft", typing: "body", controlId: next.controlId, index: index, component: el && el.controlComponent || "" };
  }
  return { stop: "plain", typing: "body", controlId: "", index: index, component: el && el.controlComponent || "" };
}
function coalesceEmrFillBoundary(list, from, dir, id, kind) {
  let i = from, step = dir > 0 ? 1 : -1;
  let match = kind === "prefix" ? isEmrFillPrefixComp : isEmrFillPostfixComp;
  while (true) {
    let n = i + step;
    if (n < 0 || n >= list.length) break;
    let t = list[n];
    if (!t || t.controlId !== id || !match(t.controlComponent)) break;
    i = n;
  }
  return i;
}
function skipEmrFillBoundary(list, index, dir) {/*__EMR_FILL_SKIP_BOUNDARY_V6__*/
  if (!list || index == null || index < 0 || index >= list.length) return index;
  let el = list[index];
  if (!el || !el.controlId || !isEmrFillEdgeControl(el)) return index;
  let comp = el.controlComponent, id = el.controlId;
  if (dir > 0) {
    if (isEmrFillPrefixComp(comp)) return coalesceEmrFillBoundary(list, index, 1, id, "prefix");
    if (isEmrFillPostfixComp(comp)) return coalesceEmrFillBoundary(list, index, 1, id, "postfix");
  } else {
    if (isEmrFillPrefixComp(comp)) return coalesceEmrFillBoundary(list, index, -1, id, "prefix");
    if (isEmrFillPostfixComp(comp)) return coalesceEmrFillBoundary(list, index, -1, id, "postfix");
  }
  return index;
}
function applyEmrFillCursorOffset(draw, w) {/*__EMR_FILL_CURSOR_OFFSET_V6__*/
  try {
    if (!draw) return w;
    let range = draw.getRange && draw.getRange();
    if (!range || !range.getIsCollapsed || !range.getIsCollapsed()) return w;
    let cur = range.getRange();
    if (!cur || cur.startIndex == null || cur.startIndex < 0) return w;
    let list = draw.getElementList && draw.getElementList();
    if (!list) return w;
    let info = classifyEmrFillSlot(list, cur.startIndex);
    if (!info) return w;
    if (info.stop === "innerEnd" || info.stop === "outsideLeft") return w - ${FILL_SLOT_CURSOR_GAP};
    if (info.stop === "innerStart" || info.stop === "outsideRight") return w + ${FILL_SLOT_CURSOR_GAP};
    return w;
  } catch (_err) { return w; }
}
function snapEmrFillClickIndex(draw, pos, xy) {/*__EMR_FILL_CLICK_SNAP_V6__*/
  try {
    if (!draw || !pos || pos.isTable) return pos && (pos.isTable ? pos.tdValueIndex : pos.index);
    let idx = pos.index;
    let list = draw.getElementList && draw.getElementList();
    if (!list) return idx;
    let positions = draw.getPosition && draw.getPosition().getPositionList && draw.getPosition().getPositionList();
    let span = findEmrFillSpan(list, idx) || findEmrFillSpan(list, idx + 1) || findEmrFillSpan(list, idx - 1);
    if (!span) return idx;
    function box(i) {
      if (i == null || i < 0 || !positions || !positions[i] || !positions[i].coordinate) return null;
      let c = positions[i].coordinate;
      return { left: c.leftTop[0], right: c.rightTop[0] };
    }
    let el = list[idx];
    let near = (el && el.controlId === span.id) || idx === span.start - 1 || idx === span.end || idx === span.end + 1;
    if (!near) return idx;
    let x = xy && xy.x;
    if (x == null) return idx;
    let contentLeft = span.firstContent >= 0 ? box(span.firstContent) : null;
    let contentRight = span.lastContent >= 0 ? box(span.lastContent) : null;
    let preBox = span.prefixStart >= 0 ? box(span.prefixStart) : null;
    let postBox = span.postfixStart >= 0 ? box(span.postfixStart) : null;
    let leftFence = preBox ? preBox.left : (contentLeft ? contentLeft.left : null);
    let rightFence = postBox ? postBox.right : (contentRight ? contentRight.right : null);
    let innerStart = span.prefixStart >= 0 ? span.prefixStart : span.firstContent;
    let innerEnd = span.lastContent >= 0 ? span.lastContent : span.postfixStart;
    let outerRight = span.postfixStart >= 0 ? span.postfixStart : span.end;
    let outerLeft = Math.max(0, innerStart >= 0 ? innerStart - 1 : span.start - 1);
    if (leftFence != null && rightFence != null && x >= leftFence && x <= rightFence) {
      if (isEmrFillPrefixComp(el && el.controlComponent)) return innerStart;
      if (isEmrFillPostfixComp(el && el.controlComponent) && innerEnd >= 0) return innerEnd;
      return idx;
    }
    if (preBox && x >= preBox.left && x <= preBox.right) return innerStart;
    if (postBox && x >= postBox.left && x <= postBox.right) return outerRight;
    if (leftFence != null && x < leftFence) {
      if (x >= leftFence - ${FILL_SLOT_BOUNDARY_GAP}) return innerStart;
      if (leftFence - x <= ${FILL_SLOT_CLICK_CORRIDOR}) return outerLeft;
      return idx;
    }
    if (rightFence != null && x > rightFence) {
      if (x <= rightFence + ${FILL_SLOT_BOUNDARY_GAP}) return outerRight;
      if (x - rightFence <= ${FILL_SLOT_CLICK_CORRIDOR}) return outerRight;
      return idx;
    }
    return idx;
  } catch (_err) { return pos && pos.index; }
}
try { if (typeof window !== "undefined") window.__EMR_CLASSIFY_FILL_SLOT__ = classifyEmrFillSlot; } catch (_e) {}
`;

const RESOLVE_EDITING_ID_FN = `function resolveEmrFillEditingControlId(draw) {/*__EMR_FILL_EDITING_ID_V6__*/
  try {
    if (!draw) return "";
    let range = draw.getRange && draw.getRange();
    if (!range || !range.getIsCollapsed || !range.getIsCollapsed()) return "";
    let cur = range.getRange();
    if (!cur || cur.startIndex == null || cur.startIndex < 0) return "";
    let list = draw.getElementList && draw.getElementList();
    if (!list || !list.length) return "";
    let idx = cur.startIndex;
    let el = list[idx];
    if (!el || !el.controlId || !isEmrFillEdgeControl(el)) return "";
    if (!isEmrFillContentComp(el.controlComponent)) return "";
    return el.controlId || "";
  } catch (_err) {
    return "";
  }
}
`;

/** 必填槽右下角红/绿点（空=红，有值=绿；打印不画）。权威绘制在 POSTFIX，不走高亮块（高亮会在下一槽清掉 _emrReqMark）。 */
const REQUIRED_MARK_FNS = `
function emrStripZw(text) {
  return String(text || "").replace(/[\\u200B\\u200C\\u200D\\u2060\\ufeff]/g, "").trim();
}
function emrControlHasContent(el) {/*__EMR_REQUIRED_MARK_V2__*/
  let c = el && el.control;
  if (!c) return false;
  if (c.code != null && String(c.code).trim() !== "") return true;
  // 展开态：当前是 VALUE 且本字非空
  let comp = el.controlComponent;
  if (comp === "value" || (typeof k !== "undefined" && comp === k.VALUE)) {
    if (emrStripZw(el.value)) return true;
  }
  // 压缩态 / 快照：看 control.value
  let vals = c.value;
  if (!Array.isArray(vals) || !vals.length) return false;
  let text = "";
  for (let i = 0; i < vals.length; i++) {
    let item = vals[i];
    if (item && item.value != null) text += String(item.value);
  }
  return !!emrStripZw(text);
}
function drawEmrRequiredMark(draw, ctx, el, x, baselineY, scale) {/*__EMR_REQUIRED_MARK_DRAW__*/
  if (!ctx || !draw || !el || !el.control || !el.control.required || draw.isPrintMode()) return;
  let metrics = el.metrics || {};
  let ascent = metrics.boundingBoxAscent || metrics.height || 16;
  let descent = metrics.boundingBoxDescent || 2;
  let s = scale || 1;
  let size = Math.max(3.5, 4 * s);
  let y0 = baselineY - ascent;
  let h = ascent + descent || ascent;
  let px = x - size;
  let py = y0 + h - size;
  // postfix 自身无字；扫同 controlId 的 VALUE 才准
  let filled = emrControlHasContent(el);
  if (!filled && draw.getElementList) {
    try {
      let list = draw.getElementList() || [];
      let id = el.controlId;
      for (let i = 0; i < list.length; i++) {
        let item = list[i];
        if (!item || item.controlId !== id) continue;
        if (emrControlHasContent(item)) { filled = true; break; }
      }
    } catch (_err) {}
  }
  ctx.save();
  ctx.globalAlpha = 1;
  ctx.fillStyle = filled ? "#22c55e" : "#ef4444";
  ctx.fillRect(px, py, size, size);
  ctx.restore();
}
`;

/** 1.2.0 drawRow 文本落笔尾；只挂必填点，禁止再挂 drawEmrFillEdge（会与高亮竖线叠成两条） */
const FILL_REQ_MARK_DRAW =
  ': (c.left && this.textParticle.complete(), this.textParticle.record(e, c, E, D + w), (c.width || c.letterSpacing || I.test(c.value)) && this.textParticle.complete());';

const FILL_REQ_MARK_DRAW_REPLACEMENT =
  ': (c.left && this.textParticle.complete(), this.textParticle.record(e, c, E, D + w), (c.width || c.letterSpacing || I.test(c.value)) && this.textParticle.complete(), c.controlComponent === k.POSTFIX && typeof drawEmrRequiredMark === "function" && drawEmrRequiredMark(this, e, c, E, D + w, n));';

const FILL_EDGE_HELPER = `
function isEmrFillEdgeControl(el) {
  let t = el && el.control && el.control.type;
  return t === O.TEXT || t === O.NUMBER || t === O.DATE || t === "text" || t === "number" || t === "date";
}
${FILL_SLOT_EDGE_FNS}
${RESOLVE_EDITING_ID_FN}
${REQUIRED_MARK_FNS}
function pushEmrFillHitRect(draw, id, x, y, w, h, pageNo) {/*__EMR_FILL_HIT_GAP__*/
  if (!draw || !id) return;
  if (!draw._emrFillHitRects) draw._emrFillHitRects = [];
  draw.hitEmrFillControl = hitEmrFillControl;
  let nrW = Math.max(w, 1), nrH = Math.max(h, 1);
  let last = draw._emrFillHitRects[draw._emrFillHitRects.length - 1];
  let same = last && last.id === id && last.pageNo === pageNo;
  if (same && y <= last.y + last.h + 2 && y + nrH >= last.y - 2) {
    let right = Math.max(last.x + last.w, x + nrW);
    last.x = Math.min(last.x, x);
    last.y = Math.min(last.y, y);
    last.w = right - last.x;
    last.h = Math.max(last.y + last.h, y + nrH) - last.y;
    return;
  }
  if (same && y > last.y + last.h) {
    let gapMax = Math.max(36, last.h * 1.5);
    if (y <= last.y + last.h + gapMax) {
      let gx = Math.min(last.x, x);
      let gr = Math.max(last.x + last.w, x + nrW);
      draw._emrFillHitRects.push({ id: id, x: gx, y: last.y + last.h, w: Math.max(gr - gx, 1), h: y - (last.y + last.h), pageNo: pageNo });
    }
  }
  draw._emrFillHitRects.push({ id: id, x: x, y: y, w: nrW, h: nrH, pageNo: pageNo });
}
function hitEmrFillControl(draw, x, y, pageNo) {
  let list = draw && draw._emrFillHitRects;
  if (!list || !list.length) return "";
  for (let i = list.length - 1; i >= 0; i--) {
    let r = list[i];
    if (r.pageNo != null && pageNo != null && r.pageNo !== pageNo) continue;
    if (x >= r.x && x <= r.x + r.w && y >= r.y && y <= r.y + r.h) return r.id || "";
  }
  let cur = draw._emrHoverControlId || "";
  if (!cur) return "";
  let pad = 10;
  for (let i = list.length - 1; i >= 0; i--) {
    let r = list[i];
    if ((r.id || "") !== cur) continue;
    if (r.pageNo != null && pageNo != null && r.pageNo !== pageNo) continue;
    if (x >= r.x - pad && x <= r.x + r.w + pad && y >= r.y - pad && y <= r.y + r.h + pad) return cur;
  }
  return "";
}
function restoreEmrCursorAfterHover(draw) {/*__EMR_FILL_HOVER_RESTORE__*/
  try {
    if (!draw || draw.isReadonly && draw.isReadonly()) return;
    let range = draw.getRange && draw.getRange();
    if (!range || !range.getIsCollapsed || !range.getIsCollapsed()) return;
    let cur = range.getRange();
    if (!cur || cur.startIndex == null || cur.startIndex < 0) return;
    let cursor = draw.getCursor && draw.getCursor();
    cursor && cursor.drawCursor && cursor.drawCursor({ isFocus: false }); /*__EMR_FILL_HOVER_NOFOCUS__*/
  } catch (_err) {}
}
function applyEmrFillHoverFromEvent(draw, e) {/*__EMR_FILL_HOVER_APPLY__*/
  try {
    if (!draw || !e || draw.isPrintMode && draw.isPrintMode()) return;
    if (typeof hitEmrFillControl === "function") draw.hitEmrFillControl = hitEmrFillControl;
    let canvas = null;
    if (e.target && e.target.dataset && e.target.dataset.index != null && e.target.tagName === "CANVAS") canvas = e.target;
    else if (e.composedPath) {
      let path = e.composedPath();
      for (let i = 0; i < path.length; i++) {
        let node = path[i];
        if (node && node.tagName === "CANVAS" && node.dataset && node.dataset.index != null) { canvas = node; break; }
      }
    }
    if (!canvas && e.clientX != null && typeof document !== "undefined" && document.elementsFromPoint) {
      let stack = document.elementsFromPoint(e.clientX, e.clientY);
      for (let i = 0; i < stack.length; i++) {
        let node = stack[i];
        if (node && node.tagName === "CANVAS" && node.dataset && node.dataset.index != null) { canvas = node; break; }
      }
    }
    if (!canvas) return;
    let rect = canvas.getBoundingClientRect();
    let id = typeof hitEmrFillControl === "function" ? hitEmrFillControl(draw, e.clientX - rect.left, e.clientY - rect.top, Number(canvas.dataset.index)) : "";
    if ((draw._emrHoverControlId || "") === id) return;
    draw._emrHoverControlId = id;
    draw.render({ isCompute: !1, isSetCursor: !1, isSubmitHistory: !1, isLazy: !1 });
    typeof restoreEmrCursorAfterHover === "function" && restoreEmrCursorAfterHover(draw);
  } catch (_err) {}
}
`;

/** 高亮块：idle 铺底；悬停/编辑无底；竖线认 _emrDrawEdgeLeft/Right（editing 或 hover） */
const FILL_EDGE_HIGHLIGHT_RENDER =
  'render(e) {\n\t\tif (!this.fillRect.width) return;\n\t\tlet { highlightAlpha: t } = this.options, { x: n, y: r, width: i, height: a } = this.fillRect;\n\t\te.save(), e.globalAlpha = t, e.fillStyle = this.fillColor, e.fillRect(n, r, i, a), e.restore(), this.clearFillInfo();\n\t}';

/** 高亮绘制：idle 槽底 highlightAlpha；悬停/编辑 transparent 不铺底，仍可画下划线；竖线认头尾 flag */
const FILL_EDGE_HIGHLIGHT_RENDER_REPLACEMENT =
  'render(e) {/*__EMR_FILL_HOVER_EDGE_HL__*/' +
  FILL_STYLE_TAG +
  '\n\t\tif (!this.fillRect.width) return;\n\t\tlet { highlightAlpha: t } = this.options, { x: n, y: r, width: i, height: a } = this.fillRect;\n\t\tlet fillColor = String(this.fillColor || \"\").trim().toLowerCase().replace(/\\s+/g, \"\");\n\t\tlet isNone = fillColor === \"transparent\" || fillColor === \"rgba(0,0,0,0)\" || fillColor === \"#0000\" || fillColor === \"#00000000\"; /*__EMR_FILL_ACTIVE_NONE__*/\n\t\tlet isEdit = isNone || fillColor === \"' +
  FILL_EDIT_V16_HEX +
  '\" || fillColor === \"' +
  FILL_EDIT_V15_HEX +
  '\" || fillColor === \"' +
  FILL_EDIT_V14_HEX +
  '\" || fillColor === \"' +
  FILL_EDIT_V13_HEX +
  '\" || fillColor === \"' +
  FILL_EDIT_GRAY_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_EDIT_BLUE_HEX +
  '\" || fillColor === \"' +
  FILL_EDIT_PREV_HEX +
  '\" || fillColor === \"rgb(219,234,254)\" || fillColor === \"rgba(219,234,254,1)\" || fillColor === \"rgb(247,248,250)\" || fillColor === \"rgba(247,248,250,1)\" || fillColor === \"rgb(240,243,247)\" || fillColor === \"rgba(240,243,247,1)\" || fillColor === \"rgb(230,237,246)\" || fillColor === \"rgba(230,237,246,1)\" || fillColor === \"rgb(212,215,222)\" || fillColor === \"rgba(212,215,222,1)\" || fillColor === \"rgb(126,184,247)\" || fillColor === \"rgba(126,184,247,1)\" || fillColor === \"rgb(158,202,248)\" || fillColor === \"rgba(158,202,248,1)\";\n\t\tlet isChrome = isEdit || fillColor === \"' +
  FILL_HOVER_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_HOVER_LEGACY_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_PALE_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_PALE_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_DEEP_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_DEEP_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_VISIBLE_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_VISIBLE_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_V15_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_V15_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_V14_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_V14_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_V13_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_V13_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_GRAY_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_GRAY_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_BLUE_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_SOFT_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_SOFT2_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_LEGACY_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_DEEP_HEX +
  '\" || fillColor === \"rgb(240,248,255)\" || fillColor === \"rgba(240,248,255,1)\" || fillColor === \"aliceblue\" || fillColor === \"rgb(197,220,240)\" || fillColor === \"rgba(197,220,240,1)\" || fillColor === \"rgb(212,230,244)\" || fillColor === \"rgba(212,230,244,1)\" || fillColor === \"rgb(224,236,248)\" || fillColor === \"rgba(224,236,248,1)\" || fillColor === \"rgb(236,242,250)\" || fillColor === \"rgba(236,242,250,1)\" || fillColor === \"rgb(239,246,255)\" || fillColor === \"rgba(239,246,255,1)\" || fillColor === \"rgb(245,249,255)\" || fillColor === \"rgba(245,249,255,1)\" || fillColor === \"rgb(248,249,250)\" || fillColor === \"rgba(248,249,250,1)\" || fillColor === \"rgb(252,252,253)\" || fillColor === \"rgba(252,252,253,1)\" || fillColor === \"rgb(245,246,248)\" || fillColor === \"rgba(245,246,248,1)\" || fillColor === \"rgb(250,251,252)\" || fillColor === \"rgba(250,251,252,1)\" || fillColor === \"rgb(240,242,245)\" || fillColor === \"rgba(240,242,245,1)\" || fillColor === \"rgb(228,230,234)\" || fillColor === \"rgba(228,230,234,1)\" || fillColor === \"rgb(238,240,243)\" || fillColor === \"rgba(238,240,243,1)\" || fillColor === \"rgb(226,237,250)\" || fillColor === \"rgba(226,237,250,1)\" || fillColor === \"rgb(183,214,252)\" || fillColor === \"rgba(183,214,252,1)\" || fillColor === \"rgb(165,200,252)\" || fillColor === \"rgba(165,200,252,1)\" || fillColor === \"rgb(191,219,254)\" || fillColor === \"rgba(191,219,254,1)\" || fillColor === \"rgb(147,197,253)\" || fillColor === \"rgba(147,197,253,1)\" || fillColor === \"rgb(96,165,250)\" || fillColor === \"rgba(96,165,250,1)\";\n\t\tif (!isNone) { e.save(), e.globalAlpha = isChrome && !isEdit ? ' +
  FILL_IDLE_ALPHA +
  ' : t, e.fillStyle = this.fillColor, e.fillRect(n, r, i, a), e.restore(); } /*__EMR_FILL_IDLE_ALPHA__*/\n\t\tif (isChrome) {\n\t\t\tlet ruleCol = \"' +
  FILL_RULE_ACTIVE_HEX +
  '\";\n\t\t\tlet ruleW = 1;\n\t\t\tif (isNone) { ruleCol = \"' +
  FILL_RULE_ACTIVE_HEX +
  '\"; ruleW = 1; }\n\t\t\telse if (fillColor === \"' +
  FILL_CHROME_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_PALE_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_DEEP_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_VISIBLE_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_V15_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_V14_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_V13_HEX +
  '\" || fillColor === \"' +
  FILL_CHROME_GRAY_PREV_HEX +
  '\" || fillColor === \"rgb(240,248,255)\" || fillColor === \"rgba(240,248,255,1)\" || fillColor === \"aliceblue\" || fillColor === \"rgb(197,220,240)\" || fillColor === \"rgba(197,220,240,1)\" || fillColor === \"rgb(224,236,248)\" || fillColor === \"rgba(224,236,248,1)\" || fillColor === \"rgb(239,246,255)\" || fillColor === \"rgba(239,246,255,1)\" || fillColor === \"rgb(248,249,250)\" || fillColor === \"rgba(248,249,250,1)\" || fillColor === \"rgb(245,246,248)\" || fillColor === \"rgba(245,246,248,1)\" || fillColor === \"rgb(240,242,245)\" || fillColor === \"rgba(240,242,245,1)\" || fillColor === \"rgb(228,230,234)\" || fillColor === \"rgba(228,230,234,1)\") { ruleCol = \"' +
  FILL_RULE_EMPTY_HEX +
  '\"; ruleW = 1; }\n\t\t\telse if (fillColor === \"' +
  FILL_FILLED_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_PALE_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_DEEP_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_VISIBLE_PREV_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_V15_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_V14_HEX +
  '\" || fillColor === \"' +
  FILL_FILLED_GRAY_PREV_HEX +
  '\" || fillColor === \"rgb(212,230,244)\" || fillColor === \"rgba(212,230,244,1)\" || fillColor === \"rgb(236,242,250)\" || fillColor === \"rgba(236,242,250,1)\" || fillColor === \"rgb(245,249,255)\" || fillColor === \"rgba(245,249,255,1)\" || fillColor === \"rgb(252,252,253)\" || fillColor === \"rgba(252,252,253,1)\" || fillColor === \"rgb(250,251,252)\" || fillColor === \"rgba(250,251,252,1)\" || fillColor === \"rgb(238,240,243)\" || fillColor === \"rgba(238,240,243,1)\") { ruleCol = \"' +
  FILL_RULE_FILLED_HEX +
  '\"; ruleW = 1; }\n\t\t\te.save(), e.globalAlpha = 1, e.strokeStyle = ruleCol, e.lineWidth = ruleW, e.beginPath(), e.moveTo(n, r + a - ruleW / 2), e.lineTo(n + i, r + a - ruleW / 2), e.stroke(), e.restore();\n\t\t}\n\t\tif (this._emrDrawEdgeLeft || this._emrDrawEdgeRight) {\n\t\t\te.save(), e.globalAlpha = 1, e.strokeStyle = \"' +
  FILL_EDGE_HEX +
  '\", e.lineWidth = 1.15, e.beginPath();\n\t\t\tif (this._emrDrawEdgeLeft) { e.moveTo(n + 1, r), e.lineTo(n + 1, r + a); }\n\t\t\tif (this._emrDrawEdgeRight) { e.moveTo(n + i - 1, r), e.lineTo(n + i - 1, r + a); }\n\t\t\te.stroke(), e.restore();\n\t\t\tthis._emrDrawEdgeLeft = false;\n\t\t\tthis._emrDrawEdgeRight = false;\n\t\t\tthis._emrDrawEdge = false;\n\t\t}\n\t\tthis.clearFillInfo();\n\t}';

const EDITOR_EXPOSE_DRAW =
  'this.command = new ps(new qs(l)), this.macro = new rl(this.command);';

const EDITOR_EXPOSE_DRAW_REPLACEMENT =
  'this.command = new ps(new qs(l)), this.macro = new rl(this.command), this.getDraw = () => l, this.draw = l;';

/** 每页重绘前清掉该页填写槽命中框，再由 _drawHighlight 重新登记（1.2.0 _drawPage 在 resize 块之后才取 options） */
const FILL_HIT_CLEAR_PAGE =
  'let { inactiveAlpha: o, pageMode: s, header: c, footer: l, pageNumber: u, lineNumber: d, pageBorder: f } = this.options, p = this.mode === g.PRINT';

const FILL_HIT_CLEAR_PAGE_REPLACEMENT =
  '/*__EMR_FILL_HIT_CLEAR__*/\n\t\tthis._emrFillHitRects = (this._emrFillHitRects || []).filter((r) => r.pageNo !== a);\n\t\tlet { inactiveAlpha: o, pageMode: s, header: c, footer: l, pageNumber: u, lineNumber: d, pageBorder: f } = this.options, p = this.mode === g.PRINT';

/** 主 mousemove（CanvasEvent.br）入口补悬停：优先高亮命中框 */
const FILL_HOVER_BR =
  'function xi(e, t) {\n\tlet n = t.getDraw();\n\tn.getTraceParticle().handleMouseMove(e), n.getHintParticle().handleMouseMove(e);';

const FILL_HOVER_BR_REPLACEMENT = `function xi(e, t) {
	let n = t.getDraw();
	typeof applyEmrFillHoverFromEvent === "function" && applyEmrFillHoverFromEvent(n, e);
	n.getTraceParticle().handleMouseMove(e), n.getHintParticle().handleMouseMove(e);`
/**
 * 悬停只认 applyEmrFillHoverFromEvent：xi 管纸面，_mousemove 管光标代理盖住 canvas。
 * 两处调用同一闸门，禁止再复制命中逻辑。
 */
const FILL_HOVER_MOUSEMOVE =
  '\t_mousemove(e) {\n\t\tthis.eventBus.isSubscribe("mousemove") && this.eventBus.emit("mousemove", e);\n\t}';

const FILL_HOVER_MOUSEMOVE_REPLACEMENT = `
	_mousemove(e) {/*__EMR_FILL_HOVER_MOVE__*/
		typeof applyEmrFillHoverFromEvent === "function" && applyEmrFillHoverFromEvent(this.draw, e);
		this.eventBus.isSubscribe("mousemove") && this.eventBus.emit("mousemove", e);
	}`;

const FILL_HOVER_MOUSELEAVE =
  '\t_mouseleave(e) {\n\t\tthis.eventBus.isSubscribe("mouseleave") && this.eventBus.emit("mouseleave", e);\n\t}';

const FILL_HOVER_MOUSELEAVE_REPLACEMENT = `
	_mouseleave(e) {/*__EMR_FILL_HOVER_LEAVE__*/
		try {
			let draw = this.draw;
			if (draw && (draw._emrHoverControlId || "") !== "") {
				draw._emrHoverControlId = "";
				draw.render({ isCompute: !1, isSetCursor: !1, isSubmitHistory: !1, isLazy: !1 });
				typeof restoreEmrCursorAfterHover === "function" && restoreEmrCursorAfterHover(draw);
			}
		} catch (_err) {}
		this.eventBus.isSubscribe("mouseleave") && this.eventBus.emit("mouseleave", e);
	}`;

/** 填写槽点击：PREFIX=槽内起，POSTFIX=槽外右；禁止把 PREFIX 折到首字后面 */
const FILL_MOVE_CURSOR_NEEDLE =
  'if (s.controlComponent === k.VALUE) return {\n\t\t\tnewIndex: c,\n\t\t\tnewElement: s\n\t\t};\n\t\tif (s.controlComponent === k.POSTFIX) {';

const FILL_MOVE_CURSOR_REPLACEMENT =
  'if (s.controlComponent === k.VALUE) return {\n\t\t\tnewIndex: c,\n\t\t\tnewElement: s\n\t\t};\n\t\tif (typeof isEmrFillEdgeControl === "function" && isEmrFillEdgeControl(s) && s.controlId) {/*__EMR_FILL_MOVE_CURSOR_V6__*/\n\t\t\tif (s.controlComponent === k.PLACEHOLDER) return {\n\t\t\t\tnewIndex: c,\n\t\t\t\tnewElement: s\n\t\t\t};\n\t\t\tif (s.controlComponent === k.PREFIX || s.controlComponent === k.PRE_TEXT) {\n\t\t\t\tlet snap = typeof coalesceEmrFillBoundary === "function" ? coalesceEmrFillBoundary(o, c, 1, s.controlId, "prefix") : c;\n\t\t\t\treturn {\n\t\t\t\t\tnewIndex: snap,\n\t\t\t\t\tnewElement: o[snap]\n\t\t\t\t};\n\t\t\t} else if (s.controlComponent === k.POSTFIX || s.controlComponent === k.POST_TEXT) {\n\t\t\t\tlet snap = typeof coalesceEmrFillBoundary === "function" ? coalesceEmrFillBoundary(o, c, 1, s.controlId, "postfix") : c;\n\t\t\t\treturn {\n\t\t\t\t\tnewIndex: snap,\n\t\t\t\t\tnewElement: o[snap]\n\t\t\t\t};\n\t\t\t}\n\t\t}\n\t\tif (s.controlComponent === k.POSTFIX) {';

/** 槽内末 / 槽外右：只偏移光标 DOM，不改字盒 */
const FILL_CURSOR_OFFSET_NEEDLE =
  'let S = u.boundingBoxDescent < 0 ? 0 : u.boundingBoxDescent, C = d[1] + p + S - (b - y) + _, w = (l ? d[0] : f[0]) + g;';

const FILL_CURSOR_OFFSET_REPLACEMENT =
  'let S = u.boundingBoxDescent < 0 ? 0 : u.boundingBoxDescent, C = d[1] + p + S - (b - y) + _, w = (l ? d[0] : f[0]) + g;\n\t\tif (typeof applyEmrFillCursorOffset === "function") w = applyEmrFillCursorOffset(this.draw, w); /*__EMR_FILL_CURSOR_OFFSET_V6__*/';

/** 点击竖线走廊：先保住纸面坐标（后面 index 会把形参 e 盖掉） */
/** 只给 PREFIX/POSTFIX 4px；填写槽不走库 minWidth 空位 */
const FILL_BOUNDARY_GAP_NEEDLE =
  'if (G.control?.minWidth && !G.isControlMinWidthPlaceholder && !t.getTraceParticle().isTraceHidden(G) && (G.controlComponent && (le += D.width), G.controlComponent === k.POSTFIX)) {';

const FILL_BOUNDARY_GAP_REPLACEMENT =
  'if (!t.isPrintMode() && typeof isEmrFillEdgeControl === "function" && isEmrFillEdgeControl(G) && (G.controlComponent === k.PREFIX || G.controlComponent === k.POSTFIX || G.controlComponent === k.PRE_TEXT || G.controlComponent === k.POST_TEXT)) {/*__EMR_FILL_BOUNDARY_GAP_V6__*/ let gap = ' +
  FILL_SLOT_BOUNDARY_GAP +
  ' * h; if (D.width < gap) { D.width = gap; G.metrics.width = gap; } }\n\t\t\tif (G.control?.minWidth && !G.isControlMinWidthPlaceholder && !(typeof isEmrFillEdgeControl === "function" && isEmrFillEdgeControl(G)) && !t.getTraceParticle().isTraceHidden(G) && (G.controlComponent && (le += D.width), G.controlComponent === k.POSTFIX)) {';

const FILL_CLICK_XY_NEEDLE = 'adjustPositionContext(e) {\n\t\tlet t = this.getPositionByXY(e);';

const FILL_CLICK_XY_REPLACEMENT =
  'adjustPositionContext(e) {/*__EMR_FILL_CLICK_SNAP_V6__*/\n\t\tlet emrFillClickXY = e;\n\t\tlet t = this.getPositionByXY(e);';

const FILL_CLICK_SNAP_NEEDLE =
  'let { index: e, isTable: n, trIndex: r, tdIndex: i, tdValueIndex: a } = t, { newIndex: o } = this.draw.getControl().moveCursor({\n\t\t\t\tindex: e,\n\t\t\t\tisTable: n,\n\t\t\t\ttrIndex: r,\n\t\t\t\ttdIndex: i,\n\t\t\t\ttdValueIndex: a\n\t\t\t});\n\t\t\tn ? t.tdValueIndex = o : t.index = o;';

const FILL_CLICK_SNAP_REPLACEMENT =
  'let { index: e, isTable: n, trIndex: r, tdIndex: i, tdValueIndex: a } = t, { newIndex: o } = this.draw.getControl().moveCursor({\n\t\t\t\tindex: e,\n\t\t\t\tisTable: n,\n\t\t\t\ttrIndex: r,\n\t\t\t\ttdIndex: i,\n\t\t\t\ttdValueIndex: a\n\t\t\t});\n\t\t\tn ? t.tdValueIndex = o : t.index = o;\n\t\t\tif (typeof snapEmrFillClickIndex === "function") { o = snapEmrFillClickIndex(this.draw, t, emrFillClickXY); n ? t.tdValueIndex = o : t.index = o; }';

/** 左键：折叠光标落到填写槽 postfix/prefix 时跳进/跳出内容 */
const FILL_ARROW_LEFT_NEEDLE =
  '_ = Jn(b, _, i.BEFORE, (e) => y.isTraceHidden(e)), v = Jn(b, v, i.BEFORE, (e) => y.isTraceHidden(e)), c.setRange(_, v);';

const FILL_ARROW_LEFT_REPLACEMENT =
  '_ = Jn(b, _, i.BEFORE, (e) => y.isTraceHidden(e)), v = Jn(b, v, i.BEFORE, (e) => y.isTraceHidden(e));\n\tif (!e.shiftKey && _ === v && typeof skipEmrFillBoundary === "function") {/*__EMR_FILL_ARROW_LEFT__*/ let snap = skipEmrFillBoundary(b, _, -1); _ = snap; v = snap; }\n\tc.setRange(_, v);';

/** 右键：对称跳过填写槽零宽边界 */
const FILL_ARROW_RIGHT_NEEDLE =
  'v = Jn(S, v, i.AFTER, (e) => x.isTraceHidden(e)), y = Jn(S, y, i.AFTER, (e) => x.isTraceHidden(e)), l.setRange(v, y);';

const FILL_ARROW_RIGHT_REPLACEMENT =
  'v = Jn(S, v, i.AFTER, (e) => x.isTraceHidden(e)), y = Jn(S, y, i.AFTER, (e) => x.isTraceHidden(e));\n\tif (!e.shiftKey && v === y && typeof skipEmrFillBoundary === "function") {/*__EMR_FILL_ARROW_RIGHT__*/ let snap = skipEmrFillBoundary(S, v, 1); v = snap; y = snap; }\n\tl.setRange(v, y);';

/**
 * FILL 冷启直打现行（V17）：idle Word 填空 #f0f8ff α1；悬停/编辑无底、头尾竖线；改色后须冷启 Vite。
 * 改补丁后须冷启或依赖 watcher invalidate；半打旧模块请重启 Vite。
 */
function patchFillControlHoverEdge(code: string): string {
  let next = code;
  if (
    !next.includes('function hitEmrFillControl(') &&
    (next.includes('//#region src/editor/core/draw/control/checkbox/CheckboxControl.ts') ||
      next.includes('// src/editor/core/draw/control/checkbox/CheckboxControl.ts'))
  ) {
    const checkboxRegion = next.includes(
      '//#region src/editor/core/draw/control/checkbox/CheckboxControl.ts',
    )
      ? '//#region src/editor/core/draw/control/checkbox/CheckboxControl.ts'
      : '// src/editor/core/draw/control/checkbox/CheckboxControl.ts';
    next = next.replace(checkboxRegion, `${checkboxRegion}\n${FILL_EDGE_HELPER}`);
  }
  // 已注入过 helper 的模块：补行缝命中（同族，禁止另起一套）
  if (
    next.includes('function hitEmrFillControl(') &&
    !next.includes('/*__EMR_FILL_HIT_GAP__*/')
  ) {
    next = next.replace(
      'function hitEmrFillControl(draw, x, y, pageNo) {\n  let list = draw && draw._emrFillHitRects;\n  if (!list || !list.length) return "";\n  for (let i = list.length - 1; i >= 0; i--) {\n    let r = list[i];\n    if (r.pageNo != null && pageNo != null && r.pageNo !== pageNo) continue;\n    if (x >= r.x && x <= r.x + r.w && y >= r.y && y <= r.y + r.h) return r.id || "";\n  }\n  return "";\n}',
      `function pushEmrFillHitRect(draw, id, x, y, w, h, pageNo) {/*__EMR_FILL_HIT_GAP__*/
  if (!draw || !id) return;
  if (!draw._emrFillHitRects) draw._emrFillHitRects = [];
  draw.hitEmrFillControl = hitEmrFillControl;
  let nrW = Math.max(w, 1), nrH = Math.max(h, 1);
  let last = draw._emrFillHitRects[draw._emrFillHitRects.length - 1];
  let same = last && last.id === id && last.pageNo === pageNo;
  if (same && y <= last.y + last.h + 2 && y + nrH >= last.y - 2) {
    let right = Math.max(last.x + last.w, x + nrW);
    last.x = Math.min(last.x, x);
    last.y = Math.min(last.y, y);
    last.w = right - last.x;
    last.h = Math.max(last.y + last.h, y + nrH) - last.y;
    return;
  }
  if (same && y > last.y + last.h) {
    let gapMax = Math.max(36, last.h * 1.5);
    if (y <= last.y + last.h + gapMax) {
      let gx = Math.min(last.x, x);
      let gr = Math.max(last.x + last.w, x + nrW);
      draw._emrFillHitRects.push({ id: id, x: gx, y: last.y + last.h, w: Math.max(gr - gx, 1), h: y - (last.y + last.h), pageNo: pageNo });
    }
  }
  draw._emrFillHitRects.push({ id: id, x: x, y: y, w: nrW, h: nrH, pageNo: pageNo });
}
function hitEmrFillControl(draw, x, y, pageNo) {
  let list = draw && draw._emrFillHitRects;
  if (!list || !list.length) return "";
  for (let i = list.length - 1; i >= 0; i--) {
    let r = list[i];
    if (r.pageNo != null && pageNo != null && r.pageNo !== pageNo) continue;
    if (x >= r.x && x <= r.x + r.w && y >= r.y && y <= r.y + r.h) return r.id || "";
  }
  let cur = draw._emrHoverControlId || "";
  if (!cur) return "";
  let pad = 10;
  for (let i = list.length - 1; i >= 0; i--) {
    let r = list[i];
    if ((r.id || "") !== cur) continue;
    if (r.pageNo != null && pageNo != null && r.pageNo !== pageNo) continue;
    if (x >= r.x - pad && x <= r.x + r.w + pad && y >= r.y - pad && y <= r.y + r.h + pad) return cur;
  }
  return "";
}`,
    );
    next = next.replace(
      'if (!this._emrFillHitRects) this._emrFillHitRects = [];\n      this._emrFillHitRects.push({ id: n.controlId, x: hx, y: hy, w: Math.max(hw, 1), h: Math.max(hh, 1), pageNo: pageNo });',
      'if (typeof pushEmrFillHitRect === "function") pushEmrFillHitRect(this, n.controlId, hx, hy, hw, hh, pageNo);\n      else {\n        if (!this._emrFillHitRects) this._emrFillHitRects = [];\n        this._emrFillHitRects.push({ id: n.controlId, x: hx, y: hy, w: Math.max(hw, 1), h: Math.max(hh, 1), pageNo: pageNo });\n      }',
    );
  }
  // 已注入过 helper 的模块：把悬停补光标改成不抢滚动（同族，禁止另起一套）
  if (
    next.includes('/*__EMR_FILL_HOVER_RESTORE__*/') &&
    !next.includes('/*__EMR_FILL_HOVER_NOFOCUS__*/')
  ) {
    next = next.replace(
      'cursor && cursor.drawCursor && cursor.drawCursor();',
      'cursor && cursor.drawCursor && cursor.drawCursor({ isFocus: false }); /*__EMR_FILL_HOVER_NOFOCUS__*/',
    );
  }
  // 必填红/绿点：只挂 POSTFIX，勿恢复 drawEmrFillEdge
  if (
    next.includes(FILL_REQ_MARK_DRAW) &&
    next.includes('function drawEmrRequiredMark(') &&
    !next.includes('drawEmrRequiredMark(this, e, c, E, D + w, n)')
  ) {
    next = next.replace(FILL_REQ_MARK_DRAW, FILL_REQ_MARK_DRAW_REPLACEMENT);
  }
  if (
    next.includes(FILL_EDGE_HIGHLIGHT_RENDER) &&
    !next.includes('/*__EMR_FILL_HOVER_EDGE_HL__*/')
  ) {
    next = next.replace(FILL_EDGE_HIGHLIGHT_RENDER, FILL_EDGE_HIGHLIGHT_RENDER_REPLACEMENT);
  }
  // v12～v16→v17：悬停/编辑无底色（transparent）；idle 仍淡蓝
  if (
    (next.includes('/*__EMR_FILL_STYLE_V12__*/') ||
      next.includes('/*__EMR_FILL_STYLE_V13__*/') ||
      next.includes('/*__EMR_FILL_STYLE_V14__*/') ||
      next.includes('/*__EMR_FILL_STYLE_V15__*/') ||
      next.includes('/*__EMR_FILL_STYLE_V16__*/')) &&
    !next.includes('/*__EMR_FILL_STYLE_V17__*/')
  ) {
    next = next.replace(
      /paint = isActive \? '(?:#[0-9a-fA-F]{6}|transparent)' : \(isPh \? '#[0-9a-fA-F]{6}' : '#[0-9a-fA-F]{6}'\);/,
      `paint = isActive ? '${FILL_EDIT_HEX}' : (isPh ? '${FILL_CHROME_HEX}' : '${FILL_FILLED_HEX}'); /*__EMR_FILL_ACTIVE_NONE__*/`,
    );
    next = next.replace(
      'e.globalAlpha = isChrome ? 1 : t, e.fillStyle = this.fillColor, e.fillRect(n, r, i, a), e.restore();',
      'if (!isNone) { e.save(), e.globalAlpha = t, e.fillStyle = this.fillColor, e.fillRect(n, r, i, a), e.restore(); } /*__EMR_FILL_BG_ALPHA__*/',
    );
    next = next.replace(
      'e.globalAlpha = t, e.fillStyle = this.fillColor, e.fillRect(n, r, i, a), e.restore(); /*__EMR_FILL_BG_ALPHA__*/',
      'if (!isNone) { e.save(), e.globalAlpha = t, e.fillStyle = this.fillColor, e.fillRect(n, r, i, a), e.restore(); } /*__EMR_FILL_BG_ALPHA__*/',
    );
    if (!next.includes('/*__EMR_FILL_ACTIVE_NONE__*/') && next.includes('/*__EMR_FILL_HOVER_EDGE_HL__*/')) {
      next = next.replace(
        'let fillColor = String(this.fillColor || "").trim().toLowerCase().replace(/\\s+/g, "");',
        'let fillColor = String(this.fillColor || "").trim().toLowerCase().replace(/\\s+/g, "");\n\t\tlet isNone = fillColor === "transparent" || fillColor === "rgba(0,0,0,0)" || fillColor === "#0000" || fillColor === "#00000000"; /*__EMR_FILL_ACTIVE_NONE__*/',
      );
    }
    next = next.replace(/let ruleCol = "#[0-9a-fA-F]{6}"/, `let ruleCol = "${FILL_RULE_ACTIVE_HEX}"`);
    next = next.replace(
      /e\.strokeStyle = "#[0-9a-fA-F]{6}", e\.lineWidth = 0\.75/,
      `e.strokeStyle = "${FILL_EDGE_HEX}", e.lineWidth = 1.15`,
    );
    next = next
      .replace('/*__EMR_FILL_STYLE_V12__*/', FILL_STYLE_TAG)
      .replace('/*__EMR_FILL_STYLE_V13__*/', FILL_STYLE_TAG)
      .replace('/*__EMR_FILL_STYLE_V14__*/', FILL_STYLE_TAG)
      .replace('/*__EMR_FILL_STYLE_V15__*/', FILL_STYLE_TAG)
      .replace('/*__EMR_FILL_STYLE_V16__*/', FILL_STYLE_TAG);
  }
  // 已打 V17：竖线从「每行两端」收成整段头尾，下划线减淡、编辑竖线加深
  if (
    next.includes('/*__EMR_FILL_HOVER_EDGE_HL__*/') &&
    !next.includes('/*__EMR_FILL_EDGE_ENDS__*/')
  ) {
    next = next.replace(
      'if (editId && n.controlId === editId) this.highlight._emrDrawEdge = true;',
      FILL_PAINT_TRI_STATE.slice(FILL_PAINT_TRI_STATE.indexOf('const edgeId')),
    );
    next = next.replace(
      'if (this._emrDrawEdge) {\n\t\t\te.save(), e.globalAlpha = 1, e.strokeStyle = "#93c5fd", e.lineWidth = 0.75, e.beginPath(), e.moveTo(n, r), e.lineTo(n, r + a), e.moveTo(n + i, r), e.lineTo(n + i, r + a), e.stroke(), e.restore();\n\t\t\tthis._emrDrawEdge = false;\n\t\t}',
      'if (this._emrDrawEdgeLeft || this._emrDrawEdgeRight) {\n\t\t\te.save(), e.globalAlpha = 1, e.strokeStyle = "' +
        FILL_EDGE_HEX +
        '", e.lineWidth = 1.15, e.beginPath();\n\t\t\tif (this._emrDrawEdgeLeft) { e.moveTo(n + 1, r), e.lineTo(n + 1, r + a); }\n\t\t\tif (this._emrDrawEdgeRight) { e.moveTo(n + i - 1, r), e.lineTo(n + i - 1, r + a); }\n\t\t\te.stroke(), e.restore();\n\t\t\tthis._emrDrawEdgeLeft = false;\n\t\t\tthis._emrDrawEdgeRight = false;\n\t\t\tthis._emrDrawEdge = false;\n\t\t}',
    );
    next = next.replace(/let ruleW = 1\.25;/g, 'let ruleW = 1;');
    next = next.replace(/ruleW = 1\.25;/g, 'ruleW = 1;');
    next = next.replace(
      'if (isNone) { ruleCol = "#60a5fa"; ruleW = 1; }',
      `if (isNone) { ruleCol = "${FILL_RULE_ACTIVE_HEX}"; ruleW = 1; }`,
    );
    next = next.replace(`let ruleCol = "#60a5fa"`, `let ruleCol = "${FILL_RULE_ACTIVE_HEX}"`);
    next = next.replace(
      `{ ruleCol = "#93c5fd"; ruleW = 1; }`,
      `{ ruleCol = "${FILL_RULE_EMPTY_HEX}"; ruleW = 1; }`,
    );
    next = next.replace(
      `{ ruleCol = "#bfdbfe"; ruleW = 1; }`,
      `{ ruleCol = "${FILL_RULE_FILLED_HEX}"; ruleW = 1; }`,
    );
  }
  // 已打 EDGE_ENDS：悬停也画整段头尾竖线
  if (
    next.includes('/*__EMR_FILL_EDGE_ENDS__*/') &&
    !next.includes('/*__EMR_FILL_HOVER_EDGE__*/')
  ) {
    next = next.replace(
      'if (editId && n.controlId === editId) {/*__EMR_FILL_EDGE_ENDS__*/',
      'const edgeId = (editId && n.controlId === editId) ? editId : ((hoverId && n.controlId === hoverId) ? hoverId : ""); /*__EMR_FILL_HOVER_EDGE__*/\n      if (edgeId) {/*__EMR_FILL_EDGE_ENDS__*/',
    );
    next = next.replace(
      'if (!pe || pe.controlId !== editId) break;',
      'if (!pe || pe.controlId !== edgeId) break;',
    );
    next = next.replace(
      'if (!ne || ne.controlId !== editId) break;',
      'if (!ne || ne.controlId !== edgeId) break;',
    );
  }
  if (next.includes('/*__EMR_FILL_STYLE_V17__*/')) {
    next = next.replace(
      `isPh ? '${FILL_CHROME_DEEP_PREV_HEX}' : '${FILL_FILLED_DEEP_PREV_HEX}'`,
      `isPh ? '${FILL_CHROME_HEX}' : '${FILL_FILLED_HEX}'`,
    );
    next = next.replace(
      `isPh ? '${FILL_CHROME_PALE_PREV_HEX}' : '${FILL_FILLED_PALE_PREV_HEX}'`,
      `isPh ? '${FILL_CHROME_HEX}' : '${FILL_FILLED_HEX}'`,
    );
    next = next.replace(
      `isPh ? '${FILL_CHROME_VISIBLE_PREV_HEX}' : '${FILL_FILLED_VISIBLE_PREV_HEX}'`,
      `isPh ? '${FILL_CHROME_HEX}' : '${FILL_FILLED_HEX}'`,
    );
    if (!next.includes('/*__EMR_FILL_IDLE_ALPHA__*/')) {
      next = next.replace(
        'if (!isNone) { e.save(), e.globalAlpha = t, e.fillStyle = this.fillColor, e.fillRect(n, r, i, a), e.restore(); } /*__EMR_FILL_BG_ALPHA__*/',
        `if (!isNone) { e.save(), e.globalAlpha = isChrome && !isEdit ? ${FILL_IDLE_ALPHA} : t, e.fillStyle = this.fillColor, e.fillRect(n, r, i, a), e.restore(); } /*__EMR_FILL_IDLE_ALPHA__*/`,
      );
    }
    next = next.replace(
      'isChrome && !isEdit ? 0.7 : t',
      `isChrome && !isEdit ? ${FILL_IDLE_ALPHA} : t`,
    );
  }
  if (next.includes(EDITOR_EXPOSE_DRAW) && !next.includes('this.getDraw = () => l')) {
    next = next.replace(EDITOR_EXPOSE_DRAW, EDITOR_EXPOSE_DRAW_REPLACEMENT);
  }
  if (
    next.includes(FILL_HIT_CLEAR_PAGE) &&
    !next.includes('/*__EMR_FILL_HIT_CLEAR__*/')
  ) {
    next = next.replace(FILL_HIT_CLEAR_PAGE, FILL_HIT_CLEAR_PAGE_REPLACEMENT);
  }
  if (
    next.includes(FILL_HOVER_BR) &&
    !next.includes('applyEmrFillHoverFromEvent(n, e)')
  ) {
    next = next.replace(FILL_HOVER_BR, FILL_HOVER_BR_REPLACEMENT);
  }
  if (
    next.includes(FILL_HOVER_MOUSEMOVE) &&
    !next.includes('/*__EMR_FILL_HOVER_MOVE__*/')
  ) {
    next = next.replace(FILL_HOVER_MOUSEMOVE, FILL_HOVER_MOUSEMOVE_REPLACEMENT);
  }
  if (
    next.includes(FILL_HOVER_MOUSELEAVE) &&
    next.includes('/*__EMR_FILL_HOVER_MOVE__*/') &&
    !next.includes('/*__EMR_FILL_HOVER_LEAVE__*/')
  ) {
    next = next.replace(FILL_HOVER_MOUSELEAVE, FILL_HOVER_MOUSELEAVE_REPLACEMENT);
  }
  if (
    next.includes('function isEmrFillEdgeControl(') &&
    !next.includes('/*__EMR_FILL_SLOT_EDGE_V6__*/')
  ) {
    if (next.includes('/*__EMR_FILL_SLOT_EDGE_V5__*/')) {
      const fromSpan = FILL_SLOT_EDGE_FNS.slice(
        FILL_SLOT_EDGE_FNS.indexOf('function findEmrFillSpan'),
      ).replace(/^\s+|\s+$/g, '');
      next = next.replace(
        /function findEmrFillSpan\(list, index\) \{\/\*__EMR_FILL_SLOT_EDGE_V5__\*\/[\s\S]*?window\.__EMR_CLASSIFY_FILL_SLOT__ = classifyEmrFillSlot; \} catch \(_e\) \{\}/,
        fromSpan,
      );
    } else {
      next = next.replace(
        'function isEmrFillEdgeControl(el) {\n  let t = el && el.control && el.control.type;\n  return t === O.TEXT || t === O.NUMBER || t === O.DATE || t === "text" || t === "number" || t === "date";\n}\n',
        `function isEmrFillEdgeControl(el) {\n  let t = el && el.control && el.control.type;\n  return t === O.TEXT || t === O.NUMBER || t === O.DATE || t === "text" || t === "number" || t === "date";\n}\n${FILL_SLOT_EDGE_FNS}`,
      );
    }
  }
  if (
    (next.includes('/*__EMR_FILL_EDITING_ID_V2__*/') ||
      next.includes('/*__EMR_FILL_EDITING_ID_V5__*/')) &&
    !next.includes('/*__EMR_FILL_EDITING_ID_V6__*/')
  ) {
    next = next.replace(
      /function resolveEmrFillEditingControlId\(draw\) \{\/\*__EMR_FILL_EDITING_ID_V[25]__\*\/[\s\S]*?\n\}\n/,
      RESOLVE_EDITING_ID_FN,
    );
  }
  if (next.includes('/*__EMR_FILL_SKIP_BOUNDARY_V3__*/')) {
    next = next.replace(
      'function skipEmrFillBoundary(list, index, dir) {/*__EMR_FILL_SKIP_BOUNDARY_V3__*/',
      'function skipEmrFillBoundaryLegacyV3(list, index, dir) {/*__EMR_FILL_SKIP_BOUNDARY_V3_DEAD__*/',
    );
  }
  if (
    next.includes(FILL_MOVE_CURSOR_NEEDLE) &&
    !next.includes('/*__EMR_FILL_MOVE_CURSOR_V6__*/') &&
    !next.includes('/*__EMR_FILL_MOVE_CURSOR_V2__*/')
  ) {
    next = next.replace(FILL_MOVE_CURSOR_NEEDLE, FILL_MOVE_CURSOR_REPLACEMENT);
  }
  if (
    next.includes('/*__EMR_FILL_MOVE_CURSOR_V2__*/') &&
    !next.includes('/*__EMR_FILL_MOVE_CURSOR_V6__*/')
  ) {
    next = next.replace(
      /if \(typeof isEmrFillEdgeControl === "function" && isEmrFillEdgeControl\(s\) && s\.controlId\) \{\/\*__EMR_FILL_MOVE_CURSOR_V2__\*\/[\s\S]*?\n\t\t\}\n\t\tif \(s\.controlComponent === k\.POSTFIX\) \{/,
      FILL_MOVE_CURSOR_REPLACEMENT.replace(
        'if (s.controlComponent === k.VALUE) return {\n\t\t\tnewIndex: c,\n\t\t\tnewElement: s\n\t\t};\n\t\t',
        '',
      ),
    );
  }
  if (
    next.includes(FILL_CURSOR_OFFSET_NEEDLE) &&
    !next.includes('/*__EMR_FILL_CURSOR_OFFSET_V6__*/')
  ) {
    next = next.replace(FILL_CURSOR_OFFSET_NEEDLE, FILL_CURSOR_OFFSET_REPLACEMENT);
  }
  if (
    next.includes('/*__EMR_FILL_CURSOR_OFFSET_V5__*/') &&
    !next.includes('/*__EMR_FILL_CURSOR_OFFSET_V6__*/')
  ) {
    next = next.replace('/*__EMR_FILL_CURSOR_OFFSET_V5__*/', '/*__EMR_FILL_CURSOR_OFFSET_V6__*/');
  }
  if (
    next.includes(FILL_CLICK_XY_NEEDLE) &&
    !next.includes('/*__EMR_FILL_CLICK_SNAP_V6__*/')
  ) {
    next = next.replace(FILL_CLICK_XY_NEEDLE, FILL_CLICK_XY_REPLACEMENT);
  }
  if (
    next.includes('/*__EMR_FILL_CLICK_SNAP_V5__*/') &&
    !next.includes('/*__EMR_FILL_CLICK_SNAP_V6__*/')
  ) {
    next = next.replace('/*__EMR_FILL_CLICK_SNAP_V5__*/', '/*__EMR_FILL_CLICK_SNAP_V6__*/');
  }
  if (
    next.includes(FILL_CLICK_SNAP_NEEDLE) &&
    next.includes('emrFillClickXY') &&
    !next.includes('snapEmrFillClickIndex(this.draw, t, emrFillClickXY)')
  ) {
    next = next.replace(FILL_CLICK_SNAP_NEEDLE, FILL_CLICK_SNAP_REPLACEMENT);
  }
  if (
    next.includes(FILL_ARROW_LEFT_NEEDLE) &&
    !next.includes('/*__EMR_FILL_ARROW_LEFT__*/')
  ) {
    next = next.replace(FILL_ARROW_LEFT_NEEDLE, FILL_ARROW_LEFT_REPLACEMENT);
  }
  if (
    next.includes(FILL_ARROW_RIGHT_NEEDLE) &&
    !next.includes('/*__EMR_FILL_ARROW_RIGHT__*/')
  ) {
    next = next.replace(FILL_ARROW_RIGHT_NEEDLE, FILL_ARROW_RIGHT_REPLACEMENT);
  }
  if (
    next.includes(FILL_BOUNDARY_GAP_NEEDLE) &&
    !next.includes('/*__EMR_FILL_BOUNDARY_GAP_V6__*/')
  ) {
    next = next.replace(FILL_BOUNDARY_GAP_NEEDLE, FILL_BOUNDARY_GAP_REPLACEMENT);
  }
  if (
    next.includes('else if (!(isChromeColor && n.controlId && isFillBoundary)) {') &&
    !next.includes('/*__EMR_FILL_PAD_IN_BOX_V6__*/')
  ) {
    next = next.replace(
      'else if (!(isChromeColor && n.controlId && isFillBoundary)) {',
      'else if (!(isChromeColor && n.controlId && isFillBoundary && !isFillType)) {/*__EMR_FILL_PAD_IN_BOX_V6__*/',
    );
  }
  if (
    next.includes('/*__EMR_FILL_MOVE_CURSOR_V5__*/') &&
    !next.includes('/*__EMR_FILL_MOVE_CURSOR_V6__*/')
  ) {
    next = next.replace('/*__EMR_FILL_MOVE_CURSOR_V5__*/', '/*__EMR_FILL_MOVE_CURSOR_V6__*/');
  }
  if (
    next.includes('_emrDrawEdgeLeft') &&
    next.includes('e.moveTo(n, r), e.lineTo(n, r + a)') &&
    !next.includes('e.moveTo(n + 1, r), e.lineTo(n + 1, r + a)')
  ) {
    next = next.replace(
      'if (this._emrDrawEdgeLeft) { e.moveTo(n, r), e.lineTo(n, r + a); }\n\t\t\tif (this._emrDrawEdgeRight) { e.moveTo(n + i, r), e.lineTo(n + i, r + a); }',
      'if (this._emrDrawEdgeLeft) { e.moveTo(n + 1, r), e.lineTo(n + 1, r + a); }\n\t\t\tif (this._emrDrawEdgeRight) { e.moveTo(n + i - 1, r), e.lineTo(n + i - 1, r + a); }',
    );
  }
  return next;
}

/**
 * 库原始行高 = 8px × 行距倍数，上下各加一份。正文 1.5 倍时单元格一行约 40px，
 * 拖完边框下一次排版会把 minHeight 写回这个高度，所以行高拖不小。
 * 单元格没写 rowMargin 时按单倍排，行高下限用 table.defaultTrMinHeight。
 * 工具栏显式选 1.5 倍会把 rowMargin 写成 1.5（与 defaultRowMargin 相同），必须按 1.5 排，
 * 并由库的「内容高于格子则撑高 tr」长高；禁止再用当前行高当 maxLineHeight 把行盒夹回去。
 *
 * 额外行间：小四 1.5 倍纸面空白 15px（行盒 = 字号 + 15）。
 * 库用「中」的 actualBoundingBox 当 ink，往往比字号高一截；若仍按 ink+15 排，
 * 用户量「字到字」会变成 ~21px。所以 2b = 15 + size - ink，R 钉在 size+15。
 * 其它字号按 size/16、其它倍数按 (m-1)/0.5 同比。
 * 表格当块排时不要再套正文行距。表下默认只加半份 8px（下一行还有上半份 → 15px）。
 * 禁止改表格后面任何正文行的 height/ascent。table.spacingAfter 可手改；
 * 表上只留 4px 细缝；表下紧挨横线时默认不加段后距。
 */
const ROW_MARGIN_FN =
  /getElementRowMargin\(e\) \{\s*let \{ defaultSize: t, defaultBasicRowMarginHeight: n, defaultRowMargin: r, scale: i \} = this\.options, a = e\.size \|\| t, o = 1;\s*return a < 12 \? o = a \/ 12 : a > 30 && \(o = 1 \+ \(a - 30\) \/ 30\), n \* o \* \(e\.rowMargin \?\? r\) \* i;\s*\}/;

const ROW_MARGIN_REPLACEMENT = [
  'getElementRowMargin(e, fromTable) {',
  '  let { defaultSize: t, defaultBasicRowMarginHeight: n, defaultRowMargin: r, scale: i, defaultFont: fontName } = this.options;',
  '  let size = e.actualSize || e.size || t;',
  '  let multiple = e.rowMargin ?? r;',
  '  let inTable = !!fromTable || !!this._rowMarginInTable;',
  '  if (inTable && e.rowMargin == null) multiple = 1;',
  '  let type = e.type;',
  '  if (type === "table") return 0; /*__EMR_TABLE_BLOCK_GAP_0__*/',
  '  let textLike = !type || type === "text" || type === "hyperlink" || type === "superscript" || type === "subscript" || type === "control" || type === "date" || type === "tab" || type === "title" || type === "list";',
  '  if (!textLike) {',
  '    let o = 1;',
  '    size < 12 ? (o = size / 12) : size > 30 && (o = 1 + (size - 30) / 30);',
  '    return n * o * multiple * i;',
  '  }',
  '  let font = (e.italic ? "italic " : "") + (e.bold ? "bold " : "") + size + "px " + (e.font || fontName);',
  '  if (!this._wordLineInk) this._wordLineInk = new Map();',
  '  let ink = this._wordLineInk.get(font);',
  '  if (ink == null) {',
  '    ink = size;',
  '    if (typeof document !== "undefined") {',
  '      if (!this._wordLineCtx) this._wordLineCtx = document.createElement("canvas").getContext("2d");',
  '      let ctx = this._wordLineCtx;',
  '      if (ctx) {',
  '        ctx.save();',
  '        ctx.font = font;',
  '        let metrics = ctx.measureText("\\u4e2d");',
  '        ctx.restore();',
  '        let box = (metrics.actualBoundingBoxAscent || 0) + (metrics.actualBoundingBoxDescent || 0);',
  '        if (!box) box = (metrics.fontBoundingBoxAscent || 0) + (metrics.fontBoundingBoxDescent || 0);',
  '        if (box) ink = box;',
  '      }',
  '    }',
  '    this._wordLineInk.set(font, ink);',
  '  }',
  '  /*__EMR_LINE_GAP_15__*/',
  '  let extra = 15 * (size / 16) * (multiple - 1) / 0.5;',
  '  if (extra < 0) extra = 0;',
  '  let gap = extra + size - ink;',
  '  if (gap < 0) gap = 0;',
  '  return gap / 2 * i;',
  '}',
].join('\n');

/** 1.2.0 layoutEngine：表 tr 最低高、单元格二次排版 */
const TABLE_ROW_FLOOR =
  'let e = _[1] + _[3], r = _[0] + _[2], o = l.trList, s = r + m + b * 2 / h;\n\t\t\t\tfor (let e = 0; e < o.length; e++) {\n\t\t\t\t\tlet t = o[e];\n\t\t\t\t\tt.height = Math.max(s, t.minHeight || 0), t.minHeight = t.height;\n\t\t\t\t}';

/** 必须保留 e/r/o（后面单元格排版还要用）；只改行高地板，禁止整段冲掉声明 */
const TABLE_ROW_FLOOR_REPLACEMENT =
  'let e = _[1] + _[3], r = _[0] + _[2], o = l.trList, minH = t.options.table.defaultTrMinHeight;\n\t\t\t\tfor (let e = 0; e < o.length; e++) {\n\t\t\t\t\tlet row = o[e];\n\t\t\t\t\tif (!row.minHeight || row.minHeight < minH) row.minHeight = minH;\n\t\t\t\t\trow.height = row.minHeight;\n\t\t\t\t}';

const TABLE_CELL_CALL =
  'let s = n.tdList[i], c = this.computeRowList({\n\t\t\t\t\t\t\tinnerWidth: (s.width - e) * h,\n\t\t\t\t\t\t\telementList: s.value,\n\t\t\t\t\t\t\tisFromTable: !0,\n\t\t\t\t\t\t\tisPagingMode: a\n\t\t\t\t\t\t}), l = c.reduce((e, t) => e + t.height, 0);';

/** 表内按真实行距排，内容高于格子时走库的 tr 撑高；禁止把当前行高当 maxLineHeight */
const TABLE_CELL_CALL_REPLACEMENT =
  'let s = n.tdList[i], _prevInTable = this._rowMarginInTable;\n\t\t\t\t\t\t\tthis._rowMarginInTable = !0;\n\t\t\t\t\t\t\tlet c = this.computeRowList({\n\t\t\t\t\t\t\tinnerWidth: (s.width - e) * h,\n\t\t\t\t\t\t\telementList: s.value,\n\t\t\t\t\t\t\tisFromTable: !0,\n\t\t\t\t\t\t\tisPagingMode: a\n\t\t\t\t\t\t}); /*__EMR_TABLE_CELL_GROW__*/\n\t\t\t\t\t\t\tthis._rowMarginInTable = _prevInTable;\n\t\t\t\t\t\t\tlet l = c.reduce((e, t) => e + t.height, 0);';
/** 旧版曾用 spanH 当 maxLineHeight，会把工具栏 1.5 倍夹回当前行高 */
const TABLE_CELL_CLAMP_OLD =
  'let s = n.tdList[i], _prevInTable = this._rowMarginInTable, spanH = 0;\n\t\t\t\t\t\t\tfor (let _ri = 0; _ri < (s.rowspan || 1); _ri++) spanH += (o[t + _ri] || n).height;\n\t\t\t\t\t\t\tthis._rowMarginInTable = !0;\n\t\t\t\t\t\t\tlet c = this.computeRowList({\n\t\t\t\t\t\t\tinnerWidth: (s.width - e) * h,\n\t\t\t\t\t\t\telementList: s.value,\n\t\t\t\t\t\t\tisFromTable: !0,\n\t\t\t\t\t\t\tisPagingMode: a,\n\t\t\t\t\t\t\tmaxLineHeight: Math.max(0, spanH - r) * h\n\t\t\t\t\t\t});\n\t\t\t\t\t\t\tthis._rowMarginInTable = _prevInTable;\n\t\t\t\t\t\t\tlet l = c.reduce((e, t) => e + t.height, 0);';

const TABLE_SPLIT_CALL =
  'e.rowList = this.draw.computeRowList({\n\t\t\t\tinnerWidth: (e.width - (i[1] + i[3])) * r,\n\t\t\t\telementList: e.value,\n\t\t\t\tisFromTable: !0,\n\t\t\t\tisPagingMode: this.draw.getIsPagingMode()\n\t\t\t})';

const TABLE_SPLIT_CALL_REPLACEMENT =
  'e.rowList = (this.draw._rowMarginInTable = !0, this.draw._rowListTmp = this.draw.computeRowList({\n\t\t\t\tinnerWidth: (e.width - (i[1] + i[3])) * r,\n\t\t\t\telementList: e.value,\n\t\t\t\tisFromTable: !0,\n\t\t\t\tisPagingMode: this.draw.getIsPagingMode()\n\t\t\t}), this.draw._rowMarginInTable = !1, this.draw._rowListTmp)';

const ROW_MARGIN_CALL = 'let u = le, b = t.getElementRowMargin(l), D = {';
const ROW_MARGIN_CALL_REPLACEMENT = 'let u = le, b = t.getElementRowMargin(l, s), D = {';

/** 表上细缝：1px 会被 1px 表框盖住，按 4px 排才看得出 */
const TABLE_FLUSH_ABOVE_PX = 4;
/** 半份 1.5 倍额外行间（小四 15px 的一半）。下一行自己还有上半份，禁止再改正文行高 */
const TABLE_AFTER_HALF_GAP_PX = 8;
const TABLE_FLUSH_PUSH =
  '(l.spacingBefore || i[n + 1]?.spacingBefore || 0) * h), z.push(e);';
const TABLE_FLUSH_PUSH_REPLACEMENT = [
  '(l.spacingBefore || i[n + 1]?.spacingBefore || 0) * h), z.push(e); /*__EMR_TABLE_FLUSH__*/',
  '\t\t\t\tif (!s && l.type === T.TABLE) {',
  `\t\t\t\t\tlet aboveKeep = ${TABLE_FLUSH_ABOVE_PX} * h;`,
  '\t\t\t\t\tlet afterPx = l.spacingAfter;',
  '\t\t\t\t\tlet nextEl = i[n + 1];',
  '\t\t\t\t\tlet keep = 0;',
  '\t\t\t\t\tif (nextEl && nextEl.type === T.SEPARATOR) {',
  '\t\t\t\t\t\tkeep = (afterPx != null ? afterPx : 0) * h;',
  '\t\t\t\t\t} else if (afterPx != null) {',
  '\t\t\t\t\t\tlet nextIsPara = nextEl && nextEl.value === "\\u200b" && !nextEl.listWrap;',
  '\t\t\t\t\t\tkeep = nextIsPara ? 0 : afterPx * h;',
  '\t\t\t\t\t} else {',
  `\t\t\t\t\t\tkeep = ${TABLE_AFTER_HALF_GAP_PX} * h;`,
  '\t\t\t\t\t}',
  '\t\t\t\t\tif (keep > 0) e.height = (e.height || R) + keep;',
  '\t\t\t\t\tlet prev = z[z.length - 2];',
  '\t\t\t\t\tlet last = prev && prev.elementList[prev.elementList.length - 1];',
  '\t\t\t\t\tif (prev && last && last.type !== T.TABLE && last.type !== T.SEPARATOR) {',
  '\t\t\t\t\t\tlet pb = t.getElementRowMargin(last, !1);',
  '\t\t\t\t\t\tlet minH = (prev.ascent || 0) + ((last.metrics && last.metrics.boundingBoxDescent) || 0);',
  '\t\t\t\t\t\tlet cut = pb > aboveKeep ? pb - aboveKeep : 0;',
  '\t\t\t\t\t\tif (cut > 0 && prev.height - cut >= minH) prev.height -= cut;',
  '\t\t\t\t\t}',
  '\t\t\t\t}',
].join('\n');

const ROW_LIST_SIG =
  'isFromTable: s = !1, startX: c = 0, startY: l = 0, pageHeight: u = 0, surroundElementList: d = [] } = e';
const ROW_LIST_SIG_REPLACEMENT =
  'isFromTable: s = !1, startX: c = 0, startY: l = 0, pageHeight: u = 0, surroundElementList: d = [], maxLineHeight: maxLH = 0 } = e';

/** 仅当调用方显式传入 maxLH 时才收行；表内排版不再传，避免把 1.5 倍夹死 */
const LINE_BOX =
  'let te = !l.hide && !t.getTraceParticle().isTraceHidden(l) && (l.imgDisplay !== r.INLINE && l.type === T.IMAGE || l.type === T.LATEX) ? D.height + b : D.boundingBoxAscent + b, R = b + D.boundingBoxAscent + D.boundingBoxDescent + b, G = Object.assign(l, {';
const LINE_BOX_REPLACEMENT = `let te = !l.hide && !t.getTraceParticle().isTraceHidden(l) && (l.imgDisplay !== r.INLINE && l.type === T.IMAGE || l.type === T.LATEX) ? D.height + b : D.boundingBoxAscent + b, R = b + D.boundingBoxAscent + D.boundingBoxDescent + b;
			if (s && maxLH > 0 && R > maxLH && (!l.type || l.type === T.TEXT || l.type === T.HYPERLINK || l.type === T.SUPERSCRIPT || l.type === T.SUBSCRIPT || l.type === T.CONTROL || l.type === T.DATE || l.type === T.TAB || l.type === T.TITLE || l.type === T.LIST)) {
				let glyph = D.boundingBoxAscent + D.boundingBoxDescent;
				if (glyph >= maxLH) b = 0, R = maxLH, te = Math.min(D.boundingBoxAscent, maxLH), D.height = Math.min(D.height, maxLH);
				else b = (maxLH - glyph) / 2, R = maxLH, te = D.boundingBoxAscent + b;
			}
			let G = Object.assign(l, {`;

const CURSOR_BOX =
  'let { metrics: u, coordinate: { leftTop: d, rightTop: f }, ascent: p, pageNo: m } = t, h = this.draw.getZone().isMainActive() ? m : this.draw.getPageNo(), { x: g, y: _ } = this.draw.getPageOffset(h), v = 12 * n, y = Math.min(u.height / 4, v), b = u.height + y * 2, x = this.cursorAgent.getAgentCursorDom();';
const CURSOR_BOX_REPLACEMENT =
  'let { metrics: u, coordinate: { leftTop: d, rightTop: f }, ascent: p, lineHeight: lineH, pageNo: m } = t, h = this.draw.getZone().isMainActive() ? m : this.draw.getPageNo(), { x: g, y: _ } = this.draw.getPageOffset(h), v = 12 * n, y = Math.min(u.height / 4, v), b = u.height + y * 2, x = this.cursorAgent.getAgentCursorDom();';

const CURSOR_TOP =
  'let S = u.boundingBoxDescent < 0 ? 0 : u.boundingBoxDescent, C = d[1] + p + S - (b - y) + _, w = (l ? d[0] : f[0]) + g;';
const CURSOR_TOP_REPLACEMENT = `let S = u.boundingBoxDescent < 0 ? 0 : u.boundingBoxDescent, C = d[1] + p + S - (b - y) + _, w = (l ? d[0] : f[0]) + g;
		if (lineH > 2) {
			let lineTop = d[1] + _;
			if (b > lineH) b = lineH;
			if (C < lineTop) C = lineTop;
			let limit = lineTop + lineH - b;
			if (C > limit) C = limit;
		}`;

/** 画布把 \\u200B 当成换行，选项文字里的换行必须写回 valueSets，下次打开才还在 */
const CHOICE_BREAK = '"\\u200B"';

/** 1.2.0 ESM 压缩：ElementType=T，ControlComponent=k，ControlType=O */
const CHOICE_HELPERS = `
function choiceBoxIndex(list, index) {
  let cur = list[index];
  let id = cur && cur.controlId;
  if (!id) return -1;
  for (let i = index; i >= 0; i--) {
    let el = list[i];
    if (!el || el.controlId !== id || el.controlComponent === k.PREFIX || el.controlComponent === k.PRE_TEXT) break;
    if (el.controlComponent === k.CHECKBOX || el.controlComponent === k.RADIO) return i;
  }
  return -1;
}
function choiceOptionIndex(list, box) {
  let id = list[box] && list[box].controlId;
  let n = 0;
  for (let i = box - 1; i >= 0; i--) {
    let el = list[i];
    if (!el || el.controlId !== id || el.controlComponent === k.PREFIX || el.controlComponent === k.PRE_TEXT) break;
    if (el.controlComponent === k.CHECKBOX || el.controlComponent === k.RADIO) n++;
  }
  return n;
}
function choiceWriteOption(list, box) {
  let el = list[box];
  let sets = el && el.control && el.control.valueSets;
  if (!sets) return;
  let text = "";
  let id = el.controlId;
  for (let i = box + 1; i < list.length; i++) {
    let item = list[i];
    if (!item || item.controlId !== id) break;
    if (item.controlComponent === k.CHECKBOX || item.controlComponent === k.RADIO || item.controlComponent === k.POSTFIX || item.controlComponent === k.POST_TEXT) break;
    if (item.controlComponent === k.VALUE) text += item.value === ${CHOICE_BREAK} ? "\\n" : (item.value || "");
  }
  let option = sets[choiceOptionIndex(list, box)];
  if (option) option.value = text;
}
function choiceInsertValue(host, data) {
  let list = host.control.getElementList();
  let range = host.control.getRange();
  let start = range.startIndex;
  let end = range.endIndex;
  let cur = list[start];
  if (start !== end || !data || !data.length || !cur) return -1;
  let box = -1;
  if (cur.controlComponent === k.VALUE) box = choiceBoxIndex(list, start);
  else if (cur.controlComponent === k.CHECKBOX || cur.controlComponent === k.RADIO) box = start;
  if (box < 0) return -1;
  let added = data.map((item) => ({
    value: item.value === "\\n" ? ${CHOICE_BREAK} : item.value,
    type: T.CONTROL,
    font: cur.font,
    size: cur.size,
    bold: cur.bold,
    color: cur.color,
    italic: cur.italic,
    controlId: cur.controlId,
    control: cur.control,
    controlComponent: k.VALUE
  }));
  host.control.getDraw().spliceElementList(list, start + 1, 0, added);
  choiceWriteOption(list, box);
  return start + added.length;
}
function choiceGapHit(host, list, index, el, xPos, left, right) {
  let isRadio = el.type === T.RADIO || el.controlComponent === k.RADIO;
  let gap = ((isRadio ? host.options.radio?.gap : host.options.checkbox?.gap) || 0) * (host.options.scale || 1);
  let boxLeft = left + gap;
  let boxRight = right - gap;
  if (xPos >= boxLeft && xPos <= boxRight) return {
    index: index,
    isDirectHit: !0,
    isCheckbox: !isRadio,
    isRadio: isRadio
  };
  if (xPos < boxLeft) {
    let prev = index - 1;
    while (prev >= 0) {
      let item = list[prev];
      if (!item) break;
      if (item.controlComponent === k.PREFIX || item.controlComponent === k.PRE_TEXT || item.controlComponent === k.POSTFIX || item.controlComponent === k.POST_TEXT) {
        prev--;
        continue;
      }
      break;
    }
    if (prev < 0) prev = 0;
    let item = list[prev];
    return {
      isDirectHit: !0,
      index: prev,
      isControl: !!(item && item.controlId && item.controlComponent === k.VALUE)
    };
  }
  return {
    isDirectHit: !0,
    index: index,
    isControl: !!el.controlId
  };
}
function choiceDeleteValue(host, index) {
  let list = host.control.getElementList();
  let cur = list[index];
  if (!cur || cur.controlComponent !== k.VALUE) return null;
  let box = choiceBoxIndex(list, index);
  if (box < 0) return null;
  host.control.getDraw().spliceElementList(list, index, 1);
  choiceWriteOption(list, box);
  return Math.max(index - 1, 0);
}
/** 拖选多字：按 TextControl 约定删 (start, end]，只动 VALUE，并回写选项文案 */
function choiceDeleteSelection(host, start, end) {
  if (end <= start) return start;
  let list = host.control.getElementList();
  let boxes = Object.create(null);
  for (let i = end; i > start; i--) {
    let el = list[i];
    if (!el || el.controlComponent !== k.VALUE) continue;
    let box = choiceBoxIndex(list, i);
    if (box >= 0) boxes[box] = !0;
    host.control.getDraw().spliceElementList(list, i, 1);
  }
  Object.keys(boxes).forEach((k) => choiceWriteOption(list, Number(k)));
  return start;
}
function emrEnsureActiveControl(ctrl) {
  if (!ctrl) return null;
  if (!ctrl.getActiveControl() && ctrl.getIsRangeWithinControl && ctrl.getIsRangeWithinControl()) {
    ctrl.initControl();
  }
  return ctrl.getActiveControl && ctrl.getActiveControl();
}
`;

const CHECKBOX_SET_VALUE = `	setValue() {
		return -1;
	}`;

const CHECKBOX_SET_VALUE_REPLACEMENT = `	setValue(data) {
		return choiceInsertValue(this, data);
	}`;

const CHECKBOX_KEYDOWN = `	keydown(e) {
		if (this.control.getIsDisabledControl()) return null;
		let t = this.control.getRange();
		this.control.shrinkBoundary();
		let { startIndex: n, endIndex: r } = t;
		return e.key === Z.Backspace || e.key === Z.Delete ? this.control.removeControl(n) : r;
	}`;

const CHECKBOX_KEYDOWN_REPLACEMENT = `	keydown(e) {
		if (this.control.getIsDisabledControl()) return null;
		let t = this.control.getRange();
		let { startIndex: n, endIndex: r } = t;
		let list = this.control.getElementList();
		if (e.key === Z.Backspace || e.key === Z.Delete) {
			// 有拖选：一次删掉选区 VALUE，禁止 shrink 后 removeControl / 逐字删
			if (n !== r) return choiceDeleteSelection(this, n, r);
			let cur = list[n];
			if (cur?.controlComponent === k.CHECKBOX || cur?.controlComponent === k.RADIO) {
				if (e.key === Z.Delete && list[n + 1]?.controlComponent === k.VALUE && list[n + 1]?.controlId === cur.controlId) {
					choiceDeleteValue(this, n + 1);
				}
				return n;
			}
			if (e.key === Z.Backspace && cur?.controlComponent === k.VALUE) {
				let next = choiceDeleteValue(this, n);
				if (next !== null) return next;
			}
			if (e.key === Z.Delete && list[n + 1]?.controlComponent === k.VALUE && list[n + 1]?.controlId === cur?.controlId) {
				choiceDeleteValue(this, n + 1);
				return n;
			}
			this.control.shrinkBoundary();
			return this.control.removeControl(this.control.getRange().startIndex);
		}
		return r;
	}`;

const CHOICE_BOX_HIT = `if (s.type === T.CHECKBOX || s.controlComponent === k.CHECKBOX) return {
					index: i,
					isDirectHit: !0,
					isCheckbox: !0
				};`;

const CHOICE_BOX_HIT_REPLACEMENT = `if (s.type === T.CHECKBOX || s.controlComponent === k.CHECKBOX || s.type === T.RADIO || s.controlComponent === k.RADIO) return choiceGapHit(this, a, i, s, t, f[0], p[0]);`;

/**
 * 选项末尾的空格被当成普通字：点左半边会把光标退到空格前面，贴在文字上。
 * 这个空格就是两个方框之间的落点，点哪里都把光标放在空格后面。
 */
const CHOICE_SPACE_HIT = `if (a[r].value !== "​") {
					let n = p[0] - f[0];
					t < f[0] + n / 2 && (i = e - 1, d && (l = e));
				}`;

const CHOICE_SPACE_HIT_REPLACEMENT = `if (a[r].value !== "​") {
					let n = p[0] - f[0];
					let choiceSpace = s.controlComponent === k.VALUE && (s.control?.type === O.CHECKBOX || s.control?.type === O.RADIO) && !(s.value || "").trim();
					!choiceSpace && t < f[0] + n / 2 && (i = e - 1, d && (l = e));
				}`;

const CHOICE_RADIO_HIT = `if (s.type === T.RADIO || s.controlComponent === k.RADIO) return {
					index: i,
					isDirectHit: !0,
					isRadio: !0
				};`;

const CHOICE_CLICK_PUSH = 'else n?.code && e.push(n.code);';
const CHOICE_CLICK_PUSH_REPLACEMENT =
  'else if (n?.code) { r.max === 1 ? e.splice(0, e.length, n.code) : e.push(n.code); }';

/** 产品：点选项文字不勾选，只能点方框。勿删还官方「点文字勾选」。 */
const CHOICE_LABEL_CLICK = `		else if (P.controlComponent === k.VALUE && (P.control?.type === O.CHECKBOX || P.control?.type === O.RADIO)) {
			let e = j;
			for (; e > 0;) {
				let t = M[e];
				if (t.controlComponent === k.CHECKBOX) {
					li(t, n);
					break;
				}
				if (t.controlComponent === k.RADIO) {
					ui(t, n);
					break;
				}
				e--;
			}
		} else n.render({`;

const CHOICE_LABEL_CLICK_REPLACEMENT = `		else n.render({`;

const REMOVE_CONTROL_TAIL =
  'return s >= n.length && (a = n.length - 1), !~i && !~a ? e : (i = ~i ? i : 0, this.draw.deleteElementList(n, i + 1, a - i), i);';

const REMOVE_CONTROL_TAIL_REPLACEMENT = `if (s >= n.length) a = n.length - 1;
		if (!~i) {
			let b = e;
			while (b > 0 && n[b - 1]?.controlId === r.controlId) b--;
			i = b - 1;
		}
		if (!~i && !~a) return e;
		return (this.draw.deleteElementList(n, i + 1, a - i), i);`;

/**
 * 点进选项文字只落了光标，不会激活控件。
 * 回车和退格在控件未激活时走文档路径：回车因没有光标坐标被丢掉，退格则把整个控件删掉。
 * 与输入法同一规则：范围内先激活，再交给控件自己插入或删除。
 */
const CHOICE_ENTER_INIT =
  'let f = n.getControl(), p = f.getActiveControl();\n\tn.getTraceParticle().markElementListInserted([u]);\n\tlet m;\n\tif (p && f.getIsRangeWithinControl()) m = f.setValue([u]), f.emitControlContentChange();';

const CHOICE_ENTER_INIT_REPLACEMENT =
  'let f = n.getControl(), p = typeof emrEnsureActiveControl === "function" ? emrEnsureActiveControl(f) : f.getActiveControl();\n\tn.getTraceParticle().markElementListInserted([u]);\n\tlet m;\n\tif (p && f.getIsRangeWithinControl()) m = f.setValue([u]), f.emitControlContentChange();';

/** Delete 键路径（wr）：范围内先激活控件再交给 keydown */
const CHOICE_DELETE_INIT =
  '} else if (l.getActiveControl() && l.getIsRangeWithinControl()) u = l.keydown(e), u && l.emitControlContentChange();\n\telse if (s && c[o + 1]?.controlId) u = l.removeControl(o + 1);';

const CHOICE_DELETE_INIT_REPLACEMENT =
  '} else if ((typeof emrEnsureActiveControl === "function" ? emrEnsureActiveControl(l) : l.getActiveControl()) && l.getIsRangeWithinControl()) u = l.keydown(e), u && l.emitControlContentChange();\n\telse if (s && c[o + 1]?.controlId) u = l.removeControl(o + 1);';

/** Backspace 路径（Sr）：与 Delete 对称，拖选前先 initControl */
const CHOICE_BACKSPACE_SR_INIT =
  '} else if (i.getActiveControl() && i.getIsRangeCanCaptureEvent()) c = i.keydown(e), c && i.emitControlContentChange();';

const CHOICE_BACKSPACE_SR_INIT_REPLACEMENT =
  '} else if ((typeof emrEnsureActiveControl === "function" ? emrEnsureActiveControl(i) : i.getActiveControl()) && i.getIsRangeCanCaptureEvent()) c = i.keydown(e), c && i.emitControlContentChange();';

/**
 * TextControl / NumberControl：有拖选时先删选区，再 shrinkBoundary。
 * 填写控件有前后缀边界，多行拖选常顶到边界，shrink 会把选区收成光标 → 只能逐字删。
 */
const TEXT_CONTROL_KEYDOWN =
  '	keydown(e) {\n\t\tif (this.control.getIsDisabledControl()) return null;\n\t\tlet t = this.control.getElementList(), n = this.control.getRange();\n\t\tthis.control.shrinkBoundary();\n\t\tlet { startIndex: r, endIndex: i } = n, a = t[r], o = t[i], s = this.control.getDraw();\n\t\tif (e.key === Z.Backspace) return r === i ?';

const TEXT_CONTROL_KEYDOWN_REPLACEMENT =
  '	keydown(e) {\n\t\tif (this.control.getIsDisabledControl()) return null;\n\t\tlet t = this.control.getElementList(), n = this.control.getRange();\n\t\tlet { startIndex: r0, endIndex: i0 } = n, s0 = this.control.getDraw();\n\t\tif ((e.key === Z.Backspace || e.key === Z.Delete) && r0 !== i0) {\n\t\t\ts0.deleteElementList(t, r0 + 1, i0 - r0, { isIgnoreDeletedRule: !0 });\n\t\t\tthis.getValue().length || this.control.addPlaceholder(r0);\n\t\t\treturn r0;\n\t\t}\n\t\tthis.control.shrinkBoundary();\n\t\tlet { startIndex: r, endIndex: i } = n, a = t[r], o = t[i], s = this.control.getDraw();\n\t\tif (e.key === Z.Backspace) return r === i ?';

/**
 * 同一文本控件内拖选：终点常落在 postfix `]` 上，原逻辑 getIsCanInput=false，
 * Backspace/Delete 直接 return，表现为「选中多行删不掉、只能逐字删」。
 */
const RANGE_CAN_INPUT =
  'return !r.controlId && !i.controlId || (!r.controlId || r.controlComponent === k.POSTFIX) && (!i.controlId || i.controlComponent === k.POSTFIX) || !!r.controlId && i.controlId === r.controlId && i.controlComponent !== k.PRE_TEXT && i.controlComponent !== k.POST_TEXT && i.controlComponent !== k.POSTFIX;';

const RANGE_CAN_INPUT_REPLACEMENT =
  'return !r.controlId && !i.controlId || (!r.controlId || r.controlComponent === k.POSTFIX) && (!i.controlId || i.controlComponent === k.POSTFIX) || !!r.controlId && i.controlId === r.controlId && i.controlComponent !== k.PRE_TEXT && i.controlComponent !== k.POST_TEXT;';

/** 有拖选时即使 canInput 为 false 也允许删选区（跨边界多行选中） */
const RANGE_CAN_INPUT_GUARD = 'if (!r.getIsCanInput()) return;';
const RANGE_CAN_INPUT_GUARD_REPLACEMENT =
  'if (!r.getIsCanInput() && r.getIsCollapsed()) return;';

function patchChoiceControls(code: string): string {
  let next = code;
  if (
    !next.includes('function choiceBoxIndex(') &&
    (next.includes('//#region src/editor/core/draw/control/checkbox/CheckboxControl.ts') ||
      next.includes('// src/editor/core/draw/control/checkbox/CheckboxControl.ts'))
  ) {
    const checkboxRegion = next.includes('//#region src/editor/core/draw/control/checkbox/CheckboxControl.ts')
      ? '//#region src/editor/core/draw/control/checkbox/CheckboxControl.ts'
      : '// src/editor/core/draw/control/checkbox/CheckboxControl.ts';
    next = next.replace(checkboxRegion, `${checkboxRegion}\n${CHOICE_HELPERS}`);
  }
  if (next.includes(CHECKBOX_SET_VALUE))
    next = next.replace(CHECKBOX_SET_VALUE, CHECKBOX_SET_VALUE_REPLACEMENT);
  if (next.includes(CHECKBOX_KEYDOWN))
    next = next.replace(CHECKBOX_KEYDOWN, CHECKBOX_KEYDOWN_REPLACEMENT);
  if (next.includes(CHOICE_BOX_HIT))
    next = next.replace(CHOICE_BOX_HIT, CHOICE_BOX_HIT_REPLACEMENT);
  if (next.includes(CHOICE_SPACE_HIT))
    next = next.replace(CHOICE_SPACE_HIT, CHOICE_SPACE_HIT_REPLACEMENT);
  if (next.includes(CHOICE_RADIO_HIT)) next = next.replace(CHOICE_RADIO_HIT, '');
  if (next.includes(CHOICE_CLICK_PUSH))
    next = next.replace(CHOICE_CLICK_PUSH, CHOICE_CLICK_PUSH_REPLACEMENT);
  if (next.includes(CHOICE_LABEL_CLICK))
    next = next.replace(CHOICE_LABEL_CLICK, CHOICE_LABEL_CLICK_REPLACEMENT);
  if (next.includes(REMOVE_CONTROL_TAIL))
    next = next.replace(REMOVE_CONTROL_TAIL, REMOVE_CONTROL_TAIL_REPLACEMENT);
  if (next.includes(CHOICE_ENTER_INIT))
    next = next.replace(CHOICE_ENTER_INIT, CHOICE_ENTER_INIT_REPLACEMENT);
  if (next.includes(CHOICE_DELETE_INIT))
    next = next.replace(CHOICE_DELETE_INIT, CHOICE_DELETE_INIT_REPLACEMENT);
  if (next.includes(CHOICE_BACKSPACE_SR_INIT))
    next = next.replace(CHOICE_BACKSPACE_SR_INIT, CHOICE_BACKSPACE_SR_INIT_REPLACEMENT);
  return next;
}

/** 填写槽拖选删除（TextControl），与 checkbox 无关，禁止再塞进 CHOICE 入口 */
function patchFillTextDragDelete(code: string): string {
  let next = code;
  if (next.includes(TEXT_CONTROL_KEYDOWN))
    next = next.replaceAll(TEXT_CONTROL_KEYDOWN, TEXT_CONTROL_KEYDOWN_REPLACEMENT);
  if (next.includes(RANGE_CAN_INPUT))
    next = next.replace(RANGE_CAN_INPUT, RANGE_CAN_INPUT_REPLACEMENT);
  if (next.includes(RANGE_CAN_INPUT_GUARD))
    next = next.replaceAll(RANGE_CAN_INPUT_GUARD, RANGE_CAN_INPUT_GUARD_REPLACEMENT);
  return next;
}

/**
 * 整表选中时 rangeStyle 取的是表格节点，表格没有 size，指示器变成 defaultSize（小四）。
 * 再点小四与 model 相同，字号命令根本不会下发。改成读选中单元格里的文字。
 */
const TABLE_RANGE_STYLE =
  'if (i) a = this.draw.getOriginalElementList()[this.position.getPositionContext().index];\n\t\telse {\n\t\t\tlet e = ~r ? r : 0, t = this.draw.getElementList();\n\t\t\ta = this.getRangeAnchorStyle(t, e);\n\t\t}\n\t\tif (!a) return;\n\t\tlet o = this.getSelection() || [a], s = a.type || T.TEXT, c = a.font || this.options.defaultFont, l = a.size || this.options.defaultSize, u = !~o.findIndex((e) => !e.bold),';

const TABLE_RANGE_STYLE_REPLACEMENT =
  'if (i) {\n\t\t\tlet cells = this.getSelectionElementList();\n\t\t\ta = cells && cells.find((el) => el && el.value !== "​") || this.draw.getOriginalElementList()[this.position.getPositionContext().index];\n\t\t} else {\n\t\t\tlet e = ~r ? r : 0, t = this.draw.getElementList();\n\t\t\ta = this.getRangeAnchorStyle(t, e);\n\t\t}\n\t\tif (!a) return;\n\t\tlet o = (i ? this.getSelectionElementList() : this.getSelection()) || [a], s = a.type || T.TEXT, c = a.font || this.options.defaultFont, l = a.size || this.options.defaultSize;\n\t\tif (o.length) {\n\t\t\tlet firstFont = o[0].font || this.options.defaultFont, firstSize = o[0].size || this.options.defaultSize;\n\t\t\tif (o.every((el) => (el.font || this.options.defaultFont) === firstFont)) c = firstFont;\n\t\t\tif (o.every((el) => (el.size || this.options.defaultSize) === firstSize)) l = firstSize;\n\t\t\telse l = 0;\n\t\t}\n\t\tlet u = !~o.findIndex((e) => !e.bold),';

/** 表内没写 rowMargin 时按单倍排，指示器也要显示单倍，不能回落成 defaultRowMargin=1.5 */
const TABLE_RANGE_MARGIN =
  'g = a.rowFlex || null, _ = a.rowMargin ?? this.options.defaultRowMargin,';
const TABLE_RANGE_MARGIN_REPLACEMENT =
  'g = a.rowFlex || null, _ = a.rowMargin != null ? a.rowMargin : (this.position.getPositionContext().isTable ? 1 : this.options.defaultRowMargin), /*__EMR_TABLE_RANGE_MARGIN__*/';

/**
 * 库把「没有 size 且目标是 defaultSize」当成已经是小四，整表改小四会被跳过。
 * 用户点了小四就写成 16，单元格里原来的四号/五号才能收回去。
 */
const SIZE_APPLY =
  '\t\ts.forEach((t) => {\n\t\t\t!t.size && e === a || t.size && t.size === e || (t.size = e, l = !0);\n\t\t}), l && this.draw.render(o);';

const SIZE_APPLY_REPLACEMENT =
  '\t\ts.forEach((t) => {\n\t\t\tif (t.size !== e) {\n\t\t\t\tt.size = e;\n\t\t\t\tl = !0;\n\t\t\t}\n\t\t}), l && this.draw.render(o);';

/**
 * 排版每个格子都会 new 一块 canvas。页数一多，每个字都是几百次 getContext。
 * 测量只改 font，一块画布反复用即可。
 */
/** 1.2.0 layoutEngine：测量 ctx 名为 w */
const ROW_MEASURE_CANVAS =
  'C = t.getDefaultBasicRowMarginHeight(), w = document.createElement("canvas").getContext("2d"), E = t.getTextParticle(), D = t.getListParticle();';
const ROW_MEASURE_CANVAS_REPLACEMENT =
  'C = t.getDefaultBasicRowMarginHeight(), w = t._rowMeasureCtx || (t._rowMeasureCtx = document.createElement("canvas").getContext("2d")), E = t.getTextParticle(), D = t.getListParticle();';

/**
 * 右键「粘贴」走 navigator.clipboard.readText；HTTP / 非安全上下文下 clipboard 为 undefined，会 Uncaught。
 * Ctrl+V 有 ClipboardEvent.clipboardData，不经过这条路径。
 * 内部缓存函数名随打包会变（曾为 Jn / Yn），用正则捕获，禁止写死 minify 名。
 */
const CLIPBOARD_READ_TEXT_RE =
  /let i = await navigator\.clipboard\.readText\(\), a = (\w+)\(\);/;
const CLIPBOARD_READ_RE = /let t = await navigator\.clipboard\.read\(\), n = !1;/;

function patchClipboardPaste(code: string): string {
  let next = code;
  if (!next.includes('typeof navigator.clipboard.readText')) {
    const patched = next.replace(CLIPBOARD_READ_TEXT_RE, (_m, cacheFn: string) =>
      [
        'if (!navigator.clipboard || typeof navigator.clipboard.readText != "function") return;',
        'let i;',
        'try { i = await navigator.clipboard.readText(); } catch (_) { return; }',
        `let a = ${cacheFn}();`,
      ].join('\n\t'),
    );
    if (patched !== next) next = patched;
  }
  if (!next.includes('typeof navigator.clipboard.read !=')) {
    const patched = next.replace(
      CLIPBOARD_READ_RE,
      [
        'if (!navigator.clipboard || typeof navigator.clipboard.read != "function") { i && e.input(i); return; }',
        'let t;',
        'try { t = await navigator.clipboard.read(); } catch (_) { i && e.input(i); return; }',
        'let n = !1;',
      ].join('\n\t\t'),
    );
    if (patched !== next) next = patched;
  }
  return next;
}

/** 1.2.0：submitHistory 增量快照已重写，仅保留测量 canvas 复用 */
function patchTypingCost(code: string): string {
  let next = code;
  if (next.includes(ROW_MEASURE_CANVAS) && !next.includes('t._rowMeasureCtx')) {
    next = next.replace(ROW_MEASURE_CANVAS, ROW_MEASURE_CANVAS_REPLACEMENT);
  }
  return next;
}

/**
 * 画布 fillText 基线常落在半像素上，宋体轮廓灰度抗锯齿发灰发糊。
 * 钉到当前纸面像素比的设备像素；2x 纸面由 B 层 setPagePixelRatio 提供。
 */
const TEXT_SHARP_NEEDLE = '_setCurXY(e, t) {\n\t\tthis.curX = e, this.curY = t;\n\t}';
const TEXT_SHARP_REPLACEMENT =
  '_setCurXY(e, t) {\n' +
  '\t\tlet dpr = (this.draw && typeof this.draw.getPagePixelRatio == "function" ? this.draw.getPagePixelRatio() : window.devicePixelRatio) || 1; /*__EMR_TEXT_SHARP__*/\n' +
  '\t\tthis.curX = Math.round(e * dpr) / dpr;\n' +
  '\t\tthis.curY = Math.round(t * dpr) / dpr;\n' +
  '\t}';

function patchTextSharpness(code: string): string {
  if (!code.includes(TEXT_SHARP_NEEDLE) || code.includes('/*__EMR_TEXT_SHARP__*/')) {
    return code;
  }
  return code.replace(TEXT_SHARP_NEEDLE, TEXT_SHARP_REPLACEMENT);
}

const TABLE_DEFAULT_MARGIN_AS_SINGLE =
  'if (inTable && (e.rowMargin == null || e.rowMargin === r)) multiple = 1;';
const TABLE_EXPLICIT_MARGIN = 'if (inTable && e.rowMargin == null) multiple = 1;';

function patchTableLayout(code: string): string {
  let next = code;
  if (ROW_MARGIN_FN.test(next)) next = next.replace(ROW_MARGIN_FN, ROW_MARGIN_REPLACEMENT);
  if (next.includes(TABLE_DEFAULT_MARGIN_AS_SINGLE)) {
    next = next.replace(TABLE_DEFAULT_MARGIN_AS_SINGLE, TABLE_EXPLICIT_MARGIN);
  }
  if (next.includes(ROW_MARGIN_CALL))
    next = next.replace(ROW_MARGIN_CALL, ROW_MARGIN_CALL_REPLACEMENT);
  if (next.includes(TABLE_ROW_FLOOR))
    next = next.replace(TABLE_ROW_FLOOR, TABLE_ROW_FLOOR_REPLACEMENT);
  if (next.includes(TABLE_CELL_CLAMP_OLD))
    next = next.replace(TABLE_CELL_CLAMP_OLD, TABLE_CELL_CALL_REPLACEMENT);
  if (next.includes(TABLE_CELL_CALL))
    next = next.replace(TABLE_CELL_CALL, TABLE_CELL_CALL_REPLACEMENT);
  if (next.includes(TABLE_SPLIT_CALL))
    next = next.replace(TABLE_SPLIT_CALL, TABLE_SPLIT_CALL_REPLACEMENT);
  if (next.includes(ROW_LIST_SIG)) next = next.replace(ROW_LIST_SIG, ROW_LIST_SIG_REPLACEMENT);
  if (next.includes(LINE_BOX)) next = next.replace(LINE_BOX, LINE_BOX_REPLACEMENT);
  if (next.includes(CURSOR_BOX)) next = next.replace(CURSOR_BOX, CURSOR_BOX_REPLACEMENT);
  if (next.includes(CURSOR_TOP) && !next.includes('let lineTop = d[1]'))
    next = next.replace(CURSOR_TOP, CURSOR_TOP_REPLACEMENT);
  if (next.includes(TABLE_FLUSH_PUSH) && !next.includes('/*__EMR_TABLE_FLUSH__*/')) {
    next = next.replace(TABLE_FLUSH_PUSH, TABLE_FLUSH_PUSH_REPLACEMENT);
  }
  return next;
}

/** 整表字号指示器 / 点小四真能改。与 frozenStyle（点下拉前冻结）互补，勿删工具条冻结。 */
function patchTableToolbarEcho(code: string): string {
  let next = code;
  if (next.includes(TABLE_RANGE_STYLE) && !next.includes('let firstSize = o[0].size')) {
    next = next.replace(TABLE_RANGE_STYLE, TABLE_RANGE_STYLE_REPLACEMENT);
  }
  if (next.includes(TABLE_RANGE_MARGIN) && !next.includes('/*__EMR_TABLE_RANGE_MARGIN__*/')) {
    next = next.replace(TABLE_RANGE_MARGIN, TABLE_RANGE_MARGIN_REPLACEMENT);
  }
  if (next.includes(SIZE_APPLY)) next = next.replace(SIZE_APPLY, SIZE_APPLY_REPLACEMENT);
  return next;
}

function patchTableRowMetrics(code: string): string {
  return patchTableToolbarEcho(patchTableLayout(code));
}

/**
 * 右键级联手感：子菜单延迟展开（路过「单元格边框」不误开），
 * 右侧放不下时避免翻到左侧盖住父菜单（挡「边框颜色」等）。
 */
const CONTEXT_SUBMENU_OPEN =
  't.some((e) => !e.isDivider) && (e.classList.add("ce-contextmenu-sub-item"), e.onmouseenter = () => {\n\t\t\t\t\t\tthis._setHoverStatus(e, !0), this._removeSubMenu(a);\n\t\t\t\t\t\tlet n = e.getBoundingClientRect(), r = n.left + n.width, i = n.top;\n\t\t\t\t\t\ts = this._render({\n\t\t\t\t\t\t\tcontextMenuList: t,\n\t\t\t\t\t\t\tleft: r,\n\t\t\t\t\t\t\ttop: i,\n\t\t\t\t\t\t\tparentMenuContainer: a\n\t\t\t\t\t\t});\n\t\t\t\t\t}, e.onmouseleave = (t) => {\n\t\t\t\t\t\ts && s.contains(t.relatedTarget) || this._setHoverStatus(e, !1);\n\t\t\t\t\t});';

/** 子菜单延迟（ms）：路过父项不误开 */
const CONTEXT_SUBMENU_DELAY_MS = 160;

const CONTEXT_SUBMENU_OPEN_REPLACEMENT =
  't.some((e) => !e.isDivider) && (e.classList.add("ce-contextmenu-sub-item"), e.onmouseenter = () => {\n\t\t\t\t\t\tthis._setHoverStatus(e, !0);\n\t\t\t\t\t\tthis._submenuTimer && clearTimeout(this._submenuTimer);\n\t\t\t\t\t\tthis._submenuTimer = setTimeout(() => {\n\t\t\t\t\t\t\tthis._submenuTimer = 0;\n\t\t\t\t\t\t\tthis._removeSubMenu(a);\n\t\t\t\t\t\t\tlet n = e.getBoundingClientRect(), r = n.left + n.width, i = n.top;\n\t\t\t\t\t\t\ts = this._render({\n\t\t\t\t\t\t\t\tcontextMenuList: t,\n\t\t\t\t\t\t\t\tleft: r,\n\t\t\t\t\t\t\t\ttop: i,\n\t\t\t\t\t\t\t\tparentMenuContainer: a\n\t\t\t\t\t\t\t});\n\t\t\t\t\t\t}, ' +
  CONTEXT_SUBMENU_DELAY_MS +
  ');\n\t\t\t\t\t}, e.onmouseleave = (t) => {\n\t\t\t\t\t\tthis._submenuTimer && (clearTimeout(this._submenuTimer), this._submenuTimer = 0);\n\t\t\t\t\t\t		s && s.contains(t.relatedTarget) || this._setHoverStatus(e, !1);\n\t\t\t\t\t});';

const CONTEXT_LEAF_ENTER =
  '} else e.onmouseenter = () => {\n\t\t\t\t\tthis._setHoverStatus(e, !0), this._removeSubMenu(a);\n\t\t\t\t}, e.onmouseleave = () => {';

const CONTEXT_LEAF_ENTER_REPLACEMENT =
  '} else e.onmouseenter = () => {\n\t\t\t\t\tthis._submenuTimer && (clearTimeout(this._submenuTimer), this._submenuTimer = 0);\n\t\t\t\t\tthis._setHoverStatus(e, !0), this._removeSubMenu(a);\n\t\t\t\t}, e.onmouseleave = () => {';

function patchContextMenuFeel(code: string): string {
  let next = code;
  if (next.includes(CONTEXT_SUBMENU_OPEN) && !next.includes('this._submenuTimer')) {
    next = next.replace(CONTEXT_SUBMENU_OPEN, CONTEXT_SUBMENU_OPEN_REPLACEMENT);
  }
  if (next.includes(CONTEXT_LEAF_ENTER) && next.includes('this._submenuTimer')) {
    next = next.replace(CONTEXT_LEAF_ENTER, CONTEXT_LEAF_ENTER_REPLACEMENT);
  }
  /** 1.2.0：_placeContextMenu 已内置贴边 flip；父菜单防盖住逻辑无法在无 parent 入参下复刻，故跳过 */
  return next;
}

/**
 * SELECT 下拉只响应鼠标左键。
 * 库 mousedown 一进来记下 e.button；awake / 建层 / 重入仅 button===0 才展开。
 */
const SELECT_MOUSEDOWN_RECORD =
  'if (e.button === ri.RIGHT && (c.isCrossRowCol || !o.getIsCollapsed())) return;';
const SELECT_MOUSEDOWN_RECORD_REPLACEMENT =
  'typeof window !== "undefined" && (window.__EMR_LAST_POINTER_BUTTON__ = e.button);\n\tif (e.button === ri.RIGHT && (c.isCrossRowCol || !o.getIsCollapsed())) return;';

const SELECT_AWAKE_BODY =
  'awake() {\n\t\tif (this.isPopup || this.control.getIsDisabledControl() || !this.control.getIsRangeWithinControl()) return;\n\t\tlet { startIndex: e } = this.control.getRange();\n\t\tthis.control.getElementList()[e + 1]?.controlId === this.element.controlId && (this._createSelectPopupDom(), this.isPopup = !0);\n\t}';
const SELECT_AWAKE_BODY_REPLACEMENT =
  'awake() {\n\t\tif (typeof window !== "undefined" && window.__EMR_LAST_POINTER_BUTTON__ !== 0) return;\n\t\tif (this.isPopup || this.control.getIsDisabledControl() || !this.control.getIsRangeWithinControl()) return;\n\t\tlet { startIndex: e } = this.control.getRange();\n\t\tthis.control.getElementList()[e + 1]?.controlId === this.element.controlId && (this._createSelectPopupDom(), this.isPopup = !0);\n\t}';

const SELECT_CREATE_POPUP =
  '_createSelectPopupDom() {\n\t\tlet e = this.element.control, t = e.valueSets;\n\t\tif (!Array.isArray(t) || !t.length) return;';
const SELECT_CREATE_POPUP_REPLACEMENT =
  '_createSelectPopupDom() {\n\t\tif (typeof window !== "undefined" && window.__EMR_LAST_POINTER_BUTTON__ !== 0) return;\n\t\tlet e = this.element.control, t = e.valueSets;\n\t\tif (!Array.isArray(t) || !t.length) return;';

const SELECT_INIT_AWAKE =
  'else if (t.type === O.SELECT) {\n\t\t\tlet t = new za(e, this);\n\t\t\tthis.activeControl = t, t.awake();\n\t\t}';
const SELECT_INIT_AWAKE_REPLACEMENT =
  'else if (t.type === O.SELECT) {\n\t\t\tlet t = new za(e, this);\n\t\t\tthis.activeControl = t;\n\t\t\t(typeof window === "undefined" || window.__EMR_LAST_POINTER_BUTTON__ === 0) && t.awake();\n\t\t}';

const SELECT_REENTER_AWAKE =
  '(this.activeControl instanceof za || this.activeControl instanceof Ha || this.activeControl instanceof Wa) && (e.controlComponent === k.POSTFIX ? this.activeControl.destroy() : this.activeControl.awake())';
const SELECT_REENTER_AWAKE_REPLACEMENT =
  '(this.activeControl instanceof za || this.activeControl instanceof Ha || this.activeControl instanceof Wa) && (e.controlComponent === k.POSTFIX ? this.activeControl.destroy() : (!(this.activeControl instanceof za) || typeof window === "undefined" || window.__EMR_LAST_POINTER_BUTTON__ === 0) && this.activeControl.awake())';

/**
 * 横线行本来不吃 spacingBefore（只认段首零宽）。不补的话只能插线、不能按像素挪位置。
 * 标记：__EMR_SEP_SPACING__
 */
const SEP_SPACING_NEEDLE =
  'l.value === "\u200b" && !l.listWrap && (e.offsetY += (l.spacingBefore || i[n + 1]?.spacingBefore || 0) * h), z.push(e);';
const SEP_SPACING_REPLACEMENT =
  '(l.value === "\u200b" && !l.listWrap || l.type === T.SEPARATOR) && (e.offsetY += (l.spacingBefore || i[n + 1]?.spacingBefore || 0) * h), z.push(e); /*__EMR_SEP_SPACING__*/';

function patchSeparatorSpacing(code: string): string {
  if (!code.includes(SEP_SPACING_NEEDLE) || code.includes('/*__EMR_SEP_SPACING__*/')) {
    return code;
  }
  return code.replace(SEP_SPACING_NEEDLE, SEP_SPACING_REPLACEMENT);
}

function patchSelectSkipAwakeOnRightClick(code: string): string {
  let next = code;
  if (
    next.includes('function di(e, t) {') &&
    !next.includes('/*__EMR_SELECT_LEFT_ONLY__*/')
  ) {
    next = next.replace(
      'function di(e, t) {\n\tlet n = t.getDraw(), i = si(e, n.getPageContainer());',
      'function di(e, t) {\n\t/*__EMR_SELECT_LEFT_ONLY__*/\n\ttypeof window !== "undefined" && (window.__EMR_LAST_POINTER_BUTTON__ = e.button);\n\tlet n = t.getDraw(), i = si(e, n.getPageContainer());',
    );
  }
  if (
    !next.includes('window.__EMR_LAST_POINTER_BUTTON__ = e.button') &&
    next.includes(SELECT_MOUSEDOWN_RECORD)
  ) {
    next = next.replace(SELECT_MOUSEDOWN_RECORD, SELECT_MOUSEDOWN_RECORD_REPLACEMENT);
  }
  if (next.includes(SELECT_AWAKE_BODY) && !next.includes('window.__EMR_LAST_POINTER_BUTTON__ !== 0) return;\n\t\tif (this.isPopup')) {
    next = next.replace(SELECT_AWAKE_BODY, SELECT_AWAKE_BODY_REPLACEMENT);
  }
  if (
    next.includes(SELECT_CREATE_POPUP) &&
    !next.includes('window.__EMR_LAST_POINTER_BUTTON__ !== 0) return;\n\t\tlet e = this.element.control, t = e.valueSets')
  ) {
    next = next.replace(SELECT_CREATE_POPUP, SELECT_CREATE_POPUP_REPLACEMENT);
  }
  if (next.includes(SELECT_INIT_AWAKE)) {
    next = next.replace(SELECT_INIT_AWAKE, SELECT_INIT_AWAKE_REPLACEMENT);
  }
  if (
    next.includes(SELECT_REENTER_AWAKE) &&
    !next.includes('window.__EMR_LAST_POINTER_BUTTON__ === 0) && this.activeControl.awake()')
  ) {
    next = next.replace(SELECT_REENTER_AWAKE, SELECT_REENTER_AWAKE_REPLACEMENT);
  }
  return next;
}

/** 控件蓝底按字形高度；表格线宽/行高；右键粘贴；级联菜单手感 */
export function canvasEditorHighlightPatch(): Plugin {
  return {
    name: 'canvas-editor-highlight-patch',
    enforce: 'pre',
    configureServer(server) {
      const patchFile = fileURLToPath(new URL('./vite.canvas-editor-patch.ts', import.meta.url));
      const invalidate = (file: string) => {
        if (file.replace(/\\/g, '/') !== patchFile.replace(/\\/g, '/')) return;
        for (const mod of server.moduleGraph.idToModuleMap.values()) {
          if (mod.id && mod.id.includes('canvas-editor') && !mod.id.includes('canvas-editor-plugin')) {
            server.moduleGraph.invalidateModule(mod);
          }
        }
      };
      server.watcher.add(patchFile);
      server.watcher.on('change', invalidate);
    },
    transform(code, id) {
      if (!id.includes('canvas-editor') || id.includes('canvas-editor-plugin')) return;
      let next = code;
      let changed = false;
      if (next.includes(NEEDLE)) {
        next = next.replace(NEEDLE, REPLACEMENT);
        changed = true;
      }
      if (next.includes(BORDER_ATTR_NEEDLE)) {
        next = next.replaceAll(BORDER_ATTR_NEEDLE, BORDER_ATTR_REPLACEMENT);
        changed = true;
      }
      const withTable = patchTableRowMetrics(next);
      if (withTable !== next) {
        next = withTable;
        changed = true;
      }
      const withChoice = patchChoiceControls(next);
      if (withChoice !== next) {
        next = withChoice;
        changed = true;
      }
      const withFillTextDrag = patchFillTextDragDelete(next);
      if (withFillTextDrag !== next) {
        next = withFillTextDrag;
        changed = true;
      }
      const withTyping = patchTypingCost(next);
      if (withTyping !== next) {
        next = withTyping;
        changed = true;
      }
      const withTextSharp = patchTextSharpness(next);
      if (withTextSharp !== next) {
        next = withTextSharp;
        changed = true;
      }
      const withClipboard = patchClipboardPaste(next);
      if (withClipboard !== next) {
        next = withClipboard;
        changed = true;
      }
      const withMenu = patchContextMenuFeel(next);
      if (withMenu !== next) {
        next = withMenu;
        changed = true;
      }
      const withSelectRmb = patchSelectSkipAwakeOnRightClick(next);
      if (withSelectRmb !== next) {
        next = withSelectRmb;
        changed = true;
      }
      const withSepSpacing = patchSeparatorSpacing(next);
      if (withSepSpacing !== next) {
        next = withSepSpacing;
        changed = true;
      }
      const withFillHover = patchFillControlHoverEdge(next);
      if (withFillHover !== next) {
        next = withFillHover;
        changed = true;
      }
      if (!changed) return;
      return { code: next, map: null };
    },
  };
}

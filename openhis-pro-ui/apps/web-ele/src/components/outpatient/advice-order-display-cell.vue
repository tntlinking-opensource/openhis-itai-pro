<script setup lang="ts">
import { computed } from 'vue';

import { ElTag } from 'element-plus';

import DrugOrderGroupCell from '#/components/outpatient/drug-order-group-cell.vue';
import { resolveSkinTestOutcomePillClass } from '#/utils/advice/advice-status-display';
import {
  formatMedicationDoseDisplay,
  formatMedicationDoseSummaryLine,
} from '#/utils/doctor-station/medication-dose-display';
import { parseTcmCollapsedHerbDisplay } from '#/utils/tcm-prescription-display';

defineOptions({ name: 'AdviceOrderDisplayCell' });

const props = withDefaults(
  defineProps<{
    /** 申请单整单号（有值时在扩展行右侧展示 Tag） */
    applyFormNo?: null | string;
    content?: null | string;
    dosageText?: null | string;
    extension?: null | string;
    groupItems?: AdviceDrugLineSource[] | null;
    /**
     * 申请单主行下挂的派生辅助行（耗材 / 采血费等诊疗费用）。
     * 内容列缩进展示，不另占表格行。
     */
    serviceApplyBoundRows?: Array<{
      content?: null | string;
      dosageText?: null | string;
      key?: string;
      lineTotalAmount?: null | string;
    }> | null;
    rowKey: string;
    /** 单行（非成组）皮试结果 code */
    skinTestOutcomeCode?: null | string;
    /** 单行（非成组）皮试结果展示 */
    skinTestOutcomeText?: null | string;
    /** 签发时间（辅助行右侧；未签发为空） */
    startTime?: null | string;
    /**
     * 加急展示文案（检验/检查 priorityEnum=EM 时为「急」；空不展示）。
     * 医生站/护士站医嘱内容旁回显，与打印中心急采同口径。
     */
    urgencyText?: null | string;
    /** 病案首页：方闭合用法/付数 */
    tcmClosingMeta?: string;
    /** 病案首页：代煎 companion 文案 */
    tcmDecoctionText?: string;
    /** 中药方折叠行：药名+剂量改流式网格，避免横排 nowrap 挤成竖字 */
    tcmFlag?: boolean;
    /** 病案首页：同方饮片行 */
    tcmHerbLines?: null | TcmPrescriptionHerbLine[];
    /** 病案首页：按方合并后的标题（如中药汤剂） */
    tcmPrescriptionTitle?: string;
    /**
     * 药名超长时换行展示（住院护士站执行/校对）；默认省略以免把剂量挤到下一行。
     * 换行后剂量仍靠右，完整药名可悬停 title 查看。
     */
    wrapTitle?: boolean;
  }>(),
  {
    applyFormNo: undefined,
    content: undefined,
    dosageText: undefined,
    extension: undefined,
    groupItems: undefined,
    serviceApplyBoundRows: undefined,
    startTime: undefined,
    tcmFlag: false,
    skinTestOutcomeCode: undefined,
    skinTestOutcomeText: undefined,
    urgencyText: undefined,
    tcmPrescriptionTitle: undefined,
    tcmHerbLines: undefined,
    tcmClosingMeta: undefined,
    tcmDecoctionText: undefined,
    wrapTitle: false,
  },
);

/** 按方合并后的一味饮片（与住院 AdviceRowItem.tcmHerbLines 同构） */
interface TcmPrescriptionHerbLine {
  name: string;
  dose: string;
}

/**
 * 与医嘱编辑保存项展示字段对齐（仅声明本组件用到的键；调用方传入完整 DTO 亦可）。
 */
interface AdviceDrugLineSource {
  selectedDrugName?: string;
  selectedDrugSpec?: string;
  pharmacy?: string;
  singleDose?: number | string;
  doseSubUnit?: string;
  totalAmount?: number | string;
  totalAmountUnit?: string;
  usage?: string;
  frequency?: string;
  medicationDays?: number | string;
  /** 医嘱备注（成组共用行与扩展行同源） */
  remark?: string;
  dosageDisplay?: string;
  /** 成组共用行滴速展示 */
  speedDisplay?: string;
  /** 皮试结果 code / 展示（仅皮试药且已登记） */
  skinTestOutcomeCode?: string;
  skinTestOutcomeText?: string;
  splitDose?: number | string;
  splitDoseUnitCode?: string;
  splitDoseUnitName?: string;
  doseUnitCode?: string;
}

function str(v: unknown): string {
  if (v === null || v === undefined) return '';
  return String(v).trim();
}

function toLineSource(item: unknown): AdviceDrugLineSource {
  return (item ?? {}) as AdviceDrugLineSource;
}

/** 题名：名称【规格】（药房）；缺省则不拼对应片段 */
function formatDrugTitle(d: AdviceDrugLineSource): string {
  const name = str(d.selectedDrugName);
  const spec = str(d.selectedDrugSpec);
  const ph = str(d.pharmacy);
  let out = name;
  if (spec) out += `【${spec}】`;
  if (ph) out += `（${ph}）`;
  return out;
}

/**
 * 剂量行：优先 dosageDisplay / 结构化计量+拆零；总量仍拼「共」。
 * 住院护士站仅下发整段 dosageDisplay 时走 singleDose 原样回显。
 */
function formatDrugDose(d: AdviceDrugLineSource): string {
  const readyDisplay = str(d.dosageDisplay);
  const dosePart = formatMedicationDoseDisplay({
    dosageDisplay: readyDisplay || undefined,
    dose: d.singleDose,
    doseUnitCode: d.doseUnitCode,
    doseUnitName: d.doseSubUnit,
    splitDose: d.splitDose,
    splitDoseUnitCode: d.splitDoseUnitCode,
    splitDoseUnitName: d.splitDoseUnitName,
  });
  // 仅有现成文案且无单位字段时（如住院护士 dosageDisplay 塞进 singleDose）
  const left = dosePart || (str(d.singleDose) && !str(d.doseSubUnit) ? str(d.singleDose) : '');
  return formatMedicationDoseSummaryLine({
    dosageDisplay: left || undefined,
    quantity: d.totalAmount,
    unitName: d.totalAmountUnit,
    includeTotal: true,
  });
}

function lineParts(item: unknown) {
  const d = toLineSource(item);
  return { title: formatDrugTitle(d), dose: formatDrugDose(d) };
}

/** 从扩展行抽出备注正文（成组不走 fallback，需单独拼到共用行） */
function remarkFromExtension(extension: string): string {
  for (const part of extension.split('；')) {
    const text = part.trim();
    if (text.startsWith('备注：')) {
      return text.slice('备注：'.length).trim();
    }
  }
  return '';
}

/** 组内首条非空备注；缺则回落 extension 的「备注：」段 */
function pickSharedRemark(items: readonly unknown[]): string {
  for (const item of items) {
    const remark = str(toLineSource(item).remark);
    if (remark) {
      return remark;
    }
  }
  return remarkFromExtension(str(props.extension));
}

/** 组内共用行：用法、频次、滴速、天数、备注；缺省则不拼该段 */
function formatSharedLine(items: readonly unknown[]): string {
  if (items.length === 0) return '';
  const d = toLineSource(items[0]);
  const usage = str(d.usage);
  const freq = str(d.frequency);
  const days = str(d.medicationDays);
  // 同组滴速一致；首行常为溶媒无码，从组内任一条取展示名
  let speed = '';
  for (const item of items) {
    speed = str(toLineSource(item).speedDisplay);
    if (speed) {
      break;
    }
  }
  const dayPart = days ? `（${days}天）` : '';
  const parts: string[] = [];
  if (usage && freq) {
    parts.push(`${usage}，${freq}`);
  } else if (usage || freq) {
    parts.push(usage || freq);
  }
  if (speed) {
    parts.push(`滴速：${speed}`);
  }
  const body = parts.length === 0 ? dayPart : `${parts.join('，')}${dayPart}`;
  const remark = pickSharedRemark(items);
  const remarkPart = remark ? `备注：${remark}` : '';
  if (body && remarkPart) {
    return `${body}；${remarkPart}`;
  }
  return body || remarkPart;
}

/** 手术医嘱内容段分隔（与后端 InpatientNurseStationConstants 一致） */
const SURGERY_CONTENT_SEGMENT_SEP = '｜';

/** 固定主句识别：拟于{时间}在{麻醉方式}下行{术式} */
const SURGERY_SENTENCE_MARKER = '下行';
const SURGERY_SENTENCE_PLANNED_PREFIX = '拟于';

/** 拟手术时间前缀（旧串兼容） */
const SURGERY_TIME_PREFIX = '拟手术：';

/** 人员/详情段前缀（主刀/助/护士/麻醉医生；护士站详情） */
const SURGERY_PERSON_PREFIXES = ['主刀：', '一助：', '二助：', '配合护士：', '麻醉医生：'] as const;

/** 临床属性段前缀（级别/切口） */
const SURGERY_CLINICAL_PREFIXES = ['手术级别：', '切口：'] as const;

/** 麻醉方式前缀（旧串兼容；主内容已并入固定句式） */
const SURGERY_ANESTHESIA_METHOD_PREFIX = '麻醉方式：';
const SURGERY_LEGACY_LINKED_ANESTHESIA_PREFIX = '关联麻醉：';

/** 麻醉相关前缀（旧串） */
const SURGERY_ANESTHESIA_PREFIXES = [
  SURGERY_ANESTHESIA_METHOD_PREFIX,
  SURGERY_LEGACY_LINKED_ANESTHESIA_PREFIX,
] as const;

/** 全部手术横表前缀：用于识别手术内容串 */
const SURGERY_META_PREFIXES = [
  ...SURGERY_PERSON_PREFIXES,
  ...SURGERY_CLINICAL_PREFIXES,
  SURGERY_TIME_PREFIX,
  ...SURGERY_ANESTHESIA_PREFIXES,
] as const;

/**
 * 是否手术固定主句（拟于…下行… / 在…下行…）。
 */
function isSurgeryMainSentence(text: string): boolean {
  const t = text.trim();
  if (!t.includes(SURGERY_SENTENCE_MARKER)) {
    return false;
  }
  return t.startsWith(SURGERY_SENTENCE_PLANNED_PREFIX) || t.startsWith('在');
}

const contentTrim = computed(() => str(props.content));
const dosageTrim = computed(() => str(props.dosageText));
const extensionTrim = computed(() => str(props.extension));
const applyFormNoTrim = computed(() => str(props.applyFormNo));
const startTimeTrim = computed(() => str(props.startTime));

/**
 * 从「前缀：值」段取展示值；不匹配返回空串。
 *
 * @param segment 单段文案
 * @param prefix 前缀
 */
function surgerySegmentValue(segment: string, prefix: string): string {
  if (!segment.startsWith(prefix)) {
    return '';
  }
  return segment.slice(prefix.length).trim();
}

/**
 * 按前缀集合收集段值（保序），拼成「标签 值」项。
 *
 * @param segments 全部横表段
 * @param prefixes 前缀列表
 */
function collectSurgeryLabeledItems(
  segments: readonly string[],
  prefixes: readonly string[],
): Array<{ label: string; value: string }> {
  const items: Array<{ label: string; value: string }> = [];
  for (const segment of segments) {
    for (const prefix of prefixes) {
      const value = surgerySegmentValue(segment, prefix);
      if (!value) {
        continue;
      }
      // 标签去掉冒号，版式里用「主刀 王某某」
      items.push({ label: prefix.replace(/：$/, ''), value });
      break;
    }
  }
  return items;
}

/**
 * 从固定主句「在{麻醉方式}下行… / 拟于…在{麻醉方式}下行…」抽出麻醉方式。
 */
function extractAnesthesiaMethodFromSentence(sentence: string): string {
  const text = sentence.trim();
  if (!text.includes(SURGERY_SENTENCE_MARKER)) {
    return '';
  }
  const markerIndex = text.lastIndexOf(SURGERY_SENTENCE_MARKER);
  if (markerIndex <= 0) {
    return '';
  }
  const before = text.slice(0, markerIndex);
  const inIndex = before.lastIndexOf('在');
  if (inIndex === -1) {
    return '';
  }
  return before.slice(inIndex + 1).trim();
}

/**
 * 解析手术医嘱内容。
 * 标题原样用开立/接口主句，前端不再截术式短名、也不再二次拼装；
 * 仅从「｜」后段拆麻醉方式/麻醉医生等附加信息。
 */
const surgeryContentBlock = computed(() => {
  const raw = contentTrim.value;
  if (!raw) {
    return null;
  }
  // 医生站仅主句、无分隔符：原样展示，附加信息只抽麻醉方式
  if (!raw.includes(SURGERY_CONTENT_SEGMENT_SEP)) {
    if (!isSurgeryMainSentence(raw)) {
      return null;
    }
    const methodFromSentence = extractAnesthesiaMethodFromSentence(raw);
    const metaItems: Array<{ label: string; value: string }> = [];
    if (methodFromSentence) {
      metaItems.push({ label: '麻醉方式', value: methodFromSentence });
    }
    return {
      title: raw,
      procedureTime: '',
      personItems: [] as Array<{ label: string; value: string }>,
      clinicalItems: [] as Array<{ label: string; value: string }>,
      anesthesiaText: methodFromSentence,
      metaItems,
    };
  }
  const parts = raw
    .split(SURGERY_CONTENT_SEGMENT_SEP)
    .map((part) => part.trim())
    .filter((part) => part.length > 0);
  if (parts.length === 0) {
    return null;
  }
  const head = parts[0] ?? '';
  const metaParts = parts.slice(1);
  const looksLikeNew = isSurgeryMainSentence(head);
  const looksLikeLegacy =
    !looksLikeNew &&
    parts.length >= 2 &&
    metaParts.some((part) => SURGERY_META_PREFIXES.some((prefix) => part.startsWith(prefix)));
  if (!looksLikeNew && !looksLikeLegacy) {
    return null;
  }
  let procedureTime = '';
  let anesthesiaText = '';
  // 新句式：麻醉方式嵌在主句；旧串才从段里拆拟手术/麻醉方式
  if (looksLikeNew) {
    anesthesiaText = extractAnesthesiaMethodFromSentence(head);
  } else {
    for (const segment of metaParts) {
      const timeValue = surgerySegmentValue(segment, SURGERY_TIME_PREFIX);
      if (timeValue) {
        procedureTime = timeValue;
        break;
      }
    }
    for (const segment of metaParts) {
      for (const prefix of SURGERY_ANESTHESIA_PREFIXES) {
        const anesthValue = surgerySegmentValue(segment, prefix);
        if (!anesthValue) {
          continue;
        }
        anesthesiaText = anesthValue;
        break;
      }
      if (anesthesiaText) {
        break;
      }
    }
  }
  const personItems = collectSurgeryLabeledItems(metaParts, SURGERY_PERSON_PREFIXES);
  const clinicalItems = collectSurgeryLabeledItems(metaParts, SURGERY_CLINICAL_PREFIXES);
  const metaItems: Array<{ label: string; value: string }> = [];
  if (anesthesiaText) {
    metaItems.push({ label: '麻醉方式', value: anesthesiaText });
  }
  metaItems.push(...personItems, ...clinicalItems);
  return {
    // 首段原样展示（开立/后端给什么显示什么）
    title: head,
    procedureTime,
    personItems,
    clinicalItems,
    anesthesiaText,
    metaItems,
  };
});

/**
 * 手术附加信息项；扩展行若只剩执行科室名则对手术行隐藏。
 */
const surgeryMetaItems = computed(() => surgeryContentBlock.value?.metaItems ?? []);

/** 非手术扩展文案；手术行丢掉纯科室名 */
const nonSurgeryExtensionText = computed(() => {
  if (surgeryContentBlock.value) {
    const rawExtension = extensionTrim.value;
    if (!rawExtension) {
      return '';
    }
    const looksLikeDeptOnly =
      !rawExtension.includes('：') &&
      !rawExtension.includes('备注') &&
      !rawExtension.includes('滴速') &&
      !rawExtension.includes('医技');
    return looksLikeDeptOnly ? '' : rawExtension;
  }
  return extensionTrim.value;
});

/** 中药折叠行：空格并列药名/剂量 → 配对单元；付数拆到扩展行旁 */
const tcmCollapsed = computed(() => {
  if (props.tcmFlag !== true) {
    return null;
  }
  if ((props.tcmHerbLines?.length ?? 0) > 0) {
    return null;
  }
  return parseTcmCollapsedHerbDisplay(props.content, props.dosageText);
});

/** 按方合并后的饮片明细 */
const tcmRxHerbLines = computed(() => props.tcmHerbLines ?? []);

/** 方标题（中药汤剂） */
const tcmRxTitle = computed(() => str(props.tcmPrescriptionTitle));

/** 方闭合：用法 + 付数 */
const tcmRxClosing = computed(() => str(props.tcmClosingMeta));

/** 代煎 companion 文案 */
const tcmRxDecoction = computed(() => str(props.tcmDecoctionText));

/** 病案首页按方合并块：有饮片明细时走竖排汤剂版式 */
const showTcmPrescriptionBlock = computed(
  () => props.tcmFlag === true && tcmRxHerbLines.value.length > 0,
);

const tcmHerbPairs = computed(() => tcmCollapsed.value?.pairs ?? []);

const tcmDoseCountText = computed(() => tcmCollapsed.value?.doseCountText ?? '');

const tcmDosageFallback = computed(() => tcmCollapsed.value?.dosageWithoutCount ?? '');

const showFallbackMain = computed(
  () => contentTrim.value.length > 0 || dosageTrim.value.length > 0,
);

/** 扩展行：手术附加项 / 申请单 / 折叠付数 / 签发时间；汤剂块内已画代煎，此处不再重复 */
const showExtensionRow = computed(
  () =>
    (surgeryMetaItems.value.length > 0 && !showTcmPrescriptionBlock.value) ||
    (nonSurgeryExtensionText.value.length > 0 && !showTcmPrescriptionBlock.value) ||
    applyFormNoTrim.value.length > 0 ||
    tcmDoseCountText.value.length > 0 ||
    (tcmRxDecoction.value.length > 0 && !showTcmPrescriptionBlock.value) ||
    startTimeTrim.value.length > 0,
);

/** 无组或空数组时交给 DrugOrderGroupCell #fallback */
const shellItems = computed(() => {
  const g = props.groupItems;
  if (g === null || g === undefined || g.length === 0) {
    return undefined;
  }
  return g;
});

/** 申请单派生辅助行（耗材/采血费等） */
const boundChildRows = computed(() => {
  const rows = props.serviceApplyBoundRows;
  if (rows === null || rows === undefined || rows.length === 0) {
    return [];
  }
  return rows
    .map((row, index) => ({
      key: str(row.key) || `${props.rowKey}-bound-${index}`,
      content: str(row.content),
      dosageText: str(row.dosageText),
      lineTotalAmount: str(row.lineTotalAmount),
    }))
    .filter((row) => row.content.length > 0 || row.dosageText.length > 0);
});

/** 成组/单条共用行：用法频次等 + 申请单号 + 签发时间 */
const showSharedAuxRow = computed(
  () =>
    Boolean(formatSharedLine(shellItems.value ?? [])) ||
    applyFormNoTrim.value.length > 0 ||
    startTimeTrim.value.length > 0,
);

/** 单行皮试结果角标（非成组 fallback 用） */
const fallbackSkinTestOutcomeText = computed(() => str(props.skinTestOutcomeText));
const fallbackSkinTestOutcomeCode = computed(() => str(props.skinTestOutcomeCode));

/** 加急「急」角标（检验/检查 EM） */
const urgencyPillText = computed(() => str(props.urgencyText));

/** 成组行内皮试结果角标 */
function lineSkinTestOutcomeText(item: unknown): string {
  return str(toLineSource(item).skinTestOutcomeText);
}

function lineSkinTestOutcomeCode(item: unknown): string {
  return str(toLineSource(item).skinTestOutcomeCode);
}
</script>

<template>
  <div class="advice-order-display-cell">
  <DrugOrderGroupCell :row-key="rowKey" :items="shellItems">
    <template #line="{ item }">
      <div class="advice-order-line-row">
        <span
          v-if="lineParts(item).title"
          class="drug-main-text drug-main-text--with-tag"
          :class="{ 'drug-main-text--wrap': wrapTitle }"
        >
          <span :title="lineParts(item).title">{{ lineParts(item).title }}</span>
          <span
            v-if="lineSkinTestOutcomeText(item)"
            class="skin-test-outcome-pill"
            :class="resolveSkinTestOutcomePillClass(lineSkinTestOutcomeCode(item))"
          >
            {{ lineSkinTestOutcomeText(item) }}
          </span>
          <span v-if="urgencyPillText" class="urgency-pill" title="加急">{{ urgencyPillText }}</span>
        </span>
        <span v-if="lineParts(item).dose" class="group-drug-dose">{{ lineParts(item).dose }}</span>
      </div>
    </template>
    <template #shared="{ items }">
      <div
        v-if="showSharedAuxRow"
        class="advice-order-extension-row advice-order-extension-row--spread"
      >
        <div class="advice-order-extension-row__start">
          <span v-if="formatSharedLine(items)" class="advice-order-extension-text">{{
            formatSharedLine(items)
          }}</span>
        </div>
        <div class="advice-order-extension-row__end">
          <ElTag
            v-if="applyFormNoTrim"
            class="advice-order-apply-form-tag"
            effect="plain"
            type="primary"
          >
            申请单 {{ applyFormNoTrim }}
          </ElTag>
          <span v-if="startTimeTrim" class="advice-order-extension-row__time">{{
            startTimeTrim
          }}</span>
        </div>
      </div>
    </template>
    <template #main="{ item }">
      <div class="advice-order-line-row">
        <span
          v-if="lineParts(item).title"
          class="drug-main-text drug-main-text--with-tag"
          :class="{ 'drug-main-text--wrap': wrapTitle }"
        >
          <span :title="lineParts(item).title">{{ lineParts(item).title }}</span>
          <span
            v-if="lineSkinTestOutcomeText(item)"
            class="skin-test-outcome-pill"
            :class="resolveSkinTestOutcomePillClass(lineSkinTestOutcomeCode(item))"
          >
            {{ lineSkinTestOutcomeText(item) }}
          </span>
          <span v-if="urgencyPillText" class="urgency-pill" title="加急">{{ urgencyPillText }}</span>
        </span>
        <span v-if="lineParts(item).dose" class="group-drug-dose">{{ lineParts(item).dose }}</span>
      </div>
    </template>
    <template #fallback>
      <!-- 病案首页：一张中药方一行，饮片竖排，末味后接用法/付数 -->
      <template v-if="showTcmPrescriptionBlock">
        <div class="tcm-rx-block">
          <div
            v-for="(herb, index) in tcmRxHerbLines"
            :key="`${rowKey}-rx-${index}`"
            class="tcm-rx-block__line"
          >
            <span v-if="index === 0 && tcmRxTitle" class="tcm-rx-block__title">
              {{ tcmRxTitle }}(
            </span>
            <span class="tcm-rx-block__herb">
              {{ herb.name }}<template v-if="herb.dose">:{{ herb.dose }}</template>
            </span>
            <span v-if="index === tcmRxHerbLines.length - 1" class="tcm-rx-block__close">
              )<template v-if="tcmRxClosing">{{ tcmRxClosing }}</template>
            </span>
          </div>
          <div v-if="tcmRxDecoction" class="tcm-rx-block__decoction">{{ tcmRxDecoction }}</div>
        </div>
      </template>
      <!-- 护士站折叠中药方：药名+剂量流式网格，避免横排 nowrap 挤成逐字竖排 -->
      <template v-else-if="tcmFlag">
        <div v-if="tcmHerbPairs.length > 0" class="tcm-herb-grid">
          <span
            v-for="(pair, index) in tcmHerbPairs"
            :key="`${rowKey}-tcm-${index}`"
            class="tcm-herb-chip"
          >
            <span class="tcm-herb-name">{{ pair.name }}</span>
            <span v-if="pair.dose" class="tcm-herb-dose">{{ pair.dose }}</span>
          </span>
        </div>
        <div v-else-if="showFallbackMain" class="advice-order-tcm-stack">
          <span
            v-if="contentTrim"
            class="drug-main-text"
            :class="{ 'drug-main-text--wrap': wrapTitle }"
            :title="contentTrim"
          >
            {{ contentTrim }}
          </span>
          <span v-if="tcmDosageFallback" class="group-drug-dose group-drug-dose--wrap">
            {{ tcmDosageFallback }}
          </span>
        </div>
      </template>
      <!-- 手术：主句一行（不展示次数）；麻醉方式/麻醉医生等进下方附加信息行 -->
      <div v-else-if="surgeryContentBlock" class="surgery-advice-block">
        <div class="surgery-advice-block__title-row">
          <span class="surgery-advice-block__title">{{ surgeryContentBlock.title }}</span>
          <span
            v-if="surgeryContentBlock.procedureTime"
            class="surgery-advice-block__time"
            :title="`拟手术时间 ${surgeryContentBlock.procedureTime}`"
          >
            <span class="surgery-advice-block__time-label">拟手术</span>
            <span class="surgery-advice-block__time-value">{{
              surgeryContentBlock.procedureTime
            }}</span>
          </span>
          <span
            v-if="fallbackSkinTestOutcomeText"
            class="skin-test-outcome-pill"
            :class="resolveSkinTestOutcomePillClass(fallbackSkinTestOutcomeCode)"
          >
            {{ fallbackSkinTestOutcomeText }}
          </span>
          <span v-if="urgencyPillText" class="urgency-pill" title="加急">{{ urgencyPillText }}</span>
        </div>
      </div>
      <div v-else-if="showFallbackMain" class="advice-order-line-row">
        <span
          v-if="contentTrim"
          class="drug-main-text drug-main-text--with-tag"
          :class="{ 'drug-main-text--wrap': wrapTitle }"
        >
          <span :title="contentTrim">{{ contentTrim }}</span>
          <span
            v-if="fallbackSkinTestOutcomeText"
            class="skin-test-outcome-pill"
            :class="resolveSkinTestOutcomePillClass(fallbackSkinTestOutcomeCode)"
          >
            {{ fallbackSkinTestOutcomeText }}
          </span>
          <span v-if="urgencyPillText" class="urgency-pill" title="加急">{{ urgencyPillText }}</span>
        </span>
        <span v-if="dosageTrim" class="group-drug-dose">{{ dosageTrim }}</span>
      </div>
      <div
        v-if="showExtensionRow"
        class="normal-drug-shared advice-order-extension-row advice-order-extension-row--spread"
        :class="{ 'advice-order-extension-row--surgery': !!surgeryContentBlock }"
      >
        <div class="advice-order-extension-row__start">
          <span v-if="tcmDoseCountText" class="advice-order-tcm-fu">{{ tcmDoseCountText }}</span>
          <span v-if="tcmRxDecoction" class="advice-order-extension-text">{{
            tcmRxDecoction
          }}</span>
          <template v-else-if="surgeryMetaItems.length > 0">
            <span
              v-for="(item, index) in surgeryMetaItems"
              :key="`${rowKey}-surg-meta-${index}`"
              class="surgery-advice-meta-item"
            >
              <span class="surgery-advice-meta-item__label">{{ item.label }}</span>
              <span class="surgery-advice-meta-item__value">{{ item.value }}</span>
            </span>
            <span
              v-if="nonSurgeryExtensionText"
              class="advice-order-extension-text surgery-advice-meta-extra"
            >
              {{ nonSurgeryExtensionText }}
            </span>
          </template>
          <span v-else-if="nonSurgeryExtensionText" class="advice-order-extension-text">{{
            nonSurgeryExtensionText
          }}</span>
        </div>
        <div class="advice-order-extension-row__end">
          <ElTag
            v-if="applyFormNoTrim"
            class="advice-order-apply-form-tag"
            effect="plain"
            type="primary"
          >
            申请单 {{ applyFormNoTrim }}
          </ElTag>
          <span v-if="startTimeTrim" class="advice-order-extension-row__time">{{
            startTimeTrim
          }}</span>
        </div>
      </div>
    </template>
  </DrugOrderGroupCell>
  <!-- 申请单带出的耗材/诊疗费用：挂主行下辅助行 -->
  <div
    v-for="bound in boundChildRows"
    :key="bound.key"
    class="advice-order-bound-row"
  >
    <span class="advice-order-bound-row__marker" aria-hidden="true" />
    <span
      v-if="bound.content"
      class="advice-order-bound-row__name"
      :title="bound.content"
    >
      {{ bound.content }}
    </span>
    <span v-if="bound.dosageText" class="advice-order-bound-row__dose">{{
      bound.dosageText
    }}</span>
  </div>
  </div>
</template>

<style scoped>
.advice-order-display-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
  width: 100%;
  min-width: 0;
}

.advice-order-bound-row {
  display: grid;
  grid-template-columns: 12px minmax(0, 1fr) auto;
  align-items: baseline;
  column-gap: 6px;
  width: 100%;
  min-width: 0;
  padding-left: 4px;
  color: var(--el-text-color-regular);
  font-size: 13px;
  line-height: 1.4;
}

.advice-order-bound-row__marker {
  width: 6px;
  height: 6px;
  margin-top: 0.35em;
  border: 1px solid var(--el-border-color);
  border-radius: 1px;
  background: transparent;
}

.advice-order-bound-row__name {
  min-width: 0;
  overflow: hidden;
  font-weight: 500;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.advice-order-bound-row__dose {
  flex: 0 0 auto;
  color: var(--el-text-color-secondary);
  white-space: nowrap;
}

/* 药名【规格】居左、剂量居右，同一行对齐；超长药名省略，不把剂量甩到下一行，也不撑出横向滚动 */
.advice-order-line-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: baseline;
  column-gap: 12px;
  width: 100%;
  max-width: 100%;
  min-width: 0;
}

.advice-order-line-row .drug-main-text {
  min-width: 0;
  max-width: 100%;
  overflow: hidden;
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 600;
  text-align: left;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.advice-order-line-row .drug-main-text--with-tag {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
}

.advice-order-line-row .drug-main-text--with-tag > span:first-child {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 护士站：超长药名换行，剂量仍靠右，避免规格被省略号截断 */
.advice-order-line-row:has(.drug-main-text--wrap) {
  align-items: start;
}

.advice-order-line-row .drug-main-text.drug-main-text--wrap,
.advice-order-tcm-stack .drug-main-text.drug-main-text--wrap {
  overflow: visible;
  white-space: normal;
  text-overflow: unset;
  word-break: break-word;
  overflow-wrap: anywhere;
}

.advice-order-line-row .drug-main-text--wrap.drug-main-text--with-tag > span:first-child {
  overflow: visible;
  white-space: normal;
  text-overflow: unset;
  word-break: break-word;
  overflow-wrap: anywhere;
}

.drug-main-text--with-tag {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.skin-test-outcome-pill {
  flex-shrink: 0;
  display: inline-block;
  height: 20px;
  padding: 0 8px;
  border-radius: 4px;
  color: var(--el-color-white);
  font-size: 12px;
  font-weight: 700;
  line-height: 20px;
  text-align: center;
  white-space: nowrap;
  vertical-align: middle;
}

.skin-test-outcome-pill--positive {
  background: var(--el-color-danger);
}

.skin-test-outcome-pill--negative {
  background: var(--el-color-success);
}

/** 检验/检查加急「急」角标（与打印中心急采同口径） */
.urgency-pill {
  flex-shrink: 0;
  display: inline-block;
  height: 20px;
  padding: 0 8px;
  border-radius: 4px;
  color: var(--el-color-white);
  font-size: 12px;
  font-weight: 700;
  line-height: 20px;
  text-align: center;
  white-space: nowrap;
  vertical-align: middle;
  background: var(--el-color-danger);
}

.skin-test-outcome-pill--default {
  background: var(--el-color-info);
}

.advice-order-line-row .group-drug-dose {
  color: var(--el-text-color-primary);
  font-size: 14px;
  white-space: nowrap;
  text-align: right;
}

/* 中药方：药名与剂量同芯片，自动换行，避免长剂量 nowrap 挤扁药名 */
.tcm-herb-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 14px;
  width: 100%;
  min-width: 0;
  line-height: 1.45;
}

.tcm-herb-chip {
  display: inline-flex;
  align-items: baseline;
  gap: 4px;
  max-width: 100%;
  white-space: nowrap;
}

.tcm-herb-name {
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 500;
}

.tcm-herb-dose {
  color: var(--el-text-color-primary);
  font-size: 13px;
}

/* 配对失败时纵向堆叠，剂量允许换行 */
.advice-order-tcm-stack {
  display: flex;
  flex-direction: column;
  gap: 2px;
  width: 100%;
  min-width: 0;
}

.advice-order-tcm-stack .group-drug-dose--wrap {
  flex: none;
  text-align: left;
  white-space: normal;
  word-break: break-word;
}

.advice-order-tcm-fu {
  flex: 0 0 auto;
  color: var(--el-text-color-primary);
  font-weight: 600;
}

/* 辅助行：左扩展文案，右申请单号 + 签发时间 */
.advice-order-extension-row {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-width: 0;
}

.advice-order-extension-row--spread {
  justify-content: space-between;
}

.advice-order-extension-row__start {
  display: flex;
  flex: 1 1 auto;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.advice-order-extension-row__end {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 8px;
  margin-left: auto;
}

.advice-order-extension-row__time {
  flex: 0 0 auto;
  color: var(--el-text-color-primary);
  font-size: 13px;
  line-height: 1.4;
  white-space: nowrap;
  text-align: right;
}

/* 手术附加信息：与主句虚线分隔；麻醉信息用强调色 */
.advice-order-extension-row--surgery {
  border-top: 1px dashed #cbd5e1;
  color: var(--el-color-primary);
  flex-wrap: wrap;
  gap: 6px 20px;
  margin-top: 4px;
  padding-top: 6px;
}

.surgery-advice-meta-item {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
  font-size: 13px;
  line-height: 1.45;
  white-space: nowrap;
}

.surgery-advice-meta-item__label {
  color: var(--el-text-color-primary);
  font-weight: 500;
}

.surgery-advice-meta-item__value {
  color: var(--el-color-primary);
  font-weight: 600;
}

.surgery-advice-meta-extra {
  color: var(--el-text-color-primary);
  font-size: 13px;
}

.advice-order-extension-text {
  flex: 1 1 auto;
  min-width: 0;
  color: var(--el-text-color-primary);
  font-size: 13px;
  line-height: 1.4;
  text-align: left;
}

.advice-order-apply-form-tag {
  flex: 0 0 auto;
}

/* 病案首页：一张方竖排饮片，标题与首味同行，末味后闭合用法/付数 */
.tcm-rx-block {
  display: flex;
  flex-direction: column;
  gap: 1px;
  width: 100%;
  min-width: 0;
  line-height: 1.5;
  color: var(--el-text-color-primary);
  white-space: normal;
  word-break: break-word;
}

.tcm-rx-block__line {
  display: block;
}

.tcm-rx-block__title,
.tcm-rx-block__herb,
.tcm-rx-block__close,
.tcm-rx-block__decoction {
  font-size: 14px;
}

.tcm-rx-block__decoction {
  margin-top: 2px;
}

/* 手术医嘱：主句一行放大，附加信息走扩展行 */
.surgery-advice-block {
  display: flex;
  flex-direction: column;
  gap: 2px;
  width: 100%;
  min-width: 0;
  line-height: 1.45;
  white-space: normal;
  word-break: break-word;
}

.surgery-advice-block__title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 6px 12px;
  width: 100%;
  min-width: 0;
}

.surgery-advice-block__title {
  flex: 1 1 auto;
  min-width: 0;
  color: var(--el-text-color-primary);
  font-size: 16px;
  font-weight: 700;
  line-height: 1.4;
  white-space: normal;
  word-break: break-word;
}

.surgery-advice-block__time {
  display: inline-flex;
  flex-shrink: 0;
  align-items: baseline;
  gap: 6px;
  max-width: 100%;
}

.surgery-advice-block__time-label {
  flex-shrink: 0;
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 500;
}

.surgery-advice-block__time-value {
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
</style>

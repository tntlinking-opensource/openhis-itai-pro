import type { DocumentSummaryDto } from '#/api/emr/document';
import type { DocumentTypeDto } from '#/api/emr/document-type';
import { isEmrTemplateFolder, type TemplateDto } from '#/api/emr/template';
import type { ProgressNoteOutlineMap } from '#/emr-canvas/utils/progress-note-outline';

import { preserveApiIdForRequest } from '#/utils/format/preserve-api-id';
import {
  EMR_DOCUMENT_TYPE_PROGRESS_NOTE,
  isProgressNoteTypeCode,
  isProgressNoteTypeName,
} from '#/views/basic/emr-template/emr-progress-note.constants';
import { EMR_TEMPLATE_SCOPE_LEVEL } from '#/views/basic/emr-template/emr-template-scope.constants';

/** 病历侧栏树节点：目录分类 → 范围分组 → 模板；已写病历挂「历史病历」 */
export interface EmrTemplateTreeNode {
  /** Element Plus Tree `node-key`，全局唯一 */
  nodeKey: string;
  label: string;
  /** 文书类型编码（模板/病历节点携带；分类节点不带） */
  documentTypeCode?: string;
  /** 文书类型中文名（模板节点携带，供新建 Tab 标题） */
  documentTypeName?: string;
  /** 目录分类编码 */
  categoryCode?: string;
  /** 模板主键字符串（模板节点） */
  templateId?: string;
  /** 是否为目录分类父节点（门诊病历模板/住院病历/…） */
  isDocumentType?: boolean;
  /** 是否为分组节点（如「个人」「科室」「全院」「其他病历」，不可点选） */
  isGroup?: boolean;
  /** 个人 / 科室 / 全院范围夹（系统夹，不可改名删除） */
  isScopeGroup?: boolean;
  /** 个人/科室自定义文件夹（同表 folder 行） */
  isCustomFolder?: boolean;
  /** 历史按科室归组的夹 */
  isHistoryDeptGroup?: boolean;
  /** 模板范围：PERSONAL / DEPARTMENT / HOSPITAL */
  scopeLevel?: string;
  /** 自定义文件夹 id（同表 folder 行） */
  folderId?: string;
  /** 是否为模板节点（点选 → 新建） */
  isTemplate?: boolean;
  /** 是否为已有病历节点（点选 → 打开） */
  isDocument?: boolean;
  /** 本诊病程文书：文内标题挂在这份文书下，不是类型夹 */
  isProgressNoteRoot?: boolean;
  /** 病程文内标题叶子（点选 → 定位，不新开文书） */
  isProgressEntry?: boolean;
  /** 病程标题 id，对应 canvas titleId */
  progressTitleId?: string;
  /** 是否挂在「历史病历」下（只读浏览，不可删） */
  isHistoryDocument?: boolean;
  /** 模板列表 DTO */
  template?: TemplateDto;
  /** 自定义文件夹对应的模板行 */
  folderTemplate?: TemplateDto;
  /** 病历摘要 DTO */
  document?: DocumentSummaryDto;
  children?: EmrTemplateTreeNode[];
}

/** 侧栏目录五类（顺序即展示顺序） */
export const EMR_DIRECTORY_CATEGORIES = [
  { code: 'OUTPATIENT', label: '门诊病历模板' },
  { code: 'INPATIENT', label: '住院病历' },
  { code: 'NOTICE', label: '告知书' },
  { code: 'SURGERY', label: '手术病历' },
  { code: 'OTHER', label: '其他' },
] as const;

/** 模板范围子父级（个人 / 科室 / 全院），顺序即展示顺序 */
const EMR_TEMPLATE_SCOPE_GROUPS = [
  { code: EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL, label: '个人' },
  { code: EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT, label: '科室' },
  { code: EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL, label: '全院' },
] as const;

const CATEGORY_LABEL_BY_CODE: Record<string, string> = Object.fromEntries(
  EMR_DIRECTORY_CATEGORIES.map((c) => [c.code, c.label]),
);

function formatUpdatedAt(raw?: string): string {
  const s = (raw ?? '').trim();
  if (!s) return '';
  return s.includes('T') ? s.replace('T', ' ').slice(0, 16) : s.slice(0, 16);
}

export type EmrDocumentSortMode = 'updatedAtDesc' | 'createdAtAsc';

/** 仅文书树分组：扁平 / 按科室（跨就诊历史） / 按文书类型（本诊） */
export type EmrDocumentGroupBy = 'none' | 'dept' | 'type';

export function formatDocumentTreeTime(
  doc: DocumentSummaryDto,
  sortMode: EmrDocumentSortMode = 'updatedAtDesc',
): string {
  const raw =
    sortMode === 'createdAtAsc' ? (doc.createdAt ?? doc.updatedAt) : (doc.updatedAt ?? doc.createdAt);
  return formatUpdatedAt(raw);
}

/** 侧栏单行时间：去掉年份，避免和标题抢宽 */
export function formatDocumentTreeTimeShort(
  doc: DocumentSummaryDto,
  sortMode: EmrDocumentSortMode = 'updatedAtDesc',
): string {
  const full = formatDocumentTreeTime(doc, sortMode);
  return full.replace(/^\d{4}-/, '');
}

export function formatDocumentTreeDept(doc: DocumentSummaryDto): string {
  return (doc.deptName ?? '').trim();
}

export function formatDocumentTreeSaver(doc: DocumentSummaryDto): string {
  return (doc.savedByName ?? '').trim();
}

/** 文书类型码 → 中文名；接口没带回名称时侧栏不能直接甩 PROGRESS_NOTE */
const DOCUMENT_TYPE_NAME_FALLBACK: Record<string, string> = {
  ADMISSION_RECORD: '入院记录',
  PROGRESS_NOTE: '病程记录',
  FIRST_PROGRESS_NOTE: '首次病程',
  DISCHARGE_SUMMARY: '出院小结',
  DISCHARGE_RECORD: '出院记录',
  TWENTY_FOUR_HOUR_RECORD: '24小时入出院记录',
  OUTPATIENT_RECORD: '门诊病历',
  NOTICE: '告知书',
  PREOP_SUMMARY: '术前小结',
  PREOP_DISCUSSION: '术前讨论',
  SURGERY_HANDOVER: '手术交接',
  PASTE_SHEET: '粘贴单',
};

/** 全大写蛇形（PROGRESS_NOTE）当编码，不能当展示名 */
export function looksLikeDocumentTypeCode(text: string): boolean {
  return /^[A-Z][A-Z0-9_]{2,}$/.test(text.trim());
}

/**
 * 侧栏/夹名用的文书类型中文。
 * 候选里若是编码则跳过，再走平台码表，避免夹名直接显示 PROGRESS_NOTE。
 */
export function resolveDocumentTypeDisplayName(
  code: string,
  ...candidates: Array<string | undefined | null>
): string {
  const typeCode = code.trim();
  for (const raw of candidates) {
    const name = (raw ?? '').trim();
    if (name && !looksLikeDocumentTypeCode(name)) return name;
  }
  const mapped = DOCUMENT_TYPE_NAME_FALLBACK[typeCode.toUpperCase()];
  if (mapped) return mapped;
  if (typeCode && !looksLikeDocumentTypeCode(typeCode)) return typeCode;
  return '未归类';
}

/** 全院范围夹：模板分页里这一层是空壳，类型夹已经能说明归属 */
function isHospitalScopeNode(node: EmrTemplateTreeNode): boolean {
  return Boolean(
    node.isGroup &&
      node.nodeKey.startsWith('scope:') &&
      node.nodeKey.endsWith(`:${EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL}`),
  );
}

/** 个人/科室夹要保留，名称本身有信息 */
function isPersonalOrDeptScopeNode(node: EmrTemplateTreeNode): boolean {
  return Boolean(
    node.isGroup &&
      (node.nodeKey.endsWith(`:${EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL}`) ||
        node.nodeKey.endsWith(`:${EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT}`)),
  );
}

/**
 * 模板顶栏已经标明「模板」，去掉「住院病历模板 → 全院」两层空壳。
 * 类型夹 / 个人 / 科室文件夹全部保留，一份模板也挂在夹下面。
 */
function flattenTemplateSidebar(nodes: EmrTemplateTreeNode[]): EmrTemplateTreeNode[] {
  let list = nodes;
  const only = list[0];
  if (
    list.length === 1 &&
    only &&
    (only.isDocumentType || only.isGroup) &&
    (only.children?.length ?? 0) > 0 &&
    !isPersonalOrDeptScopeNode(only)
  ) {
    list = only.children ?? [];
  }

  const out: EmrTemplateTreeNode[] = [];
  for (const node of list) {
    if (isHospitalScopeNode(node)) {
      out.push(...(node.children ?? []));
      continue;
    }
    out.push(node);
  }
  return out;
}

/** 书写文书节点：(时间) 科室 保存人（筛选/title 用；树内用卡片分开展示） */
export function buildDocumentTreeLabel(
  doc: DocumentSummaryDto,
  options?: { currentEncounterId?: string },
): string {
  const dept = formatDocumentTreeDept(doc);
  const saver = formatDocumentTreeSaver(doc);
  const time = formatDocumentTreeTime(doc);
  const parts: string[] = [];
  if (time) parts.push(`(${time})`);
  if (dept) parts.push(dept);
  if (saver) parts.push(saver);
  const current = preserveApiIdForRequest(options?.currentEncounterId) ?? '';
  const docEnc = preserveApiIdForRequest(doc.encounterId) ?? '';
  if (current && docEnc && docEnc !== current) {
    parts.push('[历史]');
  }
  return parts.length > 0 ? parts.join(' ') : '未保存';
}

function buildTemplateLeafLabel(tpl: TemplateDto): string {
  return (
    tpl.name ??
    tpl.code ??
    (tpl.id === null || tpl.id === undefined ? '未命名模板' : String(tpl.id))
  );
}

/** 归一化模板范围；未知/空按全院归组（与历史默认全院模板一致） */
function resolveTemplateScopeGroupCode(scopeLevel?: string | null): string {
  const scope = String(scopeLevel ?? '')
    .trim()
    .toUpperCase();
  if (scope === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL) {
    return EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL;
  }
  if (scope === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT) {
    return EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT;
  }
  return EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL;
}

/**
 * 全院模板再按文书类型分一层（入院记录、病程记录等）。
 * 模板进入顺序即类型 sortOrder，文件夹按首次出现顺序排列。
 */
function groupHospitalTemplatesByDocumentType(
  catCode: string,
  templates: EmrTemplateTreeNode[],
): EmrTemplateTreeNode[] {
  const buckets = new Map<string, EmrTemplateTreeNode[]>();
  const order: string[] = [];
  for (const node of templates) {
    const code = (node.documentTypeCode ?? '').trim() || '__unknown__';
    if (!buckets.has(code)) {
      order.push(code);
      buckets.set(code, []);
    }
    buckets.get(code)!.push(node);
  }
  return order.map((code) => {
    const list = buckets.get(code) ?? [];
    const named = list.find((node) => (node.documentTypeName ?? '').trim());
    const typeName = resolveDocumentTypeDisplayName(
      code === '__unknown__' ? '' : code,
      named?.documentTypeName,
    );
    return {
      nodeKey: `type:${catCode}:${code}`,
      label: typeName,
      documentTypeCode: code === '__unknown__' ? undefined : code,
      documentTypeName: typeName,
      categoryCode: catCode,
      isDocumentType: true,
      scopeLevel: EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL,
      children: list,
    };
  });
}

/**
 * 个人/科室模板按 parentId 再分一层；文件夹行从 folderById 取名。
 */
function groupPersonalOrDeptTemplatesByFolder(
  catCode: string,
  scopeCode: string,
  templates: EmrTemplateTreeNode[],
  folderById: Map<string, TemplateDto>,
): EmrTemplateTreeNode[] {
  const folderBuckets = new Map<string, EmrTemplateTreeNode[]>();
  const folderOrder: string[] = [];
  const ungrouped: EmrTemplateTreeNode[] = [];

  for (const node of templates) {
    if (isEmrTemplateFolder(node.template)) continue;
    const parentId = preserveApiIdForRequest(node.template?.parentId) ?? '';
    if (!parentId || !folderById.has(parentId)) {
      ungrouped.push(node);
      continue;
    }
    if (!folderBuckets.has(parentId)) {
      folderOrder.push(parentId);
      folderBuckets.set(parentId, []);
    }
    folderBuckets.get(parentId)!.push(node);
  }

  // 空自定义夹也要留下，否则刚建的夹刷新后消失、没法再右键
  for (const [folderId, folder] of folderById) {
    if (folderBuckets.has(folderId)) continue;
    if (resolveTemplateScopeGroupCode(folder.scopeLevel) !== scopeCode) continue;
    folderOrder.push(folderId);
    folderBuckets.set(folderId, []);
  }

  const children: EmrTemplateTreeNode[] = folderOrder.map((folderId) => {
    const list = folderBuckets.get(folderId) ?? [];
    const folder = folderById.get(folderId);
    const label = (folder?.name ?? '').trim() || '未命名文件夹';
    return {
      nodeKey: `folder:${catCode}:${scopeCode}:${folderId}`,
      label,
      categoryCode: catCode,
      isGroup: true,
      isCustomFolder: true,
      scopeLevel: scopeCode,
      folderId,
      folderTemplate: folder,
      children: list,
    };
  });
  children.push(...ungrouped);
  return children;
}

/**
 * 将模板叶子按个人 / 科室 / 全院分组；空组不展示。
 * 范围已体现在父节点，模板名不再拼接 [个人]/[科室]/[全院]。
 * 住院全院组可再按文书类型分一层；个人 / 科室按自定义文件夹分一层。
 */
function groupTemplateNodesByScope(
  catCode: string,
  templateNodes: EmrTemplateTreeNode[],
  hospitalByDocumentType = false,
  folderById: Map<string, TemplateDto> = new Map(),
): EmrTemplateTreeNode[] {
  if (templateNodes.length === 0) return [];

  const buckets = new Map<string, EmrTemplateTreeNode[]>();
  for (const node of templateNodes) {
    const key = resolveTemplateScopeGroupCode(node.template?.scopeLevel);
    const list = buckets.get(key) ?? [];
    list.push(node);
    buckets.set(key, list);
  }

  const groups: EmrTemplateTreeNode[] = [];
  for (const { code, label } of EMR_TEMPLATE_SCOPE_GROUPS) {
    const list = buckets.get(code) ?? [];
    // 个人/科室空夹也要留下，否则右键没法新建文件夹
    if (list.length === 0 && code === EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL) continue;
    let children: EmrTemplateTreeNode[];
    if (hospitalByDocumentType && code === EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL) {
      children = groupHospitalTemplatesByDocumentType(catCode, list);
    } else if (
      code === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL ||
      code === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT
    ) {
      children = groupPersonalOrDeptTemplatesByFolder(catCode, code, list, folderById);
    } else {
      children = list;
    }
    groups.push({
      nodeKey: `scope:${catCode}:${code}`,
      label,
      categoryCode: catCode,
      isGroup: true,
      isScopeGroup: true,
      scopeLevel: code,
      children,
    });
  }
  return groups;
}

/** 住院侧栏只保留一个「住院病历模板」，顺序为全院（按文书类型）、个人、科室 */
const INPATIENT_TEMPLATE_ROOT_SCOPES = [
  { code: EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL, label: '全院' },
  { code: EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL, label: '个人' },
  { code: EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT, label: '科室' },
] as const;

function takeTemplatesMatchingType(
  typeCode: string,
  templatesByCode: Map<string, TemplateDto[]>,
): TemplateDto[] {
  const matched: TemplateDto[] = [];
  const direct = templatesByCode.get(typeCode);
  if (direct?.length) {
    matched.push(...direct);
  }
  templatesByCode.delete(typeCode);
  const suffix = `::${typeCode}`;
  for (const key of [...templatesByCode.keys()]) {
    if (!key.endsWith(suffix)) continue;
    matched.push(...(templatesByCode.get(key) ?? []));
    templatesByCode.delete(key);
  }
  return matched;
}

function appendInpatientTemplateRoot(
  nodes: EmrTemplateTreeNode[],
  sortedTypes: DocumentTypeDto[],
  typeByCode: Map<string, DocumentTypeDto>,
  templatesByCode: Map<string, TemplateDto[]>,
  docsByTemplateId: Map<string, DocumentSummaryDto[]>,
  orphanDocsByType: Map<string, DocumentSummaryDto[]>,
  allowedCategorySet: Set<string> | null,
  folderById: Map<string, TemplateDto>,
  typeCatalogCategories?: string[],
): void {
  const personalNodes: EmrTemplateTreeNode[] = [];
  const departmentNodes: EmrTemplateTreeNode[] = [];
  const typeFolders: EmrTemplateTreeNode[] = [];
  const emitted = new Set<string>();
  const catalog = new Set(
    (typeCatalogCategories ?? []).map((c) => c.trim().toUpperCase()).filter(Boolean),
  );

  const pushTemplates = (typeCode: string, typeName: string, rawList: TemplateDto[]) => {
    if (emitted.has(typeCode)) return;
    emitted.add(typeCode);
    const hospitalNodes: EmrTemplateTreeNode[] = [];
    for (const tpl of sortTemplates(rawList)) {
      const tplId = tpl.id === null || tpl.id === undefined ? '' : String(tpl.id);
      const docs = tplId ? (docsByTemplateId.get(tplId) ?? []) : [];
      if (tplId) docsByTemplateId.delete(tplId);
      const leaf = toTemplateNode(tpl, hospitalNodes.length + personalNodes.length, docs, typeName);
      const scope = resolveTemplateScopeGroupCode(tpl.scopeLevel);
      if (scope === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL) {
        personalNodes.push(leaf);
        continue;
      }
      if (scope === EMR_TEMPLATE_SCOPE_LEVEL.DEPARTMENT) {
        departmentNodes.push(leaf);
        continue;
      }
      hospitalNodes.push(leaf);
    }
    orphanDocsByType.delete(typeCode);
    typeFolders.push({
      nodeKey: `type:INPATIENT_TEMPLATES:${typeCode || '__empty__'}`,
      label: typeName || '未归类',
      documentTypeCode: typeCode || undefined,
      documentTypeName: typeName || undefined,
      isDocumentType: true,
      scopeLevel: EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL,
      children: hospitalNodes,
    });
  };

  for (const dt of sortedTypes) {
    const typeCode = String(dt.code ?? '').trim();
    if (!typeCode) continue;
    const cat = resolveEmrDirectoryCategory(typeCode, dt.categoryCode);
    const rawList = takeTemplatesMatchingType(typeCode, templatesByCode);
    if (allowedCategorySet && !allowedCategorySet.has(cat)) {
      orphanDocsByType.delete(typeCode);
      continue;
    }
    // 目录分类外的空类型不出夹；目录内即使没模板也出空文件夹
    if (rawList.length === 0 && (catalog.size === 0 || !catalog.has(cat))) {
      continue;
    }
    pushTemplates(
      typeCode,
      resolveDocumentTypeDisplayName(typeCode, dt.name),
      rawList,
    );
  }

  for (const bucketKey of [...templatesByCode.keys()]) {
    const typeCode = bucketKey.includes('::')
      ? bucketKey.slice(bucketKey.indexOf('::') + 2)
      : bucketKey;
    const known = typeByCode.get(typeCode) ?? typeByCode.get(bucketKey);
    const cat = resolveEmrDirectoryCategory(typeCode, known?.categoryCode);
    const rawList = takeTemplatesMatchingType(typeCode || bucketKey, templatesByCode);
    if (allowedCategorySet && !allowedCategorySet.has(cat)) continue;
    pushTemplates(
      typeCode || bucketKey,
      resolveDocumentTypeDisplayName(typeCode || bucketKey, known?.name),
      rawList,
    );
  }

  const scopeChildren: EmrTemplateTreeNode[] = [];
  for (const { code, label } of INPATIENT_TEMPLATE_ROOT_SCOPES) {
    let children: EmrTemplateTreeNode[];
    if (code === EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL) {
      children = typeFolders;
    } else if (code === EMR_TEMPLATE_SCOPE_LEVEL.PERSONAL) {
      children = groupPersonalOrDeptTemplatesByFolder(
        'INPATIENT_TEMPLATES',
        code,
        personalNodes,
        folderById,
      );
    } else {
      children = groupPersonalOrDeptTemplatesByFolder(
        'INPATIENT_TEMPLATES',
        code,
        departmentNodes,
        folderById,
      );
    }
    // 个人/科室空夹保留，供右键新建；全院空了才跳过（类型夹已按目录铺）
    if (children.length === 0 && code === EMR_TEMPLATE_SCOPE_LEVEL.HOSPITAL) continue;
    scopeChildren.push({
      nodeKey: `scope:INPATIENT_TEMPLATES:${code}`,
      label,
      isGroup: true,
      isScopeGroup: true,
      scopeLevel: code,
      children,
    });
  }
  if (scopeChildren.length === 0) return;
  nodes.push({
    nodeKey: 'cat:INPATIENT_TEMPLATES',
    label: '住院病历模板',
    isDocumentType: true,
    children: scopeChildren,
  });
}

function toDocumentLeaf(
  doc: DocumentSummaryDto,
  options?: { history?: boolean; currentEncounterId?: string },
): EmrTemplateTreeNode {
  const idStr = preserveApiIdForRequest(doc.id) ?? `noid-${String(doc.updatedAt ?? '')}`;
  const history = Boolean(options?.history);
  return {
    nodeKey: history ? `hist-doc:${idStr}` : `doc:${idStr}`,
    label: [
      (doc.title ?? '').trim() || (doc.documentTypeName ?? '').trim(),
      buildDocumentTreeLabel(doc, { currentEncounterId: options?.currentEncounterId }),
    ]
      .filter(Boolean)
      .join(' '),
    documentTypeCode: (doc.documentTypeCode ?? '').trim() || undefined,
    documentTypeName: (doc.documentTypeName ?? '').trim() || undefined,
    isDocument: true,
    isHistoryDocument: history || undefined,
    document: doc,
  };
}

/** 侧栏树内容模式：整树 / 仅模板 / 仅已写文书 */
export type EmrSidebarTreeMode = 'all' | 'templatesOnly' | 'documentsOnly';

/** 按科室聚合历史文书；时间放在卡片内展示 */
function buildHistoryDocumentTree(
  historyDocuments: DocumentSummaryDto[],
  currentEncounterId?: string,
  historyRootLabel = '历史病历',
  sortMode: EmrDocumentSortMode = 'updatedAtDesc',
): EmrTemplateTreeNode | null {
  if (historyDocuments.length === 0) return null;

  // 按科室名分桶（同科室跨就诊合并）
  const byDept = new Map<string, DocumentSummaryDto[]>();
  for (const doc of historyDocuments) {
    const dept = formatDocumentTreeDept(doc) || '未知科室';
    const bucket = byDept.get(dept) ?? [];
    bucket.push(doc);
    byDept.set(dept, bucket);
  }

  // 组间按组内最新文书时间降序；组内按传入排序
  const groups = [...byDept.entries()].map(([dept, docs]) => {
    const sorted = sortDocuments(docs, sortMode);
    const latest = sortMode === 'createdAtAsc' ? sorted[sorted.length - 1] : sorted[0];
    return {
      dept,
      latestTs: documentSortTime(latest ?? docs[0]!, sortMode),
      node: {
        nodeKey: `hist-dept:${dept}`,
        label: dept,
        isGroup: true,
        isHistoryDeptGroup: true,
        children: sorted.map((d) => toDocumentLeaf(d, { history: true, currentEncounterId })),
      } satisfies EmrTemplateTreeNode,
    };
  });
  groups.sort((a, b) => b.latestTs - a.latestTs);

  return {
    nodeKey: 'cat:HISTORY',
    label: historyRootLabel,
    categoryCode: 'HISTORY',
    isDocumentType: true,
    children: groups.map((g) => g.node),
  };
}

/**
 * 仅已写文书树（本诊按类型 / 历史按科室 / 扁平）。
 * 供侧栏「本诊」「历史」分页使用，不混入模板。
 */
export function buildEmrDocumentOnlyTree(
  documents: DocumentSummaryDto[],
  options?: {
    currentEncounterId?: string;
    /** none=扁平；dept=按科室（跨就诊历史）；type=按文书类型（本诊） */
    groupBy?: EmrDocumentGroupBy;
    rootLabel?: string;
    documentSort?: EmrDocumentSortMode;
    documentTypes?: DocumentTypeDto[];
    /** 空类型夹也展示时，按这些目录分类铺文件夹 */
    typeCatalogCategories?: string[];
    progressOutlineByDocId?: ProgressNoteOutlineMap;
  },
): EmrTemplateTreeNode[] {
  const currentEncounterId = options?.currentEncounterId;
  const groupBy = options?.groupBy ?? 'none';
  const sortMode = options?.documentSort ?? 'updatedAtDesc';

  if (groupBy === 'type') {
    return buildDocumentTypeGroupTree(documents, {
      currentEncounterId,
      documentSort: sortMode,
      documentTypes: options?.documentTypes,
      typeCatalogCategories: options?.typeCatalogCategories,
      progressOutlineByDocId: options?.progressOutlineByDocId,
    });
  }

  if (documents.length === 0) return [];

  if (groupBy === 'none') {
    return sortDocuments(documents, sortMode).map((d) =>
      toDocumentLeaf(d, { history: true, currentEncounterId }),
    );
  }

  const root = buildHistoryDocumentTree(
    documents,
    currentEncounterId,
    options?.rootLabel?.trim() || '历史',
    sortMode,
  );
  const deptFolders = root?.children ?? [];
  // 「历史」顶栏已经标明，不再套「历史病历」根；科室文件夹一律保留
  return deptFolders;
}

/** 本诊：按文书类型分夹；目录里有的类型即使还没写也出空文件夹 */
function buildDocumentTypeGroupTree(
  documents: DocumentSummaryDto[],
  options: {
    currentEncounterId?: string;
    documentSort: EmrDocumentSortMode;
    documentTypes?: DocumentTypeDto[];
    typeCatalogCategories?: string[];
    progressOutlineByDocId?: ProgressNoteOutlineMap;
  },
): EmrTemplateTreeNode[] {
  const buckets = new Map<string, DocumentSummaryDto[]>();
  for (const doc of documents) {
    const code = (doc.documentTypeCode ?? '').trim().toUpperCase() || '__empty__';
    const list = buckets.get(code) ?? [];
    list.push(doc);
    buckets.set(code, list);
  }

  const typeOrder = new Map<string, number>();
  const typeName = new Map<string, string>();
  const types = options.documentTypes ?? [];
  const catalog = new Set(
    (options.typeCatalogCategories ?? []).map((c) => c.trim().toUpperCase()).filter(Boolean),
  );
  const codes: string[] = [];
  const seen = new Set<string>();

  // 先按文书类型目录铺夹（含空夹）
  for (let i = 0; i < types.length; i++) {
    const dt = types[i];
    const code = String(dt?.code ?? '').trim().toUpperCase();
    if (!code) continue;
    typeOrder.set(code, typeof dt?.sortOrder === 'number' ? dt.sortOrder : i);
    const name = dt?.name?.trim();
    if (name) typeName.set(code, name);
    const cat = resolveEmrDirectoryCategory(code, dt?.categoryCode);
    const hasDocs = (buckets.get(code)?.length ?? 0) > 0;
    if (catalog.size > 0 && !catalog.has(cat) && !hasDocs) continue;
    if (seen.has(code)) continue;
    seen.add(code);
    codes.push(code);
  }

  // 目录里两个类型同名（种子 PROGRESS_NOTE 与手工再建的「病程记录」）合成一夹
  const catalogCodes = mergeTypeCodesByDisplayName(codes, buckets, typeName);
  codes.length = 0;
  codes.push(...catalogCodes);
  seen.clear();
  for (const code of codes) seen.add(code);

  // 已写文书的类型不在目录里：能对上同名目录夹就并进去，避免侧栏出现两个「病程记录」
  for (const code of [...buckets.keys()]) {
    if (seen.has(code)) continue;
    const name = resolveDocumentTypeFolderName(code, typeName, buckets.get(code));
    const existing = codes.find(
      (c) => resolveDocumentTypeFolderName(c, typeName, buckets.get(c)) === name,
    );
    if (existing) {
      buckets.set(existing, [...(buckets.get(existing) ?? []), ...(buckets.get(code) ?? [])]);
      buckets.delete(code);
      continue;
    }
    seen.add(code);
    codes.push(code);
  }

  foldProgressNoteTypeBuckets(codes, buckets, typeName, typeOrder);

  codes.sort((a, b) => {
    const oa = typeOrder.get(a) ?? 9999;
    const ob = typeOrder.get(b) ?? 9999;
    if (oa !== ob) return oa - ob;
    const na = resolveDocumentTypeFolderName(a, typeName, buckets.get(a));
    const nb = resolveDocumentTypeFolderName(b, typeName, buckets.get(b));
    return na.localeCompare(nb, 'zh-CN');
  });

  return codes.map((code) => {
    const docs = sortDocuments(buckets.get(code) ?? [], options.documentSort);
    const name = resolveDocumentTypeFolderName(code, typeName, docs);
    if (isProgressNoteTypeFolder(code, name)) {
      return toProgressNoteTypeFolder(docs, {
        name,
        currentEncounterId: options.currentEncounterId,
        outlineByDocId: options.progressOutlineByDocId,
      });
    }
    return {
      nodeKey: `type:CURRENT:${code}`,
      label: name,
      documentTypeCode: code === '__empty__' ? undefined : code,
      documentTypeName: name,
      isDocumentType: true,
      children: docs.map((d) =>
        toDocumentLeaf(d, { history: true, currentEncounterId: options.currentEncounterId }),
      ),
    };
  });
}

/** 病程段叶子：挂在这份病程文书下 */
function toProgressEntryLeaf(
  doc: DocumentSummaryDto,
  entry: { titleId: string; label: string },
): EmrTemplateTreeNode {
  const docId = preserveApiIdForRequest(doc.id) ?? 'noid';
  return {
    nodeKey: `pn-entry:${docId}:${entry.titleId}`,
    label: entry.label,
    documentTypeCode: EMR_DOCUMENT_TYPE_PROGRESS_NOTE,
    documentTypeName: '病程记录',
    isProgressEntry: true,
    progressTitleId: entry.titleId,
    document: doc,
    isHistoryDocument: true,
  };
}

/** 类型夹是否按病程处理：平台码、首次病程码、或夹名就是「病程记录」 */
function isProgressNoteTypeFolder(code: string, name: string): boolean {
  return isProgressNoteTypeCode(code) || isProgressNoteTypeName(name);
}

/**
 * 手工「病程记录」类型、FIRST_PROGRESS_NOTE 与平台 PROGRESS_NOTE 合成一夹，
 * 避免已写文书落成普通文件叶子，右键只剩打开/删除。
 */
function foldProgressNoteTypeBuckets(
  codes: string[],
  buckets: Map<string, DocumentSummaryDto[]>,
  typeName: Map<string, string>,
  typeOrder: Map<string, number>,
) {
  const drop: string[] = [];
  const merged: DocumentSummaryDto[] = [];
  for (const code of codes) {
    const name = resolveDocumentTypeFolderName(code, typeName, buckets.get(code));
    if (!isProgressNoteTypeFolder(code, name)) continue;
    merged.push(...(buckets.get(code) ?? []));
    if (code !== EMR_DOCUMENT_TYPE_PROGRESS_NOTE) drop.push(code);
  }
  if (merged.length === 0 && drop.length === 0) return;
  const keep = EMR_DOCUMENT_TYPE_PROGRESS_NOTE;
  const existing = buckets.get(keep) ?? [];
  const seen = new Set(existing.map((d) => preserveApiIdForRequest(d.id) ?? ''));
  const next = [...existing];
  for (const doc of merged) {
    const id = preserveApiIdForRequest(doc.id) ?? '';
    if (id && seen.has(id)) continue;
    if (id) seen.add(id);
    next.push(doc);
  }
  buckets.set(keep, next);
  if (!typeName.has(keep)) typeName.set(keep, '病程记录');
  if (!typeOrder.has(keep)) {
    const fromDropped = drop
      .map((c) => typeOrder.get(c))
      .find((n) => typeof n === 'number');
    typeOrder.set(keep, fromDropped ?? 2);
  }
  for (const code of drop) {
    buckets.delete(code);
    const idx = codes.indexOf(code);
    if (idx >= 0) codes.splice(idx, 1);
  }
  if (!codes.includes(keep) && (next.length > 0 || drop.length > 0)) {
    codes.push(keep);
  }
}

/** 病程文书：文件节点，文内标题挂在它下面 */
function toProgressNoteDocumentNode(
  doc: DocumentSummaryDto,
  options: {
    currentEncounterId?: string;
    outlineByDocId?: ProgressNoteOutlineMap;
  },
): EmrTemplateTreeNode {
  const leaf = toDocumentLeaf(doc, {
    history: true,
    currentEncounterId: options.currentEncounterId,
  });
  const docId = preserveApiIdForRequest(doc.id) ?? '';
  const outline = (docId && options.outlineByDocId?.[docId]) || [];
  return {
    ...leaf,
    isProgressNoteRoot: true,
    children:
      outline.length > 0
        ? outline.map((entry) => toProgressEntryLeaf(doc, entry))
        : undefined,
  };
}

/**
 * 本诊病程：类型夹下挂文书（和出院记录同构），文内标题再挂到文书下。
 * 尚未书写时仍出空夹，方便右键新增。
 */
function toProgressNoteTypeFolder(
  docs: DocumentSummaryDto[],
  options: {
    name: string;
    currentEncounterId?: string;
    outlineByDocId?: ProgressNoteOutlineMap;
  },
): EmrTemplateTreeNode {
  const sorted = sortDocuments(docs, 'createdAtAsc');
  return {
    nodeKey: `type:CURRENT:${EMR_DOCUMENT_TYPE_PROGRESS_NOTE}`,
    label: options.name,
    documentTypeCode: EMR_DOCUMENT_TYPE_PROGRESS_NOTE,
    documentTypeName: options.name,
    isDocumentType: true,
    children: sorted.map((doc) => toProgressNoteDocumentNode(doc, options)),
  };
}

function resolveDocumentTypeFolderName(
  code: string,
  typeName: Map<string, string>,
  docs: DocumentSummaryDto[] | undefined,
): string {
  if (code === '__empty__' || code === '__unknown__') return '未归类';
  return resolveDocumentTypeDisplayName(code, typeName.get(code), docs?.[0]?.documentTypeName);
}

/** 同名类型夹只留一个；优先保留平台码（PROGRESS_NOTE）方便右键「新增病程记录」 */
function mergeTypeCodesByDisplayName(
  codes: string[],
  buckets: Map<string, DocumentSummaryDto[]>,
  typeName: Map<string, string>,
): string[] {
  const kept: string[] = [];
  const nameToCode = new Map<string, string>();
  for (const code of codes) {
    const name = resolveDocumentTypeFolderName(code, typeName, buckets.get(code));
    const prev = nameToCode.get(name);
    if (!prev) {
      nameToCode.set(name, code);
      kept.push(code);
      continue;
    }
    const keep = preferCanonicalDocumentTypeCode(prev, code);
    const drop = keep === prev ? code : prev;
    buckets.set(keep, [...(buckets.get(keep) ?? []), ...(buckets.get(drop) ?? [])]);
    buckets.delete(drop);
    if (keep !== prev) {
      const idx = kept.indexOf(prev);
      if (idx >= 0) kept[idx] = keep;
      nameToCode.set(name, keep);
    }
  }
  return kept;
}

/** 两个同名类型码里留哪一个：有平台中文映射的优先 */
function preferCanonicalDocumentTypeCode(a: string, b: string): string {
  const aCanon = Boolean(DOCUMENT_TYPE_NAME_FALLBACK[a]);
  const bCanon = Boolean(DOCUMENT_TYPE_NAME_FALLBACK[b]);
  if (aCanon && !bCanon) return a;
  if (bCanon && !aCanon) return b;
  return a;
}

function toTemplateNode(
  tpl: TemplateDto,
  leafIndex: number,
  docs: DocumentSummaryDto[],
  documentTypeName?: string,
  sortMode: EmrDocumentSortMode = 'updatedAtDesc',
): EmrTemplateTreeNode {
  const codeText = String(tpl.code ?? 'tpl');
  const idStr =
    tpl.id === null || tpl.id === undefined
      ? `noid-${codeText.replace(/\W/g, '')}-${leafIndex}`
      : String(tpl.id);
  const documentTypeCode = String(tpl.documentTypeCode ?? '').trim() || undefined;
  const children = sortDocuments(docs, sortMode).map((d) => toDocumentLeaf(d));
  return {
    nodeKey: `tpl:${idStr}`,
    label: buildTemplateLeafLabel(tpl),
    documentTypeCode,
    documentTypeName: documentTypeName?.trim() || undefined,
    templateId: tpl.id === null || tpl.id === undefined ? undefined : String(tpl.id),
    isTemplate: true,
    template: tpl,
    scopeLevel: resolveTemplateScopeGroupCode(tpl.scopeLevel),
    children: children.length > 0 ? children : undefined,
  };
}

function sortTemplates(list: TemplateDto[]) {
  return [...list].toSorted((a, b) =>
    (a.name ?? '').localeCompare(b.name ?? '', 'zh-CN', { numeric: true }),
  );
}

function documentSortTime(doc: DocumentSummaryDto, mode: EmrDocumentSortMode): number {
  if (mode === 'createdAtAsc') {
    return Date.parse(doc.createdAt ?? doc.updatedAt ?? '') || 0;
  }
  return Date.parse(doc.updatedAt ?? doc.createdAt ?? '') || 0;
}

function sortDocuments(
  list: DocumentSummaryDto[],
  mode: EmrDocumentSortMode = 'updatedAtDesc',
) {
  return [...list].toSorted((a, b) => {
    const ta = documentSortTime(a, mode);
    const tb = documentSortTime(b, mode);
    return mode === 'createdAtAsc' ? ta - tb : tb - ta;
  });
}

function docSourceTemplateId(doc: DocumentSummaryDto): string {
  return preserveApiIdForRequest(doc.sourceTemplateId) ?? '';
}

/**
 * 将文书类型归入五类目录（优先 categoryCode；旧 MEDICAL_RECORD/缺省按类型编码兜底）。
 */
export function resolveEmrDirectoryCategory(
  typeCode: string,
  categoryCode?: string | null,
): string {
  const cat = (categoryCode ?? '').trim().toUpperCase();
  if (cat && CATEGORY_LABEL_BY_CODE[cat]) {
    return cat;
  }
  const code = typeCode.trim().toUpperCase();
  if (code === 'OUTPATIENT_RECORD') return 'OUTPATIENT';
  if (code === 'NOTICE') return 'NOTICE';
  if (code === 'PREOP_SUMMARY' || code === 'PREOP_DISCUSSION' || code === 'SURGERY_HANDOVER') {
    return 'SURGERY';
  }
  if (code === 'PASTE_SHEET') return 'OTHER';
  if (
    code === 'ADMISSION_RECORD' ||
    code === 'PROGRESS_NOTE' ||
    code === 'DISCHARGE_SUMMARY' ||
    code === 'TWENTY_FOUR_HOUR_RECORD'
  ) {
    return 'INPATIENT';
  }
  // 旧 MEDICAL_RECORD / CONSENT / 未知
  if (cat === 'CONSENT' || cat === 'MEDICAL_RECORD') {
    return code === 'OUTPATIENT_RECORD' ? 'OUTPATIENT' : 'INPATIENT';
  }
  return 'OTHER';
}

/** 按目录分类白名单过滤文书（类型表优先带 categoryCode） */
export function filterDocumentsByDirectoryCategories(
  documents: DocumentSummaryDto[],
  documentTypes: DocumentTypeDto[],
  allowedCategories: string[] | undefined,
): DocumentSummaryDto[] {
  if (!allowedCategories?.length) {
    return documents;
  }
  const allowed = new Set(allowedCategories.map((c) => c.trim().toUpperCase()).filter(Boolean));
  if (allowed.size === 0) {
    return documents;
  }
  const categoryByTypeCode = new Map<string, string>();
  for (const dt of documentTypes) {
    const code = String(dt.code ?? '').trim();
    if (!code) continue;
    categoryByTypeCode.set(code, resolveEmrDirectoryCategory(code, dt.categoryCode));
  }
  return documents.filter((doc) => {
    const typeCode = (doc.documentTypeCode ?? '').trim();
    const cat =
      categoryByTypeCode.get(typeCode) ?? resolveEmrDirectoryCategory(typeCode, undefined);
    return allowed.has(cat);
  });
}

/**
 * 以目录分类为父、范围（个人/科室/全院）为子、模板为孙；
 * documents 若传入仍可挂在对应模板下（兼容）；医生站侧栏已改为全部走 historyDocuments；
 * 追加顶级「历史病历」（按科室合并）。
 * sidebarMode=templatesOnly 时不挂历史；documentsOnly 时仅返回文书树。
 */
export function buildEmrTemplateTree(
  documentTypes: DocumentTypeDto[],
  templates: TemplateDto[],
  documents: DocumentSummaryDto[] = [],
  historyDocuments: DocumentSummaryDto[] = [],
  options?: {
    allowedCategories?: string[];
    currentEncounterId?: string;
    /** 「历史病历」根节点文案；病案按就诊打开时可改为「本次就诊病历」 */
    historyRootLabel?: string;
    /** 侧栏分页：整树 / 仅模板 / 仅文书 */
    sidebarMode?: EmrSidebarTreeMode;
    /** documentsOnly 时：none 扁平，dept 按科室，type 按文书类型 */
    documentGroupBy?: EmrDocumentGroupBy;
    /**
     * 住院侧栏：一个「住院病历模板」。
     * 其下为全院（再按文书类型）、个人、科室；个人和科室直接挂模板。
     */
    groupByDocumentType?: boolean;
    /** 已写病历排序：住院按创建时间升序，门诊按更新时间降序 */
    documentSort?: EmrDocumentSortMode;
    /** 空文书类型夹按这些目录分类铺出（INPATIENT / OUTPATIENT / NOTICE / SURGERY） */
    typeCatalogCategories?: string[];
    /** 本诊病程文书 id → 文内标题目录 */
    progressOutlineByDocId?: ProgressNoteOutlineMap;
  },
): EmrTemplateTreeNode[] {
  const currentEncounterId = options?.currentEncounterId;
  const allowedCategories = options?.allowedCategories;
  const historyRootLabel = options?.historyRootLabel?.trim() || '历史病历';
  const sidebarMode = options?.sidebarMode ?? 'all';
  const sortMode = options?.documentSort ?? 'updatedAtDesc';
  const scopedDocuments = filterDocumentsByDirectoryCategories(
    documents,
    documentTypes,
    allowedCategories,
  );
  const scopedHistoryDocuments = filterDocumentsByDirectoryCategories(
    historyDocuments,
    documentTypes,
    allowedCategories,
  );

  if (sidebarMode === 'documentsOnly') {
    return buildEmrDocumentOnlyTree(scopedHistoryDocuments, {
      currentEncounterId,
      groupBy: options?.documentGroupBy ?? 'dept',
      rootLabel: historyRootLabel,
      documentSort: sortMode,
      documentTypes,
      typeCatalogCategories: options?.typeCatalogCategories,
      progressOutlineByDocId: options?.progressOutlineByDocId,
    });
  }

  // 本诊 / 跨就诊拆分：本诊置顶，历史垫底，中间才是模板
  const currentEncId = preserveApiIdForRequest(currentEncounterId) ?? '';
  const currentEncounterDocs: DocumentSummaryDto[] = [];
  const crossEncounterDocs: DocumentSummaryDto[] = [];
  if (currentEncId) {
    for (const doc of scopedHistoryDocuments) {
      const docEnc = preserveApiIdForRequest(doc.encounterId) ?? '';
      if (docEnc && docEnc === currentEncId) {
        currentEncounterDocs.push(doc);
      } else {
        crossEncounterDocs.push(doc);
      }
    }
  } else {
    crossEncounterDocs.push(...scopedHistoryDocuments);
  }

  const nodes: EmrTemplateTreeNode[] = [];

  // 本诊已写置顶（有文书才挂根节点，避免空文件夹挡模板）
  if (sidebarMode !== 'templatesOnly' && currentEncounterDocs.length > 0) {
    const currentLabel =
      historyRootLabel === '本次就诊病历'
        ? `${historyRootLabel} (${currentEncounterDocs.length})`
        : `本诊已写 (${currentEncounterDocs.length})`;
    nodes.push({
      nodeKey: 'cat:CURRENT',
      label: currentLabel,
      categoryCode: 'CURRENT',
      isDocumentType: true,
      children: sortDocuments(currentEncounterDocs, sortMode).map((d) =>
        toDocumentLeaf(d, { history: true, currentEncounterId }),
      ),
    });
  }

  const typeByCode = new Map<string, DocumentTypeDto>();
  for (const dt of documentTypes) {
    const code = String(dt.code ?? '').trim();
    if (code) typeByCode.set(code, dt);
  }

  const folderById = new Map<string, TemplateDto>();
  const templatesByCode = new Map<string, TemplateDto[]>();
  for (const t of templates) {
    if (isEmrTemplateFolder(t)) {
      const folderId = preserveApiIdForRequest(t.id);
      if (folderId) folderById.set(folderId, t);
      continue;
    }
    const code = (t.documentTypeCode ?? '').trim();
    const bucket = templatesByCode.get(code) ?? [];
    bucket.push(t);
    templatesByCode.set(code, bucket);
  }

  const docsByTemplateId = new Map<string, DocumentSummaryDto[]>();
  const orphanDocsByType = new Map<string, DocumentSummaryDto[]>();
  for (const doc of scopedDocuments) {
    const tplId = docSourceTemplateId(doc);
    if (tplId) {
      const bucket = docsByTemplateId.get(tplId) ?? [];
      bucket.push(doc);
      docsByTemplateId.set(tplId, bucket);
      continue;
    }
    const typeCode = (doc.documentTypeCode ?? '').trim();
    const bucket = orphanDocsByType.get(typeCode) ?? [];
    bucket.push(doc);
    orphanDocsByType.set(typeCode, bucket);
  }

  const knownTemplateIds = new Set(
    templates.map((t) => (t.id === null || t.id === undefined ? '' : String(t.id))).filter(Boolean),
  );

  /** 模板已删但仍有病历：归入对应类型的「其他病历」 */
  for (const [tplId, docs] of docsByTemplateId) {
    if (knownTemplateIds.has(tplId)) continue;
    for (const doc of docs) {
      const typeCode = (doc.documentTypeCode ?? '').trim();
      const bucket = orphanDocsByType.get(typeCode) ?? [];
      bucket.push(doc);
      orphanDocsByType.set(typeCode, bucket);
    }
    docsByTemplateId.delete(tplId);
  }

  const typesByCategory = new Map<string, DocumentTypeDto[]>();
  const sortedTypes = [...documentTypes].toSorted((a, b) => {
    const order = (a.sortOrder ?? 0) - (b.sortOrder ?? 0);
    if (order !== 0) return order;
    return (a.name ?? '').localeCompare(b.name ?? '', 'zh-CN', { numeric: true });
  });
  for (const dt of sortedTypes) {
    const code = String(dt.code ?? '').trim();
    const cat = resolveEmrDirectoryCategory(code, dt.categoryCode);
    const bucket = typesByCategory.get(cat) ?? [];
    bucket.push(dt);
    typesByCategory.set(cat, bucket);
  }

  /** 模板挂在未知类型：按模板上的 documentTypeCode 推断分类 */
  const orphanTypeCodes = [...templatesByCode.keys()].filter((c) => !typeByCode.has(c));
  for (const typeCode of orphanTypeCodes) {
    const cat = resolveEmrDirectoryCategory(typeCode, undefined);
    if (!typesByCategory.has(cat)) {
      typesByCategory.set(cat, []);
    }
    // 用占位类型，便于后续收集模板
    const placeholder: DocumentTypeDto = {
      code: typeCode,
      name: resolveDocumentTypeDisplayName(typeCode),
      categoryCode: cat,
    };
    typesByCategory.get(cat)!.push(placeholder);
    typeByCode.set(typeCode, placeholder);
  }

  const allowedCategorySet = allowedCategories?.length
    ? new Set(allowedCategories.map((c) => c.trim().toUpperCase()).filter(Boolean))
    : null;
  const hospitalByDocumentType = Boolean(options?.groupByDocumentType);

  if (hospitalByDocumentType) {
    appendInpatientTemplateRoot(
      nodes,
      sortedTypes,
      typeByCode,
      templatesByCode,
      docsByTemplateId,
      orphanDocsByType,
      allowedCategorySet,
      folderById,
      options?.typeCatalogCategories,
    );
  } else {
  for (const { code: catCode, label: catLabel } of EMR_DIRECTORY_CATEGORIES) {
    if (allowedCategorySet && !allowedCategorySet.has(catCode)) {
      typesByCategory.delete(catCode);
      continue;
    }
    const typesInCat = typesByCategory.get(catCode) ?? [];
    typesByCategory.delete(catCode);
    if (typesInCat.length === 0) continue;

    const templateNodes: EmrTemplateTreeNode[] = [];
    const orphanDocs: DocumentSummaryDto[] = [];

    for (const dt of typesInCat) {
      const typeCode = String(dt.code ?? '').trim();
      const typeName = resolveDocumentTypeDisplayName(typeCode, dt.name);
      const rawList = templatesByCode.get(typeCode) ?? [];
      templatesByCode.delete(typeCode);
      for (const tpl of sortTemplates(rawList)) {
        const tplId = tpl.id === null || tpl.id === undefined ? '' : String(tpl.id);
        const docs = tplId ? (docsByTemplateId.get(tplId) ?? []) : [];
        if (tplId) docsByTemplateId.delete(tplId);
        templateNodes.push(toTemplateNode(tpl, templateNodes.length, docs, typeName || undefined));
      }
      orphanDocs.push(...(orphanDocsByType.get(typeCode) ?? []));
      orphanDocsByType.delete(typeCode);
    }

    const children: EmrTemplateTreeNode[] = [
      ...groupTemplateNodesByScope(catCode, templateNodes, hospitalByDocumentType, folderById),
    ];

    if (orphanDocs.length > 0) {
      children.push({
        nodeKey: `orphan:cat:${catCode}`,
        label: '其他病历',
        categoryCode: catCode,
        isGroup: true,
        children: sortDocuments(orphanDocs, sortMode).map((d) => toDocumentLeaf(d)),
      });
    }

    if (children.length === 0) continue;

    nodes.push({
      nodeKey: `cat:${catCode}`,
      label: catLabel,
      categoryCode: catCode,
      isDocumentType: true,
      children,
    });
  }

  /** 未落入五类的残余（理论上不应出现；白名单模式下若未放行 OTHER 则跳过） */
  const leftoverTypeBuckets = [...typesByCategory.entries()];
  const allowLeftoverCategory = !allowedCategorySet || allowedCategorySet.has('OTHER');
  if (
    allowLeftoverCategory &&
    (leftoverTypeBuckets.length > 0 || templatesByCode.size > 0 || orphanDocsByType.size > 0)
  ) {
    const templateNodes: EmrTemplateTreeNode[] = [];
    for (const [, types] of leftoverTypeBuckets) {
      for (const dt of types) {
        const typeCode = String(dt.code ?? '').trim();
        const typeName = resolveDocumentTypeDisplayName(typeCode, dt.name);
        const rawList = templatesByCode.get(typeCode) ?? [];
        templatesByCode.delete(typeCode);
        for (const tpl of sortTemplates(rawList)) {
          const tplId = tpl.id === null || tpl.id === undefined ? '' : String(tpl.id);
          const docs = tplId ? (docsByTemplateId.get(tplId) ?? []) : [];
          if (tplId) docsByTemplateId.delete(tplId);
          templateNodes.push(
            toTemplateNode(tpl, templateNodes.length, docs, typeName || undefined),
          );
        }
      }
    }
    for (const [, rawList] of templatesByCode) {
      for (const tpl of sortTemplates(rawList)) {
        const tplId = tpl.id === null || tpl.id === undefined ? '' : String(tpl.id);
        const docs = tplId ? (docsByTemplateId.get(tplId) ?? []) : [];
        if (tplId) docsByTemplateId.delete(tplId);
        templateNodes.push(toTemplateNode(tpl, templateNodes.length, docs));
      }
    }
    const children: EmrTemplateTreeNode[] = [
      ...groupTemplateNodesByScope('OTHER', templateNodes, hospitalByDocumentType, folderById),
    ];
    const leftovers = [...orphanDocsByType.values()].flat();
    if (leftovers.length > 0) {
      children.push({
        nodeKey: 'orphan:__untyped__',
        label: '其他病历',
        isGroup: true,
        children: sortDocuments(leftovers, sortMode).map((d) => toDocumentLeaf(d)),
      });
    }
    if (children.length > 0) {
      nodes.push({
        nodeKey: 'cat:__orphan__',
        label: '其他',
        categoryCode: 'OTHER',
        isDocumentType: true,
        children,
      });
    }
  }
  }

  if (sidebarMode !== 'templatesOnly') {
    // 仅跨就诊进「历史」；本诊已在顶部，避免重复
    const historyRoot = buildHistoryDocumentTree(
      currentEncId ? crossEncounterDocs : scopedHistoryDocuments,
      currentEncounterId,
      currentEncId ? '历史病历' : historyRootLabel,
      sortMode,
    );
    if (historyRoot) {
      nodes.push(historyRoot);
    }
  }

  if (sidebarMode === 'templatesOnly') {
    return flattenTemplateSidebar(nodes);
  }

  return nodes;
}

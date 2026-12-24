import { ref } from 'vue';

import {
  getEnabledMetadataFieldListApi,
  mapMetadataFieldDtoToEmr,
} from '#/api/emr/metadata-field';
import {
  EMR_METADATA_FIELDS,
  EMR_METADATA_GROUP_ORDER,
  resolveEmrMetadataGroup,
  type EmrMetadataField,
} from '#/emr-canvas/constants/emr-metadata';

export interface EmrMetadataGroupBucket {
  group: string;
  fields: EmrMetadataField[];
}

/** 进程内目录缓存：侧栏与快捷插入弹层共用一次启用列表 */
let catalogCache: EmrMetadataField[] | null = null;
let catalogPromise: Promise<EmrMetadataField[]> | null = null;

/** 清目录缓存（维护页改必填后，设计器需重新拉取） */
export function invalidateEmrMetadataCatalog() {
  catalogCache = null;
  catalogPromise = null;
}

/** 同步取必填映射（未拉过接口时用本地兜底，required 均为 false） */
export function getEmrMetadataRequiredMap(): Map<string, boolean> {
  const catalog = catalogCache?.length ? catalogCache : EMR_METADATA_FIELDS;
  return new Map(catalog.map((f) => [f.fieldKey, f.required === true]));
}

/** 同步取允许删除映射（未拉过接口时本地兜底默认允许删） */
export function getEmrMetadataAllowDeleteMap(): Map<string, boolean> {
  const catalog = catalogCache?.length ? catalogCache : EMR_METADATA_FIELDS;
  return new Map(catalog.map((f) => [f.fieldKey, f.allowDelete !== false]));
}

/** 同步取默认可编辑映射（写病历运行时回填 disabled；设计态不锁） */
export function getEmrMetadataEditableMap(): Map<string, boolean> {
  const catalog = catalogCache?.length ? catalogCache : EMR_METADATA_FIELDS;
  return new Map(catalog.map((f) => [f.fieldKey, f.editable !== false]));
}

/** 按 valueSource 映射分组并保留 sortOrder */
function toSidebarFields(
  rows: Array<{
    fieldKey?: string;
    label?: string;
    editableDefault?: boolean;
    valueSource?: string;
    dataType?: string;
    sortOrder?: number;
  }>,
): EmrMetadataField[] {
  return rows
    .map((dto) => {
      const mapped = mapMetadataFieldDtoToEmr(dto);
      const fieldKey = String(mapped.fieldKey ?? '').trim();
      if (!fieldKey) return null;
      return {
        fieldKey,
        label: mapped.label || fieldKey,
        editable: mapped.editable !== false,
        valueSource: mapped.valueSource,
        dataType: mapped.dataType,
        controlType: mapped.controlType,
        required: mapped.required === true,
        allowDelete: mapped.allowDelete !== false,
        options: mapped.options,
        formatPattern: mapped.formatPattern,
        group: resolveEmrMetadataGroup(mapped.valueSource, fieldKey),
        sortOrder: typeof dto.sortOrder === 'number' ? dto.sortOrder : 0,
      };
    })
    .filter((x): x is EmrMetadataField & { sortOrder: number } => x != null)
    .sort((a, b) => a.sortOrder - b.sortOrder || a.label.localeCompare(b.label, 'zh-CN'))
    .map(({ sortOrder: _s, ...field }) => field);
}

/** 拉取启用字段；失败用本地兜底；同进程默认只打一次接口 */
async function fetchEnabledCatalog(force = false): Promise<EmrMetadataField[]> {
  if (!force && catalogCache?.length) return catalogCache;
  if (!force && catalogPromise) return catalogPromise;

  catalogPromise = (async () => {
    try {
      const list = await getEnabledMetadataFieldListApi({});
      const rows = Array.isArray(list) ? list : [];
      const mapped = toSidebarFields(rows);
      catalogCache = mapped.length ? mapped : [...EMR_METADATA_FIELDS];
    } catch (error) {
      console.error(error);
      catalogCache = [...EMR_METADATA_FIELDS];
    }
    return catalogCache ?? [...EMR_METADATA_FIELDS];
  })();

  try {
    return await catalogPromise;
  } finally {
    catalogPromise = null;
  }
}

/** 名称 / fieldKey 模糊过滤 */
export function filterEmrMetadataFields(
  catalog: EmrMetadataField[],
  keyword: string,
): EmrMetadataField[] {
  const q = keyword.trim();
  if (!q) return catalog;
  const lower = q.toLowerCase();
  return catalog.filter(
    (item) => item.label.includes(q) || item.fieldKey.toLowerCase().includes(lower),
  );
}

/** 按约定分组顺序归桶 */
export function groupEmrMetadataFields(fields: EmrMetadataField[]): EmrMetadataGroupBucket[] {
  const byGroup = new Map<string, EmrMetadataField[]>();
  for (const item of fields) {
    const bucket = byGroup.get(item.group) ?? [];
    bucket.push(item);
    byGroup.set(item.group, bucket);
  }
  const ordered = EMR_METADATA_GROUP_ORDER.filter((g) => byGroup.has(g)).map((group) => ({
    group,
    fields: byGroup.get(group) ?? [],
  }));
  for (const [group, groupFields] of byGroup) {
    if (!EMR_METADATA_GROUP_ORDER.includes(group)) {
      ordered.push({ group, fields: groupFields });
    }
  }
  return ordered.filter((item) => item.fields.length);
}

/** 侧栏 / 快捷插入共用的启用元数据目录 */
export function useEmrMetadataCatalog() {
  const catalog = ref<EmrMetadataField[]>(catalogCache?.length ? [...catalogCache] : [...EMR_METADATA_FIELDS]);
  const loading = ref(false);

  /** 拉取或复用缓存目录；force=true 时绕过缓存（维护改必填后用） */
  async function loadCatalog(force = false) {
    loading.value = true;
    try {
      if (force) invalidateEmrMetadataCatalog();
      catalog.value = await fetchEnabledCatalog(force);
    } finally {
      loading.value = false;
    }
  }

  return {
    catalog,
    loading,
    loadCatalog,
  };
}

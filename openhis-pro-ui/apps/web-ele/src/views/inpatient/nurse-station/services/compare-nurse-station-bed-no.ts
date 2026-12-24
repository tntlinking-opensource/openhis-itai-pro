/**
 * 护士站床号自然序（按展示名，不按 busNo/id）。
 * 例：504-4 < 504-5 < 505-4；505-5 < 505-5（加床） < 505-6；
 * 505-15 < 505-17 < 505-加床（同房文字床排在数字床之后）；未分床垫底。
 *
 * 排序键在映射队列行时预计算，列表热路径只比数字。
 */

/** 未分床 / 无数字时的垫底房号 */
export const NURSE_STATION_BED_SORT_UNASSIGNED = Number.MAX_SAFE_INTEGER;

/**
 * 同房「文字床」排序键（如 505-加床）：大于任意数字床号，小于未分床。
 */
export const NURSE_STATION_BED_SORT_TEXT = Number.MAX_SAFE_INTEGER - 1;

/** 床号排序键：房号 → 床号 → 是否加床 */
export interface NurseStationBedNoSortKey {
  /** 加床：0=普通，1=加床（同号时普通在前） */
  extra: number;
  /** 连字符后床位号；文字床为 NURSE_STATION_BED_SORT_TEXT */
  bed: number;
  /** 连字符前房号 */
  room: number;
}

/** 从床位展示名解析排序键（空串视为未分床） */
export function parseNurseStationBedNoSortKey(
  raw: string | undefined,
): NurseStationBedNoSortKey {
  const trimmed = (raw ?? '').trim();
  if (!trimmed) {
    return {
      room: NURSE_STATION_BED_SORT_UNASSIGNED,
      bed: NURSE_STATION_BED_SORT_UNASSIGNED,
      extra: 0,
    };
  }
  const extra = trimmed.includes('加床') ? 1 : 0;
  const cleaned = extra
    ? trimmed.replace(/[（(]?\s*加床\s*[）)]?/g, '').trim()
    : trimmed;
  // 房号-床号：床位段有数字则按数字排；无数字（505-加床 清标记后为「505-」）文字床靠后
  const roomDash = cleaned.match(/(\d+)\s*[-－—]\s*(.*)$/);
  if (roomDash) {
    const room = Number(roomDash[1]);
    const bedPart = (roomDash[2] ?? '').trim();
    const bedDigits = bedPart.match(/^(\d+)/);
    if (bedDigits) {
      return { room, bed: Number(bedDigits[1]), extra };
    }
    return { room, bed: NURSE_STATION_BED_SORT_TEXT, extra };
  }
  const single = cleaned.match(/(\d+)/);
  if (single) {
    return { room: Number(single[1]), bed: 0, extra };
  }
  return { room: NURSE_STATION_BED_SORT_UNASSIGNED - 1, bed: 0, extra };
}

/**
 * 按展示名自然序比较（病房勾选列表 / 床位图床号等）。
 * 例：508 < 509；504-4 < 504-5；505-15 < 505-加床。
 */
export function compareNurseStationBedNo(
  a: string | undefined,
  b: string | undefined,
): number {
  const ka = parseNurseStationBedNoSortKey(a);
  const kb = parseNurseStationBedNoSortKey(b);
  if (ka.room !== kb.room) {
    return ka.room - kb.room;
  }
  if (ka.bed !== kb.bed) {
    return ka.bed - kb.bed;
  }
  if (ka.extra !== kb.extra) {
    return ka.extra - kb.extra;
  }
  const as = (a ?? '').trim();
  const bs = (b ?? '').trim();
  if (as === bs) {
    return 0;
  }
  return as < bs ? -1 : 1;
}

/** 可挂床号排序键的患者行 */
export type PatientBedSortable = {
  bedNo?: string;
  bedSortBed?: number;
  bedSortExtra?: number;
  bedSortRoom?: number;
  name?: string;
};

/** 按 bedNo 写回预计算排序键（映射 / 换床时调用） */
export function applyNurseStationBedSortKeys(item: PatientBedSortable): void {
  const key = parseNurseStationBedNoSortKey(item.bedNo);
  item.bedSortRoom = key.room;
  item.bedSortBed = key.bed;
  item.bedSortExtra = key.extra;
}

/**
 * 按预计算键比较（热路径只比数字）；缺键视为未分床垫底。
 * 同床号再比姓名。
 */
export function comparePatientItemsByBedNo(
  a: PatientBedSortable,
  b: PatientBedSortable,
): number {
  const ar = a.bedSortRoom ?? NURSE_STATION_BED_SORT_UNASSIGNED;
  const br = b.bedSortRoom ?? NURSE_STATION_BED_SORT_UNASSIGNED;
  if (ar !== br) {
    return ar - br;
  }
  const ab = a.bedSortBed ?? NURSE_STATION_BED_SORT_UNASSIGNED;
  const bb = b.bedSortBed ?? NURSE_STATION_BED_SORT_UNASSIGNED;
  if (ab !== bb) {
    return ab - bb;
  }
  const ae = a.bedSortExtra ?? 0;
  const be = b.bedSortExtra ?? 0;
  if (ae !== be) {
    return ae - be;
  }
  const an = a.name ?? '';
  const bn = b.name ?? '';
  if (an === bn) {
    return 0;
  }
  return an < bn ? -1 : 1;
}

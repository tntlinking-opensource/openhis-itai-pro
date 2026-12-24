/** 住院退药单明细行（与 ip-returnMedicine-print 模板 drugRows 列一致；多传字段供模板选绑） */
export interface InpatientReturnMedicineDrugRow {
  seqText: string;
  /** 药品业务编号 */
  itemBusNo: string;
  drugName: string;
  lotNumber: string;
  quantityText: string;
  unitText: string;
  /** 账单单价展示 */
  unitPriceText: string;
  /** 应退总价展示 */
  totalPriceText: string;
  doctorName: string;
  /** 申请退药人 */
  applicantName: string;
  /** 申请退药自然日 YYYY-MM-DD */
  applyDayText: string;
  statusText: string;
  /**
   * 是否为申请日分区标题行（扁平表模板用：插入在各日药品行之前）。
   * 标题行仅 `drugName` 有文案，其余列空。
   */
  isDayHeader?: boolean;
}

/** 按申请退药自然日分块（与页面日块同源；供可循环 dayBlocks 的模板） */
export interface InpatientReturnMedicinePrintDayBlock {
  dayKey: string;
  /** 如「申请退药 2026-10-20」 */
  dayTitle: string;
  drugRows: InpatientReturnMedicineDrugRow[];
}

/**
 * 住院退药单 PrintData。
 * 一名患者一张：表头是该患者；明细按申请退药日分区。
 * - `dayBlocks`：结构化日块（按申请日新→旧）
 * - `drugRows`：扁平表（现网模板）：连续序号 + 行内 `applyDayText`，无分隔假行
 */
export interface InpatientReturnMedicinePrintData {
  hospitalName: string;
  documentTitle: string;
  patientName: string;
  genderAgeText: string;
  hospitalizationNo: string;
  wardName: string;
  bedName: string;
  feeNatureText: string;
  statusText: string;
  printedAtText: string;
  /**
   * 本次打印对应的申请退药日范围文案；空=在院期间未筛。
   * 例：`2026-10-20` 或 `2026-10-17 至 2026-10-20`
   */
  applyRangeText: string;
  dayBlocks: InpatientReturnMedicinePrintDayBlock[];
  drugRows: InpatientReturnMedicineDrugRow[];
}

/** 住院退药单 mapper 入参 */
export interface InpatientReturnMedicinePrintSource {
  hospitalName?: string;
  documentTitle?: string;
  patientName?: string;
  genderAgeText?: string;
  hospitalizationNo?: string;
  wardName?: string;
  bedName?: string;
  feeNatureText?: string;
  statusText?: string;
  printedAtText?: string;
  applyRangeText?: string;
  /** 已按申请日分块的明细；优先于扁平 drugRows */
  dayBlocks?: InpatientReturnMedicinePrintDayBlock[];
  /** 未分块时的扁平行；将按 applyDayText 再分块 */
  drugRows?: InpatientReturnMedicineDrugRow[];
}

function str(value: null | number | string | undefined): string {
  if (value === null || value === undefined) {
    return '';
  }
  return String(value).trim();
}

function emptyDrugRow(partial: Partial<InpatientReturnMedicineDrugRow>): InpatientReturnMedicineDrugRow {
  return {
    seqText: '',
    itemBusNo: '',
    drugName: '',
    lotNumber: '',
    quantityText: '',
    unitText: '',
    unitPriceText: '',
    totalPriceText: '',
    doctorName: '',
    applicantName: '',
    applyDayText: '',
    statusText: '',
    isDayHeader: false,
    ...partial,
  };
}

function mapDrugRow(
  row: InpatientReturnMedicineDrugRow,
  index: number,
): InpatientReturnMedicineDrugRow {
  if (row.isDayHeader) {
    return emptyDrugRow({
      drugName: str(row.drugName),
      applyDayText: str(row.applyDayText),
      isDayHeader: true,
    });
  }
  return {
    seqText: str(row.seqText) || String(index + 1),
    itemBusNo: str(row.itemBusNo),
    drugName: str(row.drugName),
    lotNumber: str(row.lotNumber),
    quantityText: str(row.quantityText),
    unitText: str(row.unitText),
    unitPriceText: str(row.unitPriceText),
    totalPriceText: str(row.totalPriceText),
    doctorName: str(row.doctorName),
    applicantName: str(row.applicantName),
    applyDayText: str(row.applyDayText),
    statusText: str(row.statusText),
    isDayHeader: false,
  };
}

function resolveDayKey(row: InpatientReturnMedicineDrugRow): string {
  const day = str(row.applyDayText);
  if (day) {
    return day;
  }
  return 'empty';
}

function resolveDayTitle(dayKey: string): string {
  if (dayKey === 'empty') {
    return '申请退药 日期未知';
  }
  return `申请退药 ${dayKey}`;
}

/**
 * 将扁平明细按申请退药自然日分块（新日在前）；同日内保持原序。
 */
export function groupReturnMedicineDrugRowsByApplyDay(
  rows: InpatientReturnMedicineDrugRow[],
): InpatientReturnMedicinePrintDayBlock[] {
  const buckets = new Map<string, InpatientReturnMedicineDrugRow[]>();
  for (const row of rows) {
    if (row.isDayHeader) {
      continue;
    }
    const key = resolveDayKey(row);
    const list = buckets.get(key);
    if (list) {
      list.push(row);
    } else {
      buckets.set(key, [row]);
    }
  }
  const keys = [...buckets.keys()].sort((a, b) => {
    if (a === 'empty') return 1;
    if (b === 'empty') return -1;
    return b.localeCompare(a);
  });
  return keys.map((dayKey) => {
    const dayRows = buckets.get(dayKey) ?? [];
    const mapped = dayRows.map((row, index) => mapDrugRow(row, index));
    return {
      dayKey,
      dayTitle: resolveDayTitle(dayKey),
      drugRows: mapped,
    };
  });
}

/**
 * 日块 → 扁平表行：按申请日新→旧拼接，全程连续序号；
 * **不**插入日期分隔假行（扁平行表会很难看）；申请日走 `applyDayText` 列。
 */
export function flattenReturnMedicineDayBlocksToDrugRows(
  dayBlocks: InpatientReturnMedicinePrintDayBlock[],
): InpatientReturnMedicineDrugRow[] {
  const flat: InpatientReturnMedicineDrugRow[] = [];
  let seq = 0;
  for (const block of dayBlocks) {
    const dayText = block.dayKey === 'empty' ? '' : block.dayKey;
    for (const row of block.drugRows) {
      seq += 1;
      flat.push(
        mapDrugRow(
          {
            ...row,
            applyDayText: str(row.applyDayText) || dayText,
            isDayHeader: false,
          },
          seq - 1,
        ),
      );
    }
  }
  return flat;
}

function normalizeDayBlocks(
  source: InpatientReturnMedicinePrintSource,
): InpatientReturnMedicinePrintDayBlock[] {
  if (source.dayBlocks && source.dayBlocks.length > 0) {
    return source.dayBlocks.map((block) => {
      const dayKey = str(block.dayKey) || 'empty';
      const dayTitle = str(block.dayTitle) || resolveDayTitle(dayKey);
      const drugRows = (block.drugRows ?? []).map((row, index) =>
        mapDrugRow({ ...row, applyDayText: str(row.applyDayText) || (dayKey === 'empty' ? '' : dayKey) }, index),
      );
      return { dayKey, dayTitle, drugRows };
    });
  }
  return groupReturnMedicineDrugRowsByApplyDay(source.drugRows ?? []);
}

/** 住院退药单 → PrintData（一患一单；按申请退药日分区） */
export function buildInpatientReturnMedicinePrintData(
  source: InpatientReturnMedicinePrintSource,
): InpatientReturnMedicinePrintData {
  const dayBlocks = normalizeDayBlocks(source);
  const drugRows = flattenReturnMedicineDayBlocksToDrugRows(dayBlocks);
  return {
    hospitalName: str(source.hospitalName),
    documentTitle: str(source.documentTitle) || '住院退药单',
    patientName: str(source.patientName),
    genderAgeText: str(source.genderAgeText),
    hospitalizationNo: str(source.hospitalizationNo),
    wardName: str(source.wardName),
    bedName: str(source.bedName),
    feeNatureText: str(source.feeNatureText),
    statusText: str(source.statusText),
    printedAtText: str(source.printedAtText),
    applyRangeText: str(source.applyRangeText),
    dayBlocks,
    drugRows,
  };
}

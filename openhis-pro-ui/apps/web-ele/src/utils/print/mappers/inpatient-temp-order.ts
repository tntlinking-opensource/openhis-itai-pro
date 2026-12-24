/**
 * 长期/临时医嘱明细行（与 ip-tempOrder-print / ip-longOrder-print 模板列 field 一致）。
 * hiprint 表格元素的 `options.field` 必须绑 `orderRows`（禁止绑到 startCheckerName 等单列字段，否则抬头有数、表体全空）。
 */
export interface InpatientTempOrderRow {
  /** 开嘱时间：MM-DD HH:mm（单行） */
  startAtText: string;
  /** 开嘱日期：MM-DD（种子模板「日期」列；由 startAtText 拆出） */
  startDateText?: string;
  /** 开嘱时刻：HH:mm（种子模板「时间」列；由 startAtText 拆出） */
  startTimeText?: string;
  /** 类型：药品/诊疗/护理/嘱托等 */
  orderKindText: string;
  /** 医嘱内容：药品规格一行，用法/频次/用量折行；嘱托仅展示名 */
  orderContent: string;
  /**
   * 开立总量展示（如 `1支`；仅临时/出院带药有值；长期为空）。
   * 与模板列 field `totalQuantityText` 对齐。
   */
  totalQuantityText?: string;
  /**
   * 医嘱备注（非空时模板可在用法用量下另起一行；field=`remarkText`）。
   */
  remarkText?: string;
  orderDoctorName: string;
  /** 开嘱侧校对人（纸面列头「执行护士」，取值仍为校对人） */
  startCheckerName: string;
  /** 种子模板「执行护士」列；与 startCheckerName 同值 */
  executeNurseName?: string;
  /** 执行时间：MM-DD HH:mm */
  executeAtText: string;
  stopTimeText: string;
  stopDoctorName: string;
  /** 停嘱侧校对护士（stop_performer_check_id 解析名） */
  stopCheckerName: string;
}

/** 长期/临时医嘱 PrintData（与模板 field 一致；表体数组键名固定为 orderRows） */
export interface InpatientTempOrderPrintData {
  hospitalName: string;
  documentTitle: string;
  inpatientNo: string;
  patientName: string;
  genderEnumText: string;
  ageText: string;
  departmentName: string;
  wardName: string;
  roomNo: string;
  bedNo: string;
  /** 明细行；模板表格 `options.field` 必须为此键 */
  orderRows: InpatientTempOrderRow[];
  doctorSignLabel: string;
  nurseSignLabel: string;
  printedAtText: string;
}

/** mapper 入参（字段均为展示串） */
export interface InpatientTempOrderPrintSource {
  hospitalName?: string;
  documentTitle?: string;
  inpatientNo?: string;
  patientName?: string;
  genderEnumText?: string;
  ageText?: string;
  departmentName?: string;
  wardName?: string;
  roomNo?: string;
  bedNo?: string;
  orderRows?: InpatientTempOrderRow[];
  doctorSignLabel?: string;
  nurseSignLabel?: string;
  printedAtText?: string;
}

function str(value: null | number | string | undefined): string {
  if (value === null || value === undefined) {
    return '';
  }
  return String(value).trim();
}

/** 从「MM-DD HH:mm」拆出种子模板日期/时间列 */
function splitStartAtText(startAtText: string): { startDateText: string; startTimeText: string } {
  const text = str(startAtText);
  if (!text) {
    return { startDateText: '', startTimeText: '' };
  }
  const space = text.indexOf(' ');
  if (space < 0) {
    return { startDateText: text, startTimeText: '' };
  }
  return {
    startDateText: text.slice(0, space),
    startTimeText: text.slice(space + 1),
  };
}

function mapOrderRow(row: InpatientTempOrderRow): InpatientTempOrderRow {
  const startAtText = str(row.startAtText);
  const startCheckerName = str(row.startCheckerName);
  const split = splitStartAtText(startAtText);
  return {
    startAtText,
    startDateText: str(row.startDateText) || split.startDateText,
    startTimeText: str(row.startTimeText) || split.startTimeText,
    orderKindText: str(row.orderKindText),
    orderContent: str(row.orderContent),
    totalQuantityText: str(row.totalQuantityText),
    remarkText: str(row.remarkText),
    orderDoctorName: str(row.orderDoctorName),
    startCheckerName,
    executeNurseName: str(row.executeNurseName) || startCheckerName,
    executeAtText: str(row.executeAtText),
    stopTimeText: str(row.stopTimeText),
    stopDoctorName: str(row.stopDoctorName),
    stopCheckerName: str(row.stopCheckerName),
  };
}

/** 长期/临时医嘱 → PrintData */
export function buildInpatientTempOrderPrintData(
  source: InpatientTempOrderPrintSource,
): InpatientTempOrderPrintData {
  return {
    hospitalName: str(source.hospitalName),
    documentTitle: str(source.documentTitle) || '临时医嘱',
    inpatientNo: str(source.inpatientNo),
    patientName: str(source.patientName),
    genderEnumText: str(source.genderEnumText),
    ageText: str(source.ageText),
    departmentName: str(source.departmentName),
    wardName: str(source.wardName),
    roomNo: str(source.roomNo),
    bedNo: str(source.bedNo),
    orderRows: (source.orderRows ?? []).map((row) => mapOrderRow(row)),
    doctorSignLabel: str(source.doctorSignLabel) || '医生：',
    nurseSignLabel: str(source.nurseSignLabel) || '护士：',
    printedAtText: str(source.printedAtText),
  };
}

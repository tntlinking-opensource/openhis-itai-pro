/** 门诊退药单明细行（与 op-returnMedicine-print 模板 drugRows 列一致） */
export interface OutpatientReturnMedicineDrugRow {
  seqText: string;
  drugName: string;
  lotNumber: string;
  quantityText: string;
  unitText: string;
  totalPriceText: string;
  doctorName: string;
  statusText: string;
}

/**
 * 门诊退药单 PrintData。
 * 一名患者一张：表头是该患者；明细为勾选或当前可见药品行。
 */
export interface OutpatientReturnMedicinePrintData {
  hospitalName: string;
  documentTitle: string;
  patientName: string;
  genderAgeText: string;
  /** 就诊号 */
  visitNo: string;
  departmentName: string;
  /** 就诊时间展示 */
  visitTimeText: string;
  feeNatureText: string;
  statusText: string;
  printedAtText: string;
  drugRows: OutpatientReturnMedicineDrugRow[];
}

/** 门诊退药单 mapper 入参 */
export interface OutpatientReturnMedicinePrintSource {
  hospitalName?: string;
  documentTitle?: string;
  patientName?: string;
  genderAgeText?: string;
  visitNo?: string;
  departmentName?: string;
  visitTimeText?: string;
  feeNatureText?: string;
  statusText?: string;
  printedAtText?: string;
  drugRows?: OutpatientReturnMedicineDrugRow[];
}

function str(value: null | number | string | undefined): string {
  if (value === null || value === undefined) {
    return '';
  }
  return String(value).trim();
}

function mapDrugRow(
  row: OutpatientReturnMedicineDrugRow,
  index: number,
): OutpatientReturnMedicineDrugRow {
  return {
    seqText: str(row.seqText) || String(index + 1),
    drugName: str(row.drugName),
    lotNumber: str(row.lotNumber),
    quantityText: str(row.quantityText),
    unitText: str(row.unitText),
    totalPriceText: str(row.totalPriceText),
    doctorName: str(row.doctorName),
    statusText: str(row.statusText),
  };
}

/** 门诊退药单 → PrintData（一患一单） */
export function buildOutpatientReturnMedicinePrintData(
  source: OutpatientReturnMedicinePrintSource,
): OutpatientReturnMedicinePrintData {
  const drugRows = (source.drugRows ?? []).map((row, index) => mapDrugRow(row, index));
  return {
    hospitalName: str(source.hospitalName),
    documentTitle: str(source.documentTitle) || '门诊退药单',
    patientName: str(source.patientName),
    genderAgeText: str(source.genderAgeText),
    visitNo: str(source.visitNo),
    departmentName: str(source.departmentName),
    visitTimeText: str(source.visitTimeText),
    feeNatureText: str(source.feeNatureText),
    statusText: str(source.statusText),
    printedAtText: str(source.printedAtText),
    drugRows,
  };
}

/**
 * 病历编辑器页边距默认值（Canvas 纸面；不再组服务端 generatePdf printConfig）。
 */

export type EmrPrintPageMargins = {
  bottom: string;
  left: string;
  right: string;
  top: string;
};

/** 文书编辑默认页边距（mm 字符串） */
export const DEFAULT_EMR_PRINT_PAGE_MARGINS: EmrPrintPageMargins = {
  top: '15mm',
  right: '15mm',
  bottom: '15mm',
  left: '15mm',
};

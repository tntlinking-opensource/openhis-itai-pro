/**
 * 日对账汇总 / 明细差异导出：UTF-8 BOM CSV，Excel 可直接打开。
 */
import type { DailyFeeRow, DailyMismatchDetail } from './components/daily-ledger-types';

import { RECON_STATUS_LABEL } from './components/daily-ledger-types';

function csvCell(value: unknown): string {
  const raw = value === undefined || value === null ? '' : String(value);
  return `"${raw.replaceAll('"', '""')}"`;
}

function money(value: unknown): string {
  const n = Number(value ?? 0);
  return Number.isFinite(n) ? n.toFixed(2) : '0.00';
}

/**
 * 下载当前日对账查询结果（不含表尾合计行）。
 *
 * @param rows 费用汇总行
 * @param fileName 可选文件名
 */
export function downloadDailyReconCsv(rows: DailyFeeRow[], fileName?: string): void {
  const header = [
    '对账开始日',
    '对账结束日',
    '险种',
    '业务类型',
    '正交易笔数',
    '反交易笔数',
    '合计笔数',
    '医疗费总额',
    '基金支付合计',
    '个账支付合计',
    '现金支付合计',
    '统筹基金',
    '大病补助',
    '公务员补助',
    '其他基金',
    '对账状态',
    '结果说明',
  ];
  const lines = [header.map(csvCell).join(',')];
  for (const row of rows) {
    if (!row || row.id === '__SUMMARY__') {
      continue;
    }
    lines.push(
      [
        row.stmtBegndate,
        row.stmtEnddate,
        row.insutypeText || row.insutype,
        row.clrTypeText || row.clrType,
        row.forwardSetlCount ?? 0,
        row.reverseSetlCount ?? 0,
        row.setlCount ?? 0,
        money(row.medfeeSumamt),
        money(row.fundPaySumamt),
        money(row.acctPay),
        money(row.cashPayamt),
        money(row.hifpPaySum),
        money(row.hifmiPaySum),
        money(row.cvlservPaySum),
        money(row.othPaySum),
        RECON_STATUS_LABEL[row.status] ?? row.status,
        row.resultDesc ?? '',
      ]
        .map(csvCell)
        .join(','),
    );
  }
  const blob = new Blob([`\uFEFF${lines.join('\n')}`], {
    type: 'text/csv;charset=utf-8;',
  });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download =
    fileName?.trim() ||
    `医保日对账_${new Date().toISOString().slice(0, 19).replaceAll(':', '')}.csv`;
  a.click();
  URL.revokeObjectURL(url);
}

/**
 * 下载 3202 明细差异行。
 *
 * @param rows 差异行
 * @param fileName 可选文件名
 */
export function downloadDetailMismatchCsv(
  rows: DailyMismatchDetail[],
  fileName?: string,
): void {
  const header = [
    '结算ID',
    '就诊ID',
    '人员编号',
    '姓名',
    '退费标志',
    '对账结果',
    '分类',
    '本院医疗费',
    '中心医疗费',
    '本院基金',
    '中心基金',
    '本院个账',
    '中心个账',
    '说明',
  ];
  const lines = [header.map(csvCell).join(',')];
  for (const row of rows) {
    if (!row) {
      continue;
    }
    lines.push(
      [
        row.setlId,
        row.mdtrtId ?? '',
        row.psnNo ?? '',
        row.psnName ?? '',
        row.refdSetlFlag ?? '',
        row.stmtRslt ?? '',
        row.kindLabel ?? '',
        money(row.localMedfeeSumamt),
        money(row.medfeeSumamt),
        money(row.localFundPaySumamt),
        money(row.fundPaySumamt),
        money(row.localAcctPay),
        money(row.acctPay),
        row.memo ?? '',
      ]
        .map(csvCell)
        .join(','),
    );
  }
  const blob = new Blob([`\uFEFF${lines.join('\n')}`], {
    type: 'text/csv;charset=utf-8;',
  });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download =
    fileName?.trim() ||
    `医保对账明细_${new Date().toISOString().slice(0, 19).replaceAll(':', '')}.csv`;
  a.click();
  URL.revokeObjectURL(url);
}

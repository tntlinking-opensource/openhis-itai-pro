import { UnionPayWinError } from '#/api/local/unionPayWin';

/**
 * 银联扫码失败是否「结果未确认」（超时/网络/查单未决）。
 *
 * <p>未确认时禁止按失败整单回滚医保+挂号，避免钱已扣却拆单。</p>
 */
export function isUncertainUnionPayScanFailure(error: unknown): boolean {
  if (error instanceof UnionPayWinError) {
    if (error.code === 'NETWORK' || error.code === 'HTTP') {
      return true;
    }
  }
  const message = error instanceof Error ? error.message : String(error ?? '');
  return /支付结果未确认|超时|无法连接|网络/.test(message);
}

/** 挂号：银联明确失败且本单已整单撤销后的窗口文案 */
export const REGISTER_ABORT_AFTER_UNION_PAY_FAILURE_MESSAGE =
  '网银收款失败，本单已撤销，请重新挂号';

/** 结果未确认时的窗口文案（勿重复扫码） */
export const UNION_PAY_SCAN_UNCERTAIN_MESSAGE =
  '支付结果未确认，请勿重复扫码；请查单确认后补结算或联系信息科处理';

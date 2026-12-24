/**
 * 耗材医保编码辅助：去空格、按位数推导高值（院点经 config 开关启用自动勾选）。
 *
 * <p>仅 21 位视为高值并自动勾选；其它位数（含输入中间态、27 位）一律取消高值。</p>
 */

/** 高值耗材医保编码位数 */
export const CHARGEABLE_YB_NO_LEN_HVCM = 21;

/**
 * 去掉医保编码中的全部空白（粘贴常带空格/换行）。
 *
 * @param ybNo 原始医保编码
 */
export function stripYbNoSpaces(ybNo: string): string {
  return String(ybNo ?? '').replace(/\s+/g, '');
}

/**
 * 按医保码位数推导高值耗材勾选：仅 21 位为 true，其余位数均为 false。
 *
 * @param ybNo 医保编码（可含空白，内部先去空格）
 */
export function resolveHvcmFlagByYbNo(ybNo: string): boolean {
  return stripYbNoSpaces(ybNo).length === CHARGEABLE_YB_NO_LEN_HVCM;
}

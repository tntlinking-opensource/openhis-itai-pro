/**
 * Word 默认「主题颜色」矩阵（首行主题色 + 5 行由浅到深变体）。
 * 色值对齐 Office 常用主题，供字体/高亮色面板预制。
 */
export const WORD_THEME_COLOR_MATRIX: readonly (readonly string[])[] = [
  [
    '#FFFFFF',
    '#000000',
    '#E7E6E6',
    '#44546A',
    '#5B9BD5',
    '#ED7D31',
    '#A5A5A5',
    '#FFC000',
    '#4472C4',
    '#70AD47',
  ],
  [
    '#F2F2F2',
    '#7F7F7F',
    '#D0CECE',
    '#D6DCE4',
    '#DDEBF7',
    '#FCE4D6',
    '#EDEDED',
    '#FFF2CC',
    '#D6DCE4',
    '#E2EFDA',
  ],
  [
    '#D9D9D9',
    '#595959',
    '#AEAAAA',
    '#ADB9CA',
    '#BDD7EE',
    '#F8CBAD',
    '#DBDBDB',
    '#FFE699',
    '#B4C6E7',
    '#C6E0B4',
  ],
  [
    '#BFBFBF',
    '#3F3F3F',
    '#757171',
    '#8497B0',
    '#9BC2E6',
    '#F4B183',
    '#C9C9C9',
    '#FFD966',
    '#8FAADC',
    '#A9D08E',
  ],
  [
    '#A6A6A6',
    '#262626',
    '#3A3838',
    '#323F4F',
    '#2F75B5',
    '#C65911',
    '#7B7B7B',
    '#BF8F00',
    '#2F5496',
    '#548235',
  ],
  [
    '#808080',
    '#0D0D0D',
    '#171616',
    '#222B35',
    '#1F4E79',
    '#833C0C',
    '#525252',
    '#806000',
    '#203864',
    '#375623',
  ],
] as const;

/** Word「标准色」一行 */
export const WORD_STANDARD_COLORS: readonly string[] = [
  '#C00000',
  '#FF0000',
  '#FFC000',
  '#FFFF00',
  '#92D050',
  '#00B050',
  '#00B0F0',
  '#0070C0',
  '#002060',
  '#7030A0',
] as const;

/** 浅色色块加边框，避免白底上看不清 */
export function isLightWordColor(hex: string): boolean {
  const raw = hex.replace('#', '');
  if (raw.length !== 6) return false;
  const r = Number.parseInt(raw.slice(0, 2), 16);
  const g = Number.parseInt(raw.slice(2, 4), 16);
  const b = Number.parseInt(raw.slice(4, 6), 16);
  return (r * 299 + g * 587 + b * 114) / 1000 > 220;
}

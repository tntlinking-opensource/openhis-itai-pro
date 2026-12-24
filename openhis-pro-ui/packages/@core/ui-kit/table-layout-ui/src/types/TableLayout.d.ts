/**
 * 表格列配置类型（历史文件名保留，避免业务大量改 import）
 */
export interface TableColumn {
  /** 对齐方式 */
  align?: 'center' | 'left' | 'right';
  /** 表头对齐方式 */
  headerAlign?: 'center' | 'left' | 'right';
  /** 是否固定列 */
  fixed?: 'left' | 'right' | boolean;
  /** 格式化函数 */
  formatter?: (row: Record<string, any>, column: any, cellValue: any, index?: number) => string;
  /** 列标签 */
  label?: string;
  /** 最小宽度 */
  minWidth?: number | string;
  /** 列字段名 */
  prop?: string;
  /** 是否可选（selection 类型） */
  selectable?: (row: Record<string, any>, index: number) => boolean;
  /** 是否显示溢出提示 */
  showOverflowTooltip?: boolean;
  /** 自定义插槽名称 */
  slot?: string;
  /** 是否可排序 */
  sortable?: 'custom' | boolean;
  /** 是否显示树形节点展开按钮（树形表格使用） */
  treeNode?: boolean;
  /** 列类型 */
  type?: 'expand' | 'index' | 'selection';
  /** 列宽度 */
  width?: number | string;
}

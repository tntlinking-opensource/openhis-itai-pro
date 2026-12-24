/**
 * 病历纸面页码文案（产品默认：当前页 + 总页数）。
 *
 * 院点经 `#/emr-canvas/emr-page-number.config` override：去掉总页数。
 * 须以 `#/emr-canvas/emr-page-number.config` 导入，勿用相对路径。
 */

/** Canvas 编辑器 pageNumber.format：`{pageNo}` / `{pageCount}` */
export const EMR_CANVAS_PAGE_NUMBER_FORMAT = '第{pageNo}页/共{pageCount}页';

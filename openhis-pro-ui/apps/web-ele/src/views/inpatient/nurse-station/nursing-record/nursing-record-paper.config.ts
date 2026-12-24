/**
 * 护理记录纸质单布局开关（产品默认：多列体征网格 + 周骨架）。
 *
 * <p>院点以同名路径 override；须用 {@code #/views/inpatient/nurse-station/nursing-record/nursing-record-paper.config} 导入。</p>
 */

/**
 * 是否按「查询天数 × 预置时点」生成空白骨架行。
 * 叙事式一般护理记录单（日期/时间/内容/签名）应为 false。
 */
export const NURSING_RECORD_PAPER_USE_WEEK_SKELETON = true;

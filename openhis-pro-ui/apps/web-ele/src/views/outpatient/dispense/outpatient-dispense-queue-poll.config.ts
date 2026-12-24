/**
 * 门诊发药患者队列静默轮询开关（院点可经 `#/` override 本文件）。
 *
 * <p>进入发药页即轮询，与是否选中患者无关；无 loading、不清当前选中。</p>
 */

export interface OutpatientDispenseQueuePollConfig {
  /** 是否启用静默轮询 */
  enabled: boolean;
  /** 页可见时轮询间隔（毫秒） */
  intervalMs: number;
}

/** 产品默认关闭；需开启的院点用 `#/` override 本文件。 */
export const OUTPATIENT_DISPENSE_QUEUE_POLL: OutpatientDispenseQueuePollConfig = {
  enabled: false,
  /** 与护士站联调间隔一致；验收后改回 15_000 */
  intervalMs: 5_000,
};

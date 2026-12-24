/**
 * 住院护士站患者队列静默轮询开关（院点可经 `#/` override 本文件）。
 *
 * <p>进入护士站即轮询，与是否勾选患者无关；静默重拉无 loading、原地 patch 校/执。</p>
 * <p>待校对在队列里始终会算；待执行须请求 {@code includePendingExecuteCount}
 *（静默轮询开启后才会带），否则顶栏/页签/卡片「执」恒为 0。</p>
 */

export interface NurseStationQueuePollConfig {
  /** 是否启用静默轮询 */
  enabled: boolean;
  /** 页可见时轮询间隔（毫秒） */
  intervalMs: number;
}

/** 产品默认关闭；需开启的院点用 `#/` override 本文件。 */
export const NURSE_STATION_QUEUE_POLL: NurseStationQueuePollConfig = {
  enabled: false,
  /** 联调暂用 5s；验收后改回 15_000 */
  intervalMs: 5_000,
};

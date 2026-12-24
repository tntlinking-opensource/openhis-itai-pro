/** 批量取消已执行医嘱计划点 */

export interface CancelNurseStationOrderExecutionsRequest {
  /** 左侧已选就诊主键 */
  encounterIds: string[];
  /** 已执行 Tab 勾选槽位对应的净剩 COMPLETED procedureId（单批 1～50；页面超限自动拆批） */
  procedureIds: string[];
  /** 取消原因（后端必填；前端使用默认文案，不弹窗收集） */
  statusReasonText: string;
  /**
   * 手术/麻醉工作站：按手麻科室可见，不依赖护士病区岗。
   * 未传时后端按护士管辖病区校验，手术站取消会误报「请选择已执行且未取消的计划点」。
   */
  surgeryAnesthWorkstationScope?: boolean;
}

export interface CancelNurseStationOrderExecutionsResponse {
  success?: boolean;
  cancelledProcedureIds?: string[];
  rebuiltSummaryNos?: string[];
  message?: string;
}

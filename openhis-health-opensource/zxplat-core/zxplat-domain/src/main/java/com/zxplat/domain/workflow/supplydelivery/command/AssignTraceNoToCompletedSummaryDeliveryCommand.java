/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.workflow.supplydelivery.command;

import com.zxplat.domain.share.command.BatchCommand;
import lombok.Getter;
import lombok.Setter;

/**
 * 已发药汇总单补扫追溯码命令（**AS-IP-PHA-002 · IF-IPS-07**）。
 *
 * <p>仅 UPDATE 已 {@code COMPLETED} 的汇总 {@code SupplyDelivery.trace_no}（空→有）；
 * 不回退状态、不重发 {@code SupplyDeliveryCompletedEvent}。</p>
 */
@Getter
@Setter
public class AssignTraceNoToCompletedSummaryDeliveryCommand
    extends BatchCommand<AssignTraceNoToCompletedSummaryDeliveryCommand.Item> {

    /** 操作人标识（审计）。 */
    private Long operatorId;

    /**
     * 补扫子命令：按供应请求行定位发放记录。
     */
    @Getter
    @Setter
    public static class Item {

        /** 供应请求行主键 {@code request_id}（与 IF-IPS-02 合并行 {@code supplyRequestId} 一致）。 */
        private Long supplyRequestId;

        /** 逗号分隔追溯码串；空白表示本行跳过不写。 */
        private String traceNo;
    }
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.chargeitem.command;

import com.zxplat.domain.share.command.BatchCommand;
import lombok.Getter;
import lombok.Setter;

/**
 * 按服务申请锚点补写 {@code procedure_id}（不改收费状态）。
 *
 * <p>门诊医技执行：收费早于执行，账单仅有 {@code service_table+service_id}；
 * 执行落库后把本趟 COMPLETED 的 procedure 挂到仍空的收费行，供工作量按 procedure 对账。</p>
 */
@Getter
@Setter
public class AttachProcedureIdByServiceAnchorsCommand
    extends BatchCommand<AttachProcedureIdByServiceAnchorsCommand.Item> {

    /**
     * 单条挂接项。
     */
    @Getter
    @Setter
    public static class Item {
        /** 服务来源表（如 {@code wkf_service_request}）。 */
        private String serviceTable;
        /** 服务申请主键。 */
        private Long serviceId;
        /** 本趟执行记录主键。 */
        private Long procedureId;
    }
}

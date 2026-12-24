/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.orderexecute.response;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 批量取消不执行响应（IF-IP-EXE-05）。
 *
 * <p>{@code cancelledSkippedProcedureIds} 为成功对冲的原 STOPPED 主键；失败整批回滚。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "批量取消不执行响应")
public class CancelSkippedNurseStationOrderSlotsResponse {

    /** 成功对冲的原 STOPPED 执行记录主键列表。 */
    @Schema(description = "成功对冲的原 STOPPED 执行记录主键列表")
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> cancelledSkippedProcedureIds;

    /** 成功处理的槽位数。 */
    @Schema(description = "成功处理的槽位数")
    private Integer processedCount;
}

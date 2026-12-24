/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.orderexecute.request;

import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.zxplat.application.inpatient.nursestation.orderexecute.dto.NurseStationOrderExecuteWriteSlotDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 批量执行医嘱计划点请求（IF-IP-EXE-02）。
 *
 * <p>每条 item 须含 orderId、orderType、planTime、accountId；{@code actualTime} 可空（空则服务端默认=planTime，
 * 仅写入 Procedure {@code recorded_time} 供展示；发药/账单逻辑时刻仍用 planTime，见 BR-IP-EXE-023/030）。
 * {@code bindItems} 为列表勾选的绑定项子集。服务端同事务处理，库存 Gate 仅药嘱，绑定耗材不参与 Gate/扣减。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "批量执行医嘱计划点请求", requiredProperties = {"items"})
public class ExecuteNurseStationOrdersRequest {

    /** 待执行槽位列表。 */
    @NotEmpty(message = "请勾选至少一条待执行槽位")
    @Valid
    @Schema(description = "待执行槽位列表", required = true)
    private List<NurseStationOrderExecuteWriteSlotDto> items;

    /**
     * 预留字段：写路径 Gate 不使用；列表 IF-IP-EXE-01 专用展示窗口上界。
     */
    @Schema(description = "预留；写路径不使用，仅列表查询用于展示窗口")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    /** 预留；写路径不使用，仅列表查询用于展示窗口。 */
    private LocalDateTime executionDeadline;

    /**
     * 巡回护士手术工作站执行：为 true 时允许执行手术本体。
     *
     * <p>普通护士站勿传；仅手术工作站委派写路径置 true。</p>
     */
    @Schema(description = "手术工作站执行：true=允许手术本体")
    private Boolean surgeryWorkstationExecute;
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.orderexecute.request;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 批量取消不执行请求（IF-IP-EXE-05）。
 *
 * <p>{@code procedureIds} 为不执行 Tab 勾选槽位对应的净 STOPPED 执行记录主键；同批禁止重复。
 * 成功后对该 STOPPED 追加 CANCEL 对冲并释放 occurrence 槽，槽位回到待执行（hedged pending）。</p>
 */
@Data
@Accessors(chain = true)
@Schema(
    description = "批量取消不执行请求",
    requiredProperties = {"encounterIds", "procedureIds", "statusReasonText"})
public class CancelSkippedNurseStationOrderSlotsRequest {

    /** 已选就诊主键列表。 */
    @NotEmpty(message = "请先选择患者")
    @Schema(description = "已选就诊主键列表", required = true)
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> encounterIds;

    /**
     * 不执行 Tab 勾选槽位的净 STOPPED procedureId（1～50，同批禁止重复，BR-IP-EXE-043）。
     */
    @NotEmpty(message = "请选择已登记不执行的计划点")
    @Schema(description = "净 STOPPED 执行记录主键列表", required = true)
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> procedureIds;

    /** 取消不执行原因（必填，写入 CANCEL 行 status_reason_text）。 */
    @NotBlank(message = "取消原因不能为空")
    @Schema(description = "取消不执行原因", required = true)
    private String statusReasonText;
}

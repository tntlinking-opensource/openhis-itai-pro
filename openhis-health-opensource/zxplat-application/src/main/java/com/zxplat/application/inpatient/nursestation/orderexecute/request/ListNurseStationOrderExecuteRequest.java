/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.orderexecute.request;

import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 医嘱执行列表查询请求（IF-IP-EXE-01）。
 *
 * <p>护士左侧多选患者后加载执行列表；{@code executionDeadline} 驱动长期频次展开上界，
 * {@code executeTab} 收窄当前 Tab 计划点，{@code therapyType} 可选收窄长临。</p>
 *
 * <p>打印中心日期区间/开嘱日过滤请走 {@link ListNurseStationOrderExecuteForPrintRequest}，
 * 勿向本契约追加打印专用字段。</p>
 */
@Data
@Accessors(chain = true)
@Schema(description = "医嘱执行列表查询请求", requiredProperties = {"encounterIds", "executeTab", "executionDeadline"})
public class ListNurseStationOrderExecuteRequest {

    /** 左侧多选就诊主键。 */
    @NotEmpty(message = "请选择至少一名患者")
    @Schema(description = "左侧多选就诊主键", required = true)
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> encounterIds;

    /** 执行 Tab：pending / executed / skipped / cancelled（BR-IP-EXE-010，必填）。 */
    @NotNull(message = "执行 Tab 不能为空")
    /** 执行 Tab：pending / executed / skipped / cancelled。 */
    @Schema(description = "执行 Tab：pending / executed / skipped / cancelled", required = true)
    private String executeTab;

    /** 长临筛选：all / long / temp。 */
    @Schema(description = "长临筛选：all / long / temp")
    private String therapyType;

    /** 截止时间（频次展开与 Tab 过滤上界，BR-IP-EXE-004/010）。 */
    @NotNull(message = "截止时间不能为空")
    /** 截止时间。 */
    @Schema(description = "截止时间", required = true)
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_TIME_PATTERN)
    private LocalDateTime executionDeadline;

    /** 中西药 Tab：west / tcm；默认 west。 */
    @Schema(description = "中西药 Tab：west / tcm；默认 west")
    private String medicineCategoryTab;

    /**
     * 麻醉申请范围（BR-IP-NUR-004-ANES-001）：true=仅麻醉申请（方号 AA 前缀）；
     * false/空=排除麻醉申请（普通护士默认）。无类目 25 / 同单号池兼容。
     */
    @Schema(description = "麻醉申请范围：true=仅麻醉申请；false/空=排除麻醉申请")
    private Boolean anesthesiaApplyOnly;

    /**
     * 手术申请范围（BR-IP-NUR-004-SUR-001 / BR-IP-SUR-WS-005）：true=仅手术本体（类目 24 / 挂靠 PD / 手术嘱托）；
     * false/空=排除手术本体（普通护士默认）。与麻醉申请分轨；执行仍走普通临嘱 EXE-02。
     * 术前嘱托不进（普通嘱托，无手术业务）。
     *
     * <p>true 时一并带出 ACTIVE 已签发手术本体；普通护士站装配清空 pending（只读），不可执行。</p>
     */
    @Schema(description = "手术申请范围：true=仅手术本体（含已签发 ACTIVE 只读）；false/空=排除")
    private Boolean surgeryApplyOnly;

    /**
     * 手术工作站执行列表：true=保留手术本体待执槽（可勾选执行）；并带出 ACTIVE 待校手术本体。
     *
     * <p>普通护士站勿传；仅手术工作站列表传 true。普通护士手术轨靠 {@code surgeryApplyOnly}
     * 带出 ACTIVE，但仍清空 pending（只读）。</p>
     */
    @Schema(description = "手术工作站列表：true=保留手术待执槽并含待校 ACTIVE")
    private Boolean surgeryWorkstationList;

    /**
     * 执行记录历史模式（医生站/病案「执行记录」只读弹窗）。
     *
     * <p>true：按 Procedure 事实行分桶（已被 CANCEL 对冲的 COMPLETED 仍进已执行），
     * 不做护士站净态折叠；false/空：护士站操作列表净态口径（默认）。</p>
     */
    @Schema(description = "执行记录历史模式：true=事实行（含对冲前 COMPLETED）；默认 false")
    private Boolean executionRecordHistory;
}

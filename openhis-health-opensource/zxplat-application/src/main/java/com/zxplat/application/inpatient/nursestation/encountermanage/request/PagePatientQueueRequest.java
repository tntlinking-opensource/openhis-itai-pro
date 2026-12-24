/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.encountermanage.request;

import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.zxplat.application.shared.pagination.PageQueryBinder.AbstractHealthPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDate;

/**
 * 在院患者列表分页查询请求（IF-IP-NUR-02）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@Schema(description = "在院患者列表分页查询请求", requiredProperties = {"pageNo", "pageSize"})
public class PagePatientQueueRequest extends AbstractHealthPageRequest {

    @Schema(description = "病区位置主键")
    @JsonSerialize(using = ToStringSerializer.class)
    /** 病区位置主键。 */
    private Long wardId;

    /** 病房位置主键。 */
    @Schema(description = "病房位置主键")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long houseId;

    /**
     * 任务筛选 code：pending-audit / pending-execute / processed。
     *
     * <p>仍做白名单 Gate；<strong>不再</strong>触发服务端全员预扫收窄（与「全部」同本页计校/执）。
     * 传 pending-execute/processed 时与 {@link #includePendingExecuteCount} 一样会对本页展待执行槽；
     * BR-IP-NUR-007 列表收窄由护士站侧栏拉齐后本地过滤。</p>
     */
    @Schema(description = "任务筛选：pending-audit / pending-execute / processed（不再服务端全员预收窄）")
    private String nurseStationTaskFilter;

    /**
     * 列表状态筛选（已废止，忽略）。
     *
     * <p>空=默认在院；历史 {@code SETTLED_DISCHARGED} 已迁出，服务端非空拒绝。</p>
     */
    @Schema(description = "列表状态筛选（已废止，请勿传）")
    /** 列表状态筛选（已废止）。 */
    private String nurseStationStatusFilter;

    /** 待执行计数自然日。 */
    @Schema(description = "待执行计数自然日")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = GeneralSharedConstants.DATE_DISPLAY_PATTERN)
    private LocalDate nurseStationExecutionDate;

    /**
     * 是否强制计算待执行计数（「全部任务」默认不算展槽；页签气泡/国基静默轮询可传 true）。
     */
    @Schema(description = "是否强制计算待执行计数；true 时即使任务筛选为空也展开执计数")
    private Boolean includePendingExecuteCount;
}

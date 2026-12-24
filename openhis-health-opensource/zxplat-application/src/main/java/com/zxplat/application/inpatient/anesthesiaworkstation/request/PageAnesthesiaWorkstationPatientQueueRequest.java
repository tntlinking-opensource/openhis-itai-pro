/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.anesthesiaworkstation.request;

import com.zxplat.domain.share.constants.SurgeryAnesthWorkstationStayScope;
import com.zxplat.framework.core.application.paging.AbstractHealthPageRequest;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.util.List;

/**
 * 麻醉工作站患者队列分页请求。
 *
 * <p>手麻科室勾选类比护士站病区；默认仅有巡回已校手术；
 * {@code includeAllPatients=true} 时看勾选科室下全部在科患者（手术仍只读门槛在右侧业务）。
 * {@code stayScope} 对齐护士站「在科」默认，并可像预交金一样切换查离院。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Accessors(chain = true)
@Schema(description = "麻醉工作站患者队列分页请求", requiredProperties = {"pageNo", "pageSize"})
public class PageAnesthesiaWorkstationPatientQueueRequest extends AbstractHealthPageRequest {

    /**
     * 勾选手麻科室主键；空=人员配置的手麻科室全部。
     */
    @Schema(description = "勾选手麻科室主键；空=管辖内全部")
    private List<Long> organizationIds;

    /**
     * 为 true 时不过滤「有已校手术」；默认 false=仅巡回已校对手术的患者。
     */
    @Schema(description = "true=手麻科室下全部患者；默认仅有已校手术")
    private Boolean includeAllPatients;

    /**
     * 在院范围：{@link SurgeryAnesthWorkstationStayScope#IN_HOSPITAL}（默认在科，不含待入科）/
     * {@link SurgeryAnesthWorkstationStayScope#NOT_IN_HOSPITAL}（已离院）/
     * {@link SurgeryAnesthWorkstationStayScope#ALL}。
     */
    @Schema(description = "在院范围：IN_HOSPITAL（默认在科）/ NOT_IN_HOSPITAL（已离院）/ ALL")
    private String stayScope;
}

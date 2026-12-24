/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.administration.encounter.queries;

import java.time.LocalDateTime;
import java.util.List;

import com.zxplat.domain.share.constants.OutpatientRegistrationReportConstants;
import com.zxplat.domain.share.query.AbstractPageQuery;

import lombok.Getter;
import lombok.Setter;

/**
 * 门诊日志报表明细分页筛选（AS-RPT-016；DM-ADM-002 §6.2.39）。
 *
 * <p>接诊医生等跨聚合收窄由应用层预写 {@link #resolvedEncounterIds}；空列表拒查。</p>
 */
@Getter
@Setter
public class OutpatientLogReportPageQuery extends AbstractPageQuery {

    private static final long serialVersionUID = 1L;

    /** 业务日起（含）；语义 coalesce(startTime, createdAt)。 */
    private LocalDateTime businessTimeFrom;

    /** 业务日止（含）。 */
    private LocalDateTime businessTimeTo;

    /** 挂号/就诊科室（{@code organization_id}）。 */
    private Long organizationId;

    /**
     * 患者姓名关键字（姓名/拼音/五笔模糊）；空不收窄。
     */
    private String patientNameKeyword;

    /**
     * 身份证号模糊关键字；空不收窄。
     */
    private String idCardLike;

    /**
     * 初复诊码（{@code EncounterConstants.FIRST_ENUM_*}）；空不收窄。
     */
    private String firstEnum;

    /**
     * 就诊主键收窄（接诊医生筛等）；非 null 时 IN；空列表拒查。
     */
    private List<Long> resolvedEncounterIds;

    /**
     * 分页大小：缺省与挂号明细报表同口径上下界。
     *
     * @return 受上下界约束的页大小
     */
    @Override
    public int getBoundedPageSize() {
        Integer pageSizeValue = getPageSize();
        if (pageSizeValue == null || pageSizeValue < 1) {
            return OutpatientRegistrationReportConstants.DEFAULT_PAGE_SIZE;
        }
        if (pageSizeValue > OutpatientRegistrationReportConstants.MAX_PAGE_SIZE) {
            return OutpatientRegistrationReportConstants.MAX_PAGE_SIZE;
        }
        return pageSizeValue;
    }
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.clinical.allergyintolerance.queries;

import com.zxplat.domain.share.constants.SkinTestRecordReportConstants;
import com.zxplat.domain.share.query.AbstractPageQuery;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 皮试记录报表明细分页入参（DM-CLN-001 §6.2.3；AS-RPT-017）。
 *
 * <p>关键字由应用层预解析为 {@link #resolvedPatientIds} / {@link #resolvedEncounterIds}；
 * 任一非 null 即进入关键字模式（两臂 OR）；两臂皆空列表则空页。</p>
 */
@Getter
@Setter
public class SkinTestRecordReportPageQuery extends AbstractPageQuery {

    private static final long serialVersionUID = 1L;

    /** 皮试开始时间窗起（含；锚 {@code recorded_date}）。 */
    private LocalDateTime dateFrom;

    /** 皮试开始时间窗止（含）。 */
    private LocalDateTime dateTo;

    /**
     * 就诊类别收窄：{@code AMB}/{@code IMP}；空或 {@link SkinTestRecordReportConstants#ENCOUNTER_SCOPE_ALL} 表示不限。
     * <p>走 Encounter.class EXISTS，禁止月窗预装巨型 encounter_id IN。</p>
     */
    private String resolvedEncounterClassCode;

    /**
     * 临床结果收窄：{@code active}/{@code inactive}；空或
     * {@link SkinTestRecordReportConstants#CLINICAL_STATUS_ALL} 表示不限。
     */
    private String clinicalStatusEnum;

    /**
     * 患者关键字预解析 patientId；{@code null}=不按患者臂过滤；空列表=该臂无命中。
     */
    private List<Long> resolvedPatientIds;

    /**
     * 门诊/住院号关键字预解析 encounterId；{@code null}=不按就诊臂过滤；空列表=该臂无命中。
     */
    private List<Long> resolvedEncounterIds;

    /**
     * 分页大小：缺省 {@link SkinTestRecordReportConstants#DEFAULT_PAGE_SIZE}，
     * 上限 {@link SkinTestRecordReportConstants#MAX_PAGE_SIZE}。
     *
     * @return 受上下界约束的页大小
     */
    @Override
    public int getBoundedPageSize() {
        Integer pageSizeValue = getPageSize();
        if (pageSizeValue == null || pageSizeValue < 1) {
            return SkinTestRecordReportConstants.DEFAULT_PAGE_SIZE;
        }
        if (pageSizeValue > SkinTestRecordReportConstants.MAX_PAGE_SIZE) {
            return SkinTestRecordReportConstants.MAX_PAGE_SIZE;
        }
        return pageSizeValue;
    }
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.financial.paymentreconciliation.queries;

import com.zxplat.domain.share.constants.SettlementRecordReportConstants;
import com.zxplat.domain.share.query.AbstractPageQuery;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 门住结算台账按就诊组分页入参（DM-FIN-002 §6.2.21；AS-RPT-018）。
 *
 * <p>关键字由应用层预解析为 {@link #resolvedPatientIds} / {@link #resolvedEncounterIds}；
 * 任一非 null 即进入关键字模式（两臂 OR）；两臂皆空列表则空页。</p>
 */
@Getter
@Setter
public class SettlementRecordLedgerPageQuery extends AbstractPageQuery {

    private static final long serialVersionUID = 1L;

    /** 结算时间窗起（含；锚 {@code bill_date}）。 */
    private LocalDateTime dateFrom;

    /** 结算时间窗止（含；实现侧按秒闭区间）。 */
    private LocalDateTime dateTo;

    /**
     * 报表范围：{@link SettlementRecordReportConstants#REPORT_SCOPE_AMB} 或
     * {@link SettlementRecordReportConstants#REPORT_SCOPE_IMP}。
     */
    private String reportScope;

    /**
     * 就诊科室收窄；{@code null}/空=不限（EXISTS Encounter.organizationId IN）。
     */
    private List<Long> organizationIds;

    /**
     * 医生收窄；空=不限。
     *
     * <p>与展示列同锚：就诊参与者（门诊接诊/挂号；住院主治/接诊/挂号）∪ {@code payment.practitioner_id} 回落。</p>
     */
    private Long practitionerId;

    /**
     * 患者关键字预解析 patientId；{@code null}=不按患者臂过滤；空列表=该臂无命中。
     */
    private List<Long> resolvedPatientIds;

    /**
     * 门诊/住院号关键字预解析 encounterId；{@code null}=不按就诊臂过滤；空列表=该臂无命中。
     */
    private List<Long> resolvedEncounterIds;

    /**
     * 费用性质预解析合同 bus_no；{@code null}=不收窄；空列表且未开空白合同号=无命中空页。
     *
     * <p>与关键字独立，AND 叠加到 {@code payment.contract_no}。</p>
     */
    private List<String> contractNosFilter;

    /**
     * 自费筛选时是否同时命中空 {@code contract_no}（无合同号按自费）。
     *
     * <p>仅与 {@link #contractNosFilter} 联用；非自费筛选保持 {@code null}/false。</p>
     */
    private Boolean includeBlankContractNo;

    /**
     * 职工/居民预解析就诊主键；{@code null}=不收窄；空列表=无命中空页。
     *
     * <p>与关键字独立，AND 叠加到 {@code payment.encounter_id}。</p>
     */
    private List<Long> insutypeEncounterIdsFilter;

    /**
     * 分页大小：缺省 {@link SettlementRecordReportConstants#DEFAULT_PAGE_SIZE}，
     * 上限 {@link SettlementRecordReportConstants#MAX_PAGE_SIZE}。
     *
     * @return 受上下界约束的页大小
     */
    @Override
    public int getBoundedPageSize() {
        Integer pageSizeValue = getPageSize();
        // 缺省或非法页大小 → 默认页
        if (pageSizeValue == null || pageSizeValue < 1) {
            return SettlementRecordReportConstants.DEFAULT_PAGE_SIZE;
        }
        // 超过上限 → 压到最大页
        if (pageSizeValue > SettlementRecordReportConstants.MAX_PAGE_SIZE) {
            return SettlementRecordReportConstants.MAX_PAGE_SIZE;
        }
        return pageSizeValue;
    }
}

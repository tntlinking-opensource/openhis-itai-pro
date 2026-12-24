/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.integration.insurance.settlement;

import com.zxplat.plugin.chs.domain.settlement.entity.YbSettlementFundDetail;
import com.zxplat.plugin.chs.domain.settlement.entity.YbSettlementRecord;
import com.zxplat.plugin.chs.domain.settlement.queries.InsuranceFeeDetailAmountSummary;
import com.zxplat.plugin.chs.domain.settlement.queries.InsuranceFeeDetailPageCriteria;
import com.zxplat.plugin.chs.domain.settlement.service.YbSettlementRecordQueryService;
import com.zxplat.domain.share.constants.InsuranceFeeDetailReportConstants;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.InsuranceSettlementRecordLookupExtension;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.ExtensionIn.InsuranceSettlementFeeDetailQueryExtensionIn;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.ExtensionOut.InsuranceSettlementEncounterSummaryExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.ExtensionOut.InsuranceSettlementFeeDetailLineExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.ExtensionOut.InsuranceSettlementFeeDetailPageExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.ExtensionOut.InsuranceSettlementFeeDetailSummaryExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.ExtensionOut.InsuranceSettlementFundDetailLineExtensionOut;
import com.zxplat.domain.infrastructure.integration.insurance.settlement.ExtensionOut.InsuranceSettlementFundLookupExtensionOut;
import com.zxplat.framework.core.application.util.StringUtils;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 吉林医保结算回执 lookup SPI 实现（日结 insutype、博思基金分项）。
 *
 * <p><b>SPI 接口</b>：{@link InsuranceSettlementRecordLookupExtension}</p>
 * <p><b>Bridge 委托</b>：{@link YbSettlementRecordQueryService}</p>
 */
@Component
@Primary
@RequiredArgsConstructor
@ConditionalOnBean(YbSettlementRecordQueryService.class)
@ConditionalOnProperty(name = "zxplat.modules.chs.enabled", havingValue = "true", matchIfMissing = true)
public class InsuranceSettlementRecordLookupExtensionImpl implements InsuranceSettlementRecordLookupExtension {

    private final YbSettlementRecordQueryService settlementRecordQueryService;

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public Map<Long, String> mapInsutypeBySettlementRecordIds(Collection<Long> settlementRecordIds) {
        if (settlementRecordIds == null || settlementRecordIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        if (tenantId == null) {
            return Collections.emptyMap();
        }
        return settlementRecordQueryService.mapInsutypeByIds(settlementRecordIds, tenantId);
    }

    @Override
    public Map<Long, String> mapInsutypeByPaymentIds(Collection<Long> paymentIds) {
        if (paymentIds == null || paymentIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        if (tenantId == null) {
            return Collections.emptyMap();
        }
        return settlementRecordQueryService.mapInsutypeByPaymentIds(paymentIds, tenantId);
    }

    @Override
    public Map<Long, BigDecimal> mapRetailUploadDiffBySettlementRecordIds(
        Collection<Long> settlementRecordIds) {
        if (settlementRecordIds == null || settlementRecordIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        if (tenantId == null) {
            return Collections.emptyMap();
        }
        return settlementRecordQueryService.mapRetailUploadDiffByIds(settlementRecordIds, tenantId);
    }

    @Override
    public Map<Long, BigDecimal> mapRetailUploadDiffByPaymentIds(Collection<Long> paymentIds) {
        if (paymentIds == null || paymentIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        if (tenantId == null) {
            return Collections.emptyMap();
        }
        return settlementRecordQueryService.mapRetailUploadDiffByPaymentIds(paymentIds, tenantId);
    }

    @Override
    public Optional<InsuranceSettlementFundLookupExtensionOut> findFundByPaymentId(Long paymentId) {
        return findFundByPaymentId(paymentId, TenantUtils.getCurrentTenantId());
    }

    /**
     * 按支付单 + 显式租户取基金分项；租户优先用入参，避免异步开票线程 TenantUtils 为空误走全自费。
     *
     * @param paymentId 支付单主键
     * @param tenantId  票据租户；可空（再回落 TenantUtils）
     * @return 已确认结算基金分项
     */
    @Override
    public Optional<InsuranceSettlementFundLookupExtensionOut> findFundByPaymentId(
            Long paymentId, Long tenantId) {
        if (paymentId == null) {
            return Optional.empty();
        }
        Long resolvedTenantId = tenantId;
        // 入参租户优先；空则回落线程租户（HTTP 入队场景）
        if (resolvedTenantId == null) {
            resolvedTenantId = TenantUtils.getCurrentTenantId();
        }
        if (resolvedTenantId == null) {
            return Optional.empty();
        }
        Long tenantForDetails = resolvedTenantId;
        return settlementRecordQueryService.findFirstConfirmedByPaymentId(paymentId, resolvedTenantId)
            .map(row -> this.toFundOut(row, tenantForDetails));
    }

    /**
     * 结算回执 → 博思基金分项出参（字段一一搬运）。
     *
     * @param row      CONFIRMED 回执
     * @param tenantId 租户 ID，用于读取 setldetail
     * @return 基金分项
     */
    private InsuranceSettlementFundLookupExtensionOut toFundOut(YbSettlementRecord row, Long tenantId) {
        InsuranceSettlementFundLookupExtensionOut out = new InsuranceSettlementFundLookupExtensionOut()
            .setSettlementRecordId(row.getId())
            .setPaymentId(row.getPaymentId())
            .setContractId(row.getContractId())
            .setAccountId(row.getAccountId())
            .setPsnNo(row.getPsnNo())
            .setPsnName(row.getPsnName())
            .setInsutype(row.getInsutype())
            .setMedType(row.getMedType())
            .setPsnType(row.getPsnType())
            .setClrOptins(row.getClrOptins())
            .setSetlTime(row.getSetlTime())
            .setStatus(row.getStatus())
            .setMedfeeSumamt(row.getMedfeeSumamt())
            .setFulamtOwnpayAmt(row.getFulamtOwnpayAmt())
            .setOverlmtSelfpay(row.getOverlmtSelfpay())
            .setPreselfpayAmt(row.getPreselfpayAmt())
            .setInscpScpAmt(row.getInscpScpAmt())
            .setActPayDedc(row.getActPayDedc())
            .setHifpPay(row.getHifpPay())
            .setPoolPropSelfpay(row.getPoolPropSelfpay())
            .setCvlservPay(row.getCvlservPay())
            .setHifesPay(row.getHifesPay())
            .setHifmiPay(row.getHifmiPay())
            .setHifobPay(row.getHifobPay())
            .setMafPay(row.getMafPay())
            .setHifdmPay(row.getHifdmPay())
            .setOthPay(row.getOthPay())
            .setFundPaySumamt(row.getFundPaySumamt())
            .setPsnPartAmt(row.getPsnPartAmt())
            .setAcctPay(row.getAcctPay())
            .setPsnCashPay(row.getPsnCashPay())
            .setHospPartAmt(row.getHospPartAmt())
            .setAcctMulaidPay(row.getAcctMulaidPay())
            .setBalc(row.getBalc());
        out.setFundDetails(this.toFundDetailLines(row.getId(), tenantId));
        return out;
    }

    /**
     * setldetail 行转为中性分项（跳过空金额行）。
     *
     * @param settlementRecordId 结算回执主键
     * @param tenantId           租户 ID
     * @return 基金分项；无明细时空列表
     */
    private List<InsuranceSettlementFundDetailLineExtensionOut> toFundDetailLines(
            Long settlementRecordId, Long tenantId) {
        List<YbSettlementFundDetail> rows =
            settlementRecordQueryService.listFundDetails(settlementRecordId, tenantId);
        List<InsuranceSettlementFundDetailLineExtensionOut> lines = new ArrayList<>();
        for (YbSettlementFundDetail row : rows) {
            if (row == null || row.getFundPayamt() == null) {
                continue;
            }
            if (row.getFundPayamt().compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }
            InsuranceSettlementFundDetailLineExtensionOut line =
                new InsuranceSettlementFundDetailLineExtensionOut();
            line.setFundPayType(row.getFundPayType());
            line.setFundPayTypeName(row.getFundPayTypeName());
            line.setFundPayamt(row.getFundPayamt());
            lines.add(line);
        }
        return lines;
    }

    /**
     * 费用明细 PATIENT 汇总：按就诊批量聚合 CONFIRMED 结算摘要。
     *
     * @param encounterIds 就诊主键集合
     * @return encounterId → 摘要；未命中不包含该 key
     */
    @Override
    public Map<Long, InsuranceSettlementEncounterSummaryExtensionOut>
        mapConfirmedSettlementSummaryByEncounterIds(Collection<Long> encounterIds) {
        if (encounterIds == null || encounterIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        if (tenantId == null) {
            return Collections.emptyMap();
        }
        List<YbSettlementRecord> rows =
            this.settlementRecordQueryService.listConfirmedByEncounterIds(encounterIds, tenantId);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, InsuranceSettlementEncounterSummaryExtensionOut> out = new HashMap<>();
        Map<Long, LocalDateTime> latestAnchorByEncounterId = new HashMap<>();
        for (YbSettlementRecord row : rows) {
            // 跳过无就诊锚点的脏回执
            if (row == null || row.getEncounterId() == null) {
                continue;
            }
            Long encounterId = row.getEncounterId();
            InsuranceSettlementEncounterSummaryExtensionOut summary = out.get(encounterId);
            // 首笔：建摘要并初始化四列为 0
            if (summary == null) {
                summary = new InsuranceSettlementEncounterSummaryExtensionOut();
                summary.setEncounterId(encounterId);
                summary.setMedfeeSumamt(BigDecimal.ZERO);
                summary.setFundPaySumamt(BigDecimal.ZERO);
                summary.setAcctPay(BigDecimal.ZERO);
                summary.setPsnCashPay(BigDecimal.ZERO);
                out.put(encounterId, summary);
            }
            summary.setMedfeeSumamt(this.addNullable(summary.getMedfeeSumamt(), row.getMedfeeSumamt()));
            summary.setFundPaySumamt(this.addNullable(summary.getFundPaySumamt(), row.getFundPaySumamt()));
            summary.setAcctPay(this.addNullable(summary.getAcctPay(), row.getAcctPay()));
            summary.setPsnCashPay(this.addNullable(summary.getPsnCashPay(), row.getPsnCashPay()));
            LocalDateTime anchor = row.getSetlTime();
            // 空 setl_time 回落 created_at，与医保费用明细展示口径一致
            if (anchor == null) {
                anchor = row.getCreatedAt();
            }
            LocalDateTime previous = latestAnchorByEncounterId.get(encounterId);
            boolean newer = previous == null;
            if (!newer && anchor != null && previous != null && anchor.isAfter(previous)) {
                newer = true;
            }
            // 最新一笔回写结算时间/合同/险种，供费用类别与职工居民解析
            if (newer) {
                latestAnchorByEncounterId.put(encounterId, anchor);
                summary.setSetlTime(anchor);
                summary.setContractId(row.getContractId());
                if (StringUtils.isNotEmpty(row.getInsutype())) {
                    summary.setInsutype(row.getInsutype().trim());
                } else {
                    summary.setInsutype(null);
                }
            }
        }
        return out;
    }

    /**
     * 可空金额相加（null 当 0）。
     *
     * @param left  左加数
     * @param right 右加数
     * @return 和
     */
    private BigDecimal addNullable(BigDecimal left, BigDecimal right) {
        BigDecimal safeLeft = left;
        if (safeLeft == null) {
            safeLeft = BigDecimal.ZERO;
        }
        BigDecimal safeRight = right;
        if (safeRight == null) {
            safeRight = BigDecimal.ZERO;
        }
        return safeLeft.add(safeRight);
    }

    /**
     * 医保费用明细：委托领域 CONFIRMED 净行 DB 分页。
     *
     * @param query SPI 筛选入参
     * @return 分页出参
     */
    @Override
    public InsuranceSettlementFeeDetailPageExtensionOut pageConfirmedFeeDetailLines(
            InsuranceSettlementFeeDetailQueryExtensionIn query) {
        InsuranceFeeDetailPageCriteria criteria = this.toFeeDetailCriteria(query);
        Page<YbSettlementRecord> page =
            this.settlementRecordQueryService.pageConfirmedInsuranceFeeDetail(criteria);
        InsuranceSettlementFeeDetailPageExtensionOut out =
            new InsuranceSettlementFeeDetailPageExtensionOut();
        out.setTotalCount(page.getTotalElements());
        out.setPageNo(page.getNumber() + 1);
        out.setPageSize(page.getSize());
        List<InsuranceSettlementFeeDetailLineExtensionOut> lines = new ArrayList<>();
        for (YbSettlementRecord row : page.getContent()) {
            // 跳过空实体，避免脏页污染
            if (row == null) {
                continue;
            }
            lines.add(this.toFeeDetailLineOut(row));
        }
        out.setContent(lines);
        return out;
    }

    /**
     * 医保费用明细：委托领域 SQL SUM 四列合计。
     *
     * @param query SPI 筛选入参（分页字段忽略）
     * @return 合计出参
     */
    @Override
    public InsuranceSettlementFeeDetailSummaryExtensionOut summarizeConfirmedFeeDetailAmounts(
            InsuranceSettlementFeeDetailQueryExtensionIn query) {
        InsuranceFeeDetailPageCriteria criteria = this.toFeeDetailCriteria(query);
        InsuranceFeeDetailAmountSummary summary =
            this.settlementRecordQueryService.summarizeConfirmedInsuranceFeeDetail(criteria);
        InsuranceSettlementFeeDetailSummaryExtensionOut out =
            new InsuranceSettlementFeeDetailSummaryExtensionOut();
        if (summary == null) {
            out.setLineCount(0L);
            out.setMedfeeSumamtTotal(BigDecimal.ZERO);
            out.setFundPaySumamtTotal(BigDecimal.ZERO);
            out.setAcctPayTotal(BigDecimal.ZERO);
            out.setPsnCashPayTotal(BigDecimal.ZERO);
            return out;
        }
        out.setLineCount(summary.getLineCount());
        out.setMedfeeSumamtTotal(summary.getMedfeeSumamtTotal());
        out.setFundPaySumamtTotal(summary.getFundPaySumamtTotal());
        out.setAcctPayTotal(summary.getAcctPayTotal());
        out.setPsnCashPayTotal(summary.getPsnCashPayTotal());
        return out;
    }

    /**
     * 医保费用明细：委托领域投影同筛选支付单主键（去重）。
     *
     * @param query SPI 筛选入参（分页字段忽略）
     * @return 支付单主键列表
     */
    @Override
    public List<Long> listConfirmedFeeDetailPaymentIds(
            InsuranceSettlementFeeDetailQueryExtensionIn query) {
        InsuranceFeeDetailPageCriteria criteria = this.toFeeDetailCriteria(query);
        List<Long> paymentIds =
            this.settlementRecordQueryService.listConfirmedInsuranceFeeDetailPaymentIds(criteria);
        if (paymentIds == null || paymentIds.isEmpty()) {
            return new ArrayList<>();
        }
        return paymentIds;
    }

    /**
     * SPI 入参 → 领域 Criteria；租户优先入参，空则 TenantUtils。
     *
     * @param query SPI 入参；可空
     * @return 领域筛选（字段可空由 QS Gate）
     */
    private InsuranceFeeDetailPageCriteria toFeeDetailCriteria(
            InsuranceSettlementFeeDetailQueryExtensionIn query) {
        InsuranceFeeDetailPageCriteria criteria = new InsuranceFeeDetailPageCriteria();
        if (query == null) {
            return criteria;
        }
        Long tenantId = query.getTenantId();
        // 入参租户优先；空则回落线程租户
        if (tenantId == null) {
            tenantId = TenantUtils.getCurrentTenantId();
        }
        criteria.setTenantId(tenantId);
        criteria.setEncounterClass(query.getEncounterClass());
        criteria.setSetlTimeFromInclusive(query.getSetlTimeFromInclusive());
        criteria.setSetlTimeToExclusive(query.getSetlTimeToExclusive());
        criteria.setWorkInjuryOnly(query.getWorkInjuryOnly());
        criteria.setWorkInjurySettleMode(InsuranceFeeDetailReportConstants.SETTLE_MODE_WORK_INJURY);
        criteria.setContractIds(query.getContractIds());
        criteria.setInsutypes(query.getInsutypes());
        criteria.setEmptyEncounterScope(query.getEmptyEncounterScope());
        criteria.setEncounterIds(query.getEncounterIds());
        criteria.setSetlIdKeyword(query.getSetlIdKeyword());
        criteria.setMdtrtIdKeyword(query.getMdtrtIdKeyword());
        criteria.setPatientNameKeyword(query.getPatientNameKeyword());
        criteria.setPageNo(query.getPageNo());
        criteria.setPageSize(query.getPageSize());
        return criteria;
    }

    /**
     * 结算回执实体 → SPI 明细行（busNo 由应用层 Encounter enrich）。
     *
     * @param row 未删除 CONFIRMED 回执
     * @return 行出参
     */
    private InsuranceSettlementFeeDetailLineExtensionOut toFeeDetailLineOut(YbSettlementRecord row) {
        InsuranceSettlementFeeDetailLineExtensionOut out =
            new InsuranceSettlementFeeDetailLineExtensionOut();
        out.setSettlementRecordId(row.getId());
        out.setEncounterId(row.getEncounterId());
        out.setPaymentId(row.getPaymentId());
        out.setPatientName(row.getPsnName());
        out.setSetlId(row.getSetlId());
        out.setMdtrtId(row.getMdtrtId());
        // 展示用结算时间：空 setl_time 回落 created_at，与筛选窗口径一致
        if (row.getSetlTime() != null) {
            out.setSetlTime(row.getSetlTime());
        } else {
            out.setSetlTime(row.getCreatedAt());
        }
        out.setMedfeeSumamt(row.getMedfeeSumamt());
        out.setFundPaySumamt(row.getFundPaySumamt());
        out.setAcctPay(row.getAcctPay());
        out.setPsnCashPay(row.getPsnCashPay());
        return out;
    }
}

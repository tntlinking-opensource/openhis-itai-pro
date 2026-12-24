/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.costdetail.mapper;

import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationCostDetailLineDto;
import com.zxplat.application.inpatient.nursestation.costdetail.dto.NurseStationCostDetailPresentationOptionDto;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationCostDetailTotalsDto;
import com.zxplat.application.inpatient.nursestation.costdetail.dto.NurseStationCostSummaryLineDto;
import com.zxplat.application.inpatient.nursestation.costdetail.request.QueryNurseStationInpatientCostDetailRequest;
import com.zxplat.application.inpatient.nursestation.costdetail.response.LoadNurseStationCostDetailPageInitResponse;
import com.zxplat.application.inpatient.nursestation.costdetail.response.QueryNurseStationInpatientCostDetailResponse;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.query.InpatientNurseStationCostDetailChargeRow;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.support.NurseStationCostDetailReadAssembler;
import com.zxplat.domain.administration.encounter.queries.InpatientEncounterPageQuery;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.framework.core.application.dto.OptionDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * {@link NurseStationCostDetailMapper} 实现：字段搬运与初始化常量下发，无跨域编排。
 */
@Component
@RequiredArgsConstructor
public class NurseStationCostDetailMapperImpl implements NurseStationCostDetailMapper {

    private final NurseStationCostDetailReadAssembler nurseStationCostDetailReadAssembler;

    /**
     * 组装费用明细页初始化响应（IF-IP-CDT-01）。
     *
     * @param today 服务端当日
     * @return 默认日期区间与展示选项
     */
    @Override
    public LoadNurseStationCostDetailPageInitResponse buildPageInitResponse(LocalDate today) {
        LoadNurseStationCostDetailPageInitResponse response = new LoadNurseStationCostDetailPageInitResponse();
        // 默认查询区间为服务端当日闭区间（BR-IP-CDT-002）
        response.setDateFrom(today);
        response.setDateTo(today);
        List<NurseStationCostDetailPresentationOptionDto> options = new ArrayList<>();
        NurseStationCostDetailPresentationOptionDto detailOption = new NurseStationCostDetailPresentationOptionDto();
        detailOption.setCode(InpatientNurseStationConstants.COST_DETAIL_PRESENTATION_MODE_DETAIL);
        detailOption.setDisplay(InpatientNurseStationConstants.COST_DETAIL_PRESENTATION_MODE_DETAIL_DISPLAY);
        options.add(detailOption);
        NurseStationCostDetailPresentationOptionDto summaryOption = new NurseStationCostDetailPresentationOptionDto();
        summaryOption.setCode(InpatientNurseStationConstants.COST_DETAIL_PRESENTATION_MODE_SUMMARY);
        summaryOption.setDisplay(InpatientNurseStationConstants.COST_DETAIL_PRESENTATION_MODE_SUMMARY_DISPLAY);
        options.add(summaryOption);
        response.setPresentationOptions(options);
        List<String> blockOrder = new ArrayList<>();
        blockOrder.add(InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_MEDICATION);
        blockOrder.add(InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_SERVICE);
        blockOrder.add(InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_DEVICE);
        response.setExpenseBlockOrder(blockOrder);
        response.setDefaultStatusEnum(InpatientNurseStationConstants.COST_DETAIL_STATUS_FILTER_PENDING_SETTLEMENT);
        List<NurseStationCostDetailPresentationOptionDto> statusOptions = new ArrayList<>();
        NurseStationCostDetailPresentationOptionDto pendingOption = new NurseStationCostDetailPresentationOptionDto();
        pendingOption.setCode(InpatientNurseStationConstants.COST_DETAIL_STATUS_FILTER_PENDING_SETTLEMENT);
        pendingOption.setDisplay(InpatientNurseStationConstants.COST_DETAIL_STATUS_FILTER_PENDING_SETTLEMENT_DISPLAY);
        statusOptions.add(pendingOption);
        NurseStationCostDetailPresentationOptionDto settledOption = new NurseStationCostDetailPresentationOptionDto();
        settledOption.setCode(InpatientNurseStationConstants.COST_DETAIL_STATUS_FILTER_SETTLED);
        settledOption.setDisplay(InpatientNurseStationConstants.COST_DETAIL_STATUS_FILTER_SETTLED_DISPLAY);
        statusOptions.add(settledOption);
        response.setStatusFilterOptions(statusOptions);
        return response;
    }

    /**
     * 查询请求 → 收费明细域查询命令（IF-IP-CDT-02 Pre）。
     *
     * @param request 查询请求；调用方保证非空
     * @return 域查询命令
     */
    @Override
    public ChargeItemQueryCommand toChargeItemQueryCommand(QueryNurseStationInpatientCostDetailRequest request) {
        ChargeItemQueryCommand command = new ChargeItemQueryCommand();
        command.setEncounterId(request.getEncounterId());
        command.setBusinessDateFrom(request.getDateFrom());
        command.setBusinessDateTo(request.getDateTo());
        List<String> statusEnumIn = new ArrayList<>();
        statusEnumIn.add(request.getStatusEnum().trim());
        command.setStatusEnumIn(statusEnumIn);
        return command;
    }

    /**
     * 护士站可见性查询入参（IF-IP-CDT-02 Gate）。
     *
     * @param encounterIds   目标就诊列表
     * @param managedWardIds 管理病区 id 列表
     * @return 住院信息读模型查询
     */
    @Override
    public InpatientEncounterPageQuery toInpatientEncounterPageQuery(List<Long> encounterIds, List<Long> managedWardIds) {
        InpatientEncounterPageQuery query = new InpatientEncounterPageQuery();
        query.setNurseStationQueue(Boolean.TRUE);
        if (encounterIds != null && !encounterIds.isEmpty()) {
            query.setEncounterIdsIn(encounterIds);
        }
        if (managedWardIds != null && !managedWardIds.isEmpty()) {
            query.setManagedWardIds(managedWardIds);
        }
        return query;
    }

    /**
     * 候选收费行 + 组套父行 → 产品读模型批量加载键（IF-IP-CDT-02 Pre）。
     *
     * @param rows       域查询候选行
     * @param parentById 父 ChargeItem 索引
     * @return 去重后的批量加载键
     */
    @Override
    public List<ProductDefinitionBatchLookup> toProductBatchLookups(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<Long, ChargeItem> parentById) {
        return nurseStationCostDetailReadAssembler.toProductBatchLookups(rows, parentById);
    }

    /**
     * 装配查询响应（IF-IP-CDT-02 Asm）。
     *
     * @param presentationMode          展示模式
     * @param detailLines               明细行；DETAIL 模式非空
     * @param summaryLines              汇总行；SUMMARY 模式非空
     * @param totals                    与行同口径合计块（含统计域过滤）
     * @param encounterTotals           住院就诊合计；非手麻统计场景传 null
     * @param categoryOptions           类型筛选项
     * @param mrSettlementTypeOptions   病案结算项筛选项
     * @return 查询响应
     */
    @Override
    public QueryNurseStationInpatientCostDetailResponse toQueryResponse(
        String presentationMode,
        List<NurseStationCostDetailLineDto> detailLines,
        List<NurseStationCostSummaryLineDto> summaryLines,
        NurseStationCostDetailTotalsDto totals,
        NurseStationCostDetailTotalsDto encounterTotals,
        List<OptionDto> categoryOptions,
        List<OptionDto> mrSettlementTypeOptions) {
        QueryNurseStationInpatientCostDetailResponse response = new QueryNurseStationInpatientCostDetailResponse();
        response.setPresentationMode(presentationMode);
        if (detailLines != null) {
            response.setDetailLines(detailLines);
        } else {
            response.setDetailLines(new ArrayList<>());
        }
        if (summaryLines != null) {
            response.setSummaryLines(summaryLines);
        } else {
            response.setSummaryLines(new ArrayList<>());
        }
        response.setTotals(totals);
        // 手麻统计场景并列回填住院合计；护士站普通查询保持 null
        response.setEncounterTotals(encounterTotals);
        // 筛选项：本窗产品去重，避免术语空表导致下拉无项
        if (categoryOptions != null) {
            response.setCategoryOptions(categoryOptions);
        } else {
            response.setCategoryOptions(new ArrayList<>());
        }
        if (mrSettlementTypeOptions != null) {
            response.setMrSettlementTypeOptions(mrSettlementTypeOptions);
        } else {
            response.setMrSettlementTypeOptions(new ArrayList<>());
        }
        return response;
    }
}

/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.report.settlementrecord.support;

import com.zxplat.application.shared.financial.ContractExpenseNatureAssembler;
import com.zxplat.domain.administration.account.service.AccountQueryService;
import com.zxplat.domain.administration.encounter.service.EncounterQueryService;
import com.zxplat.domain.administration.patient.service.PatientQueryService;
import com.zxplat.domain.financial.contract.queries.model.ContractListItemQueryModel;
import com.zxplat.domain.financial.contract.service.ContractQueryService;
import com.zxplat.domain.financial.paymentreconciliation.queries.SettlementRecordLedgerPageQuery;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.SettlementRecordLedgerEncounterGroupQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.queries.model.SettlementRecordLedgerLineQueryModel;
import com.zxplat.domain.financial.paymentreconciliation.support.SettlementRecordLedgerCriteriaSupport;
import com.zxplat.domain.share.constants.InsuranceFeeDetailReportConstants;
import com.zxplat.domain.share.constants.SettlementRecordReportConstants;
import com.zxplat.domain.share.enums.ChargeTypeCategory;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.application.util.StringUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 门住结算记录报表筛选校验、关键字/费用性质/险种 scope 与工伤排除（AS-RPT-018）。
 */
@Component
@RequiredArgsConstructor
public class SettlementRecordReportQuerySupport {

    /** 患者关键字反查。 */
    private final PatientQueryService patientQueryService;

    /** 就诊业务号关键字反查。 */
    private final EncounterQueryService encounterQueryService;

    /** 职工/居民反查就诊。 */
    private final AccountQueryService accountQueryService;

    /** 合同主数据（省/市医保 bus_no）。 */
    private final ContractQueryService contractQueryService;

    /** 工伤合同判定 / 分类文案。 */
    private final ContractExpenseNatureAssembler contractExpenseNatureAssembler;

    /**
     * 校验报表范围白名单（BR-RPT-SSL-003）。
     *
     * @param reportScope 报表范围
     * @throws BusinessException EX-RPT-SSL-102
     */
    public void assertReportScope(String reportScope) {
        String scope = StringUtils.trimToNull(reportScope);
        // Gate：范围必填
        if (scope == null) {
            throw new BusinessException(
                SettlementRecordReportConstants.EX_RPT_SSL_102,
                "请选择有效查询条件");
        }
        // Gate：须为 AMB/IMP
        if (!SettlementRecordReportConstants.REPORT_SCOPE_AMB.equals(scope)
            && !SettlementRecordReportConstants.REPORT_SCOPE_IMP.equals(scope)) {
            throw new BusinessException(
                SettlementRecordReportConstants.EX_RPT_SSL_102,
                "请选择有效查询条件");
        }
    }

    /**
     * 校验结算时间闭区间（BR-RPT-SSL-001）。
     *
     * @param dateFrom 窗起
     * @param dateTo 窗止
     * @throws BusinessException EX-RPT-SSL-102
     */
    public void assertQueryWindow(LocalDateTime dateFrom, LocalDateTime dateTo) {
        // Gate：日期必填
        if (dateFrom == null || dateTo == null) {
            throw new BusinessException(
                SettlementRecordReportConstants.EX_RPT_SSL_102,
                "请选择有效查询条件");
        }
        // Gate：止不得早于起
        if (dateTo.isBefore(dateFrom)) {
            throw new BusinessException(
                SettlementRecordReportConstants.EX_RPT_SSL_102,
                "结束时间不能早于开始时间");
        }
    }

    /**
     * 校验分页窗口。
     *
     * @param pageNo 页码
     * @param pageSize 页大小
     * @throws BusinessException EX-RPT-SSL-102
     */
    public void assertPageWindow(Integer pageNo, Integer pageSize) {
        // Gate：页码须 ≥1
        if (pageNo == null || pageNo < 1) {
            throw new BusinessException(
                SettlementRecordReportConstants.EX_RPT_SSL_102,
                "页码不合法");
        }
        // Gate：页大小须在允许区间
        if (pageSize == null
            || pageSize < 1
            || pageSize > SettlementRecordReportConstants.MAX_PAGE_SIZE) {
            throw new BusinessException(
                SettlementRecordReportConstants.EX_RPT_SSL_102,
                "页大小不合法");
        }
    }

    /**
     * 关键字是否已解析但两臂皆无命中（应空页）。
     *
     * @param query 领域 Query
     * @return 是否空命中
     */
    public boolean isKeywordScopeEmptyHit(SettlementRecordLedgerPageQuery query) {
        return SettlementRecordLedgerCriteriaSupport.isKeywordScopeEmptyHit(query);
    }

    /**
     * 写入患者/就诊号关键字 scope。
     *
     * @param query 领域 Query
     * @param patientKeyword 关键字
     */
    public void preparePatientKeywordScopes(
        SettlementRecordLedgerPageQuery query,
        String patientKeyword) {
        String keyword = StringUtils.trimToNull(patientKeyword);
        // Pre：关键字空 → 不按 patient/encounter 臂收窄
        if (keyword == null) {
            query.setResolvedPatientIds(null);
            query.setResolvedEncounterIds(null);
            return;
        }
        List<Long> patientIds = this.patientQueryService.listPatientIdsByEncounterListKeyword(keyword);
        if (patientIds == null) {
            patientIds = new ArrayList<>();
        }
        query.setResolvedPatientIds(patientIds);
        List<Long> encounterIds = this.encounterQueryService.listEncounterIdsByBusNoKeyword(keyword);
        if (encounterIds == null) {
            encounterIds = new ArrayList<>();
        }
        query.setResolvedEncounterIds(encounterIds);
    }

    /**
     * 费用性质选项：自费 / 省医保 / 市医保。
     *
     * @return 费用性质选项
     */
    public List<OptionDto> buildContractCategoryOptions() {
        List<OptionDto> options = new ArrayList<>();
        OptionDto selfPay = new OptionDto();
        selfPay.setValue(SettlementRecordReportConstants.CONTRACT_CATEGORY_SELF);
        selfPay.setLabel("自费");
        options.add(selfPay);
        OptionDto provincial = new OptionDto();
        provincial.setValue(SettlementRecordReportConstants.CONTRACT_CATEGORY_PROVINCIAL);
        provincial.setLabel("省医保");
        options.add(provincial);
        OptionDto municipal = new OptionDto();
        municipal.setValue(SettlementRecordReportConstants.CONTRACT_CATEGORY_MUNICIPAL);
        municipal.setLabel("市医保");
        options.add(municipal);
        return options;
    }

    /**
     * 职工/居民选项。
     *
     * @return 人员类别选项
     */
    public List<OptionDto> buildInsutypeGroupOptions() {
        List<OptionDto> options = new ArrayList<>();
        OptionDto employee = new OptionDto();
        employee.setValue(InsuranceFeeDetailReportConstants.INSUTYPE_GROUP_EMPLOYEE);
        employee.setLabel("职工");
        options.add(employee);
        OptionDto resident = new OptionDto();
        resident.setValue(InsuranceFeeDetailReportConstants.INSUTYPE_GROUP_RESIDENT);
        resident.setLabel("居民");
        options.add(resident);
        return options;
    }

    /**
     * 写入费用性质（多选）→ contract_no 过滤；空筛选不收窄。
     *
     * @param query              领域 Query
     * @param contractCategories {@code SELF_CHARGE}/{@code PROVINCIAL_INSURANCE}/{@code MUNICIPAL_INSURANCE}
     */
    public void prepareContractCategoryFilter(
        SettlementRecordLedgerPageQuery query,
        List<String> contractCategories) {
        List<String> categories = this.normalizeFilterCodes(contractCategories);
        // Pre：未选费用性质 → 不按合同号收窄
        if (categories.isEmpty()) {
            query.setContractNosFilter(null);
            query.setIncludeBlankContractNo(null);
            return;
        }
        LinkedHashSet<String> matchedBusNos = new LinkedHashSet<>();
        boolean includeBlank = false;
        for (String category : categories) {
            if (!SettlementRecordReportConstants.CONTRACT_CATEGORY_SELF.equals(category)
                && !SettlementRecordReportConstants.CONTRACT_CATEGORY_PROVINCIAL.equals(category)
                && !SettlementRecordReportConstants.CONTRACT_CATEGORY_MUNICIPAL.equals(category)) {
                throw new BusinessException(
                    SettlementRecordReportConstants.EX_RPT_SSL_102,
                    "请选择有效查询条件");
            }
            matchedBusNos.addAll(this.listContractBusNosByUiCategory(category));
            // 自费：同时命中空合同号结算
            if (SettlementRecordReportConstants.CONTRACT_CATEGORY_SELF.equals(category)) {
                includeBlank = true;
            }
        }
        query.setContractNosFilter(new ArrayList<>(matchedBusNos));
        query.setIncludeBlankContractNo(includeBlank);
    }

    /**
     * 写入职工/居民（多选）→ encounter 过滤；空筛选不收窄。
     *
     * @param query          领域 Query
     * @param insutypeGroups {@code EMPLOYEE}/{@code RESIDENT}
     */
    public void prepareInsutypeGroupFilter(
        SettlementRecordLedgerPageQuery query,
        List<String> insutypeGroups) {
        List<String> groups = this.normalizeFilterCodes(insutypeGroups);
        // Pre：未选人员类别 → 不按险种收窄
        if (groups.isEmpty()) {
            query.setInsutypeEncounterIdsFilter(null);
            return;
        }
        LinkedHashSet<String> insutypes = new LinkedHashSet<>();
        for (String group : groups) {
            if (InsuranceFeeDetailReportConstants.INSUTYPE_GROUP_ALL.equals(group)) {
                continue;
            }
            insutypes.addAll(this.resolveInsutypesByGroup(group));
        }
        // 仅选了 ALL 或无效空组：不收窄
        if (insutypes.isEmpty()) {
            query.setInsutypeEncounterIdsFilter(null);
            return;
        }
        List<Long> encounterIds = this.accountQueryService.listEncounterIdsByInsutypes(insutypes);
        if (encounterIds == null) {
            encounterIds = new ArrayList<>();
        }
        query.setInsutypeEncounterIdsFilter(encounterIds);
    }

    /**
     * 多选筛选项去空白去重。
     *
     * @param codes 原始码列表
     * @return 非空码列表
     */
    private List<String> normalizeFilterCodes(List<String> codes) {
        List<String> result = new ArrayList<>();
        // 未传多选：按空筛选（不收窄）
        if (codes == null || codes.isEmpty()) {
            return result;
        }
        for (String code : codes) {
            String normalized = StringUtils.trimToNull(code);
            // 空白项丢弃
            if (normalized == null) {
                continue;
            }
            // 去重，保持选择顺序
            if (!result.contains(normalized)) {
                result.add(normalized);
            }
        }
        return result;
    }

    /**
     * 关键字或费用性质/险种过滤是否已无命中（应空页）。
     *
     * @param query 领域 Query
     * @return true=空页
     */
    public boolean isFilterScopeEmptyHit(SettlementRecordLedgerPageQuery query) {
        if (this.isKeywordScopeEmptyHit(query)) {
            return true;
        }
        // 费用性质解析后无合同，且非「自费含空合同号」
        if (query.getContractNosFilter() != null
            && query.getContractNosFilter().isEmpty()
            && !Boolean.TRUE.equals(query.getIncludeBlankContractNo())) {
            return true;
        }
        // 职工/居民解析后无就诊
        if (query.getInsutypeEncounterIdsFilter() != null
            && query.getInsutypeEncounterIdsFilter().isEmpty()) {
            return true;
        }
        return false;
    }

    /**
     * UI 费用性质码 → 匹配合同 bus_no 列表。
     *
     * @param uiCategory SELF_CHARGE / PROVINCIAL_INSURANCE / MUNICIPAL_INSURANCE
     * @return bus_no 列表；无命中空列表
     */
    private List<String> listContractBusNosByUiCategory(String uiCategory) {
        List<String> persistenceCodes = this.expandCategoryPersistenceCodes(uiCategory);
        List<String> busNos = new ArrayList<>();
        for (ContractListItemQueryModel contract : this.contractQueryService.listAllContracts()) {
            if (contract == null) {
                continue;
            }
            String busNo = StringUtils.trimToNull(contract.getBusNo());
            String categoryEnum = StringUtils.trimToNull(contract.getCategoryEnum());
            if (busNo == null || categoryEnum == null) {
                continue;
            }
            if (persistenceCodes.contains(categoryEnum) && !busNos.contains(busNo)) {
                busNos.add(busNo);
            }
        }
        return busNos;
    }

    /**
     * UI 费用性质 → 库内可能的 category_enum 字面量。
     *
     * @param uiCategoryCode UI 码
     * @return persistence 码列表
     */
    private List<String> expandCategoryPersistenceCodes(String uiCategoryCode) {
        List<String> codes = new ArrayList<>();
        codes.add(uiCategoryCode);
        if (SettlementRecordReportConstants.CONTRACT_CATEGORY_SELF.equals(uiCategoryCode)) {
            codes.add(ChargeTypeCategory.SELF_PAY.getCode());
            return codes;
        }
        if (SettlementRecordReportConstants.CONTRACT_CATEGORY_PROVINCIAL.equals(uiCategoryCode)) {
            codes.add(ChargeTypeCategory.PROVINCIAL_INSURANCE.getCode());
            return codes;
        }
        if (SettlementRecordReportConstants.CONTRACT_CATEGORY_MUNICIPAL.equals(uiCategoryCode)) {
            codes.add(ChargeTypeCategory.MUNICIPAL_INSURANCE.getCode());
            return codes;
        }
        return codes;
    }

    /**
     * 职工/居民分组 → insutype 列表。
     *
     * @param insutypeGroup EMPLOYEE / RESIDENT
     * @return 险种码
     */
    private List<String> resolveInsutypesByGroup(String insutypeGroup) {
        if (InsuranceFeeDetailReportConstants.INSUTYPE_GROUP_EMPLOYEE.equals(insutypeGroup)) {
            List<String> employee = new ArrayList<>();
            employee.add(InsuranceFeeDetailReportConstants.INSUTYPE_EMPLOYEE_BASIC);
            employee.add(InsuranceFeeDetailReportConstants.INSUTYPE_EMPLOYEE_CIVIL);
            employee.add(InsuranceFeeDetailReportConstants.INSUTYPE_EMPLOYEE_LARGE);
            return employee;
        }
        if (InsuranceFeeDetailReportConstants.INSUTYPE_GROUP_RESIDENT.equals(insutypeGroup)) {
            List<String> resident = new ArrayList<>();
            resident.add(InsuranceFeeDetailReportConstants.INSUTYPE_RESIDENT);
            return resident;
        }
        throw new BusinessException(
            SettlementRecordReportConstants.EX_RPT_SSL_102,
            "请选择有效查询条件");
    }

    /**
     * 剔除工伤合同结算行（扁平列表；供全窗页脚一次求和）。
     *
     * @param lines 台账结算投影
     * @return 非工伤结算行
     */
    public List<SettlementRecordLedgerLineQueryModel> filterWorkInjuryFromLines(
        List<SettlementRecordLedgerLineQueryModel> lines) {
        List<SettlementRecordLedgerLineQueryModel> result = new ArrayList<>();
        if (lines == null || lines.isEmpty()) {
            return result;
        }
        Set<String> contractBusNos = new LinkedHashSet<>();
        for (SettlementRecordLedgerLineQueryModel line : lines) {
            if (line == null) {
                continue;
            }
            String contractNo = StringUtils.trimToNull(line.getContractNo());
            if (contractNo != null) {
                contractBusNos.add(contractNo);
            }
        }
        Map<String, Boolean> workInjuryByContract =
            this.contractExpenseNatureAssembler.mapWorkInjuryFlagByContractBusNoIn(contractBusNos);
        for (SettlementRecordLedgerLineQueryModel line : lines) {
            if (line == null) {
                continue;
            }
            // 工伤合同结算不入合计
            if (this.isWorkInjuryPayment(line, workInjuryByContract)) {
                continue;
            }
            result.add(line);
        }
        return result;
    }

    /**
     * 剔除工伤合同结算行；组内无结算则移除整组（BR-RPT-SSL-005）。
     *
     * @param groups 领域就诊组
     * @return 过滤后组列表
     */
    public List<SettlementRecordLedgerEncounterGroupQueryModel> filterWorkInjuryFromGroups(
        List<SettlementRecordLedgerEncounterGroupQueryModel> groups) {
        List<SettlementRecordLedgerEncounterGroupQueryModel> result = new ArrayList<>();
        // 空入参：直接返回
        if (groups == null || groups.isEmpty()) {
            return result;
        }
        Set<String> contractBusNos = new LinkedHashSet<>();
        for (SettlementRecordLedgerEncounterGroupQueryModel group : groups) {
            if (group == null || group.getPayments() == null) {
                continue;
            }
            for (SettlementRecordLedgerLineQueryModel line : group.getPayments()) {
                if (line == null) {
                    continue;
                }
                String contractNo = StringUtils.trimToNull(line.getContractNo());
                if (contractNo != null) {
                    contractBusNos.add(contractNo);
                }
            }
        }
        Map<String, Boolean> workInjuryByContract =
            this.contractExpenseNatureAssembler.mapWorkInjuryFlagByContractBusNoIn(contractBusNos);
        for (SettlementRecordLedgerEncounterGroupQueryModel group : groups) {
            if (group == null) {
                continue;
            }
            List<SettlementRecordLedgerLineQueryModel> kept = new ArrayList<>();
            if (group.getPayments() != null) {
                for (SettlementRecordLedgerLineQueryModel line : group.getPayments()) {
                    if (line == null) {
                        continue;
                    }
                    // 工伤合同结算不入表
                    if (this.isWorkInjuryPayment(line, workInjuryByContract)) {
                        continue;
                    }
                    kept.add(line);
                }
            }
            // 组内结算被剔空：整组丢弃
            if (kept.isEmpty()) {
                continue;
            }
            SettlementRecordLedgerEncounterGroupQueryModel copy =
                new SettlementRecordLedgerEncounterGroupQueryModel();
            copy.setEncounterId(group.getEncounterId());
            copy.setPayments(kept);
            result.add(copy);
        }
        return result;
    }

    /**
     * 判定单笔结算是否工伤合同。
     *
     * @param line 结算投影
     * @param workInjuryByContract 合同号 → 是否工伤
     * @return 是否工伤结算
     */
    private boolean isWorkInjuryPayment(
        SettlementRecordLedgerLineQueryModel line,
        Map<String, Boolean> workInjuryByContract) {
        String contractNo = StringUtils.trimToNull(line.getContractNo());
        // 无合同号：按非工伤保留
        if (contractNo == null) {
            return false;
        }
        if (workInjuryByContract == null) {
            return false;
        }
        Boolean flag = workInjuryByContract.get(contractNo);
        // 主数据未命中：保守保留
        if (flag == null) {
            return false;
        }
        return flag.booleanValue();
    }
}

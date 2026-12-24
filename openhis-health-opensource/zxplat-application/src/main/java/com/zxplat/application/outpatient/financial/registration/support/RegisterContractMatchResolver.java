/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.outpatient.financial.registration.support;

import com.zxplat.application.outpatient.financial.registration.dto.RegisterContractMatchDto;
import com.zxplat.application.outpatient.financial.registration.dto.YbRegisterBenefitAreaHintDto;
import com.zxplat.domain.financial.contract.queries.model.ContractListItemQueryModel;
import com.zxplat.domain.share.enums.ChargeTypeCategory;
import com.zxplat.domain.share.utils.InsuranceContractCategorySupport;
import com.zxplat.domain.infrastructure.integration.insurance.benefit.InsuranceRegisterBenefitQueryExtension;
import lombok.RequiredArgsConstructor;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

/**
 * 参保地（1101）与费用性质医保通道（adm_vs）匹配与推荐。
 *
 * <p>规则：2201→市医保(4)/220199；其余有效参保地→省医保(3)/229900 优先；
 * 精确 adm_vs 未命中时回退同类合同或参保地最长前缀（兼容通辽等非吉林通道）。</p>
 */
@Component
@RequiredArgsConstructor
public class RegisterContractMatchResolver {

    private final InsuranceRegisterBenefitQueryExtension registerBenefitQueryExtension;

    /**
     * 按参保地评估当前费用性质通道是否匹配，并给出推荐合同。
     *
     * <p>供门诊挂号 / 住院登记 1101 后回写 {@code recommendedContractId}；
     * 精确 {@code adm_vs} 未命中时回退同类合同或最长前缀（通辽等非吉林通道）。</p>
     *
     * @param insuplcAdmdvs             参保地医保区划
     * @param selectedContractId        当前已选费用性质主键；可空
     * @param selectedTreatmentAreaCode 当前通道就医地；可空
     * @param availableContracts        可用费用性质列表
     * @return 匹配状态、提示文案与推荐合同
     */
    public RegisterContractMatchDto evaluate(
        String insuplcAdmdvs,
        Long selectedContractId,
        String selectedTreatmentAreaCode,
        List<ContractListItemQueryModel> availableContracts) {
        RegisterContractMatchDto dto = new RegisterContractMatchDto();
        dto.setPatientInsuplcAdmdvs(StringUtils.trimToNull(insuplcAdmdvs));
        // 业务分支：有已选合同时写入字符串主键，供前端与推荐项比对
        if (selectedContractId != null) {
            dto.setSelectedContractId(String.valueOf(selectedContractId));
        } else {
            dto.setSelectedContractId(null);
        }
        dto.setSelectedTreatmentAreaCode(StringUtils.trimToNull(selectedTreatmentAreaCode));
        dto.setBlockRegister(Boolean.FALSE);

        YbRegisterBenefitAreaHintDto areaHint = RegisterBenefitAreaHintHelper.build(
            dto.getPatientInsuplcAdmdvs(), dto.getSelectedTreatmentAreaCode());
        dto.setMatchStatus(mapAreaKindToMatchStatus(areaHint.getAreaKind()));
        dto.setHintMessage(areaHint.getHintMessage());

        Long recommendedId = recommendContractId(dto.getPatientInsuplcAdmdvs(), availableContracts);
        // 业务分支：命中推荐合同时回填 id/名称/类别，供前端自动切费用性质
        if (recommendedId != null) {
            dto.setRecommendedContractId(String.valueOf(recommendedId));
            for (ContractListItemQueryModel row : availableContracts) {
                // 业务分支：在可用列表中定位推荐行展示名与类别码
                if (row != null && recommendedId.equals(row.getId())) {
                    dto.setRecommendedContractName(row.getName());
                    dto.setRecommendedCategoryCode(row.getCategoryEnum());
                    break;
                }
            }
        }
        // 推荐费用性质与当前不同：提示聚焦「通道选错」，避免被理解成「把参保人识别成省医保」
        if (recommendedId != null
            && selectedContractId != null
            && !recommendedId.equals(selectedContractId)
            && StringUtils.isNotEmpty(dto.getRecommendedContractName())) {
            dto.setHintMessage(buildContractMismatchHint(
                dto.getPatientInsuplcAdmdvs(),
                dto.getSelectedTreatmentAreaCode(),
                dto.getRecommendedContractName()));
        }
        return dto;
    }

    /**
     * 费用性质通道与参保地不匹配时的窗口文案。
     *
     * @param insuplcAdmdvs           患者参保地
     * @param selectedTreatmentArea   当前费用性质就医地/统筹区
     * @param recommendedContractName 推荐费用性质名称
     * @return 提示文案
     */
    private static String buildContractMismatchHint(
        String insuplcAdmdvs,
        String selectedTreatmentArea,
        String recommendedContractName) {
        return "费用性质与参保地不匹配：参保地 "
            + nullToDash(insuplcAdmdvs)
            + "，当前通道就医地 "
            + nullToDash(selectedTreatmentArea)
            + "；建议改用「"
            + recommendedContractName
            + "」";
    }

    /**
     * 空参保地/通道文案用破折号占位，避免拼接出「null」。
     *
     * @param value 原始区划或通道文案
     * @return 非空 trim 串；空入参返回「—」
     */
    private static String nullToDash(String value) {
        // 业务分支：空白入参用破折号，避免提示文案出现字面 null
        if (StringUtils.isEmpty(value)) {
            return "—";
        }
        return value.trim();
    }

    /**
     * 按参保地推荐费用性质主键。
     *
     * <p>顺序：类别+首选 adm_vs（吉林 220199/229900）→ 同类别任一启用合同 → 参保地与通道最长前缀（≥4）。
     * 通辽等院点合同 {@code adm_vs} 非 229900 时依赖后两级回退，避免推荐恒空。</p>
     *
     * @param insuplcAdmdvs      参保地医保区划
     * @param availableContracts 可用费用性质列表
     * @return 推荐合同主键；无可用或参保地过短时 null
     */
    public Long recommendContractId(String insuplcAdmdvs, List<ContractListItemQueryModel> availableContracts) {
        // Gate：无可用合同则无法推荐
        if (availableContracts == null || availableContracts.isEmpty()) {
            return null;
        }
        String insu = normalizeAdmdvs(insuplcAdmdvs);
        // Gate：参保地不足 4 位无法推断市/省通道
        if (insu.length() < 4) {
            return null;
        }
        String preferredCategory = inferPreferredCategory(insu);
        String preferredAdmVs = inferPreferredAdmVs(insu);
        // 先按「类别 + 首选 adm_vs」精确匹配（吉林市/省通道）；
        // 非吉林院点（如通辽 adm_vs=150502）精确未命中时回退：同类合同 → 参保地最长前缀。
        if (preferredCategory != null) {
            Long byCategoryAndAdmVs = this.findContract(
                availableContracts, preferredCategory, preferredAdmVs);
            // 业务分支：吉林默认通道精确命中则直接推荐
            if (byCategoryAndAdmVs != null) {
                return byCategoryAndAdmVs;
            }
            Long byCategoryOnly = this.findContract(availableContracts, preferredCategory, null);
            // 业务分支：同类别有启用合同（adm_vs 可与吉林首选不同）则回退该类首条
            if (byCategoryOnly != null) {
                return byCategoryOnly;
            }
        }
        // Asm：类别路径皆空时按参保地与合同 treatmentArea 最长公共前缀推荐
        return this.findByLongestTreatmentAreaPrefix(insu, availableContracts);
    }

    /**
     * 解析费用性质就医地/通道区划：优先 chs 扩展，否则回退 {@code contractAdmVsFallback}（列表项 adm_vs）。
     *
     * @param contractId              费用性质主键
     * @param contractAdmVsFallback   合同实体/列表项上的 adm_vs；扩展未命中时使用，避免再查库
     * @return 通道区划；皆空则 null
     */
    public String resolveTreatmentAreaCode(Long contractId, String contractAdmVsFallback) {
        // Pre：扩展启用时先问 chs 通道；未装配或空串则用列表已带的 adm_vs
        if (contractId != null
            && registerBenefitQueryExtension.isEnabled()) {
            String fromChs = registerBenefitQueryExtension.resolveTreatmentAreaCode(contractId);
            if (StringUtils.isNotEmpty(fromChs)) {
                return fromChs.trim();
            }
        }
        return StringUtils.trimToNull(contractAdmVsFallback);
    }

    /**
     * 按类别与首选 adm_vs 匹配启用中医保合同（displayOrder 升序取首条）。
     *
     * @param rows             可用合同列表
     * @param categoryCode     费用类别 code
     * @param preferredAdmVs   首选统筹区划；可空则仅按类别
     * @return 合同主键；无匹配则 null
     */
    private Long findContract(
        List<ContractListItemQueryModel> rows,
        String categoryCode,
        String preferredAdmVs) {
        return rows.stream()
            .filter(row -> row != null && Boolean.TRUE.equals(row.getActiveFlag()))
            .filter(row -> categoryCode.equals(StringUtils.trimToNull(row.getCategoryEnum())))
            .filter(row -> InsuranceContractCategorySupport.isInsuranceCategoryEnum(row.getCategoryEnum()))
            .filter(row -> preferredAdmVs == null
                || preferredAdmVs.equals(normalizeAdmdvs(resolveTreatmentAreaCode(row.getId(), row.getAdmVs()))))
            .sorted(Comparator.comparing(row -> {
                if (row.getDisplayOrder() != null) {
                    return row.getDisplayOrder();
                }
                return Integer.MAX_VALUE;
            }))
            .map(ContractListItemQueryModel::getId)
            .findFirst()
            .orElse(null);
    }

    /**
     * 按参保地与合同 treatmentArea 最长公共前缀推荐合同（前缀长度 ≥4）。
     *
     * @param insu 归一化参保地编码
     * @param rows 可用合同列表
     * @return 合同主键；无足够前缀匹配则 null
     */
    private Long findByLongestTreatmentAreaPrefix(
        String insu,
        List<ContractListItemQueryModel> rows) {
        Long bestId = null;
        int bestLen = -1;
        for (ContractListItemQueryModel row : rows) {
            if (row == null || !Boolean.TRUE.equals(row.getActiveFlag())) {
                continue;
            }
            if (!InsuranceContractCategorySupport.isInsuranceCategoryEnum(row.getCategoryEnum())) {
                continue;
            }
            String treatment = normalizeAdmdvs(resolveTreatmentAreaCode(row.getId(), row.getAdmVs()));
            if (treatment.isEmpty()) {
                continue;
            }
            int len = commonPrefixLength(insu, treatment);
            if (len > bestLen) {
                bestLen = len;
                bestId = row.getId();
            }
        }
        if (bestLen >= 4) {
            return bestId;
        }
        return null;
    }

    /**
     * 按参保地前缀推断首选费用类别。
     *
     * <p>2201→市医保；其余有效参保地（含省内异地、省外）→省医保通道。</p>
     *
     * @param insu 归一化参保地编码（调用方已保证长度 ≥4）
     * @return 类别 code
     */
    private static String inferPreferredCategory(String insu) {
        if (insu.startsWith("2201")) {
            return ChargeTypeCategory.MUNICIPAL_INSURANCE.getCode();
        }
        return ChargeTypeCategory.PROVINCIAL_INSURANCE.getCode();
    }

    /**
     * 按参保地前缀推断首选 adm_vs（220199 / 229900）。
     *
     * @param insu 归一化参保地编码（调用方已保证长度 ≥4）
     * @return adm_vs
     */
    private static String inferPreferredAdmVs(String insu) {
        if (insu.startsWith("2201")) {
            return "220199";
        }
        return "229900";
    }

    /**
     * 参保地提示 areaKind → 前端 matchStatus 文案码。
     *
     * @param areaKind RegisterBenefitAreaHintHelper 区域种类
     * @return MATCH / IN_PROVINCE / CROSS_PROVINCE / UNKNOWN
     */
    private static String mapAreaKindToMatchStatus(String areaKind) {
        if (RegisterBenefitAreaHintHelper.LOCAL.equals(areaKind)) {
            return "MATCH";
        }
        if (RegisterBenefitAreaHintHelper.IN_PROVINCE.equals(areaKind)) {
            return "IN_PROVINCE";
        }
        if (RegisterBenefitAreaHintHelper.CROSS_PROVINCE.equals(areaKind)) {
            return "CROSS_PROVINCE";
        }
        return "UNKNOWN";
    }

    /**
     * 统筹区划归一化：移除非数字字符。
     *
     * @param admdvs 原始区划字符串
     * @return 仅数字；空入参返回空串
     */
    private static String normalizeAdmdvs(String admdvs) {
        if (StringUtils.isEmpty(admdvs)) {
            return "";
        }
        return admdvs.replaceAll("\\D", "");
    }

    /**
     * 计算两字符串最长公共前缀长度。
     *
     * @param left  左串
     * @param right 右串
     * @return 公共前缀字符数
     */
    private static int commonPrefixLength(String left, String right) {
        int max = Math.min(left.length(), right.length());
        int len = 0;
        while (len < max && left.charAt(len) == right.charAt(len)) {
            len++;
        }
        return len;
    }
}

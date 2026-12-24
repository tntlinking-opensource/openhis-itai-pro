/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.supplier;

import com.zxplat.domain.custom.supplier.queries.model.SupplierListItemQueryModel;
import com.zxplat.domain.share.enums.SupplierType;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.framework.core.application.dto.OptionDto;
import com.zxplat.framework.core.application.util.StringUtils;
import com.zxplat.framework.core.infrastructure.util.ChineseConvertUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 供应商/厂家下拉选项装配（应用层共享）。
 *
 * <p>职责：把 {@link SupplierListItemQueryModel} 映射为带 {@code pyStr}/{@code wbStr}/{@code busNo}
 * 的 {@link OptionDto}，供进货/订货/退货/筛选等 filterable 下拉按拼音/五笔检索。</p>
 *
 * <p>迁移占位码 {@code MFG} 按名称现场重算，避免历史行无法拼音搜。</p>
 *
 * <p>落点：{@code application.shared.supplier}（跨库存/基础/财务复用；非场景父级 support）。</p>
 */
public final class SupplierSearchOptionSupport {

    /** 迁移脚本曾写入的拼音/五笔占位，不能用于检索。 */
    private static final String MIGRATION_PLACEHOLDER_SEARCH_CODE = "MFG";

    /**
     * 禁止实例化：仅提供静态装配方法。
     */
    private SupplierSearchOptionSupport() {
    }

    /**
     * 将供应商列表映射为可拼音/五笔过滤的 {@link OptionDto}（标签仅为名称）。
     *
     * <p>用于库存明细筛选、财务审批、期初明细等「只展示名称」场景。</p>
     *
     * @param suppliers 供应商列表项；可为 null
     * @return 下拉选项；空入参返回空列表
     */
    public static List<OptionDto> toNameOptions(List<SupplierListItemQueryModel> suppliers) {
        return toOptions(suppliers, false);
    }

    /**
     * 将供应商列表映射为可拼音/五笔过滤的 {@link OptionDto}（标签为「名称（类型）」）。
     *
     * <p>用于药库进货/订货等需区分供应商类型展示的场景。</p>
     *
     * @param suppliers 供应商列表项；可为 null
     * @return 下拉选项；空入参返回空列表
     */
    public static List<OptionDto> toNameWithTypeOptions(List<SupplierListItemQueryModel> suppliers) {
        return toOptions(suppliers, true);
    }

    /**
     * 解析拼音检索码：空或迁移占位 {@code MFG} 时按名称重算。
     *
     * @param item 供应商列表行
     * @return 拼音码；名称也空时返回原值（可空）
     */
    public static String resolvePyStr(SupplierListItemQueryModel item) {
        // 无行则无码，避免 NPE
        if (item == null) {
            return null;
        }
        String pyStr = item.getPyStr();
        // 正常拼音直接用；迁移脚本曾把 py 写成 MFG，不能当作检索码
        if (StringUtils.isNotEmpty(pyStr) && !MIGRATION_PLACEHOLDER_SEARCH_CODE.equals(pyStr)) {
            return pyStr;
        }
        String name = item.getName();
        // 名称也空时无法重算，保留原占位或空
        if (StringUtils.isEmpty(name)) {
            return pyStr;
        }
        return ChineseConvertUtils.toPinyinFirstLetter(name.trim());
    }

    /**
     * 解析五笔检索码：空或迁移占位 {@code MFG} 时按名称重算。
     *
     * @param item 供应商列表行
     * @return 五笔码；名称也空时返回原值（可空）
     */
    public static String resolveWbStr(SupplierListItemQueryModel item) {
        // 无行则无码，避免 NPE
        if (item == null) {
            return null;
        }
        String wbStr = item.getWbStr();
        // 正常五笔直接用；MFG 占位需按名称重算
        if (StringUtils.isNotEmpty(wbStr) && !MIGRATION_PLACEHOLDER_SEARCH_CODE.equals(wbStr)) {
            return wbStr;
        }
        String name = item.getName();
        // 名称也空时无法重算，保留原占位或空
        if (StringUtils.isEmpty(name)) {
            return wbStr;
        }
        return ChineseConvertUtils.toWBFirstLetter(name.trim());
    }

    /**
     * 装配供应商下拉项（可选类型后缀；始终透出拼音/五笔/编号）。
     *
     * @param suppliers       列表
     * @param appendTypeLabel 是否在标签后追加「（类型展示名）」
     * @return 选项列表
     */
    private static List<OptionDto> toOptions(
        List<SupplierListItemQueryModel> suppliers,
        boolean appendTypeLabel) {
        List<OptionDto> list = new ArrayList<>();
        // 空入参按空列表返回，避免调用方 NPE
        if (suppliers == null) {
            return list;
        }
        // Loop：跳过无主键脏行，并透出拼音/五笔/编号供前端 filterable
        for (SupplierListItemQueryModel row : suppliers) {
            // 无主键无法作为下拉 value，跳过
            if (row == null || row.getId() == null) {
                continue;
            }
            Long id = row.getId();
            String baseName = row.getName();
            // 名称为空时用 id 兜底展示，避免空白选项
            if (StringUtils.isEmpty(baseName)) {
                baseName = String.valueOf(id);
            }
            String label = baseName;
            // 进货/订货等场景追加类型展示，便于区分供应商与厂家
            if (appendTypeLabel) {
                String typeLabel = resolveTypeDisplay(row.getTypeEnum());
                // 类型可解析时再拼后缀，避免出现「名称（）」空括号
                if (StringUtils.isNotEmpty(typeLabel)) {
                    label = baseName + "（" + typeLabel + "）";
                }
            }
            OptionDto option = new OptionDto(id, String.valueOf(id), label);
            option.setBusNo(row.getBusNo());
            option.setPyStr(resolvePyStr(row));
            option.setWbStr(resolveWbStr(row));
            list.add(option);
        }
        return list;
    }

    /**
     * 类型 code → 展示名；非法 code 回落原串，避免下拉丢类型信息。
     *
     * @param typeEnum 类型持久化码
     * @return 展示文案；空入参返回 null
     */
    private static String resolveTypeDisplay(String typeEnum) {
        // 空类型不拼后缀
        if (StringUtils.isEmpty(typeEnum)) {
            return null;
        }
        SupplierType st = EnumUtil.fromCode(SupplierType.class, typeEnum);
        // 合法枚举用展示名；非法 code 回落原串便于排查脏数据
        if (st != null) {
            return st.getDisplay();
        }
        return typeEnum;
    }
}

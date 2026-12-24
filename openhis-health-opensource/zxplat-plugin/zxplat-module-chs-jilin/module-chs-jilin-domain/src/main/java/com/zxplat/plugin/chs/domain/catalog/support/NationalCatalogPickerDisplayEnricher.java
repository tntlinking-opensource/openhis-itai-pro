/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.domain.catalog.support;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.plugin.chs.domain.catalog.repository.YbNationalCatalogItemLookup;
import com.zxplat.plugin.chs.domain.catalog.result.NationalCatalogItemResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 选码弹窗展示字段补齐：1312 摘要行常缺包装拆零，1305 明细行常缺甲乙类。
 *
 * <p>从同码其它镜像行批量回填，不改库；局文 overlay 仍可在其后覆盖甲乙类/限价。</p>
 */
@Component
@RequiredArgsConstructor
public class NationalCatalogPickerDisplayEnricher {

    private final YbNationalCatalogItemLookup catalogItemLookup;

    /**
     * 就地补齐缺失的收费等级与包装/拆零字段。
     *
     * @param contractId 契约主键
     * @param tenantId   租户
     * @param rows       选码/分页结果行；可空
     */
    public void enrichMissingDisplayFields(
            Long contractId,
            Long tenantId,
            List<? extends NationalCatalogItemResult> rows) {
        if (contractId == null || tenantId == null || rows == null || rows.isEmpty()) {
            return;
        }
        Set<String> needPack = new LinkedHashSet<>();
        Set<String> needLv = new LinkedHashSet<>();
        for (NationalCatalogItemResult row : rows) {
            if (row == null) {
                continue;
            }
            String code = trimToNull(row.getHilistCode());
            if (code == null) {
                continue;
            }
            if (needsPackEnrich(row)) {
                needPack.add(code);
            }
            if (isEmpty(row.getChrgitmLv())) {
                needLv.add(code);
            }
        }
        Map<String, NationalCatalogPackHint> packByCode = Map.of();
        if (!needPack.isEmpty()) {
            packByCode = catalogItemLookup.loadPackHintsByHilistCodes(contractId, tenantId, needPack);
        }
        Map<String, String> lvByCode = Map.of();
        if (!needLv.isEmpty()) {
            lvByCode = catalogItemLookup.loadChrgitmLvByHilistCodes(contractId, tenantId, needLv);
        }
        if (packByCode.isEmpty() && lvByCode.isEmpty()) {
            return;
        }
        for (NationalCatalogItemResult row : rows) {
            if (row == null) {
                continue;
            }
            String code = trimToNull(row.getHilistCode());
            if (code == null) {
                continue;
            }
            applyPackHint(row, packByCode.get(code));
            if (isEmpty(row.getChrgitmLv())) {
                String lv = lvByCode.get(code);
                if (lv != null) {
                    row.setChrgitmLv(lv);
                }
            }
        }
    }

    /** 包装数量或任一单位缺失时需要从 1301 等同码行补。 */
    private static boolean needsPackEnrich(NationalCatalogItemResult row) {
        return isEmpty(row.getMinPacCnt())
            || isEmpty(row.getMinPacunt())
            || isEmpty(row.getMinPrepunt())
            || isEmpty(row.getMinPrcunt());
    }

    /** 仅填空，不覆盖行上已有包装字段。 */
    private static void applyPackHint(NationalCatalogItemResult row, NationalCatalogPackHint hint) {
        if (hint == null) {
            return;
        }
        if (isEmpty(row.getMinPacCnt()) && !isEmpty(hint.minPacCnt())) {
            row.setMinPacCnt(hint.minPacCnt());
        }
        if (isEmpty(row.getMinPacunt()) && !isEmpty(hint.minPacunt())) {
            row.setMinPacunt(hint.minPacunt());
        }
        if (isEmpty(row.getMinPrepunt()) && !isEmpty(hint.minPrepunt())) {
            row.setMinPrepunt(hint.minPrepunt());
        }
        if (isEmpty(row.getMinPrcunt()) && !isEmpty(hint.minPrcunt())) {
            row.setMinPrcunt(hint.minPrcunt());
        }
    }
}

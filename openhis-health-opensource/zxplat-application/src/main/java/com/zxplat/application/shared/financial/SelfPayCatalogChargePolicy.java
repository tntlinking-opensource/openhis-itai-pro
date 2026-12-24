/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.shared.financial;

import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.share.constants.CatalogChrgitmLvConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 三大目录「医保等级=自费」强制自费费用性质策略（门诊/住院医生站开立、护士执行/划价/滚费、医技划价、收银转医保共用）。
 *
 * <p>业务口径：院内目录 {@code chrgitm_lv=自费}（码值见 {@link CatalogChrgitmLvConstants#SELF_PAY}）的药品/诊疗/耗材，
 * 费用性质合同固定为租户启用态「自费」合同，挂个人现金自费户，不得改选医保；
 * 门诊医保结算按账户拆组，自费户行不进 2204/2206；住院结算按账户切割，自费户行不进 2301/2303/2302，
 * 从而全程不上传医保。
 * 医保国标口径的「自费」对应院内丙类，不报销但仍可上传，不在本策略范围。</p>
 *
 * <p>本类只做判定、合同解析与目录等级批量读取，不写 Account、不改目录。</p>
 */
@Component
@RequiredArgsConstructor
public class SelfPayCatalogChargePolicy {

    /** 自费费用性质合同只读解析。 */
    private final OutpatientSelfPayFeeNatureAccountResolver outpatientSelfPayFeeNatureAccountResolver;

    /** 产品目录读模型批量装载（含医保等级）。 */
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;

    /**
     * 判断目录医保等级码是否为院内「自费」。
     *
     * @param chrgitmLv 目录医保等级码；可空
     * @return 为自费等级时 true；空或其它等级 false
     */
    public boolean isSelfPayLevel(Integer chrgitmLv) {
        // Gate：未维护等级不按自费处理，保持原费用性质选择
        if (chrgitmLv == null) {
            return false;
        }
        return chrgitmLv.intValue() == CatalogChrgitmLvConstants.SELF_PAY;
    }

    /**
     * 判断产品读模型的目录医保等级是否为院内「自费」。
     *
     * @param product 产品读模型；可空
     * @return 为自费等级时 true
     */
    public boolean isSelfPayLevel(ProductDefinitionDisplayDto product) {
        // Gate：无目录行无法判定等级
        if (product == null) {
            return false;
        }
        return this.isSelfPayLevel(product.getChrgitmLv());
    }

    /**
     * 按目录医保等级强制费用性质合同：自费等级一律返回自费合同，其余原样返回所选合同。
     *
     * @param chrgitmLv           目录医保等级码；可空
     * @param requestedContractId 医生/前端所选合同主键；可空
     * @return 生效合同主键；自费等级时为自费合同主键（无论所选为何，含医保或空）
     */
    public Long enforceContractId(Integer chrgitmLv, Long requestedContractId) {
        // Gate：非自费等级不干预，沿用所选费用性质
        if (!this.isSelfPayLevel(chrgitmLv)) {
            return requestedContractId;
        }
        // Cmd：自费等级固定落自费合同，禁止被改成医保
        return outpatientSelfPayFeeNatureAccountResolver.resolveSelfPayContractId();
    }

    /**
     * 按产品读模型强制费用性质合同（同 {@link #enforceContractId(Integer, Long)}）。
     *
     * @param product             产品读模型；可空
     * @param requestedContractId 医生/前端所选合同主键；可空
     * @return 生效合同主键
     */
    public Long enforceContractId(ProductDefinitionDisplayDto product, Long requestedContractId) {
        // Gate：无目录行不干预
        if (product == null) {
            return requestedContractId;
        }
        return this.enforceContractId(product.getChrgitmLv(), requestedContractId);
    }

    /**
     * 批量读取三大目录（药/诊/材）医保等级（一次装载，避免循环 N+1）。
     *
     * @param lookups 目录定位键（表名 + 定义主键）；可空，空元素忽略
     * @return 复合键（{@link ProductDefinitionKeyUtil#buildCompositeKey}）→ 医保等级码；未维护等级的不在 Map 内
     */
    public Map<String, Integer> loadChrgitmLvByProductKey(Collection<ProductDefinitionBatchLookup> lookups) {
        // Gate：无目录目标无需读库
        if (lookups == null || lookups.isEmpty()) {
            return Map.of();
        }
        List<ProductDefinitionBatchLookup> validLookups = new ArrayList<>();
        // Pre：剔除缺表名或缺主键的无效键
        for (ProductDefinitionBatchLookup lookup : lookups) {
            // 缺表名或主键无法定位目录行
            if (lookup != null && lookup.getProductTableName() != null && lookup.getProductDefinitionId() != null) {
                validLookups.add(lookup);
            }
        }
        // Gate：无有效键则不读库
        if (validLookups.isEmpty()) {
            return Map.of();
        }
        Map<String, ProductDefinitionDisplayDto> productByKey =
            productDefinitionDisplayTerminologyAssembler.loadAsMap(validLookups);
        Map<String, Integer> result = new HashMap<>();
        // Asm：仅收录已维护医保等级的目录行
        for (Map.Entry<String, ProductDefinitionDisplayDto> entry : productByKey.entrySet()) {
            ProductDefinitionDisplayDto product = entry.getValue();
            // 目录行缺失或未维护等级视同非自费
            if (product != null && product.getChrgitmLv() != null) {
                result.put(entry.getKey(), product.getChrgitmLv());
            }
        }
        return result;
    }

    /**
     * 批量读取药品目录医保等级（一次装载，避免循环 N+1）。
     *
     * @param medicationDefinitionIds 药品定义主键集合；可空，空元素忽略
     * @return 药品定义主键 → 医保等级码；未维护等级的药品不在 Map 内
     */
    public Map<Long, Integer> loadMedicationChrgitmLvByDefinitionId(Collection<Long> medicationDefinitionIds) {
        // Gate：无药品目标无需读目录
        if (medicationDefinitionIds == null || medicationDefinitionIds.isEmpty()) {
            return Map.of();
        }
        Set<Long> distinctIds = new LinkedHashSet<>();
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        // Pre：去重并组装批量查询键（药品定义表）
        for (Long medicationDefinitionId : medicationDefinitionIds) {
            // 空主键无目录可查，直接跳过
            if (medicationDefinitionId == null || !distinctIds.add(medicationDefinitionId)) {
                continue;
            }
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(TableNameConstants.MED_MEDICATION_DEFINITION);
            lookup.setProductDefinitionId(medicationDefinitionId);
            lookups.add(lookup);
        }
        // Gate：去重后无有效主键则无需读库
        if (lookups.isEmpty()) {
            return Map.of();
        }
        Map<String, ProductDefinitionDisplayDto> productByKey =
            productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
        Map<Long, Integer> result = new HashMap<>();
        // Asm：仅收录已维护等级的药品
        for (Long medicationDefinitionId : distinctIds) {
            ProductDefinitionDisplayDto product = productByKey.get(
                ProductDefinitionKeyUtil.buildCompositeKey(
                    TableNameConstants.MED_MEDICATION_DEFINITION, medicationDefinitionId));
            // 目录行缺失或未维护等级的药品不收录，视同非自费
            if (product != null && product.getChrgitmLv() != null) {
                result.put(medicationDefinitionId, product.getChrgitmLv());
            }
        }
        return result;
    }
}

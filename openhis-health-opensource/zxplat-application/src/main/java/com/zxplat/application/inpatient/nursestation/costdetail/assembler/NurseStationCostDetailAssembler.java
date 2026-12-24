/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.costdetail.assembler;

import com.zxplat.application.inpatient.nursestation.inpatientbilling.support.NurseStationCostDetailReadAssembler;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationCostCategoryTotalDto;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationCostDetailLineDto;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationCostDetailTotalsDto;
import com.zxplat.application.inpatient.nursestation.costdetail.dto.NurseStationCostSummaryActivityLineDto;
import com.zxplat.application.inpatient.nursestation.costdetail.dto.NurseStationCostSummaryLineDto;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.InpatientNurseStationCostDetailChargeRow;
import com.zxplat.domain.administration.chargeitem.support.ChargeItemOffsetChainSupport;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.share.constants.ServiceRequestCategoryConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.framework.core.application.dto.OptionDto;
import lombok.RequiredArgsConstructor;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 住院护士站费用明细/汇总/合计装配（AS-IP-NUR-006 IF-IP-CDT-02 Asm）。
 *
 * <p>职责边界：带子项诊疗父账单 product 解析、service_table→费用大类映射、明细/汇总行与净额合计块 DTO 装配；
 * 不访问库表，产品读模型由 AppService 批量注入。</p>
 */
@Component
@RequiredArgsConstructor
public class NurseStationCostDetailAssembler {

    /** 汇总数量换算（BR-IP-CDT-011）。 */
    private final NurseStationCostDetailQuantityAssembler nurseStationCostDetailQuantityAssembler;
    private final NurseStationCostDetailReadAssembler nurseStationCostDetailReadAssembler;

    /**
     * 校验候选行均可展示：product_id、category、service_table 归类完整（IF-IP-CDT-02 Pre 步骤 10）。
     *
     * @param rows             域查询候选行
     * @param productByKey     产品读模型复合键索引
     * @param parentChargeById 父账单 ChargeItem 索引
     * @throws IllegalArgumentException 数据不完整时抛出，由 App 映射 EX-IP-CDT-203
     */
    public void validateChargeRowsForAssembly(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null || row.getChargeItem() == null) {
                throw new IllegalArgumentException("cost detail row missing charge item");
            }
            ChargeItem charge = row.getChargeItem();
            // 每条 ChargeItem 须可解析展示 product（BR-IP-CDT-007）
            Long displayProductId = this.resolveDisplayProductId(charge, parentChargeById);
            String displayProductTable = this.resolveDisplayProductTable(charge, parentChargeById);
            if (displayProductId == null || StringUtils.isEmpty(displayProductTable)) {
                throw new IllegalArgumentException("charge missing display product, chargeItemId=" + charge.getId());
            }
            if (charge.getParentId() != null && parentChargeById != null
                && !parentChargeById.containsKey(charge.getParentId())) {
                throw new IllegalArgumentException("charge missing parent bundle row, chargeItemId=" + charge.getId());
            }
            String productKey =
                ProductDefinitionKeyUtil.buildCompositeKey(displayProductTable, displayProductId);
            ProductDefinitionDisplayDto product = productByKey.get(productKey);
            if (product == null) {
                throw new IllegalArgumentException("product definition missing, productKey=" + productKey);
            }
            // category_code 须可解析（BR-IP-CDT-009）
            if (StringUtils.isEmpty(product.getCategoryCode())) {
                throw new IllegalArgumentException("product category missing, productKey=" + productKey);
            }
            // service_table 须能映射费用大类，未知表名整单失败
            this.resolveExpenseBlockCode(charge.getServiceTable());
        }
    }

    /**
     * 按项目关键字过滤收费候选行（BR-IP-CDT-019）。
     *
     * <p>关键字空白则原样返回；否则对展示用产品的 {@code productName}、{@code productBusNo}
     * 做忽略大小写的包含匹配，命中任一即保留。子项账单按父项产品匹配。</p>
     *
     * @param rows             域查询候选行（校验通过后）
     * @param productByKey     产品读模型复合键索引
     * @param parentChargeById 父账单 ChargeItem 索引
     * @param keyword          可选关键字；空白不过滤
     * @return 过滤后的候选行（保持原顺序）
     */
    public List<InpatientNurseStationCostDetailChargeRow> filterChargeRowsByItemKeyword(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById,
        String keyword) {
        if (rows == null || rows.isEmpty()) {
            return new ArrayList<>();
        }
        String normalizedKeyword = StringUtils.trimToEmpty(keyword).toLowerCase(Locale.ROOT);
        // 未填关键字：不过滤，明细/汇总/合计仍覆盖日期区间内全部合法行
        if (StringUtils.isEmpty(normalizedKeyword)) {
            return rows;
        }
        List<InpatientNurseStationCostDetailChargeRow> filtered = new ArrayList<>();
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            Long displayProductId = this.resolveDisplayProductId(charge, parentChargeById);
            String displayProductTable = this.resolveDisplayProductTable(charge, parentChargeById);
            // 缺展示产品键时跳过：上游校验已保证正常行可解析，此处仅防空指针
            if (displayProductId == null || StringUtils.isEmpty(displayProductTable)) {
                continue;
            }
            String productKey =
                ProductDefinitionKeyUtil.buildCompositeKey(displayProductTable, displayProductId);
            ProductDefinitionDisplayDto product = productByKey.get(productKey);
            if (this.matchesItemKeyword(product, normalizedKeyword)) {
                filtered.add(row);
            }
        }
        return filtered;
    }

    /**
     * 从嘱托排除后的候选行收集类型 / 病案结算项下拉（过滤前），保证与本窗费用同源有值。
     *
     * <p>按展示产品去重；label 优先术语展示名，空则回落 code。不扫全库术语表。</p>
     *
     * @param rows             嘱托排除后的收费行
     * @param productByKey     产品读模型
     * @param parentChargeById 父账单索引
     * @return 类型选项与病案结算项选项；字段皆非 null
     */
    public CatalogFilterOptions buildCatalogFilterOptionsFromRows(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById) {
        Map<String, OptionDto> categoryByCode = new LinkedHashMap<>();
        Map<String, OptionDto> mrByCode = new LinkedHashMap<>();
        if (rows != null) {
            for (InpatientNurseStationCostDetailChargeRow row : rows) {
                if (row == null || row.getChargeItem() == null) {
                    continue;
                }
                ProductDefinitionDisplayDto product =
                    this.resolveDisplayProduct(row.getChargeItem(), productByKey, parentChargeById);
                if (product == null) {
                    continue;
                }
                String categoryCode = StringUtils.trimToEmpty(product.getCategoryCode());
                // 类型：有 code 才进下拉
                if (StringUtils.isNotEmpty(categoryCode) && !categoryByCode.containsKey(categoryCode)) {
                    String categoryLabel = StringUtils.trimToEmpty(product.getCategoryCodeDictText());
                    if (StringUtils.isEmpty(categoryLabel)) {
                        categoryLabel = categoryCode;
                    }
                    categoryByCode.put(
                        categoryCode,
                        new OptionDto((long) categoryByCode.size(), categoryCode, categoryLabel));
                }
                String mrCode = StringUtils.trimToEmpty(product.getMrSettlementTypeCode());
                // 病案结算项：有 code 才进下拉
                if (StringUtils.isNotEmpty(mrCode) && !mrByCode.containsKey(mrCode)) {
                    String mrLabel = StringUtils.trimToEmpty(product.getMrSettlementTypeCodeDictText());
                    if (StringUtils.isEmpty(mrLabel)) {
                        mrLabel = mrCode;
                    }
                    mrByCode.put(mrCode, new OptionDto((long) mrByCode.size(), mrCode, mrLabel));
                }
            }
        }
        return new CatalogFilterOptions(
            new ArrayList<>(categoryByCode.values()), new ArrayList<>(mrByCode.values()));
    }

    /**
     * 本窗费用派生的类型 / 病案结算项筛选项。
     *
     * @param categoryOptions         类型选项
     * @param mrSettlementTypeOptions 病案结算项选项
     */
    public record CatalogFilterOptions(
        List<OptionDto> categoryOptions, List<OptionDto> mrSettlementTypeOptions) {
    }

    /**
     * 按关键字 + 类型 + 病案结算项一次遍历过滤（BR-IP-CDT-019/025/026）。
     *
     * <p>三者皆空则原样返回，避免无筛选时额外拷贝；有任一项时单遍扫描，
     * 避免关键字/类型/病案结算项各自全表遍历三次。</p>
     *
     * @param rows                   域查询候选行（嘱托已排除后）
     * @param productByKey           产品读模型复合键索引
     * @param parentChargeById       父账单 ChargeItem 索引
     * @param keyword                项目关键字；空白不过滤
     * @param categoryCodes          类型多选；空不过滤
     * @param mrSettlementTypeCodes  病案结算项多选；空不过滤
     * @return 过滤后的候选行（保持原顺序）
     */
    public List<InpatientNurseStationCostDetailChargeRow> filterChargeRowsByKeywordAndCatalog(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById,
        String keyword,
        List<String> categoryCodes,
        List<String> mrSettlementTypeCodes) {
        if (rows == null || rows.isEmpty()) {
            return new ArrayList<>();
        }
        String normalizedKeyword = StringUtils.trimToEmpty(keyword).toLowerCase(Locale.ROOT);
        Set<String> selectedCategoryCodes = this.normalizeFilterCodeSet(categoryCodes);
        Set<String> selectedMrSettlementCodes = this.normalizeFilterCodeSet(mrSettlementTypeCodes);
        boolean filterByKeyword = StringUtils.isNotEmpty(normalizedKeyword);
        boolean filterByCategory = !selectedCategoryCodes.isEmpty();
        boolean filterByMrSettlement = !selectedMrSettlementCodes.isEmpty();
        // 无任何目录侧筛选：直接返回原列表引用，省一次 ArrayList 拷贝
        if (!filterByKeyword && !filterByCategory && !filterByMrSettlement) {
            return rows;
        }
        List<InpatientNurseStationCostDetailChargeRow> filtered = new ArrayList<>();
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ProductDefinitionDisplayDto product =
                this.resolveDisplayProduct(row.getChargeItem(), productByKey, parentChargeById);
            // 关键字：名称/院内编码忽略大小写包含（BR-IP-CDT-019）
            if (filterByKeyword && !this.matchesItemKeyword(product, normalizedKeyword)) {
                continue;
            }
            // 类型：展示产品 categoryCode 精确命中（BR-IP-CDT-025）
            if (filterByCategory) {
                if (product == null || StringUtils.isEmpty(product.getCategoryCode())) {
                    continue;
                }
                if (!selectedCategoryCodes.contains(product.getCategoryCode().trim())) {
                    continue;
                }
            }
            // 病案结算项：展示产品 mrSettlementTypeCode 精确命中（BR-IP-CDT-026）
            if (filterByMrSettlement) {
                if (product == null || StringUtils.isEmpty(product.getMrSettlementTypeCode())) {
                    continue;
                }
                if (!selectedMrSettlementCodes.contains(product.getMrSettlementTypeCode().trim())) {
                    continue;
                }
            }
            filtered.add(row);
        }
        return filtered;
    }

    /**
     * 按产品实际分类（类型）多选过滤收费候选行（BR-IP-CDT-025）。
     *
     * <p>委托 {@link #filterChargeRowsByKeywordAndCatalog}，保留公开方法供单测/扩展调用。</p>
     *
     * @param rows             域查询候选行
     * @param productByKey     产品读模型复合键索引
     * @param parentChargeById 父账单 ChargeItem 索引
     * @param categoryCodes    分类 code 多选；空不过滤
     * @return 过滤后的候选行（保持原顺序）
     */
    public List<InpatientNurseStationCostDetailChargeRow> filterChargeRowsByCategoryCodes(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById,
        List<String> categoryCodes) {
        return this.filterChargeRowsByKeywordAndCatalog(
            rows, productByKey, parentChargeById, null, categoryCodes, null);
    }

    /**
     * 按病案结算类型多选过滤收费候选行（BR-IP-CDT-026）。
     *
     * <p>委托 {@link #filterChargeRowsByKeywordAndCatalog}，保留公开方法供单测/扩展调用。</p>
     *
     * @param rows                   域查询候选行
     * @param productByKey           产品读模型复合键索引
     * @param parentChargeById       父账单 ChargeItem 索引
     * @param mrSettlementTypeCodes  病案结算类型 code 多选；空不过滤
     * @return 过滤后的候选行（保持原顺序）
     */
    public List<InpatientNurseStationCostDetailChargeRow> filterChargeRowsByMrSettlementTypeCodes(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById,
        List<String> mrSettlementTypeCodes) {
        return this.filterChargeRowsByKeywordAndCatalog(
            rows, productByKey, parentChargeById, null, null, mrSettlementTypeCodes);
    }

    /**
     * 将多选筛选 code 列表规范为去空白、去空串的集合；空入参视为不过滤。
     *
     * @param codes 前端多选 code；可空
     * @return 非空 code 集合；无有效项时为空集
     */
    private Set<String> normalizeFilterCodeSet(List<String> codes) {
        Set<String> selected = new LinkedHashSet<>();
        if (codes == null || codes.isEmpty()) {
            return selected;
        }
        for (String code : codes) {
            String trimmed = StringUtils.trimToEmpty(code);
            // 空白选项忽略，避免误过滤成空结果
            if (StringUtils.isEmpty(trimmed)) {
                continue;
            }
            selected.add(trimmed);
        }
        return selected;
    }

    /**
     * 解析展示用产品读模型（组套子项回落父项 product 锚点）。
     *
     * @param charge           账单行
     * @param productByKey     产品读模型复合键索引
     * @param parentChargeById 父账单索引
     * @return 展示产品；缺键时 null
     */
    private ProductDefinitionDisplayDto resolveDisplayProduct(
        ChargeItem charge,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById) {
        Long displayProductId = this.resolveDisplayProductId(charge, parentChargeById);
        String displayProductTable = this.resolveDisplayProductTable(charge, parentChargeById);
        if (displayProductId == null || StringUtils.isEmpty(displayProductTable)) {
            return null;
        }
        String productKey =
            ProductDefinitionKeyUtil.buildCompositeKey(displayProductTable, displayProductId);
        return productByKey.get(productKey);
    }

    /**
     * 费用明细读侧排除子项账单行（父行展示/合计；子行不参与回显）。
     *
     * @param rows 域查询候选行
     * @return 仅父账单及无 parent_id 的普通行
     */
    public List<InpatientNurseStationCostDetailChargeRow> filterOutPackageChildChargeRows(
        List<InpatientNurseStationCostDetailChargeRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return new ArrayList<>();
        }
        List<InpatientNurseStationCostDetailChargeRow> filtered = new ArrayList<>();
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            // 子账单挂 parent_id：不进护士站费用明细/汇总，避免与父行双计
            if (row.getChargeItem().getParentId() != null) {
                continue;
            }
            filtered.add(row);
        }
        return filtered;
    }

    /**
     * 住院业务打印：有诊疗子账单时只出子账单、隐藏对应父账单（检验/检查/治疗等同口径）。
     *
     * <p>目录执行次数已在落账拆成多条物理子账单；本方法只做父子替换，不虚拟拆行。</p>
     *
     * <p>父子不同时出，避免金额双计；子项合计等于父 {@code totalPrice}，纸面总额与展开前一致。
     * 组套等其它 {@code parent_id}（非诊疗定义子账单）仍过滤掉。{@code productByKey} 保留入参以兼容调用方。</p>
     *
     * @param rows             域查询候选行（含父账单与子账单）
     * @param productByKey     产品读模型复合键索引（本过滤不按类目收窄，保留兼容）
     * @param parentChargeById 父账单 ChargeItem 索引
     * @return 打印用行：诊疗子账单 + 无子账单的普通/父行
     */
    public List<InpatientNurseStationCostDetailChargeRow> filterChargeRowsForActivityDefinitionChildrenPrint(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById) {
        if (rows == null || rows.isEmpty()) {
            // 无候选行则打印清单为空
            return new ArrayList<>();
        }
        // productByKey 保留入参兼容调用方；本过滤只认诊疗子账单 parent_id，不按类目收窄
        Map<Long, ChargeItem> chargeById = new HashMap<>();
        if (parentChargeById != null && !parentChargeById.isEmpty()) {
            // 父账单索引并入本批，便于核对父行存在
            chargeById.putAll(parentChargeById);
        }
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null || row.getChargeItem() == null || row.getChargeItem().getId() == null) {
                // 无主键无法按 id 挂父集合
                continue;
            }
            chargeById.put(row.getChargeItem().getId(), row.getChargeItem());
        }
        // 收集「已有诊疗子账单」的父收费 id：打印只出这些子行、隐藏父行
        LinkedHashSet<Long> activityDefinitionParentIds = new LinkedHashSet<>();
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null || row.getChargeItem() == null) {
                // 空行不参与父集合
                continue;
            }
            ChargeItem chargeItem = row.getChargeItem();
            if (chargeItem.getParentId() == null) {
                // 无 parent_id 不是子账单
                continue;
            }
            if (!TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(chargeItem.getProductTable())) {
                // 非诊疗定义子账单（组套等）不参与父子替换
                continue;
            }
            // 父行须在本批或父索引中，避免孤儿子行顶替
            if (!chargeById.containsKey(chargeItem.getParentId())) {
                continue;
            }
            activityDefinitionParentIds.add(chargeItem.getParentId());
        }
        List<InpatientNurseStationCostDetailChargeRow> filtered = new ArrayList<>();
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null || row.getChargeItem() == null) {
                // 空行不进打印清单
                continue;
            }
            ChargeItem chargeItem = row.getChargeItem();
            if (chargeItem.getId() != null && activityDefinitionParentIds.contains(chargeItem.getId())) {
                // 已有子账单的父行不进打印，防止与子行金额双计
                continue;
            }
            if (chargeItem.getParentId() != null
                && !activityDefinitionParentIds.contains(chargeItem.getParentId())) {
                // 未纳入替换的子行（组套等）仍不进清单
                continue;
            }
            filtered.add(row);
        }
        return filtered;
    }

    /**
     * 费用明细读侧排除嘱托活动账单行（BR-IP-CDT-020 / BR-IP-ORD-028⑤）。
     *
     * <p>识别双锚：展示产品 {@code category_code=52} 或产品名精确「嘱托」。
     * 防御存量误建 Charge；新执行写路径已禁止建账（BR-IP-EXE-033）。</p>
     *
     * @param rows             域查询候选行
     * @param productByKey     产品读模型复合键索引
     * @param parentChargeById 父账单 ChargeItem 索引
     * @return 排除嘱托后的候选行（保持原顺序）
     */
    public List<InpatientNurseStationCostDetailChargeRow> filterOutEntrustChargeRows(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById) {
        if (rows == null || rows.isEmpty()) {
            return new ArrayList<>();
        }
        List<InpatientNurseStationCostDetailChargeRow> filtered = new ArrayList<>();
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            Long displayProductId = this.resolveDisplayProductId(charge, parentChargeById);
            String displayProductTable = this.resolveDisplayProductTable(charge, parentChargeById);
            if (displayProductId == null || StringUtils.isEmpty(displayProductTable)) {
                // 缺产品键：保留由上游 validate 拦截，此处不擅自丢弃非嘱托行
                filtered.add(row);
                continue;
            }
            String productKey =
                ProductDefinitionKeyUtil.buildCompositeKey(displayProductTable, displayProductId);
            ProductDefinitionDisplayDto product = productByKey.get(productKey);
            // 嘱托不计费：费用清单不展示（BR-IP-CDT-020）
            if (this.isEntrustProduct(product)) {
                continue;
            }
            filtered.add(row);
        }
        return filtered;
    }

    /**
     * 费用清单打印：成对剔除冲销留痕（原行 + 冲销负向行）。
     *
     * <p>{@code refund_id} 双义：仅 {@link ChargeItem#isPricingOffsetLine()}（数量非正）视为冲销留痕；
     * 反结/半退再生正向行虽有 {@code refund_id} 仍保留可打印。剔除集合 = 窗内冲销负向行及其指向的原行
     * + 调用方根据窗外冲销负向行反查得到的已被冲销原行主键。</p>
     *
     * @param rows                      候选收费行
     * @param offsetSourceIdsOutsideWin 日期窗外冲销负向行指向的原行主键（可空）
     * @return 剔除成对留痕后的行
     */
    public List<InpatientNurseStationCostDetailChargeRow> filterOutOffsetPairedChargeRows(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Set<Long> offsetSourceIdsOutsideWin) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        // 成对剔除 id：冲销负向行自身、其 refund_id 原行、窗外冲销反查到的原行
        Set<Long> excludeIds = new LinkedHashSet<>();
        if (offsetSourceIdsOutsideWin != null && !offsetSourceIdsOutsideWin.isEmpty()) {
            excludeIds.addAll(offsetSourceIdsOutsideWin);
        }
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            // 反结再生正向（refund_id 有值但数量为正）不是冲销留痕，禁止成对剔除
            if (!charge.isPricingOffsetLine()) {
                continue;
            }
            // 冲销负向行与被冲销原行一并剔除
            if (charge.getId() != null) {
                excludeIds.add(charge.getId());
            }
            excludeIds.add(charge.getRefundId());
        }
        if (excludeIds.isEmpty()) {
            return rows;
        }
        List<InpatientNurseStationCostDetailChargeRow> filtered = new ArrayList<>();
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null || row.getChargeItem() == null || row.getChargeItem().getId() == null) {
                continue;
            }
            // 保留未被成对冲销的有效费用行（含反结再生正向）
            if (!excludeIds.contains(row.getChargeItem().getId())) {
                filtered.add(row);
            }
        }
        return filtered;
    }

    /**
     * 展示产品是否为嘱托活动（类目 52 或名称「嘱托」）。
     *
     * @param product 产品读模型；可 null
     * @return true 表示嘱托，须从费用清单排除
     */
    private boolean isEntrustProduct(ProductDefinitionDisplayDto product) {
        if (product == null) {
            return false;
        }
        if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_ENTRUST.equals(
            StringUtils.trimToNull(product.getCategoryCode()))) {
            return true;
        }
        return GeneralSharedConstants.ENTRUST_ACTIVITY_NAME.equals(
            StringUtils.trimToNull(product.getProductName()));
    }

    /**
     * 产品名称或院内编码是否包含已归一化关键字（忽略大小写）。
     *
     * @param product           展示用产品读模型
     * @param normalizedKeyword 已 trim 并转小写的关键字
     * @return 命中名称或编码任一则为 true
     */
    private boolean matchesItemKeyword(ProductDefinitionDisplayDto product, String normalizedKeyword) {
        if (product == null) {
            return false;
        }
        String productName = StringUtils.defaultString(product.getProductName()).toLowerCase(Locale.ROOT);
        if (productName.contains(normalizedKeyword)) {
            return true;
        }
        String productBusNo = StringUtils.defaultString(product.getProductBusNo()).toLowerCase(Locale.ROOT);
        return productBusNo.contains(normalizedKeyword);
    }

    /**
     * 装配明细行（IF-IP-CDT-02；行单价/行合计原样，BR-IP-CDT-012/013）。
     *
     * @param rows             域查询候选行（已按业务时间倒序）
     * @param productByKey     产品读模型索引
     * @param parentChargeById 父账单索引
     * @return 明细行列表
     */
    public List<NurseStationCostDetailLineDto> buildDetailLines(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById) {
        return nurseStationCostDetailReadAssembler.buildDetailLines(
            rows, productByKey, parentChargeById, Collections.emptySet());
    }

    /**
     * 装配明细行（IF-IP-CDT-02；行单价/行合计原样，BR-IP-CDT-012/013）。
     *
     * @param rows                      域查询候选行（已按业务时间倒序）
     * @param productByKey              产品读模型索引
     * @param parentChargeById          父账单索引
     * @param autoRollServiceRequestIds 床位自动计费 SR 主键集合（generate_source=auto-roll-fees）
     * @return 明细行列表
     */
    public List<NurseStationCostDetailLineDto> buildDetailLines(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById,
        Set<Long> autoRollServiceRequestIds) {
        return nurseStationCostDetailReadAssembler.buildDetailLines(
            rows, productByKey, parentChargeById, autoRollServiceRequestIds);
    }

    /**
     * 装配汇总行（IF-IP-CDT-02；按父项 product_id 分组，块顺序药→诊→材）。
     *
     * @param rows                  域查询候选行
     * @param productByKey          产品读模型索引
     * @param parentChargeById      父账单索引
     * @param practitionerNameById  操作人 id → 展示名（汇总展开明细用）
     * @return 汇总行列表
     */
    public List<NurseStationCostSummaryLineDto> buildSummaryLines(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById,
        Map<Long, String> practitionerNameById) {
        return this.buildSummaryLines(
            rows, productByKey, parentChargeById, practitionerNameById, Map.of(), Collections.emptySet());
    }

    /**
     * 装配汇总行（IF-IP-CDT-02；含自动计费活动类型识别）。
     *
     * <p>普通行仍按展示产品归并。诊疗子账单（{@code parent_id} + 活动定义）按类目分流（**BR-IP-CDT-006**）：
     * <ul>
     *   <li><strong>检查</strong>（{@code category_code=23}）：按父产品+子产品+同父同品槽位归并——执行次数拆槽各成一行；
     *       同一检查套餐多次开立同槽合并，数量单位一致时样本+{@code packageRepeatCount}「(×N)」；</li>
     *   <li><strong>检验/治疗等</strong>：按父产品+子产品归并（不按槽位拆行），同品多物理行合成一行；
     *       数量单位一致时样本+正向物理行数「(×N)」（如「1项(×5)」）；</li>
     * </ul>
     * 数量单位<strong>不一致</strong>时数量列改出组内合计、不缀 (×N)；金额均轧差合计
     * （**BR-IP-CDT-021**；组套归并父项口径不变）。</p>
     *
     * @param rows                      域查询候选行
     * @param productByKey              产品读模型索引
     * @param parentChargeById          父账单索引
     * @param practitionerNameById      操作人 id → 展示名
     * @param operatorByChargeItemId    chargeItemId → 操作人（Procedure / DeviceDispense）
     * @param autoRollServiceRequestIds 床位自动计费 SR 主键集合
     * @return 汇总行列表
     */
    public List<NurseStationCostSummaryLineDto> buildSummaryLines(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById,
        Map<Long, String> practitionerNameById,
        Map<Long, Long> operatorByChargeItemId,
        Set<Long> autoRollServiceRequestIds) {
        List<NurseStationCostSummaryLineDto> lines = new ArrayList<>();
        if (rows == null || rows.isEmpty()) {
            return lines;
        }
        // Pre：同父同品子账单按 id 定槽位，供检查类 SUMMARY 跨父套餐同槽归并
        Map<Long, Integer> activityChildSlotByChargeId =
            this.buildActivityDefinitionChildSiblingSlotByChargeId(rows);
        Map<String, List<InpatientNurseStationCostDetailChargeRow>> grouped = new LinkedHashMap<>();
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            // 检查子账单按槽位；检验/治疗子账单按父+子产品；其余按展示产品
            String groupKey = this.resolveSummaryGroupKey(
                charge, parentChargeById, activityChildSlotByChargeId, productByKey);
            List<InpatientNurseStationCostDetailChargeRow> bucket = grouped.get(groupKey);
            if (bucket == null) {
                bucket = new ArrayList<>();
                grouped.put(groupKey, bucket);
            }
            bucket.add(row);
        }
        for (Map.Entry<String, List<InpatientNurseStationCostDetailChargeRow>> entry : grouped.entrySet()) {
            List<InpatientNurseStationCostDetailChargeRow> groupRows = entry.getValue();
            if (groupRows.isEmpty()) {
                continue;
            }
            ChargeItem sampleCharge = groupRows.get(0).getChargeItem();
            Long displayProductId = this.resolveDisplayProductId(sampleCharge, parentChargeById);
            String displayProductTable = this.resolveDisplayProductTable(sampleCharge, parentChargeById);
            String productKey =
                ProductDefinitionKeyUtil.buildCompositeKey(displayProductTable, displayProductId);
            ProductDefinitionDisplayDto product = productByKey.get(productKey);
            BigDecimal lineTotal = BigDecimal.ZERO;
            BigDecimal sampleUnitPrice = null;
            String expenseBlockCode = this.resolveExpenseBlockCode(sampleCharge.getServiceTable());
            for (InpatientNurseStationCostDetailChargeRow groupRow : groupRows) {
                ChargeItem charge = groupRow.getChargeItem();
                if (charge.getTotalPrice() != null) {
                    lineTotal = lineTotal.add(charge.getTotalPrice());
                }
                if (sampleUnitPrice == null && charge.getUnitPrice() != null) {
                    sampleUnitPrice = charge.getUnitPrice();
                }
            }
            NurseStationCostSummaryLineDto summaryLine = new NurseStationCostSummaryLineDto();
            summaryLine.setProductId(displayProductId);
            summaryLine.setProductTableName(displayProductTable);
            if (product != null) {
                summaryLine.setItemName(product.getProductName());
                summaryLine.setItemSpec(product.getTotalVolume());
                summaryLine.setCategoryCode(product.getCategoryCode());
                summaryLine.setCategoryDisplay(product.getCategoryCodeDictText());
                // 医保等级：目录对照回填，汇总表与明细/打印同源
                summaryLine.setChrgitmLv(product.getChrgitmLv());
                summaryLine.setChrgitmLvText(product.getChrgitmLvText());
                // 病案结算项：仅页面列/筛选；打印不输出
                summaryLine.setMrSettlementTypeCode(product.getMrSettlementTypeCode());
                summaryLine.setMrSettlementTypeDisplay(product.getMrSettlementTypeCodeDictText());
                summaryLine.setPackageUnitCode(product.getPackageUnitCode());
                summaryLine.setPackageUnitDisplay(product.getPackageUnitCodeDictText());
                summaryLine.setSplitUnitCode(product.getSplitUnitCode());
                summaryLine.setSplitUnitDisplay(product.getSplitUnitCodeDictText());
            }
            summaryLine.setUnitPrice(sampleUnitPrice);
            summaryLine.setLineTotalAmount(lineTotal);
            boolean activityDefinitionChild =
                this.isActivityDefinitionPackageChildCharge(sampleCharge);
            if (activityDefinitionChild) {
                // 组内数量单位一致才允许样本+(×N)；否则数量合计、不缀 (×N)，与金额轧差自洽
                boolean sameQuantity = this.isActivityDefinitionSlotQuantityUniform(groupRows);
                if (sameQuantity) {
                    boolean examSplit =
                        this.isExamActivityDefinitionChildForSummarySplit(
                            sampleCharge, productByKey, parentChargeById);
                    // 检查：重复次数=正向父账单去重数；检验/治疗：=正向物理子行数
                    int packageRepeatCount;
                    if (examSplit) {
                        packageRepeatCount = this.resolveActivityDefinitionPackageRepeatCount(groupRows);
                    } else {
                        packageRepeatCount =
                            this.resolveActivityDefinitionChildLineRepeatCount(groupRows);
                    }
                    InpatientNurseStationCostDetailChargeRow quantitySampleRow =
                        this.resolveActivityDefinitionQuantitySampleRow(groupRows);
                    List<InpatientNurseStationCostDetailChargeRow> quantityRows = groupRows;
                    if (quantitySampleRow != null) {
                        quantityRows = Collections.singletonList(quantitySampleRow);
                    }
                    NurseStationCostDetailQuantityAssembler.PackageSplitQuantityResult quantityResult =
                        nurseStationCostDetailQuantityAssembler.aggregatePackageAndSplitQuantity(
                            quantityRows, product);
                    summaryLine.setPackageQuantity(quantityResult.packageQuantity());
                    summaryLine.setSplitUnitQuantity(quantityResult.splitUnitQuantity());
                    if (packageRepeatCount > 1) {
                        summaryLine.setPackageRepeatCount(packageRepeatCount);
                    }
                } else {
                    // 护士划价等各次数量不等：禁止样本×N 与金额对不上，数量列直接出合计
                    NurseStationCostDetailQuantityAssembler.PackageSplitQuantityResult quantityResult =
                        nurseStationCostDetailQuantityAssembler.aggregatePackageAndSplitQuantity(
                            groupRows, product);
                    summaryLine.setPackageQuantity(quantityResult.packageQuantity());
                    summaryLine.setSplitUnitQuantity(quantityResult.splitUnitQuantity());
                }
            } else {
                NurseStationCostDetailQuantityAssembler.PackageSplitQuantityResult quantityResult =
                    nurseStationCostDetailQuantityAssembler.aggregatePackageAndSplitQuantity(
                        groupRows, product);
                summaryLine.setPackageQuantity(quantityResult.packageQuantity());
                summaryLine.setSplitUnitQuantity(quantityResult.splitUnitQuantity());
            }
            summaryLine.setExpenseBlockCode(expenseBlockCode);
            summaryLine.setExpenseBlockDisplay(this.resolveExpenseBlockDisplay(expenseBlockCode));
            summaryLine.setActivityLines(this.buildSummaryActivityLines(
                groupRows, product, practitionerNameById, operatorByChargeItemId, autoRollServiceRequestIds));
            lines.add(summaryLine);
        }
        // 汇总块顺序：药品 → 诊疗 → 耗材（BR-IP-CDT-008）
        lines.sort(Comparator.comparingInt(line -> this.expenseBlockSortOrder(line.getExpenseBlockCode())));
        return lines;
    }

    /**
     * 汇总分组键：检查子账单按父产品+子产品+槽位；检验/治疗子账单按父产品+子产品；组套/普通行用展示产品复合键。
     *
     * @param charge                      当前收费行
     * @param parentChargeById            父账单索引（组套回落父产品 / 诊疗父产品用）
     * @param activityChildSlotByChargeId 诊疗子账单 id → 同父同品槽位下标（检查用）
     * @param productByKey                产品读模型（判定检查类目）
     * @return 非空分组键
     */
    private String resolveSummaryGroupKey(
        ChargeItem charge,
        Map<Long, ChargeItem> parentChargeById,
        Map<Long, Integer> activityChildSlotByChargeId,
        Map<String, ProductDefinitionDisplayDto> productByKey) {
        if (this.isActivityDefinitionPackageChildCharge(charge)) {
            return this.resolveActivityDefinitionChildSummaryGroupKey(
                charge, parentChargeById, activityChildSlotByChargeId, productByKey);
        }
        Long displayProductId = this.resolveDisplayProductId(charge, parentChargeById);
        String displayProductTable = this.resolveDisplayProductTable(charge, parentChargeById);
        return ProductDefinitionKeyUtil.buildCompositeKey(displayProductTable, displayProductId);
    }

    /**
     * 解析诊疗子账单 SUMMARY 分组键。
     *
     * <p>检查：父产品+子产品+槽位；检验/治疗等：父产品+子产品（同品多行归并用 (×N)）；缺父产品时回落收费主键。</p>
     *
     * @param charge                      诊疗子账单
     * @param parentChargeById            父账单索引
     * @param activityChildSlotByChargeId 子账单槽位索引（检查用）
     * @param productByKey                产品读模型
     * @return 非空分组键
     */
    private String resolveActivityDefinitionChildSummaryGroupKey(
        ChargeItem charge,
        Map<Long, ChargeItem> parentChargeById,
        Map<Long, Integer> activityChildSlotByChargeId,
        Map<String, ProductDefinitionDisplayDto> productByKey) {
        if (charge.getId() == null) {
            // 无主键无法归并，退回不可合并键
            return InpatientNurseStationConstants.COST_DETAIL_SUMMARY_AD_CHILD_FALLBACK_KEY_PREFIX
                + "NULL";
        }
        ChargeItem parentCharge = null;
        if (parentChargeById != null && charge.getParentId() != null) {
            parentCharge = parentChargeById.get(charge.getParentId());
        }
        if (parentCharge == null
            || parentCharge.getProductId() == null
            || StringUtils.isEmpty(parentCharge.getProductTable())
            || charge.getProductId() == null) {
            // 缺父产品：禁止误并，一行一键
            return InpatientNurseStationConstants.COST_DETAIL_SUMMARY_AD_CHILD_FALLBACK_KEY_PREFIX
                + charge.getId();
        }
        boolean examSplit =
            this.isExamActivityDefinitionChildForSummarySplit(charge, productByKey, parentChargeById);
        if (!examSplit) {
            // 检验/治疗等：同品归并，不按槽位拆行
            return InpatientNurseStationConstants.COST_DETAIL_SUMMARY_AD_CHILD_PRODUCT_KEY_PREFIX
                + parentCharge.getProductTable()
                + ":"
                + parentCharge.getProductId()
                + "#"
                + charge.getProductId();
        }
        Integer slot = null;
        if (activityChildSlotByChargeId != null) {
            slot = activityChildSlotByChargeId.get(charge.getId());
        }
        if (slot == null) {
            // 检查缺槽位：禁止误并，一行一键
            return InpatientNurseStationConstants.COST_DETAIL_SUMMARY_AD_CHILD_FALLBACK_KEY_PREFIX
                + charge.getId();
        }
        return InpatientNurseStationConstants.COST_DETAIL_SUMMARY_AD_SLOT_KEY_PREFIX
            + parentCharge.getProductTable()
            + ":"
            + parentCharge.getProductId()
            + "#"
            + charge.getProductId()
            + "#"
            + slot;
    }

    /**
     * 是否按「检查」口径做 SUMMARY 槽位拆行（仅 {@code category_code=23} / {@code TEST}）。
     *
     * <p>优先子产品类目，缺省回落父产品类目；皆非检查则不拆（检验/治疗等同品 (×N)）。</p>
     *
     * @param charge           诊疗子账单
     * @param productByKey     产品读模型
     * @param parentChargeById 父账单索引
     * @return true=检查，按槽位拆行
     */
    private boolean isExamActivityDefinitionChildForSummarySplit(
        ChargeItem charge,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById) {
        if (charge == null) {
            return false;
        }
        if (productByKey != null && charge.getProductId() != null) {
            String childKey = ProductDefinitionKeyUtil.buildCompositeKey(
                charge.getProductTable(), charge.getProductId());
            ProductDefinitionDisplayDto childProduct = productByKey.get(childKey);
            if (childProduct != null && this.isExamServiceCategoryCode(childProduct.getCategoryCode())) {
                return true;
            }
        }
        if (parentChargeById == null || charge.getParentId() == null) {
            return false;
        }
        ChargeItem parentCharge = parentChargeById.get(charge.getParentId());
        if (parentCharge == null || parentCharge.getProductId() == null || productByKey == null) {
            return false;
        }
        String parentKey = ProductDefinitionKeyUtil.buildCompositeKey(
            parentCharge.getProductTable(), parentCharge.getProductId());
        ProductDefinitionDisplayDto parentProduct = productByKey.get(parentKey);
        return parentProduct != null && this.isExamServiceCategoryCode(parentProduct.getCategoryCode());
    }

    /**
     * 是否为检查类目 code / 枚举名（SUMMARY 拆行门禁）。
     *
     * @param categoryCode 目录 category_code 或枚举名
     * @return true=检查
     */
    private boolean isExamServiceCategoryCode(String categoryCode) {
        String trimmed = StringUtils.trimToEmpty(categoryCode);
        if (trimmed.isEmpty()) {
            return false;
        }
        if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_TEST.equals(trimmed)) {
            return true;
        }
        return ServiceRequestCategoryConstants.CATEGORY_ENUM_NAME_TEST.equalsIgnoreCase(trimmed);
    }

    /**
     * 为诊疗子账单计算同父、同子产品下的槽位下标（按收费主键升序：0..n-1）。
     *
     * <p>目录 {@code children_num} 落账拆成的多条同品物理子行各占一槽；
     * <strong>仅检查</strong> SUMMARY 用槽位键分行，跨不同父账单实例时同槽归并。</p>
     *
     * @param rows 候选收费行
     * @return chargeItemId → 槽位；非诊疗子账单不入表
     */
    private Map<Long, Integer> buildActivityDefinitionChildSiblingSlotByChargeId(
        List<InpatientNurseStationCostDetailChargeRow> rows) {
        Map<Long, Integer> slotByChargeId = new HashMap<>();
        if (rows == null || rows.isEmpty()) {
            return slotByChargeId;
        }
        // parentId → (childProductId → chargeIds)
        Map<Long, Map<Long, List<Long>>> nested = new LinkedHashMap<>();
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            if (!this.isActivityDefinitionPackageChildCharge(charge)) {
                continue;
            }
            if (charge.getId() == null || charge.getParentId() == null || charge.getProductId() == null) {
                continue;
            }
            Map<Long, List<Long>> byProduct = nested.get(charge.getParentId());
            if (byProduct == null) {
                byProduct = new LinkedHashMap<>();
                nested.put(charge.getParentId(), byProduct);
            }
            List<Long> chargeIds = byProduct.get(charge.getProductId());
            if (chargeIds == null) {
                chargeIds = new ArrayList<>();
                byProduct.put(charge.getProductId(), chargeIds);
            }
            chargeIds.add(charge.getId());
        }
        for (Map<Long, List<Long>> byProduct : nested.values()) {
            if (byProduct == null) {
                continue;
            }
            for (List<Long> chargeIds : byProduct.values()) {
                if (chargeIds == null || chargeIds.isEmpty()) {
                    continue;
                }
                chargeIds.sort(Long::compareTo);
                for (int i = 0; i < chargeIds.size(); i++) {
                    slotByChargeId.put(chargeIds.get(i), i);
                }
            }
        }
        return slotByChargeId;
    }

    /**
     * 判断同槽归并组内正向行数量与单位是否一致（**(×N) 门禁**）。
     *
     * <p>一致才允许「样本数量 + {@code packageRepeatCount}」；不一致（如护士多次划价数量不同）
     * 须数量列出组内合计、不缀 (×N)，避免数量列与金额轧差对不上（例：样本 2×9 对实收 49×10）。</p>
     *
     * @param groupRows 同槽位归并行
     * @return true=各位数量单位一致（含仅一行或无可比正向行）
     */
    private boolean isActivityDefinitionSlotQuantityUniform(
        List<InpatientNurseStationCostDetailChargeRow> groupRows) {
        if (groupRows == null || groupRows.isEmpty()) {
            return true;
        }
        BigDecimal sampleQty = null;
        String sampleUnit = null;
        boolean hasSample = false;
        for (InpatientNurseStationCostDetailChargeRow row : groupRows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            // 冲销负向不参与「单次槽位」一致性判断
            if (charge.getTotalPrice() != null && charge.getTotalPrice().signum() < 0) {
                continue;
            }
            BigDecimal qty = charge.getQuantityValue();
            String unit = charge.getQuantityUnit();
            if (!hasSample) {
                sampleQty = qty;
                sampleUnit = unit;
                hasSample = true;
                continue;
            }
            if (!this.isSameChargeQuantity(sampleQty, sampleUnit, qty, unit)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 比较两笔收费数量值与单位是否同口径（数量 compareTo；单位忽略大小写 trim）。
     *
     * @param leftQty   左数量；可空
     * @param leftUnit  左单位 code；可空
     * @param rightQty  右数量；可空
     * @param rightUnit 右单位 code；可空
     * @return true=数量与单位均一致
     */
    private boolean isSameChargeQuantity(
        BigDecimal leftQty,
        String leftUnit,
        BigDecimal rightQty,
        String rightUnit) {
        if (leftQty == null && rightQty == null) {
            // 两侧数量皆空，仅比单位
        } else if (leftQty == null || rightQty == null) {
            // 一侧有数量一侧无：视为不一致
            return false;
        } else if (leftQty.compareTo(rightQty) != 0) {
            return false;
        }
        String left = "";
        if (leftUnit != null) {
            left = leftUnit.trim();
        }
        String right = "";
        if (rightUnit != null) {
            right = rightUnit.trim();
        }
        return left.equalsIgnoreCase(right);
    }

    /**
     * 统计检查子槽位组内「父套餐」重复次数（优先计 total_price≥0 的父账单去重数）。
     *
     * @param groupRows 同槽位归并后的候选行（检查）
     * @return ≥1；无父 id 时回落为组内行数（至少 1）
     */
    private int resolveActivityDefinitionPackageRepeatCount(
        List<InpatientNurseStationCostDetailChargeRow> groupRows) {
        if (groupRows == null || groupRows.isEmpty()) {
            return 1;
        }
        LinkedHashSet<Long> positiveParentIds = new LinkedHashSet<>();
        LinkedHashSet<Long> allParentIds = new LinkedHashSet<>();
        for (InpatientNurseStationCostDetailChargeRow row : groupRows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            Long parentId = charge.getParentId();
            if (parentId == null) {
                continue;
            }
            allParentIds.add(parentId);
            if (charge.getTotalPrice() != null && charge.getTotalPrice().signum() >= 0) {
                positiveParentIds.add(parentId);
            }
        }
        if (!positiveParentIds.isEmpty()) {
            return positiveParentIds.size();
        }
        if (!allParentIds.isEmpty()) {
            return allParentIds.size();
        }
        return groupRows.size();
    }

    /**
     * 统计检验/治疗等同品归并组内正向物理子行数（供数量列「(×N)」）。
     *
     * @param groupRows 同品归并行
     * @return ≥1
     */
    private int resolveActivityDefinitionChildLineRepeatCount(
        List<InpatientNurseStationCostDetailChargeRow> groupRows) {
        if (groupRows == null || groupRows.isEmpty()) {
            return 1;
        }
        int positiveLineCount = 0;
        int allLineCount = 0;
        for (InpatientNurseStationCostDetailChargeRow row : groupRows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            allLineCount += 1;
            ChargeItem charge = row.getChargeItem();
            if (charge.getTotalPrice() != null && charge.getTotalPrice().signum() < 0) {
                continue;
            }
            positiveLineCount += 1;
        }
        if (positiveLineCount > 0) {
            return positiveLineCount;
        }
        if (allLineCount > 0) {
            return allLineCount;
        }
        return 1;
    }

    /**
     * 选取诊疗子账单数量展示样本行（优先 total_price≥0 的首行；否则组内首行）。
     *
     * <p>仅当 {@link #isActivityDefinitionSlotQuantityUniform} 为 true 时调用：数量列表达单次样本量；
     * 重复次数由 {@code packageRepeatCount} 供数量列缀「(×N)」。</p>
     *
     * @param groupRows 同组归并行
     * @return 样本行；组空则 null
     */
    private InpatientNurseStationCostDetailChargeRow resolveActivityDefinitionQuantitySampleRow(
        List<InpatientNurseStationCostDetailChargeRow> groupRows) {
        if (groupRows == null || groupRows.isEmpty()) {
            return null;
        }
        for (InpatientNurseStationCostDetailChargeRow row : groupRows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            if (charge.getTotalPrice() != null && charge.getTotalPrice().signum() >= 0) {
                return row;
            }
        }
        return groupRows.get(0);
    }

    /**
     * 是否为带子项诊疗落出的子账单（{@code parent_id} + 活动定义产品表）。
     *
     * <p>与组套子行区分：组套仍按父产品汇总；检查子账单按槽位拆行，检验/治疗等同品用 (×N) 归并。</p>
     *
     * @param charge 收费行
     * @return true=诊疗子账单
     */
    private boolean isActivityDefinitionPackageChildCharge(ChargeItem charge) {
        if (charge == null || charge.getParentId() == null) {
            return false;
        }
        return TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(charge.getProductTable());
    }

    /**
     * 从候选收费行收集操作人主键（汇总展开明细批量查 Practitioner 用）。
     *
     * <p>操作人由调用方经 {@code ChargeItemActivityOperatorResolver} 解析后传入，
     * 本方法仅汇总 map 的 value（兼容旧调用方先 collect 再查姓名）。</p>
     *
     * @param operatorByChargeItemId chargeItemId → 操作人 practitionerId
     * @return 去重后的操作人 id 集合
     */
    public Set<Long> collectOperatorIdsFromResolvedMap(Map<Long, Long> operatorByChargeItemId) {
        Set<Long> operatorIds = new LinkedHashSet<>();
        if (operatorByChargeItemId == null || operatorByChargeItemId.isEmpty()) {
            return operatorIds;
        }
        for (Long operatorId : operatorByChargeItemId.values()) {
            if (operatorId != null) {
                operatorIds.add(operatorId);
            }
        }
        return operatorIds;
    }

    /**
     * 装配汇总行组内执行/划价/自动计费明细（BR-IP-CDT-018；按业务时间倒序）。
     *
     * @param groupRows                 同 product 分组内的候选行
     * @param product                   展示用产品读模型
     * @param practitionerNameById      操作人 id → 展示名
     * @param operatorByChargeItemId    chargeItemId → 操作人（Procedure / DeviceDispense）
     * @param autoRollServiceRequestIds 床位自动计费 SR 主键集合
     * @return 展开明细列表
     */
    private List<NurseStationCostSummaryActivityLineDto> buildSummaryActivityLines(
        List<InpatientNurseStationCostDetailChargeRow> groupRows,
        ProductDefinitionDisplayDto product,
        Map<Long, String> practitionerNameById,
        Map<Long, Long> operatorByChargeItemId,
        Set<Long> autoRollServiceRequestIds) {
        List<NurseStationCostSummaryActivityLineDto> activityLines = new ArrayList<>();
        if (groupRows == null || groupRows.isEmpty()) {
            return activityLines;
        }
        List<InpatientNurseStationCostDetailChargeRow> sortedRows = new ArrayList<>(groupRows);
        sortedRows.sort(Comparator.comparing(InpatientNurseStationCostDetailChargeRow::getBusinessDateTime).reversed());
        for (InpatientNurseStationCostDetailChargeRow row : sortedRows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            boolean cancelHighlight = this.resolveActivityCancelHighlight(charge);
            boolean anesthesiaPricing =
                GenerateSource.ANESTHESIA_PRICING.getCode().equals(charge.getGenerateSourceEnum());
            boolean surgeryPricing =
                GenerateSource.SURGERY_PRICING.getCode().equals(charge.getGenerateSourceEnum());
            boolean anesthesiaExecute =
                GenerateSource.ANESTHESIA_EXECUTE.getCode().equals(charge.getGenerateSourceEnum());
            boolean surgeryExecute =
                GenerateSource.SURGERY_EXECUTE.getCode().equals(charge.getGenerateSourceEnum());
            boolean pricingActivity = this.isPricingGenerateSource(charge.getGenerateSourceEnum());
            boolean autoRollActivity = this.isAutoRollOrderExecuteCharge(charge, autoRollServiceRequestIds);
            String activityTypeEnum;
            String activityTypeDisplay;
            if (pricingActivity) {
                activityTypeEnum = InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_PRICING;
                // 手麻划价：来源列与活动类型同文（手术划价/麻醉划价及其冲销）
                if (anesthesiaPricing) {
                    if (cancelHighlight) {
                        activityTypeDisplay =
                            InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_CANCEL_ANESTHESIA_PRICING_DISPLAY;
                    } else {
                        activityTypeDisplay =
                            InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_ANESTHESIA_PRICING_DISPLAY;
                    }
                } else if (surgeryPricing) {
                    if (cancelHighlight) {
                        activityTypeDisplay =
                            InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_CANCEL_SURGERY_PRICING_DISPLAY;
                    } else {
                        activityTypeDisplay =
                            InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_SURGERY_PRICING_DISPLAY;
                    }
                } else if (cancelHighlight) {
                    activityTypeDisplay =
                        InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_CANCEL_PRICING_DISPLAY;
                } else {
                    activityTypeDisplay =
                        InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_PRICING_DISPLAY;
                }
            } else if (autoRollActivity) {
                // 滚费落账为 order-execute，但锚点 SR 为 auto-roll-fees → 展示「自动计费」
                activityTypeEnum = InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_AUTO_ROLL;
                if (cancelHighlight) {
                    activityTypeDisplay =
                        InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_CANCEL_AUTO_ROLL_DISPLAY;
                } else {
                    activityTypeDisplay =
                        InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_AUTO_ROLL_DISPLAY;
                }
            } else {
                activityTypeEnum = InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_EXECUTE;
                // 手麻执行：来源列与活动类型同文（手术执行/麻醉执行及其取消）
                if (anesthesiaExecute) {
                    if (cancelHighlight) {
                        activityTypeDisplay =
                            InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_CANCEL_ANESTHESIA_EXECUTE_DISPLAY;
                    } else {
                        activityTypeDisplay =
                            InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_ANESTHESIA_EXECUTE_DISPLAY;
                    }
                } else if (surgeryExecute) {
                    if (cancelHighlight) {
                        activityTypeDisplay =
                            InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_CANCEL_SURGERY_EXECUTE_DISPLAY;
                    } else {
                        activityTypeDisplay =
                            InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_SURGERY_EXECUTE_DISPLAY;
                    }
                } else if (cancelHighlight) {
                    activityTypeDisplay =
                        InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_CANCEL_EXECUTE_DISPLAY;
                } else {
                    activityTypeDisplay =
                        InpatientNurseStationConstants.COST_DETAIL_ACTIVITY_TYPE_EXECUTE_DISPLAY;
                }
            }
            NurseStationCostSummaryActivityLineDto activityLine = new NurseStationCostSummaryActivityLineDto();
            activityLine.setChargeItemId(charge.getId());
            // 组内倒序/列展示：客户可见轴（recorded / 发放 / 滚费 occurrence）
            activityLine.setActivityDateTime(row.getBusinessDateTime());
            activityLine.setDisplayDateTime(row.getDisplayDateTime());
            Long operatorId = this.resolveActivityOperatorId(charge.getId(), operatorByChargeItemId);
            if (operatorId != null && practitionerNameById != null) {
                activityLine.setOperatorName(practitionerNameById.get(operatorId));
            }
            activityLine.setQuantityValue(charge.getQuantityValue());
            activityLine.setQuantityUnit(charge.getQuantityUnit());
            activityLine.setQuantityUnitDisplay(
                nurseStationCostDetailReadAssembler.resolveQuantityUnitDisplay(charge.getQuantityUnit(), product));
            // 展开子表「总价」：账单行合计原样（冲销负额保留，与明细视图同口径）
            activityLine.setTotalPrice(charge.getTotalPrice());
            activityLine.setActivityTypeEnum(activityTypeEnum);
            activityLine.setActivityTypeDisplay(activityTypeDisplay);
            activityLine.setCancelHighlight(cancelHighlight);
            activityLines.add(activityLine);
        }
        return activityLines;
    }

    /**
     * 解析汇总展开明细操作人：只读预解析 map（Procedure 主执行人 / DeviceDispense 发放或配药人）。
     *
     * <p>{@code enterer_*} 语义为收费人/收费时间（BR-OPC-016），禁止再当作划价/执行操作人。</p>
     *
     * @param chargeItemId           收费明细主键
     * @param operatorByChargeItemId 预解析操作人 map
     * @return 操作人 Practitioner 主键；无则 null
     */
    private Long resolveActivityOperatorId(Long chargeItemId, Map<Long, Long> operatorByChargeItemId) {
        if (chargeItemId == null || operatorByChargeItemId == null || operatorByChargeItemId.isEmpty()) {
            return null;
        }
        return operatorByChargeItemId.get(chargeItemId);
    }

    /**
     * 判定是否为站内划价/滚费配置来源码。
     *
     * <p>含护士划价、医技划价；历史 {@code auto-roll-fees} Charge（现行滚费 Charge 为 order-execute）。</p>
     *
     * @param generateSourceEnum 生成来源 code
     * @return true 表示站内划价或历史滚费配置源
     */
    private boolean isPricingGenerateSource(String generateSourceEnum) {
        // 护士划价 / 手术划价 / 麻醉划价 / 医技划价；历史 auto-roll-fees Charge
        if (GenerateSource.isNurseStationPricingFamilyCode(generateSourceEnum)) {
            return true;
        }
        return GenerateSource.MEDICAL_TECH_PRICING.getCode().equals(generateSourceEnum)
            || GenerateSource.AUTO_ROLL_FEES.getCode().equals(generateSourceEnum);
    }

    /**
     * 判定是否为床位自动计费落账行：Charge {@code order-execute} 且锚点 SR 为 {@code auto-roll-fees}。
     *
     * @param charge                    收费明细
     * @param autoRollServiceRequestIds 床位自动计费 SR 主键集合
     * @return true 时活动类型展示为「自动计费」
     */
    private boolean isAutoRollOrderExecuteCharge(ChargeItem charge, Set<Long> autoRollServiceRequestIds) {
        if (charge == null || charge.getServiceId() == null) {
            return false;
        }
        if (!GenerateSource.ORDER_EXECUTE.getCode().equals(charge.getGenerateSourceEnum())) {
            return false;
        }
        if (autoRollServiceRequestIds == null || autoRollServiceRequestIds.isEmpty()) {
            return false;
        }
        return autoRollServiceRequestIds.contains(charge.getServiceId());
    }

    /**
     * 判定汇总展开明细是否为取消执行/冲销（BR-IP-CDT-018）。
     *
     * <p>护士划价负向留痕行活动类型展示为「冲销」；医嘱执行类为「取消执行」；滚费为「取消自动计费」。</p>
     *
     * <p>{@code refund_id} 双义：反结/半退<strong>再生正向</strong>亦写血缘 {@code refund_id} 但数量/金额为正，
     * 禁止仅凭 {@code refund_id != null} 标红（否则汇总展开误显「冲销」且正号，易被当成「冲销没记负」）。
     * 冲销留痕以 {@link ChargeItemOffsetChainSupport#isOffsetChargeLine}（数量或金额为负）为准。</p>
     *
     * @param charge 收费明细
     * @return true 时前端标红
     */
    private boolean resolveActivityCancelHighlight(ChargeItem charge) {
        // Gate：空行无活动类型，不标红
        if (charge == null) {
            return false;
        }
        // 退费中/已退：整行取消态，汇总展开须标红
        if (ChargeItemStatus.REFUNDING.getCode().equals(charge.getStatusEnum())
            || ChargeItemStatus.REFUNDED.getCode().equals(charge.getStatusEnum())) {
            return true;
        }
        // 仅数量/金额为负的冲销留痕标红；反结再生正向有 refund_id 但不标红
        return ChargeItemOffsetChainSupport.isOffsetChargeLine(charge);
    }

    /**
     * 装配合计块（IF-IP-CDT-02；total_price 净额，BR-IP-CDT-010）。
     *
     * @param rows             域查询候选行
     * @param productByKey     产品读模型索引
     * @param parentChargeById 父账单索引
     * @return 合计块
     */
    public NurseStationCostDetailTotalsDto buildTotals(
        List<InpatientNurseStationCostDetailChargeRow> rows,
        Map<String, ProductDefinitionDisplayDto> productByKey,
        Map<Long, ChargeItem> parentChargeById) {
        NurseStationCostDetailTotalsDto totals = new NurseStationCostDetailTotalsDto();
        totals.setMedicationTotal(BigDecimal.ZERO);
        totals.setServiceTotal(BigDecimal.ZERO);
        totals.setDeviceTotal(BigDecimal.ZERO);
        totals.setGrandTotal(BigDecimal.ZERO);
        Map<String, NurseStationCostCategoryTotalDto> categoryAccumulator = new HashMap<>();
        if (rows == null || rows.isEmpty()) {
            totals.setCategoryTotals(new ArrayList<>());
            return totals;
        }
        for (InpatientNurseStationCostDetailChargeRow row : rows) {
            if (row == null || row.getChargeItem() == null) {
                continue;
            }
            ChargeItem charge = row.getChargeItem();
            BigDecimal lineAmount = charge.getTotalPrice();
            if (lineAmount == null) {
                lineAmount = BigDecimal.ZERO;
            }
            String expenseBlockCode = this.resolveExpenseBlockCode(charge.getServiceTable());
            // 按费用大类累加净额（含退费负金额，BR-IP-CDT-010）
            if (InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_MEDICATION.equals(expenseBlockCode)) {
                totals.setMedicationTotal(totals.getMedicationTotal().add(lineAmount));
            } else if (InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_SERVICE.equals(expenseBlockCode)) {
                totals.setServiceTotal(totals.getServiceTotal().add(lineAmount));
            } else if (InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_DEVICE.equals(expenseBlockCode)) {
                totals.setDeviceTotal(totals.getDeviceTotal().add(lineAmount));
            }
            totals.setGrandTotal(totals.getGrandTotal().add(lineAmount));
            Long displayProductId = this.resolveDisplayProductId(charge, parentChargeById);
            String displayProductTable = this.resolveDisplayProductTable(charge, parentChargeById);
            String productKey =
                ProductDefinitionKeyUtil.buildCompositeKey(displayProductTable, displayProductId);
            ProductDefinitionDisplayDto product = productByKey.get(productKey);
            if (product == null || StringUtils.isEmpty(product.getCategoryCode())) {
                continue;
            }
            String categoryCode = product.getCategoryCode().trim();
            NurseStationCostCategoryTotalDto categoryTotal = categoryAccumulator.get(categoryCode);
            if (categoryTotal == null) {
                categoryTotal = new NurseStationCostCategoryTotalDto();
                categoryTotal.setCategoryCode(categoryCode);
                categoryTotal.setCategoryDisplay(product.getCategoryCodeDictText());
                categoryTotal.setAmount(BigDecimal.ZERO);
                categoryAccumulator.put(categoryCode, categoryTotal);
            }
            categoryTotal.setAmount(categoryTotal.getAmount().add(lineAmount));
        }
        totals.setCategoryTotals(new ArrayList<>(categoryAccumulator.values()));
        return totals;
    }

    /**
     * 展示用产品 id：诊疗子账单用子项自身；组套子行回落父项（BR-IP-CDT-006）。
     *
     * @param charge           当前收费行
     * @param parentChargeById 父行索引
     * @return 展示用产品 id
     */
    public Long resolveDisplayProductId(ChargeItem charge, Map<Long, ChargeItem> parentChargeById) {
        return nurseStationCostDetailReadAssembler.resolveDisplayProductId(charge, parentChargeById);
    }

    /**
     * 展示用产品表名：诊疗子账单用子项自身；组套子行回落父项（BR-IP-CDT-006）。
     *
     * @param charge           当前收费行
     * @param parentChargeById 父行索引
     * @return 展示用产品表名
     */
    public String resolveDisplayProductTable(ChargeItem charge, Map<Long, ChargeItem> parentChargeById) {
        return nurseStationCostDetailReadAssembler.resolveDisplayProductTable(charge, parentChargeById);
    }

    /**
     * 将 service_table 映射为费用大类块 code（BR-IP-CDT-008）。
     *
     * <p>识别：药品 {@code med_medication_request}/{@code med_medication_dispense}；
     * 诊疗 {@code wkf_service_request}；耗材 {@code wkf_device_request}/{@code wkf_device_dispense}。</p>
     *
     * @param serviceTable 上游业务表名
     * @return MEDICATION / SERVICE / DEVICE
     * @throws IllegalArgumentException 未识别表名
     */
    public String resolveExpenseBlockCode(String serviceTable) {
        return nurseStationCostDetailReadAssembler.resolveExpenseBlockCode(serviceTable);
    }

    /**
     * 费用大类块展示名。
     *
     * @param expenseBlockCode 块 code
     * @return 展示名
     */
    private String resolveExpenseBlockDisplay(String expenseBlockCode) {
        if (InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_MEDICATION.equals(expenseBlockCode)) {
            return InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_MEDICATION_DISPLAY;
        }
        if (InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_SERVICE.equals(expenseBlockCode)) {
            return InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_SERVICE_DISPLAY;
        }
        if (InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_DEVICE.equals(expenseBlockCode)) {
            return InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_DEVICE_DISPLAY;
        }
        return expenseBlockCode;
    }

    /**
     * 费用大类块排序权重（药→诊→材）。
     *
     * @param expenseBlockCode 块 code
     * @return 排序序号
     */
    private int expenseBlockSortOrder(String expenseBlockCode) {
        if (InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_MEDICATION.equals(expenseBlockCode)) {
            return 0;
        }
        if (InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_SERVICE.equals(expenseBlockCode)) {
            return 1;
        }
        if (InpatientNurseStationConstants.COST_DETAIL_EXPENSE_BLOCK_DEVICE.equals(expenseBlockCode)) {
            return 2;
        }
        return 99;
    }
}

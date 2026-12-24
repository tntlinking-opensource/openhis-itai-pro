/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.settlement.support;

import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.chargeitem.query.ChargeItemQueryCommand;
import com.zxplat.domain.administration.chargeitem.service.ChargeItemQueryService;
import com.zxplat.domain.administration.product.service.ProductDefinitionQueryService;
import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.query.ProductDefinitionCatalogQueryModel;
import com.zxplat.domain.share.utils.MonetaryAmountSupport;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.workflow.activitydefinition.queries.model.ActivityDefinitionChildQueryModel;
import com.zxplat.domain.workflow.activitydefinition.service.ActivityDefinitionQueryService;
import com.zxplat.framework.core.application.exception.BusinessException;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static com.zxplat.framework.core.application.util.StringUtils.isEmpty;
import static com.zxplat.framework.core.application.util.StringUtils.isNotEmpty;

/**
 * 带子项诊疗费用上传展开（2204/2301）。
 *
 * <p>从父账单查子项账单，分别上传子项冻价；不查收费定价表。
 * 目录有子项但无子项账单时拒绝。有子项时<strong>只上传子项</strong>（父项通常无 {@code yb_no}）；
 * 目录执行次数落多条物理子账单时，按子账单逐行上传（各挂不同 {@code charge_item_id}、
 * {@code feedetl_sn=父流水.序号}），满足流水/收费项唯一约束，禁止把次数压成一条 quantity。
 * 金额只取子行冻价、不叠加父项，禁止父+子双计。</p>
 *
 * <p><strong>流水粘性</strong>：子账单已有未软删上传行时复用其 {@code feedetl_sn}，
 * 禁止全撤重传时按无序 list 重编号；无历史绑定时按子账单 {@code id} 升序分配
 * {@code .01/.02…}，且跳过已被粘性占用的序号。</p>
 *
 * <p>本类位于 bridge（禁止依赖 health-application），口径对齐
 * {@code ActivityDefinitionPackageChildResolver#allocateChargeSlices}。</p>
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "zxplat.modules.chs.enabled", havingValue = "true", matchIfMissing = true)
public class ChsActivityPackageFeeExpandSupport {

    /** 省平台费用明细流水号上限（2204/2301；3101 rx_id 现场同限）。 */
    private static final int FEDETL_SN_MAX_LEN = 30;

    private final ActivityDefinitionQueryService activityDefinitionQueryService;
    private final ProductDefinitionQueryService productDefinitionQueryService;
    private final ChargeItemQueryService chargeItemQueryService;

    /**
     * 本批带子项诊疗展开预取结果：目录子项列表（仅用于判断是否有子项，不取价）+
     * 可选历史流水粘性映射。
     */
    @Getter
    public static final class PackageExpandBatchContext {
        /** activityId → 子项定义列表。 */
        private final Map<Long, List<ActivityDefinitionChildQueryModel>> childrenByActivityId;

        /**
         * 子账单 charge_item_id → 历史 feedetl_sn（粘性）；无历史则为空 Map。
         */
        private final Map<Long, String> stickyFeedetlByChargeItemId;

        /**
         * @param childrenByActivityId 子项按父 activity 分组
         */
        public PackageExpandBatchContext(
            Map<Long, List<ActivityDefinitionChildQueryModel>> childrenByActivityId) {
            this(childrenByActivityId, Map.of());
        }

        /**
         * @param childrenByActivityId         子项按父 activity 分组
         * @param stickyFeedetlByChargeItemId  子账单历史流水粘性；可空
         */
        public PackageExpandBatchContext(
            Map<Long, List<ActivityDefinitionChildQueryModel>> childrenByActivityId,
            Map<Long, String> stickyFeedetlByChargeItemId) {
            this.childrenByActivityId = childrenByActivityId;
            if (stickyFeedetlByChargeItemId == null || stickyFeedetlByChargeItemId.isEmpty()) {
                this.stickyFeedetlByChargeItemId = Map.of();
            } else {
                this.stickyFeedetlByChargeItemId = stickyFeedetlByChargeItemId;
            }
        }

        /**
         * 派生带粘性流水映射的批上下文（目录预取不变）。
         *
         * @param stickyFeedetlByChargeItemId 子账单 → 历史 feedetl_sn；可空
         * @return 新上下文；never null
         */
        public PackageExpandBatchContext withStickyFeedetl(Map<Long, String> stickyFeedetlByChargeItemId) {
            return new PackageExpandBatchContext(this.childrenByActivityId, stickyFeedetlByChargeItemId);
        }
    }

    /**
     * 为本批收费项预取诊疗子项子表（无子项时返回空上下文，开销可忽略）。
     *
     * @param chargeItems            本批收费项
     * @param parentProductByItemId  chargeItemId → 父产品投影（可缺省）
     * @return 批上下文；never null
     */
    public PackageExpandBatchContext prepare(
        List<ChargeItem> chargeItems,
        Map<Long, ProductDefinitionCatalogQueryModel> parentProductByItemId) {
        LinkedHashSet<Long> activityIds = new LinkedHashSet<>();
        if (chargeItems != null) {
            for (ChargeItem item : chargeItems) {
                if (item == null) {
                    continue;
                }
                ProductDefinitionCatalogQueryModel parent = null;
                if (parentProductByItemId != null && item.getId() != null) {
                    parent = parentProductByItemId.get(item.getId());
                }
                Long activityId = this.resolveActivityDefinitionId(item, parent);
                // 非诊疗：不参与预取
                if (activityId != null) {
                    activityIds.add(activityId);
                }
            }
        }
        // 本批无诊疗定义：空上下文，expand 仍走单条路径兼容
        if (activityIds.isEmpty()) {
            return new PackageExpandBatchContext(Map.of());
        }
        Map<Long, List<ActivityDefinitionChildQueryModel>> childrenByActivityId =
            activityDefinitionQueryService.listChildrenByActivityIds(activityIds);
        if (childrenByActivityId == null) {
            childrenByActivityId = new HashMap<>();
        } else {
            childrenByActivityId = new HashMap<>(childrenByActivityId);
        }
        // 无子项的父 id 也写入空列表，expand 命中 containsKey 后不再单条回落
        for (Long activityId : activityIds) {
            childrenByActivityId.putIfAbsent(activityId, List.of());
        }
        return new PackageExpandBatchContext(childrenByActivityId);
    }

    /**
     * 将一条院内收费明细展开为医保上传逻辑行（无批上下文，兼容单条调用）。
     *
     * @param item          收费明细
     * @param parentProduct 父项目录投影（可空）
     * @param fallbackName  父项展示名兜底（可空）
     * @return 至少一行；有子项时不含父项行
     */
    public List<ChsFeeUploadSlice> expandToUploadSlices(
        ChargeItem item,
        ProductDefinitionCatalogQueryModel parentProduct,
        String fallbackName) {
        return this.expandToUploadSlices(item, parentProduct, fallbackName, null);
    }

    /**
     * 将一条院内收费明细展开为医保上传逻辑行；可复用本批预取上下文。
     *
     * @param item          收费明细
     * @param parentProduct 父项目录投影（可空）
     * @param fallbackName  父项展示名兜底（可空）
     * @param batchContext  本批预取；null 时按单条查库（语义不变）
     * @return 至少一行；有子项时不含父项行
     */
    public List<ChsFeeUploadSlice> expandToUploadSlices(
        ChargeItem item,
        ProductDefinitionCatalogQueryModel parentProduct,
        String fallbackName,
        PackageExpandBatchContext batchContext) {
        if (item == null) {
            return List.of();
        }
        // Pre：父账单下子账单分别上传；数量/单价/金额取子行冻价；粘性流水来自批上下文
        Map<Long, String> stickyFeedetl = Map.of();
        if (batchContext != null && batchContext.getStickyFeedetlByChargeItemId() != null) {
            stickyFeedetl = batchContext.getStickyFeedetlByChargeItemId();
        }
        List<ChsFeeUploadSlice> billSlices = this.expandFromBillChildren(item, stickyFeedetl);
        if (!billSlices.isEmpty()) {
            return billSlices;
        }
        Long parentActivityId = resolveActivityDefinitionId(item, parentProduct);
        if (parentActivityId == null) {
            return List.of(buildParentSlice(item, parentProduct, fallbackName));
        }
        List<ActivityDefinitionChildQueryModel> children =
            this.resolveChildren(parentActivityId, batchContext);
        // Gate：有子项无子项账单直接拒绝，不查定价表
        if (children != null && !children.isEmpty()) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_ITEM_INVALID_ARGUMENT,
                "带子项诊疗缺少已落库子项账单，无法上传医保费用");
        }
        // 无子项：上传父项单行
        return List.of(buildParentSlice(item, parentProduct, fallbackName));
    }

    /**
     * 将入参收费项归并为「展开根」：子账单上收到父，父/非子原样保留；同父只保留一次。
     *
     * <p>供 2204/2301 装载：命令或预结算快照可能只带父、只带子、或父+子混传。
     * 统一到父根后再 {@link #expandToUploadSlices}，金额只计子行（或无子时的父行），避免双计。</p>
     *
     * <p>已全额冲销且尚未成功上传医保的成对费用：冲销负向父根与被其对冲的正向父根均不进上传
     *（未发生费用）；已上传后再冲销走 2302 撤流水，不在此用负向树重传。</p>
     *
     * @param chargeItems 本批已加载的收费项（可含父与子）
     * @return 去重后的展开根；入参空则 empty
     */
    public List<ChargeItem> normalizeToExpandRoots(List<ChargeItem> chargeItems) {
        // Gate：无入参则无根可展开
        if (chargeItems == null || chargeItems.isEmpty()) {
            return List.of();
        }
        Map<Long, ChargeItem> byId = new HashMap<>();
        for (ChargeItem item : chargeItems) {
            // 跳过空行或无主键
            if (item == null || item.getId() == null) {
                continue;
            }
            byId.put(item.getId(), item);
        }
        // Gate：有效行皆空
        if (byId.isEmpty()) {
            return List.of();
        }
        // Pre：本批冲销负向行指向的源 id（已对冲的正向，含父与子）
        LinkedHashSet<Long> fullyOffsetSourceIds = new LinkedHashSet<>();
        for (ChargeItem item : byId.values()) {
            // 仅冲销负向留痕计入；反结再生正向虽有 refund_id 不算对冲
            if (item == null || !item.isPricingOffsetLine() || item.getRefundId() == null) {
                continue;
            }
            fullyOffsetSourceIds.add(item.getRefundId());
        }
        LinkedHashSet<Long> rootIds = new LinkedHashSet<>();
        for (ChargeItem item : byId.values()) {
            // 子账单：归到父主键，禁止子行再当根展开
            if (item.getParentId() != null) {
                rootIds.add(item.getParentId());
                continue;
            }
            rootIds.add(item.getId());
        }
        LinkedHashSet<Long> missingParentIds = new LinkedHashSet<>();
        for (Long rootId : rootIds) {
            // 本批未装到父行：记下待补查
            if (!byId.containsKey(rootId)) {
                missingParentIds.add(rootId);
            }
        }
        // Pre：快照仅含子 id 时补装父账单，否则无法按父展开子冻价
        if (!missingParentIds.isEmpty()) {
            ChargeItemQueryCommand query = new ChargeItemQueryCommand();
            query.setIds(new ArrayList<>(missingParentIds));
            List<ChargeItem> loaded = chargeItemQueryService.loadChargeItemsByIds(query);
            if (loaded != null) {
                for (ChargeItem parent : loaded) {
                    // 补进 byId，供根列表组装
                    if (parent != null && parent.getId() != null) {
                        byId.put(parent.getId(), parent);
                    }
                }
            }
        }
        List<ChargeItem> roots = new ArrayList<>(rootIds.size());
        for (Long rootId : rootIds) {
            ChargeItem root = byId.get(rootId);
            // Gate：父账单缺失则跳过该根，避免 NPE；装载层另有收费项完整性校验
            if (root == null) {
                continue;
            }
            // Gate：冲销负向父根不上传（取消未上传成功=整组不计费）
            if (root.isPricingOffsetLine()) {
                continue;
            }
            // Gate：已被本批冲销负向对冲的正向父根不上传，避免把已取消费用再传医保
            if (fullyOffsetSourceIds.contains(root.getId())) {
                continue;
            }
            roots.add(root);
        }
        return roots;
    }

    /**
     * 将可能含父账单的 id 展开为 fee_upload 落库口径 id：有子账单则换子 id，无子则保留自身。
     *
     * <p>预结算快照仍可能记父 id；上传行已按子 id 唯一。按父反查时须先展开，才能命中子行。</p>
     *
     * @param chargeItemIds 父和/或子收费项主键
     * @return 去重后的 fee_upload.charge_item_id 列表；入参空则 empty
     */
    public List<Long> expandToFeeUploadChargeItemIds(Collection<Long> chargeItemIds) {
        // Gate：无 id 则无上传行可定位
        if (chargeItemIds == null || chargeItemIds.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<Long> distinct = new LinkedHashSet<>();
        for (Long id : chargeItemIds) {
            if (id != null) {
                distinct.add(id);
            }
        }
        // Gate：去空后无主键
        if (distinct.isEmpty()) {
            return List.of();
        }
        List<ChargeItem> children =
            chargeItemQueryService.listChildChargeItemsByParentIds(distinct);
        Map<Long, List<Long>> childIdsByParent = new HashMap<>();
        if (children != null) {
            for (ChargeItem child : children) {
                // 跳过无效子行
                if (child == null || child.getId() == null || child.getParentId() == null) {
                    continue;
                }
                childIdsByParent
                    .computeIfAbsent(child.getParentId(), key -> new ArrayList<>())
                    .add(child.getId());
            }
        }
        LinkedHashSet<Long> result = new LinkedHashSet<>();
        for (Long id : distinct) {
            List<Long> childIds = childIdsByParent.get(id);
            // 有子账单：只落子 id，不把父 id 再写入结果，避免父+子双查
            if (childIds != null && !childIds.isEmpty()) {
                result.addAll(childIds);
                continue;
            }
            result.add(id);
        }
        return new ArrayList<>(result);
    }

    /**
     * 列出该父收费项已落库子账单对应的平台费用流水号（与 2301 展开顺序一致）。
     *
     * <p>历史数据把多个子流水挤在同一条上传记录里时，2302 用本列表补齐被覆盖的兄弟流水。
     * 无子账单、或父子金额对不上时返回空列表，调用方只撤本地已记下的流水。</p>
     *
     * @param parentChargeItemId 父收费项 ID
     * @return 子流水号；无有效子账单时 empty
     */
    public List<String> listPersistedChildFeedetlSns(Long parentChargeItemId) {
        if (parentChargeItemId == null) {
            return List.of();
        }
        ChargeItem parent = chargeItemQueryService.findOptionalChargeItemById(parentChargeItemId).orElse(null);
        if (parent == null) {
            return List.of();
        }
        List<ChsFeeUploadSlice> slices;
        try {
            // Pre：2302 补兄弟流水时无粘性上下文，按稳定 id 序展开；有历史上传时调用方应以库行为准
            slices = this.expandFromBillChildren(parent, Map.of());
        } catch (BusinessException ex) {
            // 父子金额不一致时不强行猜流水，避免 2302 撤错号
            return List.of();
        }
        if (slices == null || slices.isEmpty()) {
            return List.of();
        }
        List<String> feedetlSns = new ArrayList<>();
        for (ChsFeeUploadSlice slice : slices) {
            if (slice == null || slice.getFeedetlSn() == null || slice.getFeedetlSn().isBlank()) {
                continue;
            }
            feedetlSns.add(slice.getFeedetlSn().trim());
        }
        return feedetlSns;
    }

    /**
     * 从已落库子账单行组装医保上传切片（冻价真源）。
     *
     * <p>金额为负的冲销行不参与上传。反结再生行 {@code refund_id} 只链回源行、金额仍为正，须计入。
     * 无有效正行时返回 empty，由调用方判定缺子项账单并拒绝。
     * 子行按 {@code id} 升序稳定展开；已有历史上传流水则粘性复用，新子行再分配未占用序号。</p>
     *
     * @param parentCharge                    父收费行
     * @param stickyFeedetlByChargeItemId     子账单 → 历史 feedetl_sn；可空
     * @return 子项上传切片；无有效子账单时 empty
     */
    private List<ChsFeeUploadSlice> expandFromBillChildren(
        ChargeItem parentCharge,
        Map<Long, String> stickyFeedetlByChargeItemId) {
        if (parentCharge == null || parentCharge.getId() == null) {
            return List.of();
        }
        List<ChargeItem> billChildren =
            chargeItemQueryService.listChildChargeItemsByParentId(parentCharge.getId());
        if (billChildren == null || billChildren.isEmpty()) {
            return List.of();
        }
        // Pre：只保留可上传正行，再按子账单 id 升序，保证序号与历史一致、与无 ORDER BY 库序解耦
        List<ChargeItem> uploadChildren = new ArrayList<>();
        for (ChargeItem childRow : billChildren) {
            if (childRow == null || childRow.getProductId() == null || childRow.getId() == null) {
                continue;
            }
            // 冲销负向行不上传；反结再生子行金额为正，refund_id 仅链回源行
            if (MonetaryAmountSupport.nullToZero(childRow.getTotalPrice()).signum() < 0) {
                continue;
            }
            uploadChildren.add(childRow);
        }
        if (uploadChildren.isEmpty()) {
            return List.of();
        }
        uploadChildren.sort(Comparator.comparing(ChargeItem::getId));
        LinkedHashSet<Long> childProductIds = new LinkedHashSet<>();
        for (ChargeItem childRow : uploadChildren) {
            childProductIds.add(childRow.getProductId());
        }
        Map<String, ProductDefinitionCatalogQueryModel> childProductMap =
            this.loadChildProductsByIds(childProductIds);
        String parentFeedetlSn = resolveParentFeedetlSn(parentCharge);
        List<Long> orderedChildIds = new ArrayList<>(uploadChildren.size());
        for (ChargeItem childRow : uploadChildren) {
            orderedChildIds.add(childRow.getId());
        }
        // Pre：粘性 + 稳定序号一次算完，slice 只取映射
        Map<Long, String> feedetlByChildId = assignChildFeedetlSns(
            parentFeedetlSn, orderedChildIds, stickyFeedetlByChargeItemId);
        List<ChsFeeUploadSlice> slices = new ArrayList<>();
        BigDecimal childSum = BigDecimal.ZERO;
        for (ChargeItem childRow : uploadChildren) {
            String childKey = ProductDefinitionKeyUtil.buildCompositeKey(
                TableNameConstants.WKF_ACTIVITY_DEFINITION, childRow.getProductId());
            ProductDefinitionCatalogQueryModel childProduct = childProductMap.get(childKey);
            String childName = null;
            if (childProduct != null && isNotEmpty(childProduct.getProductName())) {
                childName = childProduct.getProductName().trim();
            }
            if (isEmpty(childName)) {
                childName = String.valueOf(childRow.getProductId());
            }
            BigDecimal quantity = MonetaryAmountSupport.nullToZero(childRow.getQuantityValue());
            BigDecimal unitPrice = MonetaryAmountSupport.scaleCalc(childRow.getUnitPrice());
            BigDecimal lineAmount = MonetaryAmountSupport.scaleCalc(childRow.getTotalPrice());
            ChsFeeUploadSlice slice = new ChsFeeUploadSlice();
            // Pre：落子账单主键，满足 charge_item_id 唯一；金额已取子行，不写父 id
            slice.setChargeItemId(childRow.getId());
            slice.setFeedetlSn(feedetlByChildId.get(childRow.getId()));
            slice.setProduct(childProduct);
            slice.setCnt(quantity);
            slice.setPric(unitPrice);
            slice.setDetItemFeeSumamt(lineAmount);
            slice.setDisplayName(childName);
            slices.add(slice);
            childSum = childSum.add(MonetaryAmountSupport.nullToZero(childRow.getTotalPrice()));
        }
        if (slices.isEmpty()) {
            return List.of();
        }
        BigDecimal parentTotal = MonetaryAmountSupport.scaleCalc(parentCharge.getTotalPrice());
        if (MonetaryAmountSupport.scaleCalc(childSum).compareTo(parentTotal) != 0) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_ITEM_INVALID_ARGUMENT,
                "父项金额与子项金额合计不一致：父项="
                    + parentTotal
                    + "，子项合计="
                    + MonetaryAmountSupport.scaleCalc(childSum));
        }
        return slices;
    }

    /**
     * 解析诊疗子项列表：优先批上下文，否则单条查库。
     *
     * @param parentActivityId 父诊疗定义 id
     * @param batchContext     批上下文；可空
     * @return 子项列表；无则 empty
     */
    private List<ActivityDefinitionChildQueryModel> resolveChildren(
        Long parentActivityId,
        PackageExpandBatchContext batchContext) {
        // 批预取命中（含空列表）：不再单条查库
        if (batchContext != null
            && batchContext.getChildrenByActivityId() != null
            && batchContext.getChildrenByActivityId().containsKey(parentActivityId)) {
            List<ActivityDefinitionChildQueryModel> cached =
                batchContext.getChildrenByActivityId().get(parentActivityId);
            if (cached == null) {
                return Collections.emptyList();
            }
            return cached;
        }
        return activityDefinitionQueryService.listChildrenByActivityId(parentActivityId);
    }

    /**
     * 按子项 id 集合批量加载产品投影（子账单上传时补医保码/名称）。
     *
     * @param childIds 子项 activity 定义 id
     * @return 复合键 → 产品
     */
    private Map<String, ProductDefinitionCatalogQueryModel> loadChildProductsByIds(LinkedHashSet<Long> childIds) {
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        for (Long childId : childIds) {
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(TableNameConstants.WKF_ACTIVITY_DEFINITION);
            lookup.setProductDefinitionId(childId);
            lookups.add(lookup);
        }
        if (lookups.isEmpty()) {
            return Map.of();
        }
        return productDefinitionQueryService.batchLoadAsMap(lookups);
    }

    /**
     * 解析父诊疗定义 id；非诊疗产品返回 null。
     *
     * @param item          收费明细
     * @param parentProduct 父产品投影；可空
     * @return activity 定义 id；非诊疗父项 null
     */
    private Long resolveActivityDefinitionId(
        ChargeItem item,
        ProductDefinitionCatalogQueryModel parentProduct) {
        if (parentProduct != null
            && TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(parentProduct.getProductTableName())
            && parentProduct.getProductDefinitionId() != null) {
            return parentProduct.getProductDefinitionId();
        }
        if (item.getProductId() != null
            && isNotEmpty(item.getProductTable())
            && TableNameConstants.WKF_ACTIVITY_DEFINITION.equals(item.getProductTable().trim())) {
            return item.getProductId();
        }
        return null;
    }

    /**
     * 组装父项单行（无子项）。
     *
     * @param item          收费明细
     * @param parentProduct 父产品
     * @param fallbackName  展示名兜底
     * @return 单行 slice
     */
    private ChsFeeUploadSlice buildParentSlice(
        ChargeItem item,
        ProductDefinitionCatalogQueryModel parentProduct,
        String fallbackName) {
        ChsFeeUploadSlice slice = new ChsFeeUploadSlice();
        slice.setChargeItemId(item.getId());
        slice.setFeedetlSn(resolveParentFeedetlSn(item));
        slice.setProduct(parentProduct);
        slice.setCnt(item.getQuantityValue());
        slice.setPric(item.getUnitPrice());
        slice.setDetItemFeeSumamt(item.getTotalPrice());
        String displayName = fallbackName;
        if (isEmpty(displayName) && parentProduct != null && isNotEmpty(parentProduct.getProductName())) {
            displayName = parentProduct.getProductName().trim();
        }
        slice.setDisplayName(displayName);
        return slice;
    }

    /**
     * 父项费用流水号：优先 busNo，否则主键。
     *
     * @param item 收费明细
     * @return 非空流水号
     */
    private static String resolveParentFeedetlSn(ChargeItem item) {
        if (isNotEmpty(item.getBusNo())) {
            return item.getBusNo().trim();
        }
        return String.valueOf(item.getId());
    }

    /**
     * 为已按 id 升序的子账单列表分配 {@code feedetl_sn}：粘性优先，其余跳过已占用序号。
     *
     * <p>包可见供单测；调用方须先按子账单 id 排好序。</p>
     *
     * @param parentFeedetlSn                 父费用流水号
     * @param childChargeItemIdsOrdered       子账单 id（稳定序）
     * @param stickyFeedetlByChargeItemId     历史粘性；可空
     * @return childId → feedetl_sn；never null
     */
    static Map<Long, String> assignChildFeedetlSns(
        String parentFeedetlSn,
        List<Long> childChargeItemIdsOrdered,
        Map<Long, String> stickyFeedetlByChargeItemId) {
        // Gate：无父流水或无子 id 则无分配结果
        if (isEmpty(parentFeedetlSn) || childChargeItemIdsOrdered == null || childChargeItemIdsOrdered.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> sticky = stickyFeedetlByChargeItemId;
        if (sticky == null) {
            sticky = Map.of();
        }
        LinkedHashSet<String> usedFeedetlSns = new LinkedHashSet<>();
        for (Long childId : childChargeItemIdsOrdered) {
            // 跳过空 id
            if (childId == null) {
                continue;
            }
            String stickySn = sticky.get(childId);
            if (isNotEmpty(stickySn)) {
                usedFeedetlSns.add(stickySn.trim());
            }
        }
        Map<Long, String> assigned = new HashMap<>();
        int nextSeq = 1;
        for (Long childId : childChargeItemIdsOrdered) {
            // 跳过空 id
            if (childId == null) {
                continue;
            }
            String stickySn = sticky.get(childId);
            // Pre：历史上传流水粘性复用
            if (isNotEmpty(stickySn)) {
                assigned.put(childId, stickySn.trim());
                continue;
            }
            // Pre：新子行跳过已被粘性占用的序号
            while (usedFeedetlSns.contains(buildChildFeedetlSn(parentFeedetlSn, nextSeq))) {
                nextSeq++;
            }
            String feedetlSn = buildChildFeedetlSn(parentFeedetlSn, nextSeq);
            nextSeq++;
            usedFeedetlSns.add(feedetlSn);
            assigned.put(childId, feedetlSn);
        }
        return assigned;
    }

    /**
     * 子项账单 {@code feedetl_sn}：{@code 父流水.序号}（序号从 01 起）。
     *
     * <p>须满足省平台 2204/2301（≤30）与 3101 {@code rx_id}（现场校验 1～30）；
     * 同父 charge 内按展开顺序唯一。</p>
     *
     * @param parentFeedetlSn 父费用流水号
     * @param childSeq        子项序号（从 1 起）
     * @return 子项费用流水号
     */
    private static String buildChildFeedetlSn(String parentFeedetlSn, int childSeq) {
        String suffix;
        if (childSeq < 100) {
            suffix = String.format("%02d", childSeq);
        } else {
            suffix = String.valueOf(childSeq);
        }
        String sn = parentFeedetlSn + "." + suffix;
        // Gate：超长拒绝，禁止静默截断导致平台重号/拒收
        if (sn.length() > FEDETL_SN_MAX_LEN) {
            throw new BusinessException(
                ErrorCodeConstants.CHARGE_ITEM_INVALID_ARGUMENT,
                "子项费用流水号超长（上限 "
                    + FEDETL_SN_MAX_LEN
                    + "）："
                    + sn
                    + "，请缩短父收费项 busNo");
        }
        return sn;
    }
}

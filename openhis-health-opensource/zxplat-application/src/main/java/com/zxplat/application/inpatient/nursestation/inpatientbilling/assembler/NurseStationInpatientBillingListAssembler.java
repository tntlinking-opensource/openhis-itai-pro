/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.application.inpatient.nursestation.inpatientbilling.assembler;

import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationPricedOrderRowDto;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationPricingPatientGroupDto;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.dto.NurseStationSupplementParentOrderRowDto;
import com.zxplat.application.inpatient.nursestation.inpatientbilling.mapper.NurseStationInpatientBillingMapper;
import com.zxplat.application.inpatient.nursestation.orderaudit.support.NurseStationOrderViewListAssembler;
import com.zxplat.application.inpatient.nursestation.orderaudit.dto.NurseStationOrderViewDisplayContext;
import com.zxplat.application.inpatient.nursestation.orderaudit.dto.NurseStationOrderViewDisplayCore;
import com.zxplat.application.inpatient.nursestation.orderaudit.dto.NurseStationOrderViewListDetailIndex;
import com.zxplat.application.shared.nursestation.InpatientNurseStationAnesthesiaApplyScopeSupport;
import com.zxplat.application.shared.nursestation.InpatientNurseStationSurgeryApplyScopeSupport;
import com.zxplat.domain.administration.chargeitem.entity.ChargeItem;
import com.zxplat.domain.administration.practitioner.entity.Practitioner;
import com.zxplat.domain.administration.practitioner.service.PractitionerQueryService;
import com.zxplat.domain.medication.medicationrequest.queries.model.MedicationRequestListQueryModel;
import com.zxplat.application.shared.advice.InpatientOrderListSkeleton;
import com.zxplat.domain.share.product.dto.ProductDefinitionDisplayDto;
import com.zxplat.application.shared.product.ProductDefinitionDisplayTerminologyAssembler;
import com.zxplat.domain.share.query.ProductDefinitionBatchLookup;
import com.zxplat.domain.share.utils.ProductDefinitionKeyUtil;
import com.zxplat.domain.share.constants.GeneralSharedConstants;
import com.zxplat.domain.share.constants.InpatientNurseStationConstants;
import com.zxplat.domain.share.constants.ReadModelOrderTypeConstants;
import com.zxplat.domain.share.constants.ServiceRequestCategoryConstants;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.workflow.devicerequest.queries.model.DeviceRequestListModel;
import com.zxplat.domain.workflow.devicerequest.service.DeviceRequestQueryService;
import com.zxplat.domain.workflow.servicerequest.service.ServiceRequestQueryService;
import com.zxplat.domain.share.enums.ChargeItemStatus;
import com.zxplat.domain.share.enums.DispenseStatus;
import com.zxplat.domain.share.enums.GenerateSource;
import com.zxplat.domain.share.utils.EnumUtil;
import com.zxplat.domain.workflow.servicerequest.queries.model.ServiceRequestListModel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import com.zxplat.framework.core.application.util.StringUtils;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * IF-IP-PRC-03/05 列表装配（委托 {@link NurseStationOrderViewListAssembler}）。
 *
 * <p>已划价：ProductDefinition 批量展示名 + Charge/Dispense 状态 + {@code based_on_*}；补费父医嘱：与医嘱视图同构展示核心。</p>
 */
@Component
@RequiredArgsConstructor
public class NurseStationInpatientBillingListAssembler {

    private final NurseStationOrderViewListAssembler orderViewListAssembler;
    private final NurseStationInpatientBillingMapper nurseStationInpatientBillingMapper;
    private final ProductDefinitionDisplayTerminologyAssembler productDefinitionDisplayTerminologyAssembler;
    private final ServiceRequestQueryService serviceRequestQueryService;
    private final DeviceRequestQueryService deviceRequestQueryService;
    /** 划价/补费操作人姓名批量解析。 */
    private final PractitionerQueryService practitionerQueryService;
    /** 麻醉申请方号口径（护士站医嘱计费剔除麻醉父项）。 */
    private final InpatientNurseStationAnesthesiaApplyScopeSupport anesthesiaApplyScopeSupport;
    /** 手术工作站父项口径（剔除申请单术式 / 手术嘱托；保留临时医嘱裸类目 24）。 */
    private final InpatientNurseStationSurgeryApplyScopeSupport surgeryApplyScopeSupport;

    /**
     * 已划价列表行展示事实（产品名、数量、单位、患者、操作人；OrderInfo 缺字段时回源写表）。
     */
    @Getter
    @Setter
    public static class PricedOrderRowFacts {
        private Long patientId;
        private BigDecimal quantity;
        private String unitCode;
        private String unitDisplay;
        private String productDisplayName;
        /** 划价/补费操作人主键（请求 requester_id）。 */
        private Long requesterId;
        /** 划价/补费操作人姓名。 */
        private String requesterName;
        /** 上级医嘱来源表（补费；OrderInfo 缺省时回源写表）。 */
        private String basedOnTable;
        /** 上级医嘱来源主键（补费）。 */
        private Long basedOnId;
    }

    /**
     * 已划价列表：批量补齐展示字段（OrderInfo + 域查询 + ProductDefinition）。
     *
     * @param skeleton OrderInfo 护士划价骨架
     * @return orderId → 展示事实
     */
    public Map<Long, PricedOrderRowFacts> buildPricedRowFactsByOrderId(List<InpatientOrderListSkeleton> skeleton) {
        Map<Long, PricedOrderRowFacts> factsByOrderId = new HashMap<>();
        if (skeleton == null || skeleton.isEmpty()) {
            return factsByOrderId;
        }
        Set<Long> serviceIds = new LinkedHashSet<>();
        Set<Long> deviceIds = new LinkedHashSet<>();
        for (InpatientOrderListSkeleton row : skeleton) {
            if (row == null || row.getOrderId() == null) {
                continue;
            }
            if (ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(row.getOrderType())) {
                serviceIds.add(row.getOrderId());
            } else if (ReadModelOrderTypeConstants.DEVICE_REQUEST.equals(row.getOrderType())) {
                deviceIds.add(row.getOrderId());
            }
        }
        Map<Long, ServiceRequestListModel> serviceById = serviceRequestQueryService.mapListModelsByIds(serviceIds);
        Map<Long, DeviceRequestListModel> deviceById = deviceRequestQueryService.mapListModelsByIds(deviceIds);
        Set<Long> activityIds = new LinkedHashSet<>();
        Set<Long> deviceDefIds = new LinkedHashSet<>();
        for (InpatientOrderListSkeleton row : skeleton) {
            if (row == null || row.getOrderId() == null) {
                continue;
            }
            PricedOrderRowFacts facts = new PricedOrderRowFacts();
            if (row.getPatientId() != null) {
                facts.setPatientId(row.getPatientId());
            }
            if (row.getQuantity() != null) {
                facts.setQuantity(row.getQuantity());
            }
            if (StringUtils.isNotEmpty(row.getUnitCode())) {
                facts.setUnitCode(row.getUnitCode());
            }
            // Pre：骨架 requester 作操作人初值；域明细有值时覆盖
            if (row.getRequesterId() != null) {
                facts.setRequesterId(row.getRequesterId());
            }
            if (ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(row.getOrderType())) {
                ServiceRequestListModel svc = serviceById.get(row.getOrderId());
                if (StringUtils.isNotEmpty(row.getBasedOnTable())) {
                    facts.setBasedOnTable(row.getBasedOnTable());
                }
                if (row.getBasedOnId() != null) {
                    facts.setBasedOnId(row.getBasedOnId());
                }
                if (svc != null) {
                    if (facts.getPatientId() == null) {
                        facts.setPatientId(svc.getPatientId());
                    }
                    if (facts.getQuantity() == null) {
                        facts.setQuantity(svc.getQuantity());
                    }
                    if (StringUtils.isEmpty(facts.getUnitCode())) {
                        facts.setUnitCode(svc.getUnitCode());
                    }
                    if (StringUtils.isEmpty(facts.getBasedOnTable()) && StringUtils.isNotEmpty(svc.getBasedOnTable())) {
                        facts.setBasedOnTable(svc.getBasedOnTable());
                    }
                    if (facts.getBasedOnId() == null && svc.getBasedOnId() != null) {
                        facts.setBasedOnId(svc.getBasedOnId());
                    }
                    // 业务：划价/补费操作人取请求申请人（与手动补费一致）
                    if (svc.getRequesterId() != null) {
                        facts.setRequesterId(svc.getRequesterId());
                    }
                    Long activityId = row.getActivityId();
                    if (activityId == null) {
                        activityId = svc.getActivityId();
                    }
                    if (activityId != null) {
                        activityIds.add(activityId);
                    }
                } else if (row.getActivityId() != null) {
                    activityIds.add(row.getActivityId());
                }
            } else if (ReadModelOrderTypeConstants.DEVICE_REQUEST.equals(row.getOrderType())) {
                DeviceRequestListModel dev = deviceById.get(row.getOrderId());
                if (StringUtils.isNotEmpty(row.getDevBasedOnTable())) {
                    facts.setBasedOnTable(row.getDevBasedOnTable());
                } else if (StringUtils.isNotEmpty(row.getBasedOnTable())) {
                    facts.setBasedOnTable(row.getBasedOnTable());
                }
                if (row.getDevBasedOnId() != null) {
                    facts.setBasedOnId(row.getDevBasedOnId());
                } else if (row.getBasedOnId() != null) {
                    facts.setBasedOnId(row.getBasedOnId());
                }
                if (dev != null) {
                    if (facts.getPatientId() == null) {
                        facts.setPatientId(dev.getPatientId());
                    }
                    if (facts.getQuantity() == null) {
                        facts.setQuantity(dev.getQuantity());
                    }
                    if (StringUtils.isEmpty(facts.getUnitCode())) {
                        facts.setUnitCode(dev.getUnitCode());
                    }
                    if (StringUtils.isEmpty(facts.getBasedOnTable()) && StringUtils.isNotEmpty(dev.getBasedOnTable())) {
                        facts.setBasedOnTable(dev.getBasedOnTable());
                    }
                    if (facts.getBasedOnId() == null && dev.getBasedOnId() != null) {
                        facts.setBasedOnId(dev.getBasedOnId());
                    }
                    if (dev.getRequesterId() != null) {
                        facts.setRequesterId(dev.getRequesterId());
                    }
                    Long deviceDefId = row.getDeviceDefId();
                    if (deviceDefId == null) {
                        deviceDefId = dev.getDeviceDefId();
                    }
                    if (deviceDefId != null) {
                        deviceDefIds.add(deviceDefId);
                    }
                } else if (row.getDeviceDefId() != null) {
                    deviceDefIds.add(row.getDeviceDefId());
                }
            }
            factsByOrderId.put(row.getOrderId(), facts);
        }
        List<ProductDefinitionBatchLookup> lookups = new ArrayList<>();
        for (Long id : activityIds) {
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(TableNameConstants.WKF_ACTIVITY_DEFINITION);
            lookup.setProductDefinitionId(id);
            lookups.add(lookup);
        }
        for (Long id : deviceDefIds) {
            ProductDefinitionBatchLookup lookup = new ProductDefinitionBatchLookup();
            lookup.setProductTableName(TableNameConstants.ADM_DEVICE_DEFINITION);
            lookup.setProductDefinitionId(id);
            lookups.add(lookup);
        }
        Map<String, ProductDefinitionDisplayDto> products;
        if (lookups.isEmpty()) {
            products = Map.of();
        } else {
            products = productDefinitionDisplayTerminologyAssembler.loadAsMap(lookups);
        }
        // Asm：批量补操作人姓名，供医嘱计费/已划价「谁补的」展示
        Set<Long> requesterIds = new LinkedHashSet<>();
        for (PricedOrderRowFacts facts : factsByOrderId.values()) {
            if (facts != null && facts.getRequesterId() != null) {
                requesterIds.add(facts.getRequesterId());
            }
        }
        Map<Long, String> requesterNameById = this.loadPractitionerNames(requesterIds);
        for (PricedOrderRowFacts facts : factsByOrderId.values()) {
            if (facts == null || facts.getRequesterId() == null) {
                continue;
            }
            String name = requesterNameById.get(facts.getRequesterId());
            if (StringUtils.isNotEmpty(name)) {
                facts.setRequesterName(name);
            }
        }
        for (InpatientOrderListSkeleton row : skeleton) {
            if (row == null || row.getOrderId() == null) {
                continue;
            }
            PricedOrderRowFacts facts = factsByOrderId.get(row.getOrderId());
            if (facts == null) {
                continue;
            }
            String table;
            Long defId;
            if (ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(row.getOrderType())) {
                table = TableNameConstants.WKF_ACTIVITY_DEFINITION;
                defId = row.getActivityId();
                if (defId == null) {
                    ServiceRequestListModel svc = serviceById.get(row.getOrderId());
                    if (svc != null) {
                        defId = svc.getActivityId();
                    }
                }
            } else if (ReadModelOrderTypeConstants.DEVICE_REQUEST.equals(row.getOrderType())) {
                table = TableNameConstants.ADM_DEVICE_DEFINITION;
                defId = row.getDeviceDefId();
                if (defId == null) {
                    DeviceRequestListModel dev = deviceById.get(row.getOrderId());
                    if (dev != null) {
                        defId = dev.getDeviceDefId();
                    }
                }
            } else {
                continue;
            }
            if (defId == null) {
                continue;
            }
            String key = ProductDefinitionKeyUtil.buildCompositeKey(table, defId);
            ProductDefinitionDisplayDto product = products.get(key);
            if (product != null) {
                facts.setProductDisplayName(product.getProductName());
                facts.setUnitDisplay(this.resolveUnitDisplay(product, facts.getUnitCode()));
            }
        }
        return factsByOrderId;
    }

    /**
     * 批量解析医务人员姓名（划价/补费操作人展示）。
     *
     * @param ids 医务人员主键集合
     * @return id → 姓名；无命中时为空 Map
     */
    private Map<Long, String> loadPractitionerNames(Set<Long> ids) {
        Map<Long, String> map = new HashMap<>();
        if (ids == null || ids.isEmpty()) {
            return map;
        }
        List<Practitioner> list = practitionerQueryService.findAllByIds(ids);
        if (list == null || list.isEmpty()) {
            return map;
        }
        for (Practitioner practitioner : list) {
            if (practitioner == null || practitioner.getId() == null) {
                continue;
            }
            if (StringUtils.isEmpty(practitioner.getName())) {
                continue;
            }
            map.put(practitioner.getId(), practitioner.getName());
        }
        return map;
    }

    /**
     * 按产品读模型与单位 code 解析单位展示名。
     *
     * @param product  产品定义读模型
     * @param unitCode 单位 code
     * @return 展示名；无匹配时返回 null
     */
    private String resolveUnitDisplay(ProductDefinitionDisplayDto product, String unitCode) {
        if (product == null || StringUtils.isEmpty(unitCode)) {
            return null;
        }
        if (unitCode.equals(product.getPackageUnitCode())) {
            return product.getPackageUnitCodeDictText();
        }
        if (unitCode.equals(product.getSplitUnitCode())) {
            return product.getSplitUnitCodeDictText();
        }
        if (unitCode.equals(product.getPurchaseUnitCode())) {
            return product.getPurchaseUnitCodeDictText();
        }
        return null;
    }

    /**
     * 补费父医嘱分组列表（按 encounter 分组，组内按开立时间倒序）。
     *
     * @param skeleton       OrderInfo 父医嘱骨架
     * @param medByEncounter 就诊 → 药品明细
     * @param svcByEncounter 就诊 → 诊疗明细
     * @return 按患者/就诊分组的父医嘱行
     */
    public List<NurseStationPricingPatientGroupDto> assembleSupplementParentGroups(
        List<InpatientOrderListSkeleton> skeleton,
        Map<Long, List<MedicationRequestListQueryModel>> medByEncounter,
        Map<Long, List<ServiceRequestListModel>> svcByEncounter) {
        if (skeleton == null || skeleton.isEmpty()) {
            return new ArrayList<>();
        }
        // 与医嘱视图共用索引与展示上下文，保证补费列表与校对/执行口径一致
        NurseStationOrderViewListDetailIndex index =
            orderViewListAssembler.indexEncounterDetails(skeleton, medByEncounter, svcByEncounter);
        NurseStationOrderViewDisplayContext ctx = orderViewListAssembler.prepareDisplayContext(index);
        Map<Long, List<NurseStationSupplementParentOrderRowDto>> byEncounter = new LinkedHashMap<>();
        for (InpatientOrderListSkeleton order : skeleton) {
            if (order == null || order.getEncounterId() == null) {
                continue;
            }
            // 转科/出院/护理类不经医嘱计费 Tab 补费（与执行/ATD 同源；护理费由自动滚费 BR-IP-ARG-009 驱动）
            if (this.shouldExcludeSupplementParentOrder(order, index)) {
                continue;
            }
            NurseStationSupplementParentOrderRowDto row = this.mapSupplementRow(order, index, ctx);
            if (row == null) {
                continue;
            }
            byEncounter.computeIfAbsent(order.getEncounterId(), k -> new ArrayList<>()).add(row);
        }
        List<NurseStationPricingPatientGroupDto> groups = new ArrayList<>();
        for (Map.Entry<Long, List<NurseStationSupplementParentOrderRowDto>> entry : byEncounter.entrySet()) {
            NurseStationPricingPatientGroupDto group = new NurseStationPricingPatientGroupDto();
            group.setEncounterId(entry.getKey());
            group.setOrders(this.sortSupplementRows(entry.getValue()));
            groups.add(group);
        }
        return groups;
    }

    /**
     * 已划价列表分组（Charge 金额、划价模式、耗材发放状态）。
     *
     * @param skeleton               OrderInfo 已划价骨架
     * @param chargeByServiceId      服务 id → Charge 列表
     * @param dispenseIdsByDeviceReqId 耗材请求 id → 发放 id 列表
     * @param primaryDispenseStatusByDeviceReqId 耗材请求 id → 主发放状态码
     * @param pricedRowFactsByOrderId orderId → 展示事实
     * @param recordedTimeByServiceRequestId 诊疗请求 id → Procedure.recorded_time（客户可见）
     * @param displayTimeByDeviceRequestId   耗材请求 id → 发放/拣配展示时刻（客户可见）
     * @param pricingChargeSourceEnum Charge 分轨码（nurse/surgery/anesthesia-pricing）；空则护士站默认
     * @return 按 encounter 分组的已划价行
     */
    public List<NurseStationPricingPatientGroupDto> assemblePricedOrderGroups(
        List<InpatientOrderListSkeleton> skeleton,
        Map<Long, List<ChargeItem>> chargeByServiceId,
        Map<Long, List<Long>> dispenseIdsByDeviceReqId,
        Map<Long, String> primaryDispenseStatusByDeviceReqId,
        Map<Long, PricedOrderRowFacts> pricedRowFactsByOrderId,
        Map<Long, LocalDateTime> recordedTimeByServiceRequestId,
        Map<Long, LocalDateTime> displayTimeByDeviceRequestId,
        String pricingChargeSourceEnum) {
        if (skeleton == null || skeleton.isEmpty()) {
            return new ArrayList<>();
        }
        // Pre：空分轨回落护士划价，禁止误用整族串页
        String chargeSourceScope = this.resolvePricingChargeSourceScope(pricingChargeSourceEnum);
        Map<Long, List<NurseStationPricedOrderRowDto>> byEncounter = new LinkedHashMap<>();
        for (InpatientOrderListSkeleton order : skeleton) {
            if (order == null || order.getEncounterId() == null) {
                continue;
            }
            NurseStationPricedOrderRowDto row = this.mapPricedRow(
                order, chargeByServiceId, dispenseIdsByDeviceReqId, primaryDispenseStatusByDeviceReqId,
                pricedRowFactsByOrderId, recordedTimeByServiceRequestId, displayTimeByDeviceRequestId,
                chargeSourceScope);
            if (row == null) {
                continue;
            }
            byEncounter.computeIfAbsent(order.getEncounterId(), k -> new ArrayList<>()).add(row);
        }
        List<NurseStationPricingPatientGroupDto> groups = new ArrayList<>();
        for (Map.Entry<Long, List<NurseStationPricedOrderRowDto>> entry : byEncounter.entrySet()) {
            NurseStationPricingPatientGroupDto group = new NurseStationPricingPatientGroupDto();
            group.setEncounterId(entry.getKey());
            group.setPricedOrders(this.sortPricedRows(entry.getValue()));
            groups.add(group);
        }
        return groups;
    }

    /**
     * 解析已划价/冲销 Charge 分轨码（三方互斥）。
     *
     * @param pricingChargeSourceEnum 请求分轨；可空
     * @return 非空 nurse-pricing / surgery-pricing / anesthesia-pricing
     */
    public String resolvePricingChargeSourceScope(String pricingChargeSourceEnum) {
        String raw = StringUtils.trimToNull(pricingChargeSourceEnum);
        // 空：护士站住院记账默认仅护士划价
        if (raw == null) {
            return GenerateSource.NURSE_PRICING.getCode();
        }
        if (GenerateSource.NURSE_PRICING.getCode().equals(raw)
            || GenerateSource.SURGERY_PRICING.getCode().equals(raw)
            || GenerateSource.ANESTHESIA_PRICING.getCode().equals(raw)) {
            return raw;
        }
        // 非法码回落护士站，避免误开整族
        return GenerateSource.NURSE_PRICING.getCode();
    }

    /**
     * 补费父医嘱是否排除（转科/出院/护理 + 手麻父项）。
     *
     * <p>转科/出院/护理与 IF-IP-EXE-01、ATD-03 同源。主术式补费迁手术站（**BR-IP-PRC-036**）；
     * 麻醉诊疗/AA 不作补费父项（麻醉仅工作站直接划价）。护士站「医嘱计费」不再列出上述行，
     * 已划价列表一律按 Charge {@code generate_source} 分轨，不刷历史。</p>
     *
     * @param order 列表骨架
     * @param index 医嘱明细索引
     * @return true 表示不进入 IF-IP-PRC-03 列表
     */
    private boolean shouldExcludeSupplementParentOrder(
        InpatientOrderListSkeleton order,
        NurseStationOrderViewListDetailIndex index) {
        if (!ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(order.getOrderType())) {
            return false;
        }
        Long requestId = orderViewListAssembler.resolveRequestId(order);
        ServiceRequestListModel svcDetail = index.getSvcDetailById().get(requestId);
        String serviceCategory = orderViewListAssembler.resolveServiceCategoryEnum(order, svcDetail);
        // 转科/出院/护理：不经医嘱计费 Tab
        if (orderViewListAssembler.isExcludedFromNurseStationExecuteList(serviceCategory)) {
            return true;
        }
        // 手麻父项：迁工作站，护士站医嘱计费不再挂入口
        return this.isHandMazuSupplementParent(order, svcDetail, serviceCategory);
    }

    /**
     * 是否手术/麻醉补费父项（列表侧；<strong>不含</strong>术前嘱托、临时医嘱裸类目 24）。
     *
     * <p>与写核手麻父项口径对齐：国临术式 PD / 手术嘱托 / 麻醉诊疗；术前嘱托与临时医嘱开的
     * 手术收费项（类目 24 无 PD）仍可走护士站普通补费（{@code nurse-pricing}）。</p>
     *
     * @param order           列表骨架
     * @param svcDetail       诊疗明细；可空
     * @param serviceCategory 已解析类目 code；可空
     * @return true=手术工作站父项或麻醉诊疗父项，应从护士站 IF-IP-PRC-03 剔除
     */
    private boolean isHandMazuSupplementParent(
        InpatientOrderListSkeleton order,
        ServiceRequestListModel svcDetail,
        String serviceCategory) {
        String category = StringUtils.trimToNull(serviceCategory);
        // 麻醉诊疗类目 25
        if (ServiceRequestCategoryConstants.SERVICE_CATEGORY_ANESTHESIA.equals(category)) {
            return true;
        }
        // 手术工作站父项（PD 术式 / 手术嘱托）；裸类目 24 临时医嘱不剔除
        if (svcDetail != null && this.surgeryApplyScopeSupport.matchesSurgeryApply(svcDetail)) {
            return true;
        }
        String prescriptionNo = null;
        if (order != null) {
            prescriptionNo = order.getPrescriptionNo();
        }
        if (svcDetail != null && StringUtils.isEmpty(prescriptionNo)) {
            prescriptionNo = svcDetail.getPrescriptionNo();
        }
        // AA 方号麻醉申请诊疗（无类目 25 时的兼容口径）
        return anesthesiaApplyScopeSupport.matchesAnesthesiaApply(prescriptionNo);
    }

    /**
     * 单条父医嘱骨架 → 补费列表行（委托 OrderView 展示核心）。
     *
     * @param order   OrderInfo 行
     * @param index   就诊明细索引
     * @param ctx     展示上下文
     * @return 补费父医嘱行；非药/诊类型返回 null
     */
    private NurseStationSupplementParentOrderRowDto mapSupplementRow(
        InpatientOrderListSkeleton order,
        NurseStationOrderViewListDetailIndex index,
        NurseStationOrderViewDisplayContext ctx) {
        Long requestId = orderViewListAssembler.resolveRequestId(order);
        NurseStationOrderViewDisplayCore core;
        if (ReadModelOrderTypeConstants.MED_REQUEST.equals(order.getOrderType())) {
            core = orderViewListAssembler.buildMedicationDisplayCore(
                order, index.getMedDetailById().get(requestId), ctx);
        } else if (ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(order.getOrderType())) {
            core = orderViewListAssembler.buildServiceDisplayCore(
                order, index.getSvcDetailById().get(requestId), ctx);
        } else {
            return null;
        }
        if (core == null) {
            return null;
        }
        NurseStationSupplementParentOrderRowDto row = new NurseStationSupplementParentOrderRowDto();
        row.setListRowKey(core.getListRowKey());
        row.setRequestId(core.getRequestId());
        row.setOrderType(core.getOrderType());
        row.setEncounterId(core.getEncounterId());
        row.setPatientId(core.getPatientId());
        row.setStatusEnum(core.getStatusEnum());
        row.setStatusDisplay(core.getStatusDisplay());
        row.setTherapyEnum(core.getTherapyEnum());
        row.setTherapyDisplay(core.getTherapyDisplay());
        row.setAdviceDisplayName(core.getAdviceDisplayName());
        row.setSpecificationText(core.getSpecificationText());
        row.setDosageDisplay(core.getDosageDisplay());
        row.setUsageDisplay(core.getUsageDisplay());
        row.setFrequencyDisplay(core.getFrequencyDisplay());
        row.setReqOpenedTime(core.getReqOpenedTime());
        row.setReqAuthoredTime(core.getReqAuthoredTime());
        row.setStopTime(core.getStopTime());
        row.setRequesterName(core.getRequesterName());
        row.setStopperId(core.getStopperId());
        row.setStopperName(core.getStopperName());
        row.setPerformerLocationDisplay(core.getPerformerLocationDisplay());
        row.setCategoryEnum(core.getCategoryEnum());
        row.setGroupId(core.getGroupId());
        row.setGroupNo(core.getGroupNo());
        row.setSortNumber(core.getSortNumber());
        return row;
    }

    /**
     * 单条已划价骨架 → 列表行（Charge、模式、父医嘱摘要、耗材发放）。
     *
     * @param order                    OrderInfo 行
     * @param chargeByServiceId        服务 id → Charge
     * @param dispenseIdsByDeviceReqId 耗材发放索引
     * @param primaryDispenseStatusByDeviceReqId 主发放状态码
     * @param pricedRowFactsByOrderId   展示事实
     * @param chargeSourceScope         本站允许的 Charge generate_source
     * @return 已划价行；无本站 Charge 则 null（异域划价不串页）
     */
    private NurseStationPricedOrderRowDto mapPricedRow(
        InpatientOrderListSkeleton order,
        Map<Long, List<ChargeItem>> chargeByServiceId,
        Map<Long, List<Long>> dispenseIdsByDeviceReqId,
        Map<Long, String> primaryDispenseStatusByDeviceReqId,
        Map<Long, PricedOrderRowFacts> pricedRowFactsByOrderId,
        Map<Long, LocalDateTime> recordedTimeByServiceRequestId,
        Map<Long, LocalDateTime> displayTimeByDeviceRequestId,
        String chargeSourceScope) {
        Long serviceId = order.getOrderId();
        if (ReadModelOrderTypeConstants.DEVICE_REQUEST.equals(order.getOrderType())) {
            serviceId = order.getOrderId();
        }
        // Charge 与 service_request / device_request 同 id 关联；读侧已 excludeSupersededSettledLines，此处仅按状态择优
        List<ChargeItem> charges = chargeByServiceId.get(serviceId);
        // 净额已冲销为 0 的本站划价行不进已划价列表（BR-IP-PRC-024 冲销后剔除）
        if (this.isScopedPricingFullyOffset(charges, chargeSourceScope)) {
            return null;
        }
        ChargeItem charge = this.resolvePrimaryLinkedCharge(charges, chargeSourceScope);
        // 无本站分轨 Charge：异域划价（手术/麻醉/护士）不进本页
        if (charge == null) {
            return null;
        }
        NurseStationPricedOrderRowDto row = new NurseStationPricedOrderRowDto();
        row.setListRowKey(String.valueOf(order.getOrderId()) + GeneralSharedConstants.PRODUCT_DEFINITION_COMPOSITE_KEY_SEPARATOR
            + order.getOrderType());
        row.setOrderId(order.getOrderId());
        row.setOrderType(order.getOrderType());
        row.setEncounterId(order.getEncounterId());
        PricedOrderRowFacts facts = null;
        if (pricedRowFactsByOrderId != null) {
            facts = pricedRowFactsByOrderId.get(order.getOrderId());
        }
        if (facts != null && facts.getPatientId() != null) {
            row.setPatientId(facts.getPatientId());
        } else {
            row.setPatientId(order.getPatientId());
        }
        if (facts != null && StringUtils.isNotEmpty(facts.getProductDisplayName())) {
            row.setProductDisplayName(facts.getProductDisplayName());
        } else {
            row.setProductDisplayName(order.getOrderType());
        }
        // Asm：补费/划价操作人（医嘱计费子行「谁补的」）
        if (facts != null && StringUtils.isNotEmpty(facts.getRequesterName())) {
            row.setRequesterName(facts.getRequesterName());
        }
        if (facts != null && facts.getQuantity() != null) {
            row.setQuantity(facts.getQuantity());
        } else {
            row.setQuantity(order.getQuantity());
        }
        if (facts != null && StringUtils.isNotEmpty(facts.getUnitCode())) {
            row.setUnitCode(facts.getUnitCode());
        } else {
            row.setUnitCode(order.getUnitCode());
        }
        if (facts != null && StringUtils.isNotEmpty(facts.getUnitDisplay())) {
            row.setUnitDisplay(facts.getUnitDisplay());
        }
        // 客户可见划价时间：诊疗 recorded_time / 耗材发放时间（BR-IP-PRC-030）
        row.setPricedTime(this.resolvePricedTime(
            order, charge, recordedTimeByServiceRequestId, displayTimeByDeviceRequestId));
        if (charge != null) {
            row.setUnitPrice(charge.getUnitPrice());
            row.setTotalPrice(charge.getTotalPrice());
            row.setChargeStatusEnum(charge.getStatusEnum());
            ChargeItemStatus status = EnumUtil.fromCode(ChargeItemStatus.class, charge.getStatusEnum());
            if (status != null) {
                row.setChargeStatusDisplay(status.getDisplay());
            }
        }
        // 无 based_on 为直接划价，否则为医嘱补费并挂父医嘱展示名
        String modeCode = nurseStationInpatientBillingMapper.resolvePricingMode(order);
        row.setPricingModeCode(modeCode);
        if (InpatientNurseStationConstants.PRICING_MODE_DIRECT.equals(modeCode)) {
            row.setPricingModeDisplay("直接划价");
        } else {
            row.setPricingModeDisplay("医嘱补费");
            String basedOnTable = null;
            Long basedOnId = null;
            if (facts != null && StringUtils.isNotEmpty(facts.getBasedOnTable())) {
                basedOnTable = facts.getBasedOnTable();
            }
            if (facts != null && facts.getBasedOnId() != null) {
                basedOnId = facts.getBasedOnId();
            }
            if (StringUtils.isEmpty(basedOnTable)) {
                if (ReadModelOrderTypeConstants.DEVICE_REQUEST.equals(order.getOrderType())
                    && StringUtils.isNotEmpty(order.getDevBasedOnTable())) {
                    basedOnTable = order.getDevBasedOnTable();
                } else {
                    basedOnTable = order.getBasedOnTable();
                }
            }
            if (basedOnId == null) {
                if (ReadModelOrderTypeConstants.DEVICE_REQUEST.equals(order.getOrderType())
                    && order.getDevBasedOnId() != null) {
                    basedOnId = order.getDevBasedOnId();
                } else {
                    basedOnId = order.getBasedOnId();
                }
            }
            row.setBasedOnTable(basedOnTable);
            row.setBasedOnId(basedOnId);
        }
        if (ReadModelOrderTypeConstants.DEVICE_REQUEST.equals(order.getOrderType())) {
            List<Long> dispenseIds = dispenseIdsByDeviceReqId.get(serviceId);
            if (dispenseIds != null && !dispenseIds.isEmpty()) {
                String statusCode = null;
                if (primaryDispenseStatusByDeviceReqId != null) {
                    statusCode = primaryDispenseStatusByDeviceReqId.get(serviceId);
                }
                if (statusCode == null) {
                    statusCode = DispenseStatus.PREPARATION.getCode();
                }
                row.setDispenseStatusEnum(statusCode);
                DispenseStatus status = EnumUtil.fromCode(DispenseStatus.class, statusCode);
                if (status != null) {
                    row.setDispenseStatusDisplay(status.getDisplay());
                }
            }
        }
        return row;
    }

    /**
     * 择优关联费用：仅本站分轨 Charge；优先未冲销正向待结算，其次同码任意态父账单。
     *
     * @param charges           同锚点费用列表
     * @param chargeSourceScope 本站允许的 generate_source
     * @return 主展示费用；无本站分轨则 null
     */
    private ChargeItem resolvePrimaryLinkedCharge(List<ChargeItem> charges, String chargeSourceScope) {
        if (charges == null || charges.isEmpty() || StringUtils.isEmpty(chargeSourceScope)) {
            return null;
        }
        String pendingCode = ChargeItemStatus.PENDING_SETTLEMENT.getCode();
        Set<Long> offsetSourceIds = new HashSet<>();
        for (ChargeItem row : charges) {
            // 仅同码冲销负向留痕计入已冲销源
            if (row == null || !row.isPricingOffsetLine()) {
                continue;
            }
            if (!chargeSourceScope.equals(row.getGenerateSourceEnum())) {
                continue;
            }
            if (!pendingCode.equals(row.getStatusEnum())) {
                continue;
            }
            offsetSourceIds.add(row.getRefundId());
        }
        for (ChargeItem row : charges) {
            if (row == null || !pendingCode.equals(row.getStatusEnum())) {
                continue;
            }
            // 子项账单不作为划价主展示行（开立/划价只见父项）
            if (row.getParentId() != null) {
                continue;
            }
            // 仅本站分轨正向未冲销行（含反结再生正向）
            if (chargeSourceScope.equals(row.getGenerateSourceEnum())
                && !row.isPricingOffsetLine()
                && row.getQuantityValue() != null
                && row.getQuantityValue().signum() > 0
                && !offsetSourceIds.contains(row.getId())) {
                return row;
            }
        }
        // 回落：同码待结算父账单
        for (ChargeItem row : charges) {
            if (row != null
                && pendingCode.equals(row.getStatusEnum())
                && row.getParentId() == null
                && chargeSourceScope.equals(row.getGenerateSourceEnum())) {
                return row;
            }
        }
        // 再回落：同码任意状态父账单（已结算展示）
        for (ChargeItem row : charges) {
            if (row != null
                && row.getParentId() == null
                && chargeSourceScope.equals(row.getGenerateSourceEnum())) {
                return row;
            }
        }
        return null;
    }

    /**
     * 判定本站分轨划价是否已整行冲销（同码父账单净额为 0）。
     *
     * <p>轧差须覆盖<strong>待结算与已结算</strong>（含拟退/已退）：冲销后出院结算时正负行均变
     * {@code SETTLED}，若只轧 {@code PENDING_SETTLEMENT} 会把已对冲的「J型导管」等仍挂回已划价/手术展开
     * （违反 {@code BR-IP-PRC-024}）。须同时见到冲销负向留痕，避免零价正向被误剔。</p>
     *
     * @param charges           同锚点费用列表
     * @param chargeSourceScope 本站允许的 generate_source
     * @return true 表示已完全冲销，应从已划价列表剔除
     */
    private boolean isScopedPricingFullyOffset(List<ChargeItem> charges, String chargeSourceScope) {
        if (charges == null || charges.isEmpty() || StringUtils.isEmpty(chargeSourceScope)) {
            return false;
        }
        BigDecimal netTotal = BigDecimal.ZERO;
        boolean hasScopedCharge = false;
        boolean hasOffsetLine = false;
        for (ChargeItem row : charges) {
            if (row == null) {
                continue;
            }
            // 子项账单不计入划价净额（与父账单双计会冲不掉）
            if (row.getParentId() != null) {
                continue;
            }
            // 仅本站分轨（护士/手术/麻醉互不轧差）
            if (!chargeSourceScope.equals(row.getGenerateSourceEnum())) {
                continue;
            }
            // 待结/已结/拟退/已退均参与轧差；冲销后结算正负同为 SETTLED
            if (!this.isPricingListNetStatus(row.getStatusEnum())) {
                continue;
            }
            hasScopedCharge = true;
            if (row.isPricingOffsetLine()) {
                hasOffsetLine = true;
            }
            if (row.getTotalPrice() != null) {
                netTotal = netTotal.add(row.getTotalPrice());
            }
        }
        // 无本站有效行、或未见冲销负向、或净额非 0：保留展示
        if (!hasScopedCharge || !hasOffsetLine) {
            return false;
        }
        return netTotal.signum() == 0;
    }

    /**
     * 已划价列表冲销轧差纳入的费用状态（待结 + 结算后正负成对）。
     *
     * @param statusEnum ChargeItem.status_enum
     * @return true 时计入净额
     */
    private boolean isPricingListNetStatus(String statusEnum) {
        if (StringUtils.isEmpty(statusEnum)) {
            return false;
        }
        if (ChargeItemStatus.PENDING_SETTLEMENT.getCode().equals(statusEnum)) {
            return true;
        }
        if (ChargeItemStatus.SETTLED.getCode().equals(statusEnum)) {
            return true;
        }
        if (ChargeItemStatus.REFUNDING.getCode().equals(statusEnum)) {
            return true;
        }
        return ChargeItemStatus.REFUNDED.getCode().equals(statusEnum);
    }

    /**
     * 划价客户可见时间：诊疗净剩 Procedure.recorded_time；耗材主发放 dispense/prepare；
     * 回落 Charge.occurrence → 骨架 createdAt → 开立时间（BR-IP-PRC-030）。
     *
     * @param order                          骨架行
     * @param charge                         主费用行
     * @param recordedTimeByServiceRequestId 诊疗 recorded 索引
     * @param displayTimeByDeviceRequestId   耗材发放展示时刻索引
     * @return 展示时刻；均空时 null
     */
    private LocalDateTime resolvePricedTime(
        InpatientOrderListSkeleton order,
        ChargeItem charge,
        Map<Long, LocalDateTime> recordedTimeByServiceRequestId,
        Map<Long, LocalDateTime> displayTimeByDeviceRequestId) {
        if (order == null) {
            return null;
        }
        Long orderId = order.getOrderId();
        // 诊疗：客户可见轴 = Procedure.recorded_time
        if (ReadModelOrderTypeConstants.SERVICE_REQUEST.equals(order.getOrderType())
            && recordedTimeByServiceRequestId != null
            && orderId != null) {
            LocalDateTime recorded = recordedTimeByServiceRequestId.get(orderId);
            if (recorded != null) {
                return recorded;
            }
        }
        // 耗材：客户可见轴 = 发放时间（dispense/prepare）
        if (ReadModelOrderTypeConstants.DEVICE_REQUEST.equals(order.getOrderType())
            && displayTimeByDeviceRequestId != null
            && orderId != null) {
            LocalDateTime dispenseDisplay = displayTimeByDeviceRequestId.get(orderId);
            if (dispenseDisplay != null) {
                return dispenseDisplay;
            }
        }
        // 回落：账单发生时间 → 骨架创建 → 开立（兼容历史无 Procedure/发放时刻）
        if (charge != null && charge.getOccurrenceTime() != null) {
            return charge.getOccurrenceTime();
        }
        if (order.getCreatedAt() != null) {
            return order.getCreatedAt();
        }
        return order.resolveOrderOpenedTime();
    }

    /**
     * 补费父医嘱组内排序：开立时间（{@code reqOpenedTime}，空回落签发）倒序。
     */
    private List<NurseStationSupplementParentOrderRowDto> sortSupplementRows(List<NurseStationSupplementParentOrderRowDto> rows) {
        List<NurseStationSupplementParentOrderRowDto> copy = new ArrayList<>(rows);
        copy.sort(Comparator
            .comparing(this::resolveSupplementSortTime, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(NurseStationSupplementParentOrderRowDto::getRequestId, Comparator.nullsLast(Comparator.naturalOrder())));
        return copy;
    }

    /**
     * 补费父医嘱排序时刻：优先开立，回落签发。
     *
     * @param row 父医嘱行
     * @return 排序时刻；均空时 null
     */
    private LocalDateTime resolveSupplementSortTime(NurseStationSupplementParentOrderRowDto row) {
        if (row == null) {
            return null;
        }
        if (row.getReqOpenedTime() != null) {
            return row.getReqOpenedTime();
        }
        return row.getReqAuthoredTime();
    }

    /**
     * 已划价组内排序：划价时间降序。
     */
    private List<NurseStationPricedOrderRowDto> sortPricedRows(List<NurseStationPricedOrderRowDto> rows) {
        List<NurseStationPricedOrderRowDto> copy = new ArrayList<>(rows);
        copy.sort(Comparator.comparing(
            NurseStationPricedOrderRowDto::getPricedTime, Comparator.nullsLast(Comparator.reverseOrder())));
        return copy;
    }
}

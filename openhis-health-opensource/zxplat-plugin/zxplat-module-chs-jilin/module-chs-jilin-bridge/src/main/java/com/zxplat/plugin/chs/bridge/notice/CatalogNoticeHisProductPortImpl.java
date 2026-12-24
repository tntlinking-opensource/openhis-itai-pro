/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.chs.bridge.notice;

import com.zxplat.plugin.chs.domain.notice.model.DisableHisProductsResult;
import com.zxplat.plugin.chs.domain.notice.model.HisMappedProduct;
import com.zxplat.plugin.chs.domain.notice.model.HisProductDisableResult;
import com.zxplat.plugin.chs.domain.notice.model.HisProductLvChange;
import com.zxplat.plugin.chs.domain.notice.port.CatalogNoticeHisProductPort;
import com.zxplat.plugin.chs.domain.share.enums.ListType;
import com.zxplat.domain.administration.chargeitemdefinition.service.ChargeItemDefinitionQueryService;
import com.zxplat.domain.administration.devicedefinition.entity.DeviceDefinition;
import com.zxplat.domain.administration.devicedefinition.repository.DeviceDefinitionRepository;
import com.zxplat.domain.medication.medicationdefinition.entity.MedicationDefinition;
import com.zxplat.domain.medication.medicationdefinition.repository.MedicationDefinitionRepository;
import com.zxplat.domain.share.constants.TableNameConstants;
import com.zxplat.domain.share.enums.PublicationStatus;
import com.zxplat.domain.workflow.activitydefinition.entity.ActivityDefinition;
import com.zxplat.domain.workflow.activitydefinition.repository.ActivityDefinitionRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 院内 MD/AD/DD {@code chrgitm_lv} 回写实现。
 * <p>按 yb_no / busNo 匹配；真改表字段。</p>
 */
@Component
@RequiredArgsConstructor
public class CatalogNoticeHisProductPortImpl implements CatalogNoticeHisProductPort {

    private final MedicationDefinitionRepository medicationDefinitionRepository;
    private final ActivityDefinitionRepository activityDefinitionRepository;
    private final DeviceDefinitionRepository deviceDefinitionRepository;
    private final ChargeItemDefinitionQueryService chargeItemDefinitionQueryService;

    /**
     * 按 yb_no / busNo 匹配 MD/AD/DD，回写 {@code chrgitm_lv} 并返回变更明细。
     *
     * @param tenantId    租户（预留；当前按全局产品定义匹配）
     * @param projectCode 项目码（可空）
     * @param hilistCode  国家目录编码（可空）
     * @param chrgitmLv   目标甲乙类
     * @return 实际发生变更的行；等级无法解析时返回空列表
     */
    @Override
    public List<HisProductLvChange> updateProductChrgitmLv(
            Long tenantId,
            String projectCode,
            String hilistCode,
            String chrgitmLv) {
        Integer targetLv = parseLv(chrgitmLv);
        if (targetLv == null) {
            return List.of();
        }
        Set<String> codes = new LinkedHashSet<>();
        addCode(codes, hilistCode);
        addCode(codes, projectCode);
        if (codes.isEmpty()) {
            return List.of();
        }

        List<HisProductLvChange> changes = new ArrayList<>();
        updateMedications(codes, targetLv, changes);
        updateActivities(codes, targetLv, changes);
        updateDevices(codes, targetLv, changes);
        return changes;
    }

    private void updateMedications(Set<String> codes, Integer targetLv, List<HisProductLvChange> changes) {
        Specification<MedicationDefinition> spec = (root, cq, cb) -> {
            List<Predicate> orList = new ArrayList<>();
            for (String code : codes) {
                orList.add(cb.equal(root.get("ybNo"), code));
                orList.add(cb.equal(root.get("busNo"), code));
            }
            return cb.and(
                cb.isFalse(root.get("isDeleted")),
                cb.or(orList.toArray(new Predicate[0])));
        };
        List<MedicationDefinition> rows = medicationDefinitionRepository.findAll(spec);
        List<MedicationDefinition> dirty = new ArrayList<>();
        for (MedicationDefinition row : rows) {
            Integer before = row.getChrgitmLv();
            if (targetLv.equals(before)) {
                continue;
            }
            row.setChrgitmLv(targetLv);
            dirty.add(row);
            changes.add(toChange(
                TableNameConstants.MED_MEDICATION_DEFINITION,
                row.getId(),
                before,
                targetLv));
        }
        if (!dirty.isEmpty()) {
            medicationDefinitionRepository.saveAll(dirty);
        }
    }

    private void updateActivities(Set<String> codes, Integer targetLv, List<HisProductLvChange> changes) {
        Specification<ActivityDefinition> spec = (root, cq, cb) -> {
            List<Predicate> orList = new ArrayList<>();
            for (String code : codes) {
                orList.add(cb.equal(root.get("ybNo"), code));
                orList.add(cb.equal(root.get("busNo"), code));
            }
            return cb.and(
                cb.isFalse(root.get("isDeleted")),
                cb.or(orList.toArray(new Predicate[0])));
        };
        List<ActivityDefinition> rows = activityDefinitionRepository.findAll(spec);
        List<ActivityDefinition> dirty = new ArrayList<>();
        for (ActivityDefinition row : rows) {
            Integer before = row.getChrgitmLv();
            if (targetLv.equals(before)) {
                continue;
            }
            row.setChrgitmLv(targetLv);
            dirty.add(row);
            changes.add(toChange(
                TableNameConstants.WKF_ACTIVITY_DEFINITION,
                row.getId(),
                before,
                targetLv));
        }
        if (!dirty.isEmpty()) {
            activityDefinitionRepository.saveAll(dirty);
        }
    }

    private void updateDevices(Set<String> codes, Integer targetLv, List<HisProductLvChange> changes) {
        Specification<DeviceDefinition> spec = (root, cq, cb) -> {
            List<Predicate> orList = new ArrayList<>();
            for (String code : codes) {
                orList.add(cb.equal(root.get("ybNo"), code));
                orList.add(cb.equal(root.get("busNo"), code));
            }
            return cb.and(
                cb.isFalse(root.get("isDeleted")),
                cb.or(orList.toArray(new Predicate[0])));
        };
        List<DeviceDefinition> rows = deviceDefinitionRepository.findAll(spec);
        List<DeviceDefinition> dirty = new ArrayList<>();
        for (DeviceDefinition row : rows) {
            Integer before = row.getChrgitmLv();
            if (targetLv.equals(before)) {
                continue;
            }
            row.setChrgitmLv(targetLv);
            dirty.add(row);
            changes.add(toChange(
                TableNameConstants.ADM_DEVICE_DEFINITION,
                row.getId(),
                before,
                targetLv));
        }
        if (!dirty.isEmpty()) {
            deviceDefinitionRepository.saveAll(dirty);
        }
    }

    /**
     * 按 yb_no / busNo 查找院内产品当前 {@code chrgitm_lv}（MD → AD → DD 优先序）。
     *
     * @param tenantId    租户（预留）
     * @param hilistCode  国家目录编码（可空）
     * @param projectCode 项目码（可空）
     * @return 首个非空等级的字符串形式；均无则 null
     */
    @Override
    public String findProductChrgitmLv(Long tenantId, String hilistCode, String projectCode) {
        Set<String> codes = new LinkedHashSet<>();
        addCode(codes, hilistCode);
        addCode(codes, projectCode);
        if (codes.isEmpty()) {
            return null;
        }
        Integer lv = findFirstMedicationLv(codes);
        if (lv == null) {
            lv = findFirstActivityLv(codes);
        }
        if (lv == null) {
            lv = findFirstDeviceLv(codes);
        }
        if (lv == null) {
            return null;
        }
        return String.valueOf(lv);
    }

    /**
     * 已启用且带医保意图的院内目录项（诊疗套餐父项除外）。
     *
     * @return 带 SALE 售价的院内项；无则空列表
     */
    @Override
    public List<HisMappedProduct> listActiveInsuranceProducts() {
        List<HisMappedProduct> products = new ArrayList<>();
        appendActivities(products);
        appendMedications(products);
        appendDevices(products);
        fillSalePrices(products);
        return products;
    }

    @Override
    public DisableHisProductsResult disableActiveProductsByBusNos(
            Collection<String> busNos, Long operatorId) {
        DisableHisProductsResult aggregate = new DisableHisProductsResult();
        if (busNos == null || busNos.isEmpty()) {
            return aggregate;
        }
        String active = PublicationStatus.ACTIVE.getCode();
        String inactive = PublicationStatus.INACTIVE.getCode();
        for (String raw : busNos) {
            String busNo = normalizeBusNo(raw);
            if (busNo == null) {
                continue;
            }
            HisProductDisableResult item = disableByBusNo(busNo, operatorId, active, inactive);
            aggregate.getItems().add(item);
            switch (item.getOutcome()) {
                case "DISABLED" -> aggregate.setDisabledCount(aggregate.getDisabledCount() + 1);
                case "NOT_FOUND" -> aggregate.setNotFoundCount(aggregate.getNotFoundCount() + 1);
                case "ALREADY_INACTIVE" -> aggregate.setAlreadyInactiveCount(
                    aggregate.getAlreadyInactiveCount() + 1);
                default -> { }
            }
        }
        return aggregate;
    }

    private HisProductDisableResult disableByBusNo(
            String busNo, Long operatorId, String activeCode, String inactiveCode) {
        HisProductDisableResult item = new HisProductDisableResult();
        item.setBusNo(busNo);
        Optional<ActivityDefinition> activity = findActivityByBusNo(busNo);
        if (activity.isPresent()) {
            return applyDisableOnActivity(activity.get(), item, operatorId, activeCode, inactiveCode);
        }
        Optional<MedicationDefinition> medication = findMedicationByBusNo(busNo);
        if (medication.isPresent()) {
            return applyDisableOnMedication(medication.get(), item, operatorId, activeCode, inactiveCode);
        }
        Optional<DeviceDefinition> device = findDeviceByBusNo(busNo);
        if (device.isPresent()) {
            return applyDisableOnDevice(device.get(), item, operatorId, activeCode, inactiveCode);
        }
        item.setOutcome("NOT_FOUND");
        item.setMessage("未找到院内项目编码");
        return item;
    }

    private HisProductDisableResult applyDisableOnActivity(
            ActivityDefinition row,
            HisProductDisableResult item,
            Long operatorId,
            String activeCode,
            String inactiveCode) {
        item.setProductTable(TableNameConstants.WKF_ACTIVITY_DEFINITION);
        item.setProductId(row.getId());
        item.setProductName(row.getName());
        if (inactiveCode.equals(row.getStatusEnum())) {
            item.setOutcome("ALREADY_INACTIVE");
            item.setMessage("已停用");
            return item;
        }
        if (!activeCode.equals(row.getStatusEnum())) {
            item.setOutcome("SKIPPED");
            item.setMessage("非启用状态，未处理");
            return item;
        }
        try {
            row.retire(operatorId);
            activityDefinitionRepository.save(row);
            item.setOutcome("DISABLED");
            item.setMessage("已停用");
        } catch (RuntimeException ex) {
            item.setOutcome("SKIPPED");
            item.setMessage(ex.getMessage());
        }
        return item;
    }

    private HisProductDisableResult applyDisableOnMedication(
            MedicationDefinition row,
            HisProductDisableResult item,
            Long operatorId,
            String activeCode,
            String inactiveCode) {
        item.setProductTable(TableNameConstants.MED_MEDICATION_DEFINITION);
        item.setProductId(row.getId());
        item.setProductName(row.getName());
        if (inactiveCode.equals(row.getStatusEnum())) {
            item.setOutcome("ALREADY_INACTIVE");
            item.setMessage("已停用");
            return item;
        }
        if (!activeCode.equals(row.getStatusEnum())) {
            item.setOutcome("SKIPPED");
            item.setMessage("非启用状态，未处理");
            return item;
        }
        try {
            row.retire(operatorId);
            medicationDefinitionRepository.save(row);
            item.setOutcome("DISABLED");
            item.setMessage("已停用");
        } catch (RuntimeException ex) {
            item.setOutcome("SKIPPED");
            item.setMessage(ex.getMessage());
        }
        return item;
    }

    private HisProductDisableResult applyDisableOnDevice(
            DeviceDefinition row,
            HisProductDisableResult item,
            Long operatorId,
            String activeCode,
            String inactiveCode) {
        item.setProductTable(TableNameConstants.ADM_DEVICE_DEFINITION);
        item.setProductId(row.getId());
        item.setProductName(row.getName());
        if (inactiveCode.equals(row.getStatusEnum())) {
            item.setOutcome("ALREADY_INACTIVE");
            item.setMessage("已停用");
            return item;
        }
        if (!activeCode.equals(row.getStatusEnum())) {
            item.setOutcome("SKIPPED");
            item.setMessage("非启用状态，未处理");
            return item;
        }
        try {
            row.retire(operatorId);
            deviceDefinitionRepository.save(row);
            item.setOutcome("DISABLED");
            item.setMessage("已停用");
        } catch (RuntimeException ex) {
            item.setOutcome("SKIPPED");
            item.setMessage(ex.getMessage());
        }
        return item;
    }

    private Optional<ActivityDefinition> findActivityByBusNo(String busNo) {
        Specification<ActivityDefinition> spec = (root, cq, cb) -> cb.and(
            cb.isFalse(root.get("isDeleted")),
            cb.equal(root.get("busNo"), busNo));
        List<ActivityDefinition> rows = activityDefinitionRepository.findAll(spec);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(rows.get(0));
    }

    private Optional<MedicationDefinition> findMedicationByBusNo(String busNo) {
        Specification<MedicationDefinition> spec = (root, cq, cb) -> cb.and(
            cb.isFalse(root.get("isDeleted")),
            cb.equal(root.get("busNo"), busNo));
        List<MedicationDefinition> rows = medicationDefinitionRepository.findAll(spec);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(rows.get(0));
    }

    private Optional<DeviceDefinition> findDeviceByBusNo(String busNo) {
        Specification<DeviceDefinition> spec = (root, cq, cb) -> cb.and(
            cb.isFalse(root.get("isDeleted")),
            cb.equal(root.get("busNo"), busNo));
        List<DeviceDefinition> rows = deviceDefinitionRepository.findAll(spec);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(rows.get(0));
    }

    private static String normalizeBusNo(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed;
    }

    private void appendActivities(List<HisMappedProduct> products) {
        String active = PublicationStatus.ACTIVE.getCode();
        Specification<ActivityDefinition> spec = (root, cq, cb) -> cb.and(
            cb.isFalse(root.get("isDeleted")),
            cb.equal(root.get("statusEnum"), active),
            cb.or(cb.isTrue(root.get("ybFlag")), hasText(root, cb, "ybNo")),
            cb.or(cb.isNull(root.get("childrenFlag")), cb.isFalse(root.get("childrenFlag"))));
        for (ActivityDefinition row : activityDefinitionRepository.findAll(spec)) {
            products.add(toProduct(
                TableNameConstants.WKF_ACTIVITY_DEFINITION,
                row.getId(),
                row.getBusNo(),
                row.getName(),
                row.getYbNo(),
                row.getChrgitmLv(),
                ListType.MEDICAL_SERVICE.getCode(),
                "ACTIVITY"));
        }
    }

    private void appendMedications(List<HisMappedProduct> products) {
        String active = PublicationStatus.ACTIVE.getCode();
        Specification<MedicationDefinition> spec = (root, cq, cb) -> cb.and(
            cb.isFalse(root.get("isDeleted")),
            cb.equal(root.get("statusEnum"), active),
            cb.or(cb.isTrue(root.get("ybMatchFlag")), hasText(root, cb, "ybNo")));
        for (MedicationDefinition row : medicationDefinitionRepository.findAll(spec)) {
            products.add(toProduct(
                TableNameConstants.MED_MEDICATION_DEFINITION,
                row.getId(),
                row.getBusNo(),
                row.getName(),
                row.getYbNo(),
                row.getChrgitmLv(),
                ListType.WESTERN_DRUG.getCode(),
                "MEDICATION"));
        }
    }

    private void appendDevices(List<HisMappedProduct> products) {
        String active = PublicationStatus.ACTIVE.getCode();
        Specification<DeviceDefinition> spec = (root, cq, cb) -> cb.and(
            cb.isFalse(root.get("isDeleted")),
            cb.equal(root.get("statusEnum"), active),
            cb.or(
                cb.isTrue(root.get("ybFlag")),
                cb.isTrue(root.get("ybMatchFlag")),
                hasText(root, cb, "ybNo")));
        for (DeviceDefinition row : deviceDefinitionRepository.findAll(spec)) {
            products.add(toProduct(
                TableNameConstants.ADM_DEVICE_DEFINITION,
                row.getId(),
                row.getBusNo(),
                row.getName(),
                row.getYbNo(),
                row.getChrgitmLv(),
                ListType.MEDICAL_CONSUMABLE.getCode(),
                "DEVICE"));
        }
    }

    private void fillSalePrices(List<HisMappedProduct> products) {
        Map<String, List<Long>> idsByTable = new java.util.LinkedHashMap<>();
        for (HisMappedProduct product : products) {
            if (product.getProductTable() == null || product.getProductId() == null) {
                continue;
            }
            idsByTable.computeIfAbsent(product.getProductTable(), key -> new ArrayList<>())
                .add(product.getProductId());
        }
        Map<String, Map<Long, BigDecimal>> prices = new java.util.HashMap<>();
        for (Map.Entry<String, List<Long>> entry : idsByTable.entrySet()) {
            prices.put(entry.getKey(),
                chargeItemDefinitionQueryService.mapFirstSalePriceValueByInstanceIds(
                    entry.getKey(), entry.getValue()));
        }
        for (HisMappedProduct product : products) {
            Map<Long, BigDecimal> byId = prices.get(product.getProductTable());
            if (byId == null) {
                continue;
            }
            product.setSalePrice(byId.get(product.getProductId()));
        }
    }

    private static HisMappedProduct toProduct(
            String table,
            Long id,
            String busNo,
            String name,
            String ybNo,
            Integer chrgitmLv,
            String listType,
            String kind) {
        HisMappedProduct product = new HisMappedProduct();
        product.setProductTable(table);
        product.setProductId(id);
        product.setBusNo(busNo);
        product.setName(name);
        product.setYbNo(ybNo);
        product.setChrgitmLv(chrgitmLv);
        product.setListType(listType);
        product.setProductKind(kind);
        return product;
    }

    private static jakarta.persistence.criteria.Predicate hasText(
            jakarta.persistence.criteria.Root<?> root,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            String field) {
        return cb.and(cb.isNotNull(root.get(field)), cb.notEqual(root.get(field), ""));
    }

    private Integer findFirstMedicationLv(Set<String> codes) {
        Specification<MedicationDefinition> spec = (root, cq, cb) -> {
            List<Predicate> orList = new ArrayList<>();
            for (String code : codes) {
                orList.add(cb.equal(root.get("ybNo"), code));
                orList.add(cb.equal(root.get("busNo"), code));
            }
            return cb.and(cb.isFalse(root.get("isDeleted")), cb.or(orList.toArray(new Predicate[0])));
        };
        for (MedicationDefinition row : medicationDefinitionRepository.findAll(spec)) {
            if (row.getChrgitmLv() != null) {
                return row.getChrgitmLv();
            }
        }
        return null;
    }

    private Integer findFirstActivityLv(Set<String> codes) {
        Specification<ActivityDefinition> spec = (root, cq, cb) -> {
            List<Predicate> orList = new ArrayList<>();
            for (String code : codes) {
                orList.add(cb.equal(root.get("ybNo"), code));
                orList.add(cb.equal(root.get("busNo"), code));
            }
            return cb.and(cb.isFalse(root.get("isDeleted")), cb.or(orList.toArray(new Predicate[0])));
        };
        for (ActivityDefinition row : activityDefinitionRepository.findAll(spec)) {
            if (row.getChrgitmLv() != null) {
                return row.getChrgitmLv();
            }
        }
        return null;
    }

    private Integer findFirstDeviceLv(Set<String> codes) {
        Specification<DeviceDefinition> spec = (root, cq, cb) -> {
            List<Predicate> orList = new ArrayList<>();
            for (String code : codes) {
                orList.add(cb.equal(root.get("ybNo"), code));
                orList.add(cb.equal(root.get("busNo"), code));
            }
            return cb.and(cb.isFalse(root.get("isDeleted")), cb.or(orList.toArray(new Predicate[0])));
        };
        for (DeviceDefinition row : deviceDefinitionRepository.findAll(spec)) {
            if (row.getChrgitmLv() != null) {
                return row.getChrgitmLv();
            }
        }
        return null;
    }

    private static HisProductLvChange toChange(
            String table, Long id, Integer before, Integer after) {
        HisProductLvChange change = new HisProductLvChange();
        change.setTargetTable(table);
        change.setTargetId(id);
        if (before == null) {
            change.setBeforeLv(null);
        } else {
            change.setBeforeLv(String.valueOf(before));
        }
        change.setAfterLv(String.valueOf(after));
        return change;
    }

    /**
     * 解析医保等级并映射到院内 {@code chrgitm_lv}（与 {@code yb_type} 一致：1自费/2甲/3乙/4丙）。
     * <p>通知/国标常见为 1/01=甲、2/02=乙、3/03=丙，需 +1 映射；已是院内 1～4 则原样落库。</p>
     */
    private static Integer parseLv(String chrgitmLv) {
        if (chrgitmLv == null) {
            return null;
        }
        String trimmed = chrgitmLv.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            int raw = Integer.parseInt(trimmed);
            // 国标三位码 01/02/03 经 parseInt 后为 1/2/3
            if (raw >= 1 && raw <= 3) {
                return raw + 1;
            }
            if (raw >= 1 && raw <= 4) {
                return raw;
            }
            return null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static void addCode(Set<String> codes, String code) {
        if (code == null) {
            return;
        }
        String trimmed = code.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        codes.add(trimmed);
    }
}

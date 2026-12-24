/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.medication.medicationdefinition.entity;

import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.domain.share.enums.PublicationStatus;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.domain.BaseAuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import com.zxplat.framework.core.application.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 药品定义聚合根。
 */
@Getter
@Setter
@Entity
@Table(name = "med_medication_definition")
public class MedicationDefinition extends BaseAuditedEntity {

    /** 药品编号（业务编码，同租户唯一）。 */
    @Column(name = "bus_no", nullable = false)
    private String busNo;
    /** 药品名称。 */
    @Column(name = "name", nullable = false)
    private String name;
    /** 适用范围编码。 */
    @Column(name = "domain_enum")
    private String domainEnum;
    /** 药品版本。 */
    @Column(name = "med_version")
    private String version;
    /** 英文药名。 */
    @Column(name = "name_en")
    private String nameEn;
    /** 药品名称拼音码。 */
    @Column(name = "py_str")
    private String pyStr;
    /** 药品名称五笔码。 */
    @Column(name = "wb_str")
    private String wbStr;
    /** 药品分类编码。 */
    @Column(name = "category_code")
    private String categoryCode;
    /** 商品名称。 */
    @Column(name = "merchandise_name")
    private String merchandiseName;
    /** 商品名拼音码。 */
    @Column(name = "merchandise_py_str")
    private String merchandisePyStr;
    /** 商品名五笔码。 */
    @Column(name = "merchandise_wb_str")
    private String merchandiseWbStr;
    /** 采购单位（5类单位之一）。 */
    @Column(name = "purchase_unit_code")
    private String purchaseUnitCode;
    /** 拆零单位（5类单位之一）。 */
    @Column(name = "split_unit_code")
    private String splitUnitCode;
    /** 所含耗材描述。 */
    @Column(name = "comprised_text")
    private String comprisedText;
    /** 成分。 */
    @Column(name = "ingredient")
    private String ingredient;
    /** 剂量形式编码。 */
    @Column(name = "dose_from")
    private Integer doseFrom;
    /** 批准文号。 */
    @Column(name = "approval_number")
    private String approvalNumber;
    /** 医保是否已对码。 */
    @Column(name = "yb_match_flag")
    private Boolean ybMatchFlag;
    /** 医保编码。 */
    @Column(name = "yb_no")
    private String ybNo;
    /**
     * 民族药类型 code（ZI01=藏药 / ZI02=蒙药 / ZI03=维药；可空）。
     *
     * <p>落库以本字段为准；医保码前缀自动带入仅为前端快捷。产品药典 UI 可不展示，由院点页控制显隐。</p>
     */
    @Column(name = "ethnic_medicine_type_code")
    private String ethnicMedicineTypeCode;
    /**
     * 药品性质编码（术语 {@code medicine_properties}：普通/麻醉/毒性/精一/精二等；
     * 门诊分方特殊管理轨道以此为准，勿与 {@link #partAttributeEnum} 门诊拆分属性混淆）。
     */
    @Column(name = "pharmacology_category_code")
    private String pharmacologyCategoryCode;
    /**
     * 药典皮试标记（目录维护字段）。
     *
     * <p>医生站开立皮试默认不选、须医生手勾，不跟本字段预勾；医嘱是否皮试以 {@code MedicationRequest.skinTestFlag} 为准。</p>
     */
    @Column(name = "skin_test_flag")
    private Boolean skinTestFlag;
    /** 是否注射药物。 */
    @Column(name = "inject_flag")
    private Boolean injectFlag;
    /** 生产厂家标识（cus_supplier.id，type=生产厂家）。 */
    @Column(name = "manufacturer_id")
    private Long manufacturerId;
    /**
     * 供应商标识（历史列；药品目录维护写路径不再写入，供应商改由进货/退供单据维护）。
     */
    @Column(name = "supply_id")
    private Long supplyId;
    /** 是否限制使用。 */
    @Column(name = "restricted_flag")
    private Boolean restrictedFlag;
    /** 限制使用范围。 */
    @Column(name = "restricted_scope", columnDefinition = "text")
    private String restrictedScope;
    /** 启用标记（true=启用，false=停用）。 */
    @Column(name = "active_flag")
    private Boolean activeFlag;
    /** 儿童用药标志。 */
    @Column(name = "children_flag")
    private Boolean childrenFlag;
    /** 产品特性编码。 */
    @Column(name = "characteristic")
    private Integer characteristic;
    /** 最小库存警戒数量。 */
    @Column(name = "item_min_quantity")
    private BigDecimal itemMinQuantity;
    /** 最大库存警戒数量。 */
    @Column(name = "item_max_quantity")
    private BigDecimal itemMaxQuantity;
    /** 默认门诊单位编码。 */
    @Column(name = "def_encounter_unit_code")
    private String defEncounterUnitCode;
    /** 默认住院单位编码。 */
    @Column(name = "def_inhospital_unit_code")
    private String defInhospitalUnitCode;
    /** 国家药品贯标编码。 */
    @Column(name = "national_drug_code")
    private String nationalDrugCode;
    /** 拆分属性编码。 */
    @Column(name = "part_attribute_enum")
    private String partAttributeEnum;
    /** 抗生素分类编码。 */
    @Column(name = "antibiotic_code")
    private String antibioticCode;
    /** 权限限制枚举编码。 */
    @Column(name = "restricted_enum")
    private String restrictedEnum;
    /** 是否自制。 */
    @Column(name = "self_flag")
    private Boolean selfFlag;
    /** 是否抗生素。 */
    @Column(name = "antibiotic_flag")
    private Boolean antibioticFlag;
    /** 是否基药。 */
    @Column(name = "basic_flag")
    private Boolean basicFlag;
    /** 是否国家重点监控药品（勾选=是，口径对齐 {@link #basicFlag}）。 */
    @Column(name = "national_monitor_flag")
    private Boolean nationalMonitorFlag;
    /** 是否集采药品（勾选=是，口径对齐 {@link #basicFlag}）。 */
    @Column(name = "central_purchase_flag")
    private Boolean centralPurchaseFlag;
    /** 是否一退两抗（勾选=是，口径对齐 {@link #basicFlag}）。 */
    @Column(name = "one_retreat_two_anti_flag")
    private Boolean oneRetreatTwoAntiFlag;
    /** 住院临时医嘱拆分属性编码。 */
    @Column(name = "tho_part_attribute_enum")
    private String thoPartAttributeEnum;
    /** 医保等级。 */
    @Column(name = "chrgitm_lv")
    private Integer chrgitmLv;
    /** 病案结算类型编码（术语 {@code mr_settlement_type_code}）。 */
    @Column(name = "mr_settlement_type_code")
    private String mrSettlementTypeCode;
    /**
     * 结余留用批次号（术语 {@code surplus_retention_batch_code}；可选；
     * 存概念 code，展示名与字段中文同名）。
     */
    @Column(name = "surplus_retention_batch_code")
    private String surplusRetentionBatchCode;
    /** 处方药标志。 */
    @Column(name = "rx_flag")
    private Boolean rxFlag;
    /** 用药说明。 */
    @Column(name = "dosage_instruction")
    private String dosageInstruction;
    /** 药品 69 码。 */
    @Column(name = "drug69_code")
    private String drug69Code;
    /** 规格。 */
    @Column(name = "total_volume")
    private String totalVolume;
    /** 剂型编码。 */
    @Column(name = "dose_form_code")
    private String doseFormCode;
    /** 剂量单位（5类单位之一）。 */
    @Column(name = "dose_unit_code")
    private String doseUnitCode;

    /** 剂量单位→拆零单位换算倍数（拆零单位为1）。 */
    @Column(name = "dose_unit_ratio")
    private BigDecimal doseUnitRatio;

    /** 采购单位→拆零单位换算倍数（拆零单位为1）。 */
    @Column(name = "purchase_unit_ratio")
    private BigDecimal purchaseUnitRatio;

    /** 库存单位→拆零单位换算倍数（拆零单位为1）。 */
    @Column(name = "stock_unit_ratio")
    private BigDecimal stockUnitRatio;

    /** 销售单位→拆零单位换算倍数（拆零单位为1）。 */
    @Column(name = "package_unit_ratio")
    private BigDecimal packageUnitRatio;

    /**
     * 默认加价倍率：进货/期初同意后批号售价 = 进价 × 本值。
     *
     * <p>空或 {@code ≤1}：不加价（售=进）。院点加价切面可覆盖本字段结果。</p>
     */
    @Column(name = "default_markup_rate")
    private BigDecimal defaultMarkupRate;

    /** 库存单位（5类单位之一）。 */
    @Column(name = "stock_unit_code")
    private String stockUnitCode;

    /** 销售单位（5类单位之一）。 */
    @Column(name = "package_unit_code")
    private String packageUnitCode;

    /**
     * 追溯码所贴包装单位（可游离于五类业务单位之外；药品目录必填）。
     *
     * <p>同意入库写入 {@code cus_trace_number.trace_unit_code}；已建码以主档为准，目录变更只影响之后新建的码。</p>
     */
    @Column(name = "trace_unit_code", length = 64)
    private String traceUnitCode;

    /**
     * 1 个追溯码单位对应的拆零数量；药品目录必填且须 &gt; 0。
     */
    @Column(name = "trace_unit_ratio")
    private BigDecimal traceUnitRatio;

    /** 默认用法编码。 */
    @Column(name = "method_code")
    private String methodCode;
    /** 默认频次编码。 */
    @Column(name = "rate_code")
    private String rateCode;
    /** 单次剂量。 */
    @Column(name = "dose")
    private BigDecimal dose;
    /** 单次最小剂量。 */
    @Column(name = "min_unit")
    private BigDecimal minUnit;
    /** 单次最大剂量。 */
    @Column(name = "max_unit")
    private BigDecimal maxUnit;
    /** 用量限定。 */
    @Column(name = "usage_limit")
    private BigDecimal usageLimit;
    /** 采购入库位置（他域事实列）。 */
    @Column(name = "location_id")
    private Long locationId;
    /** 生命周期状态编码（DRAFT/ACTIVE/INACTIVE/DISCARDED）。 */
    @Column(name = "status_enum", nullable = false)
    private String statusEnum;
    /**
     * 停用人（{@code adm_practitioner.id}）；仅停用态有值，重新启用后清空。
     */
    @Column(name = "stopped_by")
    private Long stoppedBy;
    /** 停用时间；仅停用态有值，重新启用后清空。 */
    @Column(name = "stopped_at")
    private LocalDateTime stoppedAt;
    /** 机构标识。 */
    @Column(name = "org_id", nullable = false)
    private Long orgId;
    /** 成分项。 */
    @Column(name = "ingredient_item")
    private String ingredientItem;
    /** 药品说明。 */
    @Column(name = "definition", columnDefinition = "text")
    private String definition;
    /** DDD（日限定剂量）编码。 */
    @Column(name = "ddd_code")
    private String dddCode;
    /** DDD（日限定剂量）单位编码。 */
    @Column(name = "ddd_unit_code")
    private String dddUnitCode;
    /** 最小频次编码。 */
    @Column(name = "min_rate_code")
    private String minRateCode;
    /** 最大频次编码。 */
    @Column(name = "max_rate_code")
    private String maxRateCode;

    /**
     * 初始化为已发布。
     */
    public void initPublished() {
        this.statusEnum = PublicationStatus.ACTIVE.getCode();
        this.activeFlag = Boolean.TRUE;
    }

    /**
     * 断言创建必填。
     */
    public void validateRequiredForCreate() {
        if (StringUtils.isEmpty(this.name)) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_DEFINITION_INVALID_ARGUMENT, "药品名称不能为空");
        }
        if (this.orgId == null) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_DEFINITION_INVALID_ARGUMENT, "机构标识不能为空");
        }
        // 追溯码贴码单位+倍数：药品目录必填（同意入库从药典写入主档）
        if (StringUtils.isEmpty(this.traceUnitCode)) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_DEFINITION_INVALID_ARGUMENT, "追溯码单位不能为空");
        }
        if (this.traceUnitRatio == null || this.traceUnitRatio.compareTo(java.math.BigDecimal.ZERO) <= 0) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_DEFINITION_INVALID_ARGUMENT, "追溯码单位换算比须大于 0");
        }
    }

    /**
     * 断言允许编辑。
     */
    public void ensureEditableStatus() {
        if (PublicationStatus.DISCARDED.getCode().equals(this.statusEnum)) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_DEFINITION_INVALID_STATUS, "已废弃目录不可编辑");
        }
    }

    /**
     * 断言可停用。
     */
    public void ensureRetirable() {
        if (!PublicationStatus.ACTIVE.getCode().equals(this.statusEnum)) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_DEFINITION_INVALID_STATUS, "仅已发布状态允许停用");
        }
    }

    /**
     * 断言可重新启用。
     */
    public void ensureActivatable() {
        if (!PublicationStatus.INACTIVE.getCode().equals(this.statusEnum)) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_DEFINITION_INVALID_STATUS, "仅停用状态允许重新启用");
        }
    }

    /**
     * 迁移为停用，并写入停用审计。
     *
     * @param operatorId 停用人（{@code adm_practitioner.id}）
     */
    public void retire(Long operatorId) {
        this.statusEnum = PublicationStatus.INACTIVE.getCode();
        this.activeFlag = Boolean.FALSE;
        this.stoppedBy = operatorId;
        this.stoppedAt = LocalDateTime.now();
    }

    /**
     * 迁移为启用，并清空停用审计。
     */
    public void activate() {
        this.statusEnum = PublicationStatus.ACTIVE.getCode();
        this.activeFlag = Boolean.TRUE;
        this.stoppedBy = null;
        this.stoppedAt = null;
    }

    /**
     * 逻辑废弃。
     *
     * @param operatorId 操作人
     */
    public void markDeleted(Long operatorId) {
        this.statusEnum = PublicationStatus.DISCARDED.getCode();
        this.activeFlag = Boolean.FALSE;
        this.setIsDeleted(Boolean.TRUE);
        this.setDeletedBy(operatorId);
        this.setDeletedAt(LocalDateTime.now());
    }

    /**
     * 校验医保对码参数。
     */
    public void validateInsuranceMapping() {
        if (Boolean.TRUE.equals(this.ybMatchFlag) && StringUtils.isEmpty(this.ybNo)) {
            throw new BusinessException(ErrorCodeConstants.MEDICATION_DEFINITION_INVALID_ARGUMENT, "医保对码时医保编码不能为空");
        }
    }
}

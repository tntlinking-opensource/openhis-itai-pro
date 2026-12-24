/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.domain.share.enums;

import com.zxplat.domain.share.constants.ErrorCodeConstants;
import com.zxplat.framework.core.application.exception.BusinessException;

import java.util.List;

/**
 * 供应请求单据类型：写表 {@code wkf_supply_request.type_enum} 的<strong>持久化身份白名单</strong>（当前 34 项）。
 *
 * <p><strong>B.10.8.1</strong>：对外与落库身份一律为 {@link #getCode()} 字符串；{@link #getSortOrder()} 仅用于列表/下拉排序，
 * 禁止当作 type 身份或数字串与 code 互转。{@link #getBusNoSeqKey()} 供按日流水单号分桶（B.10.9），与 {@code code} 不同维。</p>
 *
 * 药房请领 {@link #PHARMACY_REQUISITION}、药房入库 {@link #PHARMACY_STOCK_IN}（含壳单场景）等。</p>
 */
public enum SupplyType implements EnumInterface {
/** 药库订货单（SupplyType，编码 {@code CABINET_PURCHASE_ORDER}）。 */
    CABINET_PURCHASE_ORDER(0L, "CABINET_PURCHASE_ORDER", "药库订货单", "", 1L, "CPO"),
/** 药库进货单（SupplyType，编码 {@code CABINET_INBOUND_RECEIPT}）。 */
    CABINET_INBOUND_RECEIPT(0L, "CABINET_INBOUND_RECEIPT", "药库进货单", "", 2L, "CIR"),
    /** 药库向供应商退货。 */
    CABINET_RETURN_TO_SUPPLIER(0L, "CABINET_RETURN_TO_SUPPLIER", "药库退货单", "", 3L, "CRT"),
    CABINET_STOCK_OUT(0L, "CABINET_STOCK_OUT", "药库出库单", "", 4L, "CSO"),
    /** 药库侧退库入库壳单（药房/科室退库 agree 后系统生成，只读台账；库存已在退库 agree 落账）。 */
    CABINET_RETURN_STOCK_IN(0L, "CABINET_RETURN_STOCK_IN", "退库入库单", "", 5L, "CRS"),
/** 药库损益单（SupplyType）。 */
    CABINET_GAIN_LOSS(0L, "CABINET_GAIN_LOSS", "药库损益单", "", 6L, "CGL"),
/** 药库盘点单（SupplyType）。 */
    CABINET_STOCKTAKE(0L, "CABINET_STOCKTAKE", "药库盘点单", "", 7L, "CST"),
    /** 药库自其它库位调入。 */
    CABINET_TRANSFER_IN(0L, "CABINET_TRANSFER_IN", "药库调入单", "", 8L, "CTI"),
    /** 药库调至其它库位。 */
    CABINET_TRANSFER_OUT(0L, "CABINET_TRANSFER_OUT", "药库调出单", "", 9L, "CTO"),
/** 药库调入申请单（SupplyType）。 */
    CABINET_TRANSFER_IN_REQUEST(0L, "CABINET_TRANSFER_IN_REQUEST", "药库调入申请单", "", 10L, "CTQ"),
    /** 药库进货验收子流程。 */
    CABINET_INBOUND_RECEIPT_INSPECTION(0L, "CABINET_INBOUND_RECEIPT_INSPECTION", "药库进货验收单", "", 11L, "CII"),
    PHARMACY_REQUISITION(0L, "PHARMACY_REQUISITION", "药房请领单", "", 12L, "PQR"),
/** 药房入库单（SupplyType，编码 {@code PHARMACY_STOCK_IN}）。 */
    PHARMACY_STOCK_IN(0L, "PHARMACY_STOCK_IN", "药房入库单", "", 13L, "PSI"),
    /** 药房向药库退库（主动制单；{@code original_bus_no} 指向药房入库单）。 */
    PHARMACY_RETURN_TO_WAREHOUSE(0L, "PHARMACY_RETURN_TO_WAREHOUSE", "药房退库单", "", 14L, "PRW"),
/** 药房损益单（SupplyType）。 */
    PHARMACY_GAIN_LOSS(0L, "PHARMACY_GAIN_LOSS", "药房损益单", "", 15L, "PGL"),
/** 药房盘点单（SupplyType）。 */
    PHARMACY_STOCKTAKE(0L, "PHARMACY_STOCKTAKE", "药房盘点单", "", 16L, "PST"),
/** 药房调入单（SupplyType）。 */
    PHARMACY_TRANSFER_IN(0L, "PHARMACY_TRANSFER_IN", "药房调入单", "", 17L, "PTI"),
/** 药房调出单（SupplyType）。 */
    PHARMACY_TRANSFER_OUT(0L, "PHARMACY_TRANSFER_OUT", "药房调出单", "", 18L, "PTO"),
/** 药房调入申请单（SupplyType）。 */
    PHARMACY_TRANSFER_IN_REQUEST(0L, "PHARMACY_TRANSFER_IN_REQUEST", "药房调入申请单", "", 19L, "PTQ"),
/** 科室请领单（SupplyType）。 */
    DEPT_REQUISITION(0L, "DEPT_REQUISITION", "科室请领单", "", 20L, "DQR"),
/** 科室入库单（SupplyType）。 */
    DEPT_STOCK_IN(0L, "DEPT_STOCK_IN", "科室入库单", "", 21L, "DSI"),
/** 科室退库单（SupplyType）。 */
    DEPT_RETURN(0L, "DEPT_RETURN", "科室退库单", "", 22L, "DRT"),
/** 科室损益单（SupplyType）。 */
    DEPT_GAIN_LOSS(0L, "DEPT_GAIN_LOSS", "科室损益单", "", 23L, "DGL"),
/** 科室盘点单（SupplyType）。 */
    DEPT_STOCKTAKE(0L, "DEPT_STOCKTAKE", "科室盘点单", "", 24L, "DST"),
/** 科室调入单（SupplyType）。 */
    DEPT_TRANSFER_IN(0L, "DEPT_TRANSFER_IN", "科室调入单", "", 25L, "DTI"),
/** 科室调出单（SupplyType）。 */
    DEPT_TRANSFER_OUT(0L, "DEPT_TRANSFER_OUT", "科室调出单", "", 26L, "DTO"),
/** 药品汇总单（SupplyType）。 */
    MEDICATION_SUMMARY_ORDER(0L, "MEDICATION_SUMMARY_ORDER", "药品汇总单", "", 27L, "MSO"),
/** 科室耗材盘点单（SupplyType）。 */
    DEPT_DEVICE_STOCKTAKE(0L, "DEPT_DEVICE_STOCKTAKE", "科室耗材盘点单", "", 28L, "DDT"),
    /** 科室药房领用（上级科室消耗；单库房扣减，与临床 DeviceDispense 无关）。 */
    DEPT_ISSUE(0L, "DEPT_ISSUE", "科室领用单", "", 29L, "DEI"),
    /** 科室药房退领（自 {@link #DEPT_ISSUE} 未用完退回；单库房加回）。 */
    DEPT_ISSUE_RETURN(0L, "DEPT_ISSUE_RETURN", "科室退领单", "", 30L, "DTL"),
    /**
     * 科室采购申请单（科室药房提出采购需求；申请单，同意仅终态；药库订货可选手动拉取）。
     *
     * <p>序号键 {@code DPR}；单端点仅 {@code purpose_*}（科室药房）；不写供应商。</p>
     */
    DEPT_PURCHASE_REQUEST(0L, "DEPT_PURCHASE_REQUEST", "科室采购申请单", "", 31L, "DPR"),
    /**
     * 药库库存期初（AS-BAS-INV-001 · GAP-OPN-001）。
     *
     * <p>序号键 {@code COP}；单端点仅 {@code purpose_*}；同意后整库期初真源；不走财务审批。</p>
     */
    CABINET_OPENING(0L, "CABINET_OPENING", "药库期初单", "", 32L, "COP"),
    /**
     * 药房库存期初（AS-BAS-INV-001 · GAP-OPN-001）。
     *
     * <p>序号键 {@code POP}；单端点仅 {@code purpose_*}；不走财务审批。</p>
     */
    PHARMACY_OPENING(0L, "PHARMACY_OPENING", "药房期初单", "", 33L, "POP"),
    /**
     * 耗材房/科室药房库存期初（AS-BAS-INV-001 · GAP-OPN-001）。
     *
     * <p>序号键 {@code DOP}；单端点仅 {@code purpose_*}；不走财务审批。</p>
     */
    DEPT_OPENING(0L, "DEPT_OPENING", "科室药房期初单", "", 34L, "DOP"),
    /**
     * 药库货位分配单（AS-INV-WHS-016）。
     *
     * <p>序号键 {@code CLA}；同库房 {@code source_*}={@code purpose_*}；源/目货位可空且不得相同；
     * 同意后 {@code createTransferDelivery} + 库存源减目增；无调入壳单；不走财务审批。</p>
     */
    CABINET_LOCATION_ALLOCATION(0L, "CABINET_LOCATION_ALLOCATION", "药库货位分配单", "", 35L, "CLA"),
    /**
     * 药房货位分配单（AS-INV-PHA-012）。
     *
     * <p>序号键 {@code PLA}；语义同药库货位分配，库房形态为药房。</p>
     */
    PHARMACY_LOCATION_ALLOCATION(0L, "PHARMACY_LOCATION_ALLOCATION", "药房货位分配单", "", 36L, "PLA"),
    /**
     * 科室货位分配单（AS-INV-DEP-015）。
     *
     * <p>序号键 {@code DLA}；语义同药库货位分配，库房形态为科室药房。</p>
     */
    DEPT_LOCATION_ALLOCATION(0L, "DEPT_LOCATION_ALLOCATION", "科室货位分配单", "", 37L, "DLA");

    /** 编码体系占位；当前各常量恒为 {@code 0L}，与术语扩展预留一致。 */
    private final Long codeSystemId;
    /** 持久化 type 身份，与库表 / 事件载荷一致（B.10.8.1）。 */
    private final String code;
    /** 人读短名称（下拉、列表列）。 */
    private final String display;
    /** 详细定义或备注占位；当前多为空串。 */
    private final String definition;
    /** 列表/下拉排序权重；非持久化身份。 */
    private final Long sortOrder;
    private final String busNoSeqKey;

    SupplyType(
        Long codeSystemId,
        String code,
        String display,
        String definition,
        Long sortOrder,
        String busNoSeqKey) {

        this.codeSystemId = codeSystemId;
        this.code = code;
        this.display = display;
        this.definition = definition;
        this.sortOrder = sortOrder;
        this.busNoSeqKey = busNoSeqKey;
    }

    @Override
    public Long getCodeSystemId() {
        return codeSystemId;
    }

    @Override
    public String getCode() {
        return code;
    }

    @Override
    public String getDisplay() {
        return display;
    }

    @Override
    public String getDefinition() {
        return definition;
    }

    @Override
    public Long getSortOrder() {
        return sortOrder;
    }

    /**
     * 本类型在 {@link #busNoSeqPrefixForTypeCode(String)} 中使用的短键（不含 {@code SQ}）。
     *
     * @return 非空白大写简写
     */
    public String getBusNoSeqKey() {
        return busNoSeqKey;
    }

    /**
     * 解析 {@code wkf_supply_request.type_enum} 对应的按日流水单号序号键前缀。
     *
     * <p>与 {@link com.zxplat.framework.core.infrastructure.sequence.BusinessSequenceService#getSeqByDay(String, int)}
     * 配合：返回本枚举声明的 {@link #busNoSeqKey}（若干大写字母，**不含** {@code SQ}），各 {@link SupplyType} 独立分桶递增。</p>
     *
     * @param typeEnumCode 持久化码（{@link #getCode()}）
     * @return 序号服务前缀，不得为空白
     * @throws BusinessException 空白或无法匹配白名单时
     */
    public static String busNoSeqPrefixForTypeCode(String typeEnumCode) {
        if (typeEnumCode == null || typeEnumCode.isBlank()) {
            throw new BusinessException(ErrorCodeConstants.SUPPLY_REQUEST_INVALID_ARGUMENT, "供应类型 type_enum 不能为空");
        }
        String trimmed = typeEnumCode.trim();
        // —— 线性扫描白名单：体量小且调用低频，避免维护平行 Map（B.4）。——
        for (SupplyType t : SupplyType.values()) {
            if (t.code.equals(trimmed)) {
                return t.busNoSeqKey;
            }
        }
        throw new BusinessException(ErrorCodeConstants.SUPPLY_REQUEST_INVALID_ARGUMENT,
            "未知的供应类型 type_enum：" + trimmed);
    }

    /**
     * 是否为盘点类供应单据（药库/药房/科室/科室耗材盘点）。
     *
     * <p>盘点行 {@code item_quantity} 存盈亏数量（可正可负可零），与入出库等「执行正数」口径区分。</p>
     *
     * @param typeEnumCode 持久化 {@link #getCode()}；空白视为非盘点
     * @return 命中盘点白名单时为 {@code true}
     */
    public static boolean isStocktakeTypeCode(String typeEnumCode) {
        if (typeEnumCode == null || typeEnumCode.isBlank()) {
            return false;
        }
        String trimmed = typeEnumCode.trim();
        if (CABINET_STOCKTAKE.code.equals(trimmed)) {
            return true;
        }
        if (PHARMACY_STOCKTAKE.code.equals(trimmed)) {
            return true;
        }
        if (DEPT_STOCKTAKE.code.equals(trimmed)) {
            return true;
        }
        if (DEPT_DEVICE_STOCKTAKE.code.equals(trimmed)) {
            return true;
        }
        return false;
    }

    /**
     * 是否为损益类供应单据（药库/药房/科室损益）。
     *
     * <p>损益行 {@code item_quantity} 存有符号盈亏量（报溢为正、报损为负），与盘点字段口径一致。</p>
     *
     * @param typeEnumCode 持久化 {@link #getCode()}；空白视为非损益
     * @return 命中损益白名单时为 {@code true}
     */
    public static boolean isGainLossTypeCode(String typeEnumCode) {
        if (typeEnumCode == null || typeEnumCode.isBlank()) {
            return false;
        }
        String trimmed = typeEnumCode.trim();
        if (CABINET_GAIN_LOSS.code.equals(trimmed)) {
            return true;
        }
        if (PHARMACY_GAIN_LOSS.code.equals(trimmed)) {
            return true;
        }
        if (DEPT_GAIN_LOSS.code.equals(trimmed)) {
            return true;
        }
        return false;
    }

    /**
     * 单库房单据：仅写目的侧 {@code purpose_location_id} / {@code purpose_type_enum}（DM-WKF-006 §3.1.1）。
     *
     * <p>涵盖订货、盘点、损益、药品汇总、科室耗材盘点等；落库时 {@code source_*} 保持空，禁止双写。</p>
     *
     * @param typeEnumCode 持久化 {@link #getCode()}
     * @return 命中时为 {@code true}
     */
    public static boolean isPurposeOnlyLocationTypeCode(String typeEnumCode) {
        if (typeEnumCode == null || typeEnumCode.isBlank()) {
            return false;
        }
        String trimmed = typeEnumCode.trim();
        if (CABINET_PURCHASE_ORDER.code.equals(trimmed)) {
            return true;
        }
        if (CABINET_STOCKTAKE.code.equals(trimmed)) {
            return true;
        }
        if (PHARMACY_STOCKTAKE.code.equals(trimmed)) {
            return true;
        }
        if (DEPT_STOCKTAKE.code.equals(trimmed)) {
            return true;
        }
        if (CABINET_GAIN_LOSS.code.equals(trimmed)) {
            return true;
        }
        if (PHARMACY_GAIN_LOSS.code.equals(trimmed)) {
            return true;
        }
        if (DEPT_GAIN_LOSS.code.equals(trimmed)) {
            return true;
        }
        if (MEDICATION_SUMMARY_ORDER.code.equals(trimmed)) {
            return true;
        }
        if (DEPT_DEVICE_STOCKTAKE.code.equals(trimmed)) {
            return true;
        }
        if (DEPT_ISSUE.code.equals(trimmed)) {
            return true;
        }
        if (DEPT_ISSUE_RETURN.code.equals(trimmed)) {
            return true;
        }
        if (DEPT_PURCHASE_REQUEST.code.equals(trimmed)) {
            return true;
        }
        if (isOpeningTypeCode(trimmed)) {
            return true;
        }
        return false;
    }

    /**
     * 是否为库存期初类供应单据（药库/药房/科室药房 OPENING）。
     *
     * <p>对应 AS-BAS-INV-001：执行单据；同意后写库存与条件追溯；不进 {@link #requiresFinanceApproval(String)}。</p>
     *
     * @param typeEnumCode 持久化 {@link #getCode()}；空白视为非期初
     * @return 命中三类 OPENING 时为 {@code true}
     */
    public static boolean isOpeningTypeCode(String typeEnumCode) {
        if (typeEnumCode == null || typeEnumCode.isBlank()) {
            return false;
        }
        String trimmed = typeEnumCode.trim();
        if (CABINET_OPENING.code.equals(trimmed)) {
            return true;
        }
        if (PHARMACY_OPENING.code.equals(trimmed)) {
            return true;
        }
        if (DEPT_OPENING.code.equals(trimmed)) {
            return true;
        }
        return false;
    }

    /**
     * 是否为货位分配类供应单据（药库/药房/科室货位分配）。
     *
     * <p>同库房整理货位；同意后双侧发放 + 库存源减目增；不进 {@link #requiresFinanceApproval(String)}。</p>
     *
     * @param typeEnumCode 持久化 {@link #getCode()}；空白视为非货位分配
     * @return 命中三类 LOCATION_ALLOCATION 时为 {@code true}
     */
    public static boolean isLocationAllocationTypeCode(String typeEnumCode) {
        if (typeEnumCode == null || typeEnumCode.isBlank()) {
            return false;
        }
        String trimmed = typeEnumCode.trim();
        if (CABINET_LOCATION_ALLOCATION.code.equals(trimmed)) {
            return true;
        }
        if (PHARMACY_LOCATION_ALLOCATION.code.equals(trimmed)) {
            return true;
        }
        if (DEPT_LOCATION_ALLOCATION.code.equals(trimmed)) {
            return true;
        }
        return false;
    }

    /**
     * 是否为科室领用类供应单据（{@link #DEPT_ISSUE}）。
     *
     * <p>领用行 {@code item_quantity} 存正数领用量；单端点仅 {@code purpose_location_id}。</p>
     *
     * @param typeEnumCode 持久化 {@link #getCode()}；空白视为非领用
     * @return 命中领用白名单时为 {@code true}
     */
    public static boolean isDeptIssueTypeCode(String typeEnumCode) {
        if (typeEnumCode == null || typeEnumCode.isBlank()) {
            return false;
        }
        return DEPT_ISSUE.code.equals(typeEnumCode.trim());
    }

    /**
     * 是否为科室退领类供应单据（{@link #DEPT_ISSUE_RETURN}）。
     *
     * <p>退领行 {@code item_quantity} 存正数退回量；{@code original_bus_no} 指向源 {@link #DEPT_ISSUE}。</p>
     *
     * @param typeEnumCode 持久化 {@link #getCode()}；空白视为非退领
     * @return 命中退领白名单时为 {@code true}
     */
    public static boolean isDeptIssueReturnTypeCode(String typeEnumCode) {
        if (typeEnumCode == null || typeEnumCode.isBlank()) {
            return false;
        }
        return DEPT_ISSUE_RETURN.code.equals(typeEnumCode.trim());
    }

    /**
     * 是否为科室采购申请类供应单据（{@link #DEPT_PURCHASE_REQUEST}）。
     *
     * <p>申请单：同意仅终态；产品定义级选品；单端点仅 {@code purpose_location_id}；不写供应商。</p>
     *
     * @param typeEnumCode 持久化 {@link #getCode()}；空白视为非本类
     * @return 命中科室采购申请白名单时为 {@code true}
     */
    public static boolean isDeptPurchaseRequestTypeCode(String typeEnumCode) {
        if (typeEnumCode == null || typeEnumCode.isBlank()) {
            return false;
        }
        return DEPT_PURCHASE_REQUEST.code.equals(typeEnumCode.trim());
    }

    /**
     * 是否属于须「财务审批」岗位才能 agree/reject 的供应单（B.10.8.1 持久化 {@code type_enum} 白名单）。
     *
     * <p>财务审批族（对齐 <strong>AS-FIN-APR-001</strong>）：药库进货、退供应商、药库/药房/科室损益、
     * 药库/药房/科室盘点。<strong>不含</strong>已废止的科室耗材盘点。订货、退库入库、请领、出库、调拨等<strong>不在</strong>本列（原业务页审批、不校财务角色）。
     * 调价单不经本方法，走独立域 {@code FinanceApprovalAuthorizer#assertFinanceApprovalRole}。</p>
     *
     * @param typeEnumCode 持久化 {@link #getCode()}；空白视为否
     * @return 命中财务审批族白名单时为 {@code true}
     */
    public static boolean requiresFinanceApproval(String typeEnumCode) {
        if (typeEnumCode == null || typeEnumCode.isBlank()) {
            return false;
        }
        String trimmed = typeEnumCode.trim();
        if (CABINET_INBOUND_RECEIPT.code.equals(trimmed)) {
            return true;
        }
        if (CABINET_RETURN_TO_SUPPLIER.code.equals(trimmed)) {
            return true;
        }
        if (CABINET_GAIN_LOSS.code.equals(trimmed)) {
            return true;
        }
        if (PHARMACY_GAIN_LOSS.code.equals(trimmed)) {
            return true;
        }
        if (DEPT_GAIN_LOSS.code.equals(trimmed)) {
            return true;
        }
        if (CABINET_STOCKTAKE.code.equals(trimmed)) {
            return true;
        }
        if (PHARMACY_STOCKTAKE.code.equals(trimmed)) {
            return true;
        }
        if (DEPT_STOCKTAKE.code.equals(trimmed)) {
            return true;
        }
        return false;
    }

    /**
     * 财务审批族供应类型持久化码列表（只读副本），供财务审批列表 {@code typeEnums} 默认收窄。
     *
     * <p>与 {@link #requiresFinanceApproval(String)} 白名单一致；不含调价（调价非 {@code SupplyType}）；不含已废止的科室耗材盘点。</p>
     *
     * @return 不可变码列表
     */
    public static List<String> listFinanceApprovalTypeCodes() {
        return List.of(
            CABINET_INBOUND_RECEIPT.code,
            CABINET_RETURN_TO_SUPPLIER.code,
            CABINET_GAIN_LOSS.code,
            PHARMACY_GAIN_LOSS.code,
            DEPT_GAIN_LOSS.code,
            CABINET_STOCKTAKE.code,
            PHARMACY_STOCKTAKE.code,
            DEPT_STOCKTAKE.code);
    }
}

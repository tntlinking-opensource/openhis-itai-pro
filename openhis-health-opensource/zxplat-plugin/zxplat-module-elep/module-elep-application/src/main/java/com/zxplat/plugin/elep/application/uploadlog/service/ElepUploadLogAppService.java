/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.application.uploadlog.service;

import static com.zxplat.framework.core.application.util.StringUtils.trimToNull;

import com.zxplat.framework.core.application.dto.PagedResult;
import com.zxplat.framework.core.application.exception.BusinessException;
import com.zxplat.framework.core.infrastructure.multitenancy.TenantUtils;
import com.zxplat.plugin.elep.application.uploadlog.mapper.ElepUploadLogAppMapper;
import com.zxplat.plugin.elep.application.uploadlog.request.GetElepUploadLogDetailRequest;
import com.zxplat.plugin.elep.application.uploadlog.request.QueryElepUploadLogPageRequest;
import com.zxplat.plugin.elep.application.uploadlog.response.ElepUploadLogDetailResult;
import com.zxplat.plugin.elep.application.uploadlog.response.ElepUploadLogRowResult;
import com.zxplat.plugin.elep.domain.prescription.entity.YbElepPrescription;
import com.zxplat.plugin.elep.domain.prescription.entity.YbElepUploadLog;
import com.zxplat.plugin.elep.domain.prescription.repository.YbElepPrescriptionRepository;
import com.zxplat.plugin.elep.domain.prescription.repository.YbElepUploadLogRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 电子处方出站调用日志（对齐医保调用日志；表 {@code yb_elep_upload_log}）。
 *
 * <p>POST /api/app/elepUploadLog/queryUploadLogPage · getUploadLogDetail</p>
 */
@Service
@RequiredArgsConstructor
public class ElepUploadLogAppService {

    private static final long MAX_RANGE_DAYS = 31L;

    private final YbElepUploadLogRepository uploadLogRepository;
    private final YbElepPrescriptionRepository prescriptionRepository;

    /**
     * 分页查询出站日志（列表仅报文摘要）。
     */
    public PagedResult<ElepUploadLogRowResult> queryUploadLogPage(QueryElepUploadLogPageRequest request) {
        if (request == null) {
            throw new BusinessException("ELEP_UPLOAD_LOG_QUERY_REQUIRED", "查询请求不能为空");
        }
        assertTimeWindow(request.getCreatedFrom(), request.getCreatedTo());

        List<Long> prescriptionIdsFilter = resolvePrescriptionIds(request);
        if (prescriptionIdsFilter != null && prescriptionIdsFilter.isEmpty()) {
            return emptyPage(request);
        }

        int pageNo = request.getPageNo() == null || request.getPageNo() < 1 ? 1 : request.getPageNo();
        int pageSize = request.getPageSize() == null || request.getPageSize() < 1 ? 20 : request.getPageSize();
        if (pageSize > 200) {
            pageSize = 200;
        }

        Long tenantId = TenantUtils.getCurrentTenantId();
        String opCode = trimToNull(request.getOpCode());
        String errKeyword = trimToNull(request.getErrMsgKeyword());
        Boolean success = request.getSuccess();
        LocalDateTime from = request.getCreatedFrom();
        LocalDateTime to = request.getCreatedTo();
        List<Long> rxIds = prescriptionIdsFilter;

        Specification<YbElepUploadLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (tenantId != null) {
                predicates.add(cb.equal(root.get("tenantId"), tenantId));
            }
            predicates.add(cb.equal(root.get("isDeleted"), Boolean.FALSE));
            predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            if (opCode != null) {
                predicates.add(cb.equal(root.get("opCode"), opCode));
            }
            if (success != null) {
                predicates.add(cb.equal(root.get("success"), success));
            }
            if (rxIds != null) {
                predicates.add(root.get("prescriptionId").in(rxIds));
            }
            if (errKeyword != null) {
                predicates.add(cb.like(cb.lower(root.get("errorMessage")),
                        "%" + errKeyword.toLowerCase() + "%"));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<YbElepUploadLog> page = uploadLogRepository.findAll(
                spec,
                PageRequest.of(pageNo - 1, pageSize, Sort.by(Sort.Direction.DESC, "createdAt", "id")));

        Map<Long, YbElepPrescription> rxById = loadPrescriptions(page.getContent());
        List<ElepUploadLogRowResult> rows = new ArrayList<>(page.getContent().size());
        for (YbElepUploadLog row : page.getContent()) {
            rows.add(ElepUploadLogAppMapper.toRow(row, rxById.get(row.getPrescriptionId())));
        }
        return PagedResult.of(rows, page.getTotalElements(), pageNo, pageSize);
    }

    /**
     * 单条详情（含请求/响应全文）。
     */
    public ElepUploadLogDetailResult getUploadLogDetail(GetElepUploadLogDetailRequest request) {
        if (request == null || request.getId() == null) {
            throw new BusinessException("ELEP_UPLOAD_LOG_ID_REQUIRED", "日志主键不能为空");
        }
        YbElepUploadLog row = uploadLogRepository.findById(request.getId())
                .orElseThrow(() -> new BusinessException("ELEP_UPLOAD_LOG_NOT_FOUND", "出站日志不存在"));
        if (Boolean.TRUE.equals(row.getIsDeleted())) {
            throw new BusinessException("ELEP_UPLOAD_LOG_NOT_FOUND", "出站日志不存在");
        }
        Long tenantId = TenantUtils.getCurrentTenantId();
        if (tenantId != null && row.getTenantId() != null && !tenantId.equals(row.getTenantId())) {
            throw new BusinessException("ELEP_UPLOAD_LOG_NOT_FOUND", "出站日志不存在");
        }
        YbElepPrescription prescription = null;
        if (row.getPrescriptionId() != null) {
            prescription = prescriptionRepository.findById(row.getPrescriptionId()).orElse(null);
        }
        return ElepUploadLogAppMapper.toDetail(row, prescription);
    }

    /**
     * 按处方号条件解析 prescriptionId 集合；无相关条件返回 null（不收窄）。
     */
    private List<Long> resolvePrescriptionIds(QueryElepUploadLogPageRequest request) {
        Long prescriptionId = request.getPrescriptionId();
        String hiRxno = trimToNull(request.getHiRxno());
        String hospRxno = trimToNull(request.getHospRxno());
        if (prescriptionId == null && hiRxno == null && hospRxno == null) {
            return null;
        }

        Set<Long> ids = null;
        if (prescriptionId != null) {
            ids = new HashSet<>();
            ids.add(prescriptionId);
        }
        if (hiRxno != null) {
            Long foundId = prescriptionRepository
                    .findFirstByHiRxnoAndIsDeletedFalseOrderByUpdatedAtDesc(hiRxno)
                    .map(YbElepPrescription::getId)
                    .orElse(null);
            if (foundId == null) {
                return List.of();
            }
            if (ids == null) {
                ids = new HashSet<>();
                ids.add(foundId);
            } else if (!ids.contains(foundId)) {
                return List.of();
            }
        }
        if (hospRxno != null) {
            Long tenantId = TenantUtils.getCurrentTenantId();
            List<YbElepPrescription> matched = prescriptionRepository.findAll((root, query, cb) -> {
                List<Predicate> predicates = new ArrayList<>();
                if (tenantId != null) {
                    predicates.add(cb.equal(root.get("tenantId"), tenantId));
                }
                predicates.add(cb.equal(root.get("isDeleted"), Boolean.FALSE));
                predicates.add(cb.like(cb.lower(root.get("hospRxno")),
                        "%" + hospRxno.toLowerCase() + "%"));
                return cb.and(predicates.toArray(new Predicate[0]));
            });
            Set<Long> hospIds = new HashSet<>();
            for (YbElepPrescription rx : matched) {
                if (rx.getId() != null) {
                    hospIds.add(rx.getId());
                }
            }
            if (hospIds.isEmpty()) {
                return List.of();
            }
            if (ids == null) {
                ids = hospIds;
            } else {
                ids.retainAll(hospIds);
                if (ids.isEmpty()) {
                    return List.of();
                }
            }
        }
        return ids == null ? null : new ArrayList<>(ids);
    }

    private Map<Long, YbElepPrescription> loadPrescriptions(List<YbElepUploadLog> logs) {
        Set<Long> ids = new HashSet<>();
        for (YbElepUploadLog log : logs) {
            if (log.getPrescriptionId() != null) {
                ids.add(log.getPrescriptionId());
            }
        }
        Map<Long, YbElepPrescription> map = new HashMap<>();
        if (ids.isEmpty()) {
            return map;
        }
        for (YbElepPrescription rx : prescriptionRepository.findAllById(ids)) {
            if (rx != null && rx.getId() != null) {
                map.put(rx.getId(), rx);
            }
        }
        return map;
    }

    private static void assertTimeWindow(LocalDateTime from, LocalDateTime to) {
        if (from == null || to == null) {
            throw new BusinessException("ELEP_UPLOAD_LOG_TIME_REQUIRED", "请选择调用时间范围");
        }
        if (to.isBefore(from)) {
            throw new BusinessException("ELEP_UPLOAD_LOG_TIME_INVALID", "结束时间不能早于开始时间");
        }
        long days = ChronoUnit.DAYS.between(from.toLocalDate(), to.toLocalDate()) + 1;
        if (days > MAX_RANGE_DAYS) {
            throw new BusinessException(
                    "ELEP_UPLOAD_LOG_TIME_TOO_LONG",
                    "时间跨度最长 " + MAX_RANGE_DAYS + " 天");
        }
    }

    private static PagedResult<ElepUploadLogRowResult> emptyPage(QueryElepUploadLogPageRequest request) {
        int pageNo = request.getPageNo() == null || request.getPageNo() < 1 ? 1 : request.getPageNo();
        int pageSize = request.getPageSize() == null || request.getPageSize() < 1 ? 20 : request.getPageSize();
        return PagedResult.of(List.of(), 0L, pageNo, pageSize);
    }
}

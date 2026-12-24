/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.repository;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.zxplat.plugin.elep.domain.prescription.constants.ElepPrescriptionConstants;
import com.zxplat.plugin.elep.domain.prescription.queries.model.ElepPlatformMapQueryModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Optional;

/**
 * JDBC 只读 {@code yb_encounter_platform_map}（与目录镜像同一库、不经 CHS Maven）。
 * <p>并补充参保地（person_cache）与 2201 登记 begntime，供 A0001/FSI 与登记对齐。</p>
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class ElepEncounterPlatformMapReadRepositoryJdbc implements ElepEncounterPlatformMapReadRepository {

    private final JdbcTemplate jdbcTemplate;

    /**
     * 优先普通门诊 map(11)；无则回落同就诊任意有效挂号行（慢特 140104 等）。
     *
     * @param encounterId 就诊主键
     * @param tenantId    租户
     * @return 最近一条可用 map
     */
    @Override
    public Optional<ElepPlatformMapQueryModel> findGeneralOutpatientMap(Long encounterId, Long tenantId) {
        if (encounterId == null || tenantId == null) {
            return Optional.empty();
        }
        try {
            Optional<ElepPlatformMapQueryModel> general = this.queryMap(
                encounterId, tenantId, ElepPrescriptionConstants.MED_TYPE_GENERAL_OUTPATIENT);
            if (general.isPresent()) {
                return general;
            }
            return this.queryMap(encounterId, tenantId, null);
        } catch (DataAccessException ex) {
            return Optional.empty();
        }
    }

    private Optional<ElepPlatformMapQueryModel> queryMap(Long encounterId, Long tenantId, String medTypeExact) {
        String sql = """
                SELECT mdtrt_id, psn_no, ipt_otp_no, contract_id, med_type
                FROM yb_encounter_platform_map
                WHERE encounter_id = ?
                  AND tenant_id = ?
                  AND is_deleted = false
                """;
        Object[] args;
        if (medTypeExact != null) {
            sql += " AND med_type = ?";
            args = new Object[] {encounterId, tenantId, medTypeExact};
        } else {
            args = new Object[] {encounterId, tenantId};
        }
        sql += " ORDER BY updated_at DESC NULLS LAST, id DESC LIMIT 1";
        List<ElepPlatformMapQueryModel> rows = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> {
                    Long contractId = null;
                    Object contractIdObj = rs.getObject("contract_id");
                    if (contractIdObj != null) {
                        contractId = rs.getLong("contract_id");
                    }
                    return new ElepPlatformMapQueryModel()
                            .setMdtrtId(rs.getString("mdtrt_id"))
                            .setPsnNo(rs.getString("psn_no"))
                            .setIptOtpNo(rs.getString("ipt_otp_no"))
                            .setContractId(contractId)
                            .setMedType(rs.getString("med_type"));
                },
                args);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        ElepPlatformMapQueryModel map = rows.get(0);
        enrichInsuplcAdmdvs(map, tenantId);
        enrichMdtrtTimeFrom2201(map, encounterId, tenantId);
        return Optional.of(map);
    }

    /**
     * 参保地：优先 person_cache；缺省再从 2201 请求报文头/data 兜底。
     */
    private void enrichInsuplcAdmdvs(ElepPlatformMapQueryModel map, Long tenantId) {
        String psnNo = trim(map.getPsnNo());
        if (psnNo == null) {
            return;
        }
        try {
            List<String> rows = jdbcTemplate.query(
                    """
                            SELECT insuplc_admdvs
                            FROM yb_person_cache
                            WHERE psn_no = ?
                              AND tenant_id = ?
                              AND is_deleted = false
                              AND insuplc_admdvs IS NOT NULL
                              AND btrim(insuplc_admdvs) <> ''
                            ORDER BY updated_at DESC NULLS LAST, id DESC
                            LIMIT 1
                            """,
                    (rs, rowNum) -> rs.getString("insuplc_admdvs"),
                    psnNo,
                    tenantId);
            if (!rows.isEmpty()) {
                map.setInsuplcAdmdvs(trim(rows.get(0)));
            }
        } catch (DataAccessException ex) {
            log.debug("ELEP person_cache insuplc lookup skipped: {}", ex.getMessage());
        }
    }

    /**
     * mdtrtTime：取本就诊最近成功 2201 的 begntime。
     * <p>现网 2201 日志常缺 {@code encounter_id}，故同时按 response 中 mdtrt_id / request 中 psn_no 回查。</p>
     */
    private void enrichMdtrtTimeFrom2201(ElepPlatformMapQueryModel map, Long encounterId, Long tenantId) {
        String mdtrtId = trim(map.getMdtrtId());
        String psnNo = trim(map.getPsnNo());
        try {
            List<String> rows = jdbcTemplate.query(
                    """
                            SELECT request_json
                            FROM yb_invoke_log
                            WHERE tenant_id = ?
                              AND infno = '2201'
                              AND is_deleted = false
                              AND request_json IS NOT NULL
                              AND btrim(request_json) <> ''
                              AND (
                                    encounter_id = ?
                                 OR (? IS NOT NULL AND response_json IS NOT NULL
                                     AND position(? in response_json) > 0)
                                 OR (? IS NOT NULL AND position(? in request_json) > 0)
                              )
                            ORDER BY
                              CASE
                                WHEN ? IS NOT NULL
                                 AND response_json IS NOT NULL
                                 AND position(? in response_json) > 0 THEN 0
                                WHEN encounter_id = ? THEN 1
                                ELSE 2
                              END,
                              created_at DESC NULLS LAST,
                              id DESC
                            LIMIT 1
                            """,
                    (rs, rowNum) -> rs.getString("request_json"),
                    tenantId,
                    encounterId,
                    mdtrtId,
                    mdtrtId == null ? "" : mdtrtId,
                    psnNo,
                    psnNo == null ? "" : psnNo,
                    mdtrtId,
                    mdtrtId == null ? "" : mdtrtId,
                    encounterId);
            if (rows.isEmpty()) {
                return;
            }
            String begntime = extractBegntime(rows.get(0));
            if (begntime != null) {
                map.setMdtrtTime(begntime);
            }
            if (!StringUtils.hasText(map.getInsuplcAdmdvs())) {
                String insuplc = extractInsuplc(rows.get(0));
                if (insuplc != null) {
                    map.setInsuplcAdmdvs(insuplc);
                }
            }
        } catch (DataAccessException ex) {
            log.debug("ELEP 2201 begntime lookup skipped: {}", ex.getMessage());
        }
    }

    private static String extractBegntime(String requestJson) {
        if (!StringUtils.hasText(requestJson)) {
            return null;
        }
        try {
            JSONObject root = JSON.parseObject(requestJson);
            if (root == null) {
                return null;
            }
            String direct = trim(root.getString("begntime"));
            if (direct != null) {
                return direct;
            }
            JSONObject data = root.getJSONObject("data");
            if (data != null) {
                String fromData = trim(data.getString("begntime"));
                if (fromData != null) {
                    return fromData;
                }
            }
            JSONObject input = root.getJSONObject("input");
            if (input != null) {
                JSONObject inputData = input.getJSONObject("data");
                if (inputData != null) {
                    return trim(inputData.getString("begntime"));
                }
                return trim(input.getString("begntime"));
            }
        } catch (Exception ignored) {
            // ignore malformed log
        }
        return null;
    }

    private static String extractInsuplc(String requestJson) {
        if (!StringUtils.hasText(requestJson)) {
            return null;
        }
        try {
            JSONObject root = JSON.parseObject(requestJson);
            if (root == null) {
                return null;
            }
            String direct = trim(root.getString("insuplc_admdvs"));
            if (direct != null) {
                return direct;
            }
            JSONObject data = root.getJSONObject("data");
            if (data != null) {
                String fromData = trim(data.getString("insuplc_admdvs"));
                if (fromData != null) {
                    return fromData;
                }
            }
            JSONObject input = root.getJSONObject("input");
            if (input != null) {
                return trim(input.getString("insuplc_admdvs"));
            }
        } catch (Exception ignored) {
            // ignore
        }
        return null;
    }

    private static String trim(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}

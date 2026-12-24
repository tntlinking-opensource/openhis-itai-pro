/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.prescription.repository;

import com.zxplat.plugin.elep.domain.prescription.entity.YbElepUploadLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

public interface YbElepUploadLogRepository
        extends JpaRepository<YbElepUploadLog, Long>, JpaSpecificationExecutor<YbElepUploadLog> {

    List<YbElepUploadLog> findByPrescriptionIdOrderByCreatedAtDesc(Long prescriptionId);
}

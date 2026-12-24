/*
 * Copyright © 2026 OpenHIS Contributors
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */
package com.zxplat.plugin.elep.domain.client;

import com.zxplat.plugin.elep.domain.prescription.command.ElepClonePrescriptionCommand;
import com.zxplat.plugin.elep.domain.prescription.command.ElepMedResultQuery;
import com.zxplat.plugin.elep.domain.prescription.result.ElepMedResultResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepPatientHistoryQuery;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPatientHistoryResult;
import com.zxplat.plugin.elep.domain.prescription.result.ElepPrescriptionDraft;
import com.zxplat.plugin.elep.domain.prescription.command.ElepQueryCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepQueryResult;
import com.zxplat.plugin.elep.domain.prescription.command.ElepRevokeCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepRevokeResult;
import com.zxplat.plugin.elep.domain.snapshot.ElepRxNoSnapshot;
import com.zxplat.plugin.elep.domain.prescription.command.ElepUploadCommand;
import com.zxplat.plugin.elep.domain.prescription.result.ElepUploadResult;

import java.util.Optional;

/**
 * 电子处方中台 Client（由 {@code module-elep-bridge} / application 实现；省市差异在契约 transport）。
 */
public interface ElepPrescriptionClient {

    /** 合同是否走电子处方。 */
    boolean supportsContract(Long contractId);

    ElepUploadResult upload(ElepUploadCommand command);

    ElepRevokeResult revoke(ElepRevokeCommand command);

    ElepQueryResult query(ElepQueryCommand command);

    ElepMedResultResult queryMedResult(ElepMedResultQuery query);

    Optional<ElepRxNoSnapshot> findRxNoByPrescription(Long prescriptionGroupId);

    Optional<ElepRxNoSnapshot> findRxNoByPrescriptionNo(String prescriptionNo);

    ElepPatientHistoryResult listPatientHistory(ElepPatientHistoryQuery query);

    ElepPrescriptionDraft cloneToNewEncounter(ElepClonePrescriptionCommand command);
}

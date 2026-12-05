package com.parikshahub.allocationservice.admitcard;

import com.parikshahub.allocationservice.allocation.SeatDetail;
import com.parikshahub.allocationservice.allocation.SeatRepository;
import com.parikshahub.common.storage.ObjectStorageClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Shared by both SeatAllocatedEventHandler (first admit card, version 1) and
 * AdmitCardReplacementEventHandler (a later version, after a centre
 * cancellation or photo update) - the actual QR/PDF/upload work is identical
 * either way, only the version number differs.
 */
@Service
public class AdmitCardGenerationService {

    private static final Logger log = LoggerFactory.getLogger(AdmitCardGenerationService.class);

    private final SeatRepository seatRepository;
    private final AdmitCardRepository admitCardRepository;
    private final QrCodeGenerator qrCodeGenerator;
    private final AdmitCardPdfGenerator pdfGenerator;
    private final ObjectStorageClient objectStorageClient;

    public AdmitCardGenerationService(SeatRepository seatRepository,
                                       AdmitCardRepository admitCardRepository,
                                       QrCodeGenerator qrCodeGenerator,
                                       AdmitCardPdfGenerator pdfGenerator,
                                       ObjectStorageClient objectStorageClient) {
        this.seatRepository = seatRepository;
        this.admitCardRepository = admitCardRepository;
        this.qrCodeGenerator = qrCodeGenerator;
        this.pdfGenerator = pdfGenerator;
        this.objectStorageClient = objectStorageClient;
    }

    public void generate(long candidateId, long seatId, int version) {
        if (admitCardRepository.existsForCandidateAndVersion(candidateId, version)) {
            log.info("Admit card v{} already exists for candidate {} - ignoring redelivered event", version, candidateId);
            return;
        }

        SeatDetail seatDetail = seatRepository.findDetailById(seatId)
                .orElseThrow(() -> new IllegalStateException("No seat found for id " + seatId));

        // The QR token (not the candidate id) is what a scanner looks up, so
        // invalidating one version never affects a different version's token.
        String qrToken = UUID.randomUUID().toString();
        byte[] qrPng = qrCodeGenerator.generatePng(qrToken);
        byte[] pdf = pdfGenerator.generatePdf(candidateId, seatDetail.centreName(), seatDetail.district(), seatDetail.seatNumber(), qrPng);

        String storageKey = "admit-cards/%d/v%d.pdf".formatted(candidateId, version);
        objectStorageClient.putObject(storageKey, pdf, "application/pdf");

        admitCardRepository.insert(candidateId, seatId, version, qrToken, storageKey);
    }
}

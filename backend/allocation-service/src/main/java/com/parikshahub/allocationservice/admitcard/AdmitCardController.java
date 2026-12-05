package com.parikshahub.allocationservice.admitcard;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class AdmitCardController {

    private final AdmitCardRepository admitCardRepository;
    private final AdmitCardReplacementService admitCardReplacementService;

    public AdmitCardController(AdmitCardRepository admitCardRepository,
                                AdmitCardReplacementService admitCardReplacementService) {
        this.admitCardRepository = admitCardRepository;
        this.admitCardReplacementService = admitCardReplacementService;
    }

    /** Simulates what a centre's scanner device calls when it scans a QR code. */
    @GetMapping("/api/admit-cards/verify/{qrToken}")
    public Map<String, Object> verify(@PathVariable String qrToken) {
        return admitCardRepository.findByQrToken(qrToken)
                .<Map<String, Object>>map(card -> Map.of(
                        "status", card.getStatus(),
                        "candidateId", card.getCandidateId(),
                        "version", card.getVersion()))
                .orElse(Map.of("status", "NOT_FOUND"));
    }

    /** Urgent: e.g. the candidate's centre was cancelled, or their photo was updated. */
    @PostMapping("/api/candidates/{candidateId}/admit-cards/replace")
    public AdmitCard replace(@PathVariable long candidateId) {
        return admitCardReplacementService.requestReplacement(candidateId);
    }
}

package com.parikshahub.scoringresultsservice.omr;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/omr-batches")
public class OmrBatchController {

    private final OmrBatchService omrBatchService;

    public OmrBatchController(OmrBatchService omrBatchService) {
        this.omrBatchService = omrBatchService;
    }

    @PostMapping
    public ResponseEntity<OmrBatch> upload(@RequestParam("file") MultipartFile file) throws IOException {
        OmrBatch batch = omrBatchService.upload(file.getOriginalFilename(), file.getBytes());
        return ResponseEntity.status(HttpStatus.CREATED).body(batch);
    }
}

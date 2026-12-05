package com.parikshahub.applicationservice.objection;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ObjectionController {

    private final ObjectionService objectionService;

    public ObjectionController(ObjectionService objectionService) {
        this.objectionService = objectionService;
    }

    @PostMapping("/api/candidates/{candidateId}/objections")
    public ResponseEntity<Objection> submit(@PathVariable long candidateId, @RequestBody Objection request) {
        Objection objection = objectionService.submit(candidateId, request.getQuestionId(), request.getReason());
        return ResponseEntity.status(HttpStatus.CREATED).body(objection);
    }

    @PostMapping("/api/objections/{objectionId}/resolve")
    public ObjectionResolution resolve(@PathVariable long objectionId,
                                        @RequestHeader("Idempotency-Key") String idempotencyKey,
                                        @RequestBody ResolveObjectionRequest request) {
        return objectionService.resolve(objectionId, request.isUpheld(), idempotencyKey);
    }
}

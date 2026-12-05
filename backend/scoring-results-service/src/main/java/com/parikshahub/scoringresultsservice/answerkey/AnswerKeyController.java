package com.parikshahub.scoringresultsservice.answerkey;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/answer-keys")
public class AnswerKeyController {

    private final AnswerKeyService answerKeyService;

    public AnswerKeyController(AnswerKeyService answerKeyService) {
        this.answerKeyService = answerKeyService;
    }

    /** version is "v1" (provisional, published before the objection window) or "v2" (revised, after). */
    @PostMapping("/{version}")
    public void publish(@PathVariable String version, @RequestBody List<AnswerKeyEntry> entries) {
        answerKeyService.publishVersion(version, entries);
    }

    @GetMapping("/{version}")
    public List<AnswerKey> get(@PathVariable String version) {
        return answerKeyService.getVersion(version);
    }
}

package have.review.controller;

import have.review.service.RiskForm;
import have.review.service.RiskInfo;
import have.review.service.RiskService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 위험 분석 진입점 (클래스 다이어그램 v3의 RiskController, docs/api.md 5.1). 담당 B, B4. */
@RestController
public class RiskController {

    private final RiskService riskService;

    public RiskController(RiskService riskService) {
        this.riskService = riskService;
    }

    /** POST /api/versions/{versionId}/risk-assessments → 201 */
    @PostMapping("/api/versions/{versionId}/risk-assessments")
    @ResponseStatus(HttpStatus.CREATED)
    public RiskInfo assessRisk(@PathVariable long versionId, @RequestBody RiskForm form) {
        return riskService.assessRisk(versionId, form);
    }
}

package have.work.controller;

import have.auth.IAuthorization;
import have.work.service.ContributionDetail;
import have.work.service.ContributionRequest;
import have.work.service.ContributionService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 기여 기록 진입점 (IWorkAPI.addContribution, docs/api.md 4.5). 담당 A. */
@RestController
public class ContributionController {

    private final ContributionService contributionService;
    private final IAuthorization authorization;

    public ContributionController(ContributionService contributionService, IAuthorization authorization) {
        this.contributionService = contributionService;
        this.authorization = authorization;
    }

    /** POST /api/versions/{versionId}/contributions — 기여 기록 추가 (UC01, A3) */
    @PostMapping("/api/versions/{versionId}/contributions")
    @ResponseStatus(HttpStatus.CREATED)
    public ContributionDetail addContribution(@PathVariable long versionId, @RequestBody(required = false) ContributionRequest request) {
        return contributionService.addContribution(authorization.getCurrentUser().getUserId(), versionId, request);
    }
}

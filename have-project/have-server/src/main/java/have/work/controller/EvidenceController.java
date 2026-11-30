package have.work.controller;

import java.io.IOException;

import have.auth.IAuthorization;
import have.work.service.EvidenceDetail;
import have.work.service.EvidenceRequest;
import have.work.service.EvidenceService;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 근거자료 진입점 (IWorkAPI.addEvidence, docs/api.md 4.6). 담당 A.
 * 설계서의 addWebSource · addSupportFile은 주소 하나(multipart)로 받고 유형에 따라 서비스에서 나눈다.
 */
@RestController
public class EvidenceController {

    private final EvidenceService evidenceService;
    private final IAuthorization authorization;

    public EvidenceController(EvidenceService evidenceService, IAuthorization authorization) {
        this.evidenceService = evidenceService;
        this.authorization = authorization;
    }

    /** POST /api/versions/{versionId}/evidences (multipart: data, SUPPORT_FILE이면 file) — 근거자료 추가 (UC02, A5) */
    @PostMapping(path = "/api/versions/{versionId}/evidences", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public EvidenceDetail addEvidence(@PathVariable long versionId, @RequestPart(name = "data", required = false) EvidenceRequest data,
            @RequestPart(name = "file", required = false) MultipartFile file) throws IOException {
        return evidenceService.addEvidence(authorization.getCurrentUser().getUserId(), versionId, data,
                file == null ? null : file.getOriginalFilename(), file == null ? null : file.getBytes());
    }
}

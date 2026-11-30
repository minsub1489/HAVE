package have.work.controller;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import have.auth.IAuthorization;
import have.work.service.ResubmitDetail;
import have.work.service.ResubmitRequest;
import have.work.service.ResubmitResult;
import have.work.service.RevisionService;
import have.work.service.VersionFile;
import have.work.service.VersionService;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 수정본 재제출 진입점 (IWorkAPI.resubmit, docs/api.md 4.7). UC05, A14. */
@RestController
public class RevisionController {

    private final RevisionService revisionService;
    private final VersionService versionService;
    private final IAuthorization authorization;

    public RevisionController(RevisionService revisionService, VersionService versionService, IAuthorization authorization) {
        this.revisionService = revisionService;
        this.versionService = versionService;
        this.authorization = authorization;
    }

    /** POST /api/works/{workId}/resubmissions (multipart: file, data, evidenceFiles) */
    @PostMapping(path = "/api/works/{workId}/resubmissions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ResubmitDetail resubmit(@PathVariable long workId, @RequestPart(name = "file", required = false) MultipartFile file,
            @RequestPart(name = "data", required = false) ResubmitRequest data,
            @RequestPart(name = "evidenceFiles", required = false) List<MultipartFile> evidenceFiles) throws IOException {
        List<VersionFile> files = new ArrayList<>();
        if (evidenceFiles != null) {
            for (MultipartFile evidence : evidenceFiles) {
                files.add(new VersionFile(evidence.getOriginalFilename(), evidence.getBytes()));
            }
        }
        ResubmitResult result = revisionService.resubmit(authorization.getCurrentUser().getUserId(), workId,
                file == null ? null : new VersionFile(file.getOriginalFilename(), file.getBytes()), data, files);
        return new ResubmitDetail(result.isBasisChanged(), versionService.getVersionDetail(result.getVersionId()));
    }
}

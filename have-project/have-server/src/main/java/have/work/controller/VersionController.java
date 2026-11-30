package have.work.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import have.auth.IAuthorization;
import have.work.service.VersionDetail;
import have.work.service.VersionFile;
import have.work.service.VersionRequest;
import have.work.service.VersionService;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 결과물 버전 진입점 (IWorkAPI.uploadVersion · getVersionFile, docs/api.md 4.4 · 4.8). 담당 A. */
@RestController
public class VersionController {

    private final VersionService versionService;
    private final IAuthorization authorization;

    public VersionController(VersionService versionService, IAuthorization authorization) {
        this.versionService = versionService;
        this.authorization = authorization;
    }

    /**
     * POST /api/works/{workId}/versions (multipart: file, data) — 버전 등록 (UC02, A4).
     * 파트가 빠져도 400 문장이 나가도록 required = false로 받고 서비스가 검사한다.
     */
    @PostMapping(path = "/api/works/{workId}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public VersionDetail uploadVersion(@PathVariable long workId, @RequestPart(name = "file", required = false) MultipartFile file,
            @RequestPart(name = "data", required = false) VersionRequest data) throws IOException {
        return versionService.createVersion(authorization.getCurrentUser().getUserId(), workId,
                file == null ? null : file.getOriginalFilename(), file == null ? null : file.getBytes(), data);
    }

    /** GET /api/versions/{versionId}/file — 결과물 파일 내려받기 (A16). 본문은 PDF 바이트, 이름은 Content-Disposition의 filename* */
    @GetMapping("/api/versions/{versionId}/file")
    public ResponseEntity<byte[]> getVersionFile(@PathVariable long versionId) {
        VersionFile file = versionService.getVersionFile(authorization.getCurrentUser().getUserId(), versionId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.getFileName(), StandardCharsets.UTF_8).build().toString())
                .body(file.getContent());
    }
}

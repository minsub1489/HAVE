package have.work.controller;

import java.util.List;

import have.auth.IAuthorization;
import have.work.service.WorkDetail;
import have.work.service.WorkRequest;
import have.work.service.WorkService;
import have.work.service.WorkSummary;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 작업 진입점 (IWorkAPI의 작업 부분, docs/api.md 4.1 ~ 4.3). 사용자는 토큰에서 얻는다(IAuthorization.getCurrentUser). 담당 A. */
@RestController
public class WorkController {

    private final WorkService workService;
    private final IAuthorization authorization;

    public WorkController(WorkService workService, IAuthorization authorization) {
        this.workService = workService;
        this.authorization = authorization;
    }

    /** POST /api/works — 작업 생성 (UC01, A2) */
    @PostMapping("/api/works")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkDetail createWork(@RequestBody(required = false) WorkRequest request) {
        return workService.createWork(authorization.getCurrentUser().getUserId(), request);
    }

    /** GET /api/works?role=&status=&keyword= — 작업 목록 (UC09, A6) */
    @GetMapping("/api/works")
    public List<WorkSummary> getWorks(@RequestParam(required = false) String role, @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        return workService.getWorks(authorization.getCurrentUser().getUserId(), role, status, keyword);
    }

    /** GET /api/works/{workId} — 작업 상세 (A6) */
    @GetMapping("/api/works/{workId}")
    public WorkDetail getWork(@PathVariable long workId) {
        return workService.getWork(authorization.getCurrentUser().getUserId(), workId);
    }
}

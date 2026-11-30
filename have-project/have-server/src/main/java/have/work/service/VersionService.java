package have.work.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.common.ApiException;
import have.common.HashTool;
import have.common.code.WorkStatus;
import have.persistence.FileStore;
import have.persistence.work.WorkRepository;
import have.work.IWorkVersion;
import have.work.ReviewTarget;
import have.work.model.AiDisclosure;
import have.work.model.AiToolUsage;
import have.work.model.Contribution;
import have.work.model.EvidenceItem;
import have.work.model.Work;
import have.work.model.WorkVersion;
import have.work.status.WorkStatusSubject;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 결과물 버전 서비스 (02 Work · IWorkAPI · IWorkVersion, 클래스 v3 서비스 VersionService). 담당 A.
 * IWorkVersion의 유일한 구현이다. 상태 변경은 WorkStatusSubject에, 수정 회차 만들기는 RevisionService에 넘긴다.
 */
@Service
public class VersionService implements IWorkVersion {

    /** UC02: 결과물 PDF는 20MB까지 (확장 프로그램 core.MAX_PDF_BYTES와 같음) */
    static final int MAX_PDF_BYTES = 20 * 1024 * 1024;

    private final WorkRepository works;
    private final FileStore fileStore;
    private final WorkStatusSubject subject;
    private final RevisionService revisionService;
    private final IAuthorization authorization;

    public VersionService(WorkRepository works, FileStore fileStore, WorkStatusSubject subject, RevisionService revisionService,
            IAuthorization authorization) {
        this.works = works;
        this.fileStore = fileStore;
        this.subject = subject;
        this.revisionService = revisionService;
        this.authorization = authorization;
    }

    /**
     * 결과물 버전 등록 (UC02, A4 · IWorkAPI.uploadVersion). 상태 UC02의 순서대로
     * 형식 · 크기 검사(isValidFile) → SHA-256 계산 → 파일 저장(put) → 버전 저장 → setWorkStatus(SUBMITTED).
     * 첫 버전이거나 직전 버전이 APPROVED일 때만 받는다. 버전 저장 이후가 실패하면 저장한 파일을 지운다.
     * 상태는 setWorkStatus가 SUBMITTED로 만들고, 그 통지로 UPLOAD_VERSION 이력이 남는다(사유: v1은 파일 이름, v2부터 변경 사유).
     */
    @Transactional
    public VersionDetail createVersion(long ownerId, long workId, String fileName, byte[] file, VersionRequest request) {
        VersionRequest form = request == null ? new VersionRequest() : request;
        Work work = works.getWork(workId);
        if (work == null) {
            throw ApiException.notFound("작업을 찾을 수 없어요.");
        }
        if (!authorization.isAuthorized(ownerId, workId, AuthAction.EDIT_WORK)) {
            throw ApiException.forbidden("작성자만 결과물을 등록할 수 있어요.");
        }
        String name = WorkFileKey.getSafeName(fileName);
        isValidFile(name, file);
        String fileHash = HashTool.getSha256(file);
        if (form.getFileHash() != null && !form.getFileHash().equalsIgnoreCase(fileHash)) {
            throw ApiException.badRequest("파일이 전송 중에 바뀌었어요. 다시 선택해 주세요.");
        }

        WorkVersion latest = works.getLatestVersion(workId);
        String changeReason = null;
        if (latest != null) {
            if (!TextRules.isText(form.getChangeReason(), 2000)) {
                throw ApiException.badRequest("변경 사유를 2,000자 이내로 입력해 주세요.",
                        Map.of("changeReason", "변경 사유를 2,000자 이내로 입력해 주세요."));
            }
            if (latest.getStatus() != WorkStatus.APPROVED) {
                throw ApiException.conflict("승인 완료된 작업에만 새 버전을 등록할 수 있어요. 수정 요청은 수정본 재제출로 진행해 주세요.");
            }
            if (latest.getFileHash().equals(fileHash)) {
                throw ApiException.conflict("직전 버전과 같은 파일이에요. 수정한 파일을 선택해 주세요.");
            }
            changeReason = form.getChangeReason().trim();
        }
        DisclosureRequest disclosure = getDisclosureToFix(work, latest, form.getAiDisclosure());

        int versionNo = latest == null ? 1 : latest.getVersionNo() + 1;
        String key = WorkFileKey.getVersionKey(workId, versionNo, name);
        fileStore.put(key, file);
        deleteOnRollback(fileStore, key);
        try {
            WorkVersion version = works.saveVersion(new WorkVersion(null, workId, versionNo, fileHash, key, WorkStatus.DRAFT,
                    changeReason, getNow(), 0));
            works.saveDisclosure(disclosure.getDisclosure(version.getVersionId()), disclosure.getToolUsages(version.getVersionId()));
            subject.setWorkStatus(workId, WorkStatus.SUBMITTED, changeReason == null ? name : changeReason);
            return getVersionDetail(version.getVersionId());
        } catch (RuntimeException e) {
            fileStore.delete(key);
            throw e;
        }
    }

    /** 버전 하나의 응답 (docs/api.md 2.2). 작업 상세(A6)와 버전 등록(A4)의 응답에 쓴다. 없는 버전이면 404 */
    @Transactional(readOnly = true)
    public VersionDetail getVersionDetail(long versionId) {
        WorkVersion version = getVersion(versionId);
        List<ToolDetail> tools = new ArrayList<>();
        for (AiToolUsage tool : works.getTools(versionId)) {
            tools.add(new ToolDetail(tool.getToolSeq(), tool.getToolName(), tool.getModelName(), tool.getUsageMethod(), tool.getContribution()));
        }
        AiDisclosure disclosure = works.getDisclosure(versionId);
        DisclosureDetail disclosureDetail = disclosure == null ? null
                : new DisclosureDetail(disclosure.isNoAiUsed(), disclosure.getUsageScope(), tools);
        List<ContributionDetail> contributions = new ArrayList<>();
        for (Contribution row : works.getContributions(versionId)) {
            contributions.add(ContributionService.getDetail(row));
        }
        List<EvidenceDetail> evidences = new ArrayList<>();
        for (EvidenceItem item : works.getEvidences(versionId)) {
            evidences.add(EvidenceService.getDetail(item));
        }
        return new VersionDetail(versionId, version.getWorkId(), version.getVersionNo(), version.getStatus(),
                WorkFileKey.getFileName(version.getFileUri()), version.getFileHash(), version.getChangeReason(), version.getCreatedAt(),
                version.getRevision(), disclosureDetail, contributions, evidences, revisionService.getRevisionRound(versionId));
    }

    /**
     * 결과물 파일 내려받기 ((추가) IWorkAPI.getVersionFile, A16). 그 작업의 구성원만(isAuthorized(…, VIEW), 아니면 403).
     * 검토자와 최종 승인자가 결과물을 여는 데 쓴다. 저장 위치는 돌려주지 않는다.
     */
    @Transactional(readOnly = true)
    public VersionFile getVersionFile(long userId, long versionId) {
        WorkVersion version = getVersion(versionId);
        if (!authorization.isAuthorized(userId, version.getWorkId(), AuthAction.VIEW)) {
            throw ApiException.forbidden("이 작업의 구성원만 파일을 열 수 있어요.");
        }
        byte[] file = fileStore.get(version.getFileUri());
        if (file == null) {
            throw ApiException.notFound("결과물 파일을 찾을 수 없어요.");
        }
        return new VersionFile(WorkFileKey.getFileName(version.getFileUri()), file);
    }

    /**
     * 형식 · 크기 검사 (클래스 v3 VersionService.isValidFile). 확장 프로그램 model.prepareFile과 같은 순서와 문장이다.
     * PDF인지는 확장자와 앞 5바이트(%PDF-)로 본다.
     */
    static void isValidFile(String fileName, byte[] file) {
        if (file == null || file.length == 0) {
            throw ApiException.badRequest("검토할 PDF 파일을 선택해 주세요.", Map.of("file", "검토할 PDF 파일을 선택해 주세요."));
        }
        if (file.length > MAX_PDF_BYTES) {
            throw ApiException.badRequest("20 MB 이하의 PDF를 선택해 주세요.", Map.of("file", "20 MB 이하의 PDF를 선택해 주세요."));
        }
        boolean pdf = fileName.toLowerCase().endsWith(".pdf") && file.length >= 5
                && new String(Arrays.copyOf(file, 5), StandardCharsets.ISO_8859_1).equals("%PDF-");
        if (!pdf) {
            throw ApiException.badRequest("PDF 파일만 등록할 수 있어요. 파일 형식을 확인해 주세요.",
                    Map.of("file", "PDF 파일만 등록할 수 있어요. 파일 형식을 확인해 주세요."));
        }
        if (fileName.length() > 255) {
            throw ApiException.badRequest("파일 이름을 255자 이내로 줄여 주세요.", Map.of("file", "파일 이름을 255자 이내로 줄여 주세요."));
        }
    }

    /** 새 버전에 고정할 AI 신고: 요청에 있으면 그것, 없으면 첫 버전은 작업의 초안, 그다음은 직전 버전의 사본 (docs/api.md 4.4) */
    private DisclosureRequest getDisclosureToFix(Work work, WorkVersion latest, DisclosureRequest requested) {
        DisclosureRequest disclosure = requested;
        if (disclosure == null && latest == null) {
            disclosure = DisclosureRequest.getFromJson(work.getAiDisclosureDraft());
        }
        if (disclosure == null && latest != null) {
            AiDisclosure copy = works.getDisclosure(latest.getVersionId());
            if (copy != null) {
                disclosure = DisclosureRequest.getFromCopy(copy, works.getTools(latest.getVersionId()));
            }
        }
        if (disclosure == null) {
            throw ApiException.badRequest("AI 사용 여부를 선택해 주세요.", Map.of("aiDisclosure", "AI 사용 여부를 선택해 주세요."));
        }
        Map<String, String> errors = disclosure.getErrors();
        if (!errors.isEmpty()) {
            throw ApiException.badRequest(errors.values().iterator().next(), errors);
        }
        return disclosure;
    }

    /** DB 트랜잭션이 롤백되면(커밋 단계의 실패 포함) 저장한 파일을 지운다. 트랜잭션이 없으면(stub) 아무 일도 하지 않는다 */
    static void deleteOnRollback(FileStore fileStore, String key) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    fileStore.delete(key);
                }
            }
        });
    }

    /** 저장 시각. PostgreSQL TIMESTAMP의 정밀도(마이크로초)에 맞춰 두 저장 구현의 값이 같게 한다 */
    static Instant getNow() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * 검토 · 승인 대상 버전의 정보 (A8). 없는 버전이면 404.
     * currentFileHash는 저장된 파일을 지금 다시 읽어 계산한다. 파일이 없어졌으면 null이라 fileHash와 달라 위·변조로 보인다.
     */
    @Override
    @Transactional(readOnly = true)
    public ReviewTarget getReviewTarget(long versionId) {
        WorkVersion version = getVersion(versionId);
        Work work = works.getWork(version.getWorkId());
        WorkVersion latest = works.getLatestVersion(version.getWorkId());
        AiDisclosure disclosure = works.getDisclosure(versionId);
        byte[] file = fileStore.get(version.getFileUri());
        return new ReviewTarget(version.getWorkId(), versionId, version.getVersionNo(), latest.getVersionNo(), work.getOwnerId(),
                work.getTitle(), WorkFileKey.getFileName(version.getFileUri()), version.getStatus(), version.getFileHash(),
                file == null ? null : HashTool.getSha256(file), version.getRevision(), disclosure != null && disclosure.isNoAiUsed());
    }

    /** 등록 당시의 파일 SHA-256 (A8). 없는 버전이면 404 */
    @Override
    @Transactional(readOnly = true)
    public String getVersionHash(long versionId) {
        return getVersion(versionId).getFileHash();
    }

    /** 상태 변경 (A7). WorkStatusSubject가 전이를 검사하고 옵서버에 알린다 */
    @Override
    @Transactional
    public void setWorkStatus(long workId, WorkStatus status) {
        subject.setWorkStatus(workId, status);
    }

    @Override
    @Transactional
    public void setWorkStatus(long workId, WorkStatus status, String reason) {
        subject.setWorkStatus(workId, status, reason);
    }

    /** 수정 회차 만들기 (A17). RevisionService에 넘긴다 */
    @Override
    @Transactional
    public long createRevision(long versionId, Long reviewId, Long caseId, LocalDate dueDate) {
        return revisionService.createRevision(versionId, reviewId, caseId, dueDate);
    }

    /** 재제출로 생긴 버전의 직전 버전 (묶음 5). RevisionService에 넘긴다 */
    @Override
    @Transactional(readOnly = true)
    public Long getBaseVersionId(long versionId) {
        return revisionService.getBaseVersionId(versionId);
    }

    private WorkVersion getVersion(long versionId) {
        WorkVersion version = works.getVersion(versionId);
        if (version == null) {
            throw ApiException.notFound("결과물 버전을 찾을 수 없어요.");
        }
        return version;
    }
}

package have.work.service;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;

import have.common.ApiException;
import have.common.code.RevisionState;
import have.common.code.WorkStatus;
import have.persistence.work.RevisionRepository;
import have.persistence.work.WorkRepository;
import have.work.model.Revision;
import have.work.model.WorkVersion;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 수정 회차를 다루는 서비스 (02 Work · IWorkAPI, 클래스 v3 서비스 RevisionService). 담당 A.
 * 1단계에는 수정 회차 만들기(A17)만 있다. 수정본 재제출 resubmit · isAllResolved · isBasisChanged는 2단계 A14에서 더한다.
 */
@Service
public class RevisionService {

    /** 수정 요청(검토 중)과 반려(승인 대기)를 받을 수 있는 상태. 검토 대기는 IWorkVersion.createRevision의 계약대로 함께 받는다 */
    private static final Set<WorkStatus> REVISABLE = EnumSet.of(WorkStatus.REVIEW_PENDING, WorkStatus.IN_REVIEW, WorkStatus.APPROVAL_PENDING);

    private final WorkRepository works;
    private final RevisionRepository revisions;

    public RevisionService(WorkRepository works, RevisionRepository revisions) {
        this.works = works;
        this.revisions = revisions;
    }

    /**
     * 수정 회차(REVISION, OPEN) 한 행을 만들고 번호를 돌려준다. A17, IWorkVersion.createRevision의 구현.
     * 03의 수정 요청(B13)은 reviewId를, 04의 반려(C14)는 caseId를 넘긴다. 부르는 쪽이 이어서 setWorkStatus(…, REVISION_REQUIRED, 사유)를 부른다.
     */
    @Transactional
    public long createRevision(long versionId, Long reviewId, Long caseId, LocalDate dueDate) {
        if ((reviewId == null) == (caseId == null)) {
            throw ApiException.badRequest("수정 회차는 검토 회차와 승인 건 중 하나로만 만들 수 있어요.");
        }
        WorkVersion version = works.getVersion(versionId);
        if (version == null) {
            throw ApiException.notFound("결과물 버전을 찾을 수 없어요.");
        }
        if (!REVISABLE.contains(version.getStatus())) {
            throw ApiException.conflict("검토 중이거나 승인 대기인 버전만 수정을 요청할 수 있어요.");
        }
        if (revisions.getByVersion(versionId) != null || (reviewId != null && revisions.getByReview(reviewId) != null)
                || (caseId != null && revisions.getByCase(caseId) != null)) {
            throw ApiException.conflict("이미 수정 회차가 열려 있어요.");
        }
        Revision saved = revisions.save(new Revision(null, versionId, reviewId, caseId, null, RevisionState.OPEN, dueDate, "", ""));
        return saved.getRevisionId();
    }
}

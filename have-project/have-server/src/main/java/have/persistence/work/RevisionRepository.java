package have.persistence.work;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import have.persistence.IPersistence;
import have.persistence.Repository;
import have.work.model.FeedbackResponse;
import have.work.model.Revision;
import have.work.model.RevisionDraftFile;

import org.springframework.stereotype.Component;

/**
 * 수정 회차용 저장 계약 (클래스 v3 ⑯의 Revision 저장). 항목 A10.
 * REVISION은 02의 테이블이라 03 · 04는 이것을 쓰지 않고 IWorkVersion.createRevision을 부른다(가이드라인 5.4).
 */
@Component
public class RevisionRepository extends Repository<Revision> {

    public RevisionRepository(IPersistence impl) {
        super(impl, Revision.class);
    }

    /** 수정 회차 하나. 없으면 null */
    public Revision getRevision(long revisionId) {
        return getById(revisionId);
    }

    /** 그 버전이 받은 수정 요청 · 반려의 회차. 없으면 null (version_id는 UNIQUE) */
    public Revision getByVersion(long versionId) {
        List<Revision> rows = getByCondition(Map.of("version_id", versionId));
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 검토 회차(REVIEW)의 수정 요청으로 열린 회차. 없으면 null (review_id는 UNIQUE) */
    public Revision getByReview(long reviewId) {
        List<Revision> rows = getByCondition(Map.of("review_id", reviewId));
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 승인 건(APPROVAL_CASE)의 반려로 열린 회차. 없으면 null (case_id는 UNIQUE) */
    public Revision getByCase(long caseId) {
        List<Revision> rows = getByCondition(Map.of("case_id", caseId));
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 재제출로 생긴 버전의 회차. 없으면 null (submitted_version_id는 UNIQUE) */
    public Revision getBySubmittedVersion(long versionId) {
        List<Revision> rows = getByCondition(Map.of("submitted_version_id", versionId));
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 회차의 초안 파일, 순번 순 */
    public List<RevisionDraftFile> getDraftFiles(long revisionId) {
        List<RevisionDraftFile> files = new ArrayList<>(impl.getByCondition(RevisionDraftFile.class, Map.of("revision_id", revisionId)));
        files.sort(Comparator.comparingInt(RevisionDraftFile::getFileSeq));
        return files;
    }

    public RevisionDraftFile saveDraftFile(RevisionDraftFile file) {
        return impl.save(file);
    }

    /** 보완 항목에 대한 답변. 없으면 null */
    public FeedbackResponse getFeedbackResponse(long feedbackItemId) {
        return impl.getById(FeedbackResponse.class, feedbackItemId);
    }

    public FeedbackResponse saveFeedbackResponse(FeedbackResponse response) {
        return impl.save(response);
    }
}

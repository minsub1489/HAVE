package have.work.service;

import java.util.ArrayList;
import java.util.List;

/** 수정본 재제출의 data 파트 (POST /api/works/{workId}/resubmissions, docs/api.md 4.7). UC05, A14. */
public class ResubmitRequest {

    private String fileHash;
    private String changeNote;
    private String response;
    private List<FeedbackAnswer> responses = new ArrayList<>();
    private Basis basis;

    public ResubmitRequest() {
    }

    public ResubmitRequest(String fileHash, String changeNote, String response, List<FeedbackAnswer> responses, Basis basis) {
        this.fileHash = fileHash;
        this.changeNote = changeNote;
        this.response = response;
        this.responses = responses;
        this.basis = basis;
    }

    /** 화면이 계산한 SHA-256. 서버가 다시 계산해 비교한다 */
    public String getFileHash() {
        return fileHash;
    }

    public void setFileHash(String fileHash) {
        this.fileHash = fileHash;
    }

    /** 변경 요약 */
    public String getChangeNote() {
        return changeNote;
    }

    public void setChangeNote(String changeNote) {
        this.changeNote = changeNote;
    }

    /** 반려 사유에 대한 답변. 반려로 열린 회차에서만 필수 */
    public String getResponse() {
        return response;
    }

    public void setResponse(String response) {
        this.response = response;
    }

    /** 보완 항목마다 반영 여부와 답변. 수정 요청으로 열린 회차에서 모든 항목에 필수 */
    public List<FeedbackAnswer> getResponses() {
        return responses;
    }

    public void setResponses(List<FeedbackAnswer> responses) {
        this.responses = responses;
    }

    /** 고친 AI 사용 신고와 근거자료 전체. null이면 직전 버전을 그대로 이어받는다 */
    public Basis getBasis() {
        return basis;
    }

    public void setBasis(Basis basis) {
        this.basis = basis;
    }

    /** 보완 항목 하나에 대한 답변 */
    public static class FeedbackAnswer {

        private Long feedbackItemId;
        private Boolean applied;
        private String response;

        public FeedbackAnswer() {
        }

        public FeedbackAnswer(Long feedbackItemId, Boolean applied, String response) {
            this.feedbackItemId = feedbackItemId;
            this.applied = applied;
            this.response = response;
        }

        public Long getFeedbackItemId() {
            return feedbackItemId;
        }

        public void setFeedbackItemId(Long feedbackItemId) {
            this.feedbackItemId = feedbackItemId;
        }

        public Boolean getApplied() {
            return applied;
        }

        public void setApplied(Boolean applied) {
            this.applied = applied;
        }

        public String getResponse() {
            return response;
        }

        public void setResponse(String response) {
            this.response = response;
        }
    }

    /** 새 버전에 고정할 AI 사용 신고와 근거자료 전체 */
    public static class Basis {

        private DisclosureRequest aiDisclosure;
        private List<EvidenceInput> evidences = new ArrayList<>();

        public Basis() {
        }

        public Basis(DisclosureRequest aiDisclosure, List<EvidenceInput> evidences) {
            this.aiDisclosure = aiDisclosure;
            this.evidences = evidences;
        }

        public DisclosureRequest getAiDisclosure() {
            return aiDisclosure;
        }

        public void setAiDisclosure(DisclosureRequest aiDisclosure) {
            this.aiDisclosure = aiDisclosure;
        }

        public List<EvidenceInput> getEvidences() {
            return evidences;
        }

        public void setEvidences(List<EvidenceInput> evidences) {
            this.evidences = evidences;
        }
    }

    /** 근거자료 하나. evidenceId가 있으면 직전 버전의 근거를 그대로 잇고, 없으면 새 근거다(파일 근거는 fileHash로 파일과 짝을 맞춤) */
    public static class EvidenceInput extends EvidenceRequest {

        private Long evidenceId;
        private String fileHash;

        public EvidenceInput() {
        }

        public EvidenceInput(Long evidenceId, String type, String title, String uri, String fileHash) {
            super(type, title, uri);
            this.evidenceId = evidenceId;
            this.fileHash = fileHash;
        }

        public Long getEvidenceId() {
            return evidenceId;
        }

        public void setEvidenceId(Long evidenceId) {
            this.evidenceId = evidenceId;
        }

        public String getFileHash() {
            return fileHash;
        }

        public void setFileHash(String fileHash) {
            this.fileHash = fileHash;
        }
    }
}

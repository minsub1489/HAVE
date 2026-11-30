-- 스키마와 테이블의 소유자인 초기화 계정으로 실행한다. have_runtime은 관리자가 준비한 NOLOGIN 역할이다.
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE
    "user", work, work_member,
    work_version, ai_disclosure, ai_tool_usage, contribution, evidence_item, version_evidence,
    gate_policy, risk_assessment, review_request, challenge, challenge_response, evaluation,
    review, checklist_item, review_check, feedback, feedback_item,
    approval_case, approval, revocation, certificate, outbox_event, share_link,
    revision, revision_draft_file, feedback_response, notification
TO have_runtime;

REVOKE ALL PRIVILEGES ON TABLE audit_event FROM PUBLIC;
REVOKE UPDATE, DELETE, TRUNCATE, REFERENCES, TRIGGER ON TABLE audit_event FROM have_runtime;
GRANT SELECT, INSERT ON TABLE audit_event TO have_runtime;

GRANT USAGE ON SEQUENCE
    user_user_id_seq, work_work_id_seq, work_version_version_id_seq, evidence_item_evidence_id_seq,
    review_request_request_id_seq, challenge_challenge_id_seq, challenge_response_response_id_seq,
    review_review_id_seq, checklist_item_item_id_seq, feedback_item_feedback_item_id_seq,
    approval_case_case_id_seq, approval_approval_id_seq, revocation_revocation_id_seq,
    certificate_certificate_id_seq, outbox_event_event_id_seq, share_link_link_id_seq,
    revision_revision_id_seq, audit_event_event_id_seq, notification_notification_id_seq
TO have_runtime;

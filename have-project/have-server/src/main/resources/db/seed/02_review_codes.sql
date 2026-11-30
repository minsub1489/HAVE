-- HAVE 시드 02 — 검토 코드성 데이터 (담당 B, B9)
-- 위험 등급 기준 GP-2026-1(합계 4 이상 보통, 7 이상 높음)과 체크리스트 4항목(확장 프로그램 1.1.0의 CHECKLIST).
-- stub 프로필은 같은 값을 have.review.ReviewSeed가 넣는다. 두 곳의 값을 함께 고친다.
-- 여러 번 실행해도 되도록 ON CONFLICT DO NOTHING을 쓴다.
INSERT INTO gate_policy (policy_version, medium_min_total, high_min_total) VALUES
    ('GP-2026-1', 4, 7)
ON CONFLICT DO NOTHING;

INSERT INTO checklist_item (item_id, criterion, required) VALUES
    (1, '등록된 버전의 파일을 직접 열어 확인했어요', TRUE),
    (2, 'AI 사용 신고 범위와 결과물 내용을 대조했어요', TRUE),
    (3, '근거자료(출처·기록)를 확인했어요', TRUE),
    (4, '이해 확인 답변이 결과물 내용과 맞는지 확인했어요', TRUE)
ON CONFLICT DO NOTHING;

-- item_id를 직접 넣었으므로 자동 번호를 그 뒤로 옮긴다.
SELECT setval(pg_get_serial_sequence('checklist_item', 'item_id'), (SELECT MAX(item_id) FROM checklist_item));

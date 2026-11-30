-- 초기화 연결의 사용자 이름을 남기는 통합 테스트 전용 시드다.
INSERT INTO "user" (user_id, name, email, password_hash)
VALUES (9000, current_user, 'd4-seed-fixture@have.test', 'fixture-only')
ON CONFLICT (user_id) DO NOTHING;

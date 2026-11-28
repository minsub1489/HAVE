-- HAVE 시드 01 — 시연 계정 5명 (담당 B, B3)
-- 계정 구성은 docs/api.md 3절(11/28 고정, userId 1~5). 비밀번호는 모두 have-demo-1128이고 BCrypt 해시로만 넣는다.
-- stub 프로필은 같은 값을 have.auth.UserSeed가 넣는다. 두 곳의 값을 함께 고친다.
-- 여러 번 실행해도 되도록 ON CONFLICT DO NOTHING을 쓴다.
INSERT INTO "user" (user_id, name, email, password_hash) VALUES
    (1, '김하늘', 'haneul@have.test',  '$2a$10$rHQOcEzapHZO2BWOaGTu4Ou1JN5cc4hbvkSShEjo0czDSXbSsphgO'),
    (2, '김지은', 'jieun@have.test',   '$2a$10$QKrIBI.9YecElJx/OtTdjeKYeRaB1rN4GMM4aie2doaxcBN2O3oYa'),
    (3, '이도현', 'dohyun@have.test',  '$2a$10$Lv0iS57E6FRHMrtZ2nJS4.5pNMmBPH/WxBHelfDCRqWE7eN1FA/tq'),
    (4, '박서연', 'seoyeon@have.test', '$2a$10$F25SnlYUCbekT8vaBz993em6DT.DhbsR0koQ7kUo9ZREbrrzcYDXW'),
    (5, '정우진', 'woojin@have.test',  '$2a$10$jbyCQDQaAI2sXbSJgPjVd.PCzBRRNyHnnuk.dcZv6rgYdUYKpOMjS')
ON CONFLICT DO NOTHING;

-- user_id를 직접 넣었으므로 자동 번호를 그 뒤로 옮긴다(다음 사용자가 1번과 부딪치지 않게).
SELECT setval(pg_get_serial_sequence('"user"', 'user_id'), (SELECT MAX(user_id) FROM "user"));

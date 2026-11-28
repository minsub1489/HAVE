package have.auth;

import java.util.List;

import have.persistence.auth.UserRepository;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 시연 계정 5명을 넣는다(stub 프로필에서만, 서버가 시작할 때). 담당 B, B3.
 * jdbc 프로필은 같은 내용을 db/seed/01_users.sql로 넣는다. 두 곳의 값이 같아야 한다.
 * 계정 구성은 docs/api.md 3절(11/28 고정). 비밀번호는 모두 have-demo-1128이고 여기에는 BCrypt 해시만 둔다.
 */
@Component
@Profile("stub")
@Order(0)
public class UserSeed implements ApplicationRunner {

    /** 시드 계정(userId 1~5 고정). 시연 역할: 1 작성자, 2 · 3 검토자, 4 · 5 최종 승인자 */
    static final List<User> USERS = List.of(
            new User(1, "김하늘", "haneul@have.test", "$2a$10$rHQOcEzapHZO2BWOaGTu4Ou1JN5cc4hbvkSShEjo0czDSXbSsphgO"),
            new User(2, "김지은", "jieun@have.test", "$2a$10$QKrIBI.9YecElJx/OtTdjeKYeRaB1rN4GMM4aie2doaxcBN2O3oYa"),
            new User(3, "이도현", "dohyun@have.test", "$2a$10$Lv0iS57E6FRHMrtZ2nJS4.5pNMmBPH/WxBHelfDCRqWE7eN1FA/tq"),
            new User(4, "박서연", "seoyeon@have.test", "$2a$10$F25SnlYUCbekT8vaBz993em6DT.DhbsR0koQ7kUo9ZREbrrzcYDXW"),
            new User(5, "정우진", "woojin@have.test", "$2a$10$jbyCQDQaAI2sXbSJgPjVd.PCzBRRNyHnnuk.dcZv6rgYdUYKpOMjS"));

    private final UserRepository users;

    public UserSeed(UserRepository users) {
        this.users = users;
    }

    @Override
    public void run(ApplicationArguments args) {
        for (User user : USERS) {
            if (users.getById(user.getUserId()) == null) {
                users.save(user);
            }
        }
    }
}

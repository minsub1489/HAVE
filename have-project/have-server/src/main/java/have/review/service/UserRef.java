package have.review.service;

/** 사용자 요약 (docs/api.md 2.1). 이름을 찾지 못하면 name은 null이다. */
public class UserRef {

    private final long userId;
    private final String name;

    public UserRef(long userId, String name) {
        this.userId = userId;
        this.name = name;
    }

    public long getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }
}

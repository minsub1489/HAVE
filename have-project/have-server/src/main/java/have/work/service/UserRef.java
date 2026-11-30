package have.work.service;

/** 사용자 요약 (docs/api.md 2.1). */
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

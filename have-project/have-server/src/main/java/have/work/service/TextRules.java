package have.work.service;

import java.net.URI;

/** 02의 입력 검사 도구. 확장 프로그램 core.isText · model.isHttpUrl과 같은 규칙이다(화면과 서버가 같은 기준으로 검사, docs/api.md 1절). */
final class TextRules {

    private TextRules() {
    }

    /** 문자열이고 max자 이하이며 공백만 있지 않은가 (core.isText) */
    static boolean isText(String value, int max) {
        return value != null && value.length() <= max && !value.trim().isEmpty();
    }

    /** max자 이하인가. 비어도 된다 */
    static boolean isShortText(String value, int max) {
        return value == null || value.length() <= max;
    }

    /** http · https 주소이고 계정 정보가 없는가 (model.isHttpUrl) */
    static boolean isHttpUrl(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        try {
            URI uri = new URI(value.trim());
            String scheme = uri.getScheme();
            return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) && uri.getHost() != null
                    && uri.getRawUserInfo() == null;
        } catch (Exception e) {
            return false;
        }
    }

    /** 앞뒤 공백을 지운 값. null이면 빈 문자열 */
    static String getTrimmed(String value) {
        return value == null ? "" : value.trim();
    }
}

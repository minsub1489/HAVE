package have.verification;

import com.fasterxml.jackson.annotation.JsonProperty;
import have.common.ApiException;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 공개 검증 진입점 (docs/api.md 8.1). 로그인 없이 부른다. 담당 C. */
@RestController
public class VerificationController {

    private final VerificationService verification;

    public VerificationController(VerificationService verification) {
        this.verification = verification;
    }

    /** UC08: 공유 토큰과 증명서 번호 중 하나로 공개 검증한다. */
    @PostMapping("/api/public/verifications")
    public ResponseEntity<VerificationResult> verify(@RequestBody(required = false) VerificationRequest request) {
        String token = request == null ? null : request.getToken();
        String serial = request == null ? null : request.getSerial();
        String fileHash = request == null ? null : request.getFileHash();
        if (token != null && serial != null) {
            throw ApiException.badRequest("공유 토큰과 증명서 번호 중 하나만 보내 주세요.");
        }
        VerificationResult result = serial == null
                ? verification.verify(token, fileHash)
                : verification.verifyBySerial(serial, fileHash);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
    }

    public static class VerificationRequest {
        @JsonProperty
        private String token;
        @JsonProperty
        private String serial;
        @JsonProperty
        private String fileHash;

        public String getToken() {
            return token;
        }

        public String getSerial() {
            return serial;
        }

        public String getFileHash() {
            return fileHash;
        }
    }
}

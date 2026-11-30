package have.verification;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class VerificationController {

    private final VerificationService verification;

    public VerificationController(VerificationService verification) {
        this.verification = verification;
    }

    @PostMapping("/api/public/verifications")
    public ResponseEntity<VerificationResult> verify(@RequestBody(required = false) VerificationRequest request) {
        String token = request == null ? null : request.token();
        String fileHash = request == null ? null : request.fileHash();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(verification.verify(token, fileHash));
    }

    public record VerificationRequest(String token, String fileHash) {
    }
}

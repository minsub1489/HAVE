package have.certificate;

import java.time.Instant;

import have.certificate.CertificateService.CertificateView;
import have.certificate.CertificateService.CreatedShareLink;
import have.certificate.CertificateService.ShareLinkView;

import org.springframework.dao.ConcurrencyFailureException;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** 증명서 · 공유 링크 진입점 (docs/api.md 7절). 담당 C. */
@RestController
public class CertificateController {

    private final CertificateService certificates;

    public CertificateController(CertificateService certificates) {
        this.certificates = certificates;
    }

    @GetMapping("/api/certificates/{certId}")
    public CertificateView getCertificate(@PathVariable("certId") long certId) {
        return certificates.getCertificate(certId);
    }

    @GetMapping("/api/certificates")
    public CertificateView getCertificateByApproval(@RequestParam("approvalId") long approvalId) {
        return certificates.getCertificateByApproval(approvalId);
    }

    @PostMapping("/api/certificates/{certId}/share-links")
    public ResponseEntity<ShareLinkResponse> createShareLink(@PathVariable("certId") long certId,
            @RequestBody ShareLinkRequest body) {
        CreatedShareLink link = certificates.createShareLink(certId, body.getExpiresAt());
        String url = ServletUriComponentsBuilder.fromCurrentContextPath().path("/verify/index.html")
                .fragment(link.getToken()).build().toUriString();
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(new ShareLinkResponse(link.getLinkId(), link.getToken(), url, "ACTIVE", link.getExpiresAt(), null,
                        QRCode.getPngDataUrl(url)));
    }

    @PostMapping("/api/certificates/{certId}/retry-issue")
    public CertificateView retryIssue(@PathVariable("certId") long certId) {
        try {
            return certificates.retryIssue(certId);
        } catch (ConcurrencyFailureException collision) {
            return certificates.retryIssue(certId);
        }
    }

    @PostMapping("/api/share-links/{linkId}/disable")
    public ShareLinkView disableShareLink(@PathVariable("linkId") long linkId) {
        try {
            return certificates.disableShareLink(linkId);
        } catch (ConcurrencyFailureException collision) {
            return certificates.disableShareLink(linkId);
        }
    }

    /** 공유 링크 만들기 본문 (docs/api.md 7.3). 만료 없이 만들려면 null */
    public static class ShareLinkRequest {

        private Instant expiresAt;

        public Instant getExpiresAt() {
            return expiresAt;
        }

        public void setExpiresAt(Instant expiresAt) {
            this.expiresAt = expiresAt;
        }
    }

    /** 공유 링크를 만든 응답 (docs/api.md 7.3). 토큰과 주소는 여기서 한 번만 준다. */
    public static class ShareLinkResponse {

        private final long linkId;
        private final String token;
        private final String url;
        private final String state;
        private final Instant expiresAt;
        private final Instant disabledAt;
        private final String qrCode;

        public ShareLinkResponse(long linkId, String token, String url, String state, Instant expiresAt, Instant disabledAt,
                String qrCode) {
            this.linkId = linkId;
            this.token = token;
            this.url = url;
            this.state = state;
            this.expiresAt = expiresAt;
            this.disabledAt = disabledAt;
            this.qrCode = qrCode;
        }

        public long getLinkId() {
            return linkId;
        }

        public String getToken() {
            return token;
        }

        public String getUrl() {
            return url;
        }

        public String getState() {
            return state;
        }

        public Instant getExpiresAt() {
            return expiresAt;
        }

        public Instant getDisabledAt() {
            return disabledAt;
        }

        public String getQrCode() {
            return qrCode;
        }
    }
}

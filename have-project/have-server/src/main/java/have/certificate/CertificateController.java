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
        CreatedShareLink link = certificates.createShareLink(certId, body.expiresAt());
        String url = ServletUriComponentsBuilder.fromCurrentContextPath().path("/verify/index.html")
                .fragment(link.token()).build().toUriString();
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(new ShareLinkResponse(link.linkId(), link.token(), url, "ACTIVE", link.expiresAt(), null,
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

    public record ShareLinkRequest(Instant expiresAt) {
    }

    public record ShareLinkResponse(long linkId, String token, String url, String state,
            Instant expiresAt, Instant disabledAt, String qrCode) {
    }
}

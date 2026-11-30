package have.persistence.approval;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import have.certificate.Certificate;
import have.certificate.ShareLink;
import have.common.code.SigningState;
import have.persistence.IPersistence;
import have.persistence.Repository;

@org.springframework.stereotype.Repository
public class CertificateRepository extends Repository<Certificate> {

    public CertificateRepository(IPersistence persistence) {
        super(persistence, Certificate.class);
    }

    public Certificate getByApproval(long approvalId) {
        return getByCondition(Map.of("approval_id", approvalId)).stream().findFirst().orElse(null);
    }

    /** 발급이 완료됐고 번호가 하나의 증명서를 가리킬 때만 돌려준다. */
    public Certificate getBySerial(String serial) {
        List<Certificate> matches = getByCondition(Map.of("serial", serial, "signing_state", SigningState.READY.name()));
        return matches.size() == 1 ? matches.getFirst() : null;
    }

    public ShareLink saveLink(ShareLink link) {
        return impl.save(link);
    }

    public ShareLink getLink(long linkId) {
        return impl.getById(ShareLink.class, linkId);
    }

    public ShareLink getLinkByTokenHash(String tokenHash) {
        return impl.getByCondition(ShareLink.class, Map.of("token_hash", tokenHash)).stream().findFirst().orElse(null);
    }

    public List<ShareLink> getLinks(long certificateId) {
        return impl.getByCondition(ShareLink.class, Map.of("certificate_id", certificateId)).stream()
                .sorted(Comparator.comparing(ShareLink::getLinkId))
                .toList();
    }
}

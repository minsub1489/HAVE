package have.persistence.approval;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import have.certificate.Certificate;
import have.certificate.ShareLink;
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

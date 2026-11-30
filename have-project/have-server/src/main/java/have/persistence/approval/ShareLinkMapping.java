package have.persistence.approval;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import have.certificate.ShareLink;
import have.persistence.TableMapping;

import org.springframework.stereotype.Component;

@Component
public class ShareLinkMapping implements TableMapping<ShareLink> {

    @Override
    public Class<ShareLink> getType() {
        return ShareLink.class;
    }

    @Override
    public String getTableName() {
        return "share_link";
    }

    @Override
    public List<String> getKeyColumns() {
        return List.of("link_id");
    }

    @Override
    public boolean isGeneratedKey() {
        return true;
    }

    @Override
    public Map<String, Object> getColumns(ShareLink entity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("link_id", entity.getLinkId());
        row.put("certificate_id", entity.getCertificateId());
        row.put("token_hash", entity.getTokenHash());
        row.put("expires_at", entity.getExpiresAt());
        row.put("disabled_at", entity.getDisabledAt());
        return row;
    }

    @Override
    public ShareLink getEntity(Map<String, Object> row) {
        return new ShareLink((Long) row.get("link_id"),
                (Long) row.get("certificate_id"),
                (String) row.get("token_hash"),
                (Instant) row.get("expires_at"),
                (Instant) row.get("disabled_at"));
    }

    @Override
    public ShareLink setGeneratedKey(ShareLink entity, long key) {
        Map<String, Object> row = getColumns(entity);
        row.put("link_id", key);
        return getEntity(row);
    }
}

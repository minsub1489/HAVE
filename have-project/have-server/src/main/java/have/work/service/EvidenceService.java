package have.work.service;

import java.util.Map;

import have.auth.AuthAction;
import have.auth.IAuthorization;
import have.common.ApiException;
import have.common.HashTool;
import have.common.code.EvidenceType;
import have.common.code.WorkStatus;
import have.persistence.FileStore;
import have.persistence.work.WorkRepository;
import have.work.model.EvidenceItem;
import have.work.model.WorkVersion;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 근거자료 서비스 (02 Work · IWorkAPI, 클래스 v3 서비스 EvidenceService). UC02, 담당 A, 항목 A5.
 * 근거자료와 AI 신고는 검토를 요청하면 잠긴다. 그래서 제출 완료(SUBMITTED)인 버전에만 더할 수 있다.
 */
@Service
public class EvidenceService {

    private final WorkRepository works;
    private final FileStore fileStore;
    private final IAuthorization authorization;

    public EvidenceService(WorkRepository works, FileStore fileStore, IAuthorization authorization) {
        this.works = works;
        this.fileStore = fileStore;
        this.authorization = authorization;
    }

    /** 근거자료 추가 (IWorkAPI.addEvidence). 파일 근거(SUPPORT_FILE)는 addSupportFile, 그 밖에는 addWebSource로 나눈다 */
    @Transactional
    public EvidenceDetail addEvidence(long userId, long versionId, EvidenceRequest request, String fileName, byte[] file) {
        EvidenceRequest form = request == null ? new EvidenceRequest() : request;
        if (ContributionService.getCode(EvidenceType.class, form.getType()) == EvidenceType.SUPPORT_FILE) {
            return addSupportFile(userId, versionId, form, fileName, file);
        }
        return addWebSource(userId, versionId, form);
    }

    /** 주소 · 참고 문헌 · 프롬프트 기록 근거. 웹 주소는 http · https만 받는다(isValidUrl) */
    @Transactional
    public EvidenceDetail addWebSource(long userId, long versionId, EvidenceRequest form) {
        WorkVersion version = getEditableVersion(userId, versionId);
        int index = works.getEvidences(versionId).size() + 1;
        EvidenceType type = getValidType(form, index);
        String uri = getValidUri(type, form, index);
        EvidenceItem saved = works.saveEvidence(version.getVersionId(), new EvidenceItem(null, type, form.getTitle().trim(), uri, null));
        return getDetail(saved);
    }

    /** 파일 근거. 서버가 SHA-256을 계산하고 파일은 비공개로 저장한다. 저장 키는 응답에 싣지 않는다 */
    @Transactional
    public EvidenceDetail addSupportFile(long userId, long versionId, EvidenceRequest form, String fileName, byte[] file) {
        WorkVersion version = getEditableVersion(userId, versionId);
        int index = works.getEvidences(versionId).size() + 1;
        getValidType(form, index);
        isValidSupportFile(file, index);
        String key = WorkFileKey.getEvidenceKey(version.getWorkId(), version.getVersionNo(), fileName);
        fileStore.put(key, file);
        try {
            EvidenceItem saved = works.saveEvidence(versionId,
                    new EvidenceItem(null, EvidenceType.SUPPORT_FILE, form.getTitle().trim(), key, HashTool.getSha256(file)));
            return getDetail(saved);
        } catch (RuntimeException e) {
            fileStore.delete(key);
            throw e;
        }
    }

    /** http · https 주소이고 계정 정보가 없는가 (클래스 v3 EvidenceService.isValidUrl, 확장 프로그램 model.isHttpUrl) */
    static boolean isValidUrl(String url) {
        return url.length() <= 2000 && TextRules.isHttpUrl(url);
    }

    /** 응답 모양 (docs/api.md 4.6). SUPPORT_FILE의 uri는 내부 저장 키라 null */
    static EvidenceDetail getDetail(EvidenceItem item) {
        String uri = item.getType() == EvidenceType.SUPPORT_FILE ? null : item.getUri();
        return new EvidenceDetail(item.getEvidenceId(), item.getType(), item.getTitle(), uri, item.getFileHash());
    }

    private WorkVersion getEditableVersion(long userId, long versionId) {
        WorkVersion version = works.getVersion(versionId);
        if (version == null) {
            throw ApiException.notFound("결과물 버전을 찾을 수 없어요.");
        }
        if (!authorization.isAuthorized(userId, version.getWorkId(), AuthAction.EDIT_WORK)) {
            throw ApiException.forbidden("작성자만 근거자료를 더할 수 있어요.");
        }
        if (version.getStatus() != WorkStatus.SUBMITTED) {
            throw ApiException.conflict("검토 요청 뒤에는 근거자료를 바꿀 수 없어요.");
        }
        return version;
    }

    /** 주소 · 위치 칸. 웹 주소는 http · https만, 2,000자 이내. 아니면 400 */
    static String getValidUri(EvidenceType type, EvidenceRequest form, int index) {
        String uri = TextRules.getTrimmed(form.getUri());
        if (type == EvidenceType.WEB_SOURCE && !isValidUrl(uri)) {
            String message = "근거자료 " + index + "의 주소는 http 또는 https로 시작해야 해요.";
            throw ApiException.badRequest(message, Map.of("uri", message));
        }
        if (uri.length() > 2000) {
            String message = "근거자료 " + index + "의 주소를 2,000자 이내로 입력해 주세요.";
            throw ApiException.badRequest(message, Map.of("uri", message));
        }
        return uri;
    }

    /** 파일 근거의 파일. 비었거나 20MB를 넘으면 400 */
    static void isValidSupportFile(byte[] file, int index) {
        if (file == null || file.length == 0) {
            String message = "근거자료 " + index + "의 파일을 선택해 주세요.";
            throw ApiException.badRequest(message, Map.of("file", message));
        }
        if (file.length > VersionService.MAX_PDF_BYTES) {
            String message = "근거자료 " + index + "의 파일은 20 MB 이하로 선택해 주세요.";
            throw ApiException.badRequest(message, Map.of("file", message));
        }
    }

    static EvidenceType getValidType(EvidenceRequest form, int index) {
        EvidenceType type = ContributionService.getCode(EvidenceType.class, form.getType());
        if (type == null || !TextRules.isText(form.getTitle(), 200)) {
            String message = "근거자료 " + index + "의 유형과 제목을 입력해 주세요.";
            throw ApiException.badRequest(message, Map.of("title", message));
        }
        return type;
    }
}

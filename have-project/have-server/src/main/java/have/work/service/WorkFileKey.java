package have.work.service;

import java.util.UUID;

/**
 * 02가 FileStore에 쓰는 키 규칙. 키의 마지막 구간이 원래 파일 이름이다(열린 항목 3의 결정, docs/api.md 2.2).
 * 결과물: w{작업 ID}/v{버전 번호}/{파일 이름}, 근거 파일: w{작업 ID}/v{버전 번호}/evidence/{임의 값}/{파일 이름}.
 * 버전 ID는 파일을 먼저 저장하고 버전을 나중에 저장하므로(상태 UC02의 순서) 키에 쓰지 않는다.
 */
public final class WorkFileKey {

    private WorkFileKey() {
    }

    public static String getVersionKey(long workId, int versionNo, String fileName) {
        return "w" + workId + "/v" + versionNo + "/" + getSafeName(fileName);
    }

    public static String getEvidenceKey(long workId, int versionNo, String fileName) {
        return "w" + workId + "/v" + versionNo + "/evidence/" + UUID.randomUUID() + "/" + getSafeName(fileName);
    }

    /** 키의 마지막 구간(원래 파일 이름) */
    public static String getFileName(String key) {
        if (key == null) {
            return null;
        }
        return key.substring(key.lastIndexOf('/') + 1);
    }

    /** 경로를 나누는 글자와 제어 문자를 빼고, 비면 file.pdf로 둔다. 화면이 보낸 이름에 폴더가 섞여 와도 이름만 남긴다 */
    public static String getSafeName(String fileName) {
        String name = fileName == null ? "" : fileName;
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        name = name.replaceAll("[\\p{Cntrl}]", "").trim();
        if (name.isEmpty() || name.equals(".") || name.equals("..")) {
            return "file.pdf";
        }
        return name;
    }
}

package have.persistence.work;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import have.persistence.FileStore;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * FileStore 구현 (클래스 v3 ㉖). 결과물 PDF와 근거 파일을 설정 have.file-store.path 폴더 아래에 둔다. 항목 A9.
 * 설계서의 외부 저장소(IStorageAPI · bucket) 대신 서버의 로컬 폴더를 쓴다. 키는 "w12/v1/보고서.pdf"처럼 '/'로 나눈 상대 경로다.
 * 저장 위치와 키는 응답에 싣지 않는다. 키가 폴더 밖을 가리키면(.. · 절대 경로) 거절한다.
 * 디스크에는 키의 구간마다 URL 인코딩한 이름으로 둔다(한글 · 공백 · 특수 문자가 운영체제마다 다르게 다뤄지지 않도록).
 */
@Component
public class StorageFileStore implements FileStore {

    private final Path root;

    public StorageFileStore(@Value("${have.file-store.path}") String path) {
        this.root = Path.of(path).toAbsolutePath().normalize();
    }

    /** 같은 키가 있으면 덮어쓴다. 임시 파일에 쓴 뒤 옮기므로 반쯤 쓴 파일이 남지 않는다 */
    @Override
    public void put(String key, byte[] file) {
        Path target = getPath(key);
        try {
            Files.createDirectories(target.getParent());
            Path temp = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
            try {
                Files.write(temp, file);
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("파일을 저장하지 못했습니다", e);
        }
    }

    /** 없으면 null */
    @Override
    public byte[] get(String key) {
        Path target = getPath(key);
        if (!Files.isRegularFile(target)) {
            return null;
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException e) {
            throw new UncheckedIOException("파일을 읽지 못했습니다", e);
        }
    }

    /** 없으면 아무 일도 하지 않는다 */
    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(getPath(key));
        } catch (IOException e) {
            throw new UncheckedIOException("파일을 지우지 못했습니다", e);
        }
    }

    private Path getPath(String key) {
        if (key == null || key.isBlank() || key.startsWith("/") || key.contains("\\")) {
            throw new IllegalArgumentException("파일 키가 올바르지 않습니다");
        }
        Path target = root;
        for (String segment : key.split("/")) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                throw new IllegalArgumentException("파일 키가 저장 폴더 밖을 가리킵니다");
            }
            target = target.resolve(URLEncoder.encode(segment, StandardCharsets.UTF_8));
        }
        return target;
    }
}

package have.persistence.work;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A9: StorageFileStore의 저장 · 읽기 · 지우기와 폴더 밖 키 거절. */
class StorageFileStoreTest {

    @TempDir
    Path dir;

    @Test
    void 저장한_파일을_다시_읽고_지운다() {
        StorageFileStore store = new StorageFileStore(dir.toString());
        byte[] file = "%PDF-1.7 보고서".getBytes(StandardCharsets.UTF_8);

        store.put("w12/v1/HAVE 설계 보고서.pdf", file);
        assertArrayEquals(file, store.get("w12/v1/HAVE 설계 보고서.pdf"));

        store.put("w12/v1/HAVE 설계 보고서.pdf", new byte[] {1, 2});
        assertArrayEquals(new byte[] {1, 2}, store.get("w12/v1/HAVE 설계 보고서.pdf"));

        store.delete("w12/v1/HAVE 설계 보고서.pdf");
        assertNull(store.get("w12/v1/HAVE 설계 보고서.pdf"));
        store.delete("w12/v1/HAVE 설계 보고서.pdf");
    }

    @Test
    void 없는_파일은_null이다() {
        assertNull(new StorageFileStore(dir.toString()).get("w1/v1/없음.pdf"));
    }

    @Test
    void 폴더_밖을_가리키는_키는_거절한다() {
        StorageFileStore store = new StorageFileStore(dir.toString());
        assertThrows(IllegalArgumentException.class, () -> store.put("../밖.pdf", new byte[] {1}));
        assertThrows(IllegalArgumentException.class, () -> store.get("w1/../../밖.pdf"));
        assertThrows(IllegalArgumentException.class, () -> store.put("/etc/passwd", new byte[] {1}));
        assertThrows(IllegalArgumentException.class, () -> store.put("w1\\v1\\a.pdf", new byte[] {1}));
        assertThrows(IllegalArgumentException.class, () -> store.put(" ", new byte[] {1}));
    }
}

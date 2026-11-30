package have.work.service;

import java.util.HashMap;
import java.util.Map;

import have.persistence.FileStore;

/** 테스트용 메모리 FileStore. 실패를 흉내 내려면 failOnPut을 켠다 */
class MemoryFileStore implements FileStore {

    final Map<String, byte[]> files = new HashMap<>();
    boolean failOnPut;

    @Override
    public void put(String key, byte[] file) {
        if (failOnPut) {
            throw new IllegalStateException("저장 실패");
        }
        files.put(key, file);
    }

    @Override
    public byte[] get(String key) {
        return files.get(key);
    }

    @Override
    public void delete(String key) {
        files.remove(key);
    }
}

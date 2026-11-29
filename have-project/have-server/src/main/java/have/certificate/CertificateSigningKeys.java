package have.certificate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.List;

import have.common.HashTool;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class CertificateSigningKeys {

    private static final String ALGORITHM = "Ed25519";
    private static final String KEY_FILE = "certificate-ed25519.keys";
    private final Path directory;
    private KeyPair keys;

    public CertificateSigningKeys(@Value("${have.signing-key.path}") String directory) {
        this.directory = Path.of(directory);
    }

    public SignedPayload sign(String immutablePayload) throws IOException, GeneralSecurityException {
        KeyPair pair = getOrCreateKeys();
        Signature signer = Signature.getInstance(ALGORITHM);
        signer.initSign(pair.getPrivate());
        signer.update(immutablePayload.getBytes(StandardCharsets.UTF_8));
        return new SignedPayload(getKeyId(pair), Base64.getEncoder().encodeToString(signer.sign()));
    }

    public boolean verify(String keyId, String immutablePayload, String signature) {
        if (keyId == null || signature == null) {
            return false;
        }
        try {
            KeyPair pair = getExistingKeys();
            if (pair == null || !getKeyId(pair).equals(keyId)) {
                return false;
            }
            Signature verifier = Signature.getInstance(ALGORITHM);
            verifier.initVerify(pair.getPublic());
            verifier.update(immutablePayload.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(signature));
        } catch (IOException | GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    private synchronized KeyPair getExistingKeys() throws IOException, GeneralSecurityException {
        Path file = directory.resolve(KEY_FILE);
        if (keys == null && Files.isRegularFile(file)) {
            keys = readKeys(file);
        }
        return keys;
    }

    private synchronized KeyPair getOrCreateKeys() throws IOException, GeneralSecurityException {
        KeyPair existing = getExistingKeys();
        if (existing != null) {
            return existing;
        }
        Files.createDirectories(directory);
        Path file = directory.resolve(KEY_FILE);
        try (FileChannel channel = FileChannel.open(directory.resolve(KEY_FILE + ".lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                var lock = channel.lock()) {
            if (Files.isRegularFile(file)) {
                keys = readKeys(file);
            } else {
                KeyPair generated = KeyPairGenerator.getInstance(ALGORITHM).generateKeyPair();
                saveKeys(file, generated);
                keys = generated;
            }
            return keys;
        }
    }

    private Path createPrivateTempFile() throws IOException {
        if (Files.getFileStore(directory).supportsFileAttributeView("posix")) {
            return Files.createTempFile(directory, ".have-key-", ".tmp",
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        }
        return Files.createTempFile(directory, ".have-key-", ".tmp");
    }

    private void saveKeys(Path destination, KeyPair pair) throws IOException {
        Base64.Encoder encoder = Base64.getEncoder();
        Path temp = createPrivateTempFile();
        try {
            Files.write(temp, List.of(encoder.encodeToString(pair.getPublic().getEncoded()),
                    encoder.encodeToString(pair.getPrivate().getEncoded())), StandardCharsets.US_ASCII);
            Files.move(temp, destination, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static KeyPair readKeys(Path file) throws IOException, GeneralSecurityException {
        List<String> encoded = Files.readAllLines(file, StandardCharsets.US_ASCII);
        if (encoded.size() != 2) {
            throw new IOException("증명서 서명 키 파일 형식이 올바르지 않습니다.");
        }
        Base64.Decoder decoder = Base64.getDecoder();
        KeyFactory factory = KeyFactory.getInstance(ALGORITHM);
        try {
            return new KeyPair(factory.generatePublic(new X509EncodedKeySpec(decoder.decode(encoded.get(0)))),
                    factory.generatePrivate(new PKCS8EncodedKeySpec(decoder.decode(encoded.get(1)))));
        } catch (IllegalArgumentException e) {
            throw new IOException("증명서 서명 키 파일을 읽을 수 없습니다.", e);
        }
    }

    private static String getKeyId(KeyPair pair) {
        return "ed25519-" + HashTool.getSha256(pair.getPublic().getEncoded()).substring(0, 32);
    }

    public record SignedPayload(String keyId, String signature) {
    }
}

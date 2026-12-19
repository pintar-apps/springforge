package com.pintarapps.springforge.auth.security.generator;

import com.nimbusds.jose.jwk.RSAKey;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Set;

@Component
public class RsaKeyInitializer {

    private final Path keyDirectory;
    private final Path privateKeyPath;
    private final Path publicKeyPath;

    @Getter
    private RSAPrivateKey privateKey;

    @Getter
    private RSAPublicKey publicKey;

    public RsaKeyInitializer(@Value("${security.jwt.key-directory:./data/keys}") String keyDirectory) {
        this.keyDirectory = Path.of(keyDirectory).toAbsolutePath().normalize();
        this.privateKeyPath = this.keyDirectory.resolve("private.pem");
        this.publicKeyPath = this.keyDirectory.resolve("public.pem");
    }

    @PostConstruct
    public void initialize() {
        try {
            Files.createDirectories(keyDirectory);
            Path lockPath = keyDirectory.resolve(".key-generation.lock");
            try (FileChannel channel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 FileLock ignored = channel.lock()) {
                initializeKeys();
            }
            loadKeys();
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to initialize RSA keys.", exception);
        }
    }

    private void initializeKeys() throws Exception {
        boolean privateKeyExists = Files.exists(privateKeyPath);
        boolean publicKeyExists = Files.exists(publicKeyPath);

        if (privateKeyExists && publicKeyExists) return;
        if (privateKeyExists || publicKeyExists) throw new IllegalStateException("Only one RSA key exists. Both keys must be present. " + "Automatic key replacement is disabled.");

        RSAKey rsaKey = JwkSource.generateRsaKey();
        byte[] privateKeyBytes = rsaKey.toPrivateKey().getEncoded();
        byte[] publicKeyBytes = rsaKey.toPublicKey().getEncoded();

        String privatePem = toPem("PRIVATE KEY", privateKeyBytes);
        String publicPem = toPem("PUBLIC KEY", publicKeyBytes);
        Path temporaryPrivate = Files.createTempFile(keyDirectory, "private-", ".tmp");

        Path temporaryPublic = Files.createTempFile(keyDirectory, "public-", ".tmp");
        try {
            Files.writeString(temporaryPrivate, privatePem, StandardCharsets.US_ASCII);
            Files.writeString(temporaryPublic, publicPem, StandardCharsets.US_ASCII);

            setPrivatePermissions(temporaryPrivate);

            moveAtomically(temporaryPrivate, privateKeyPath);
            moveAtomically(temporaryPublic, publicKeyPath);
        } finally {
            Files.deleteIfExists(temporaryPrivate);
            Files.deleteIfExists(temporaryPublic);
        }
    }

    private void loadKeys() throws Exception {
        if (!Files.exists(privateKeyPath) || !Files.exists(publicKeyPath)) throw new IllegalStateException("RSA private or public key is missing.");

        String privatePem = Files.readString(privateKeyPath);
        String publicPem = Files.readString(publicKeyPath);

        byte[] privateBytes = fromPem(privatePem, "PRIVATE KEY");
        byte[] publicBytes = fromPem(publicPem, "PUBLIC KEY");

        KeyFactory keyFactory = KeyFactory.getInstance("RSA");

        this.privateKey = (RSAPrivateKey) keyFactory.generatePrivate(new PKCS8EncodedKeySpec(privateBytes));
        this.publicKey = (RSAPublicKey) keyFactory.generatePublic(new X509EncodedKeySpec(publicBytes));
        if (!privateKey.getModulus().equals(publicKey.getModulus())) throw new IllegalStateException("RSA public and private keys do not match.");
    }

    private String toPem(String type, byte[] encodedKey) {
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(encodedKey);
        return "-----BEGIN " + type + "-----\n" + base64 + "\n-----END " + type + "-----\n";
    }

    private byte[] fromPem(String pem, String type) {
        String begin = "-----BEGIN " + type + "-----";
        String end = "-----END " + type + "-----";

        if (!pem.contains(begin) || !pem.contains(end)) throw new IllegalStateException("Invalid PEM format for " + type + ".");
        String base64 = pem.replace(begin, "").replace(end, "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(base64);
    }

    private void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, target);
        }
    }

    private void setPrivatePermissions(Path path) throws IOException {
        try {
            Files.setPosixFilePermissions(path, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        } catch (UnsupportedOperationException ignored) {
        }
    }
}

package com.pintarapps.springforge.auth.security.generator;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.pintarapps.springforge.auth._interface.ICheckedRunnable;
import com.pintarapps.springforge.auth._interface.ICheckedSupplier;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermission;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class RsaKeyInitializer {

    private static final String PRIVATE_SUFFIX = ".private.pem";
    private static final String PUBLIC_SUFFIX = ".public.pem";
    private static final String RETIRED_SUFFIX = ".retired-at";
    private static final String ACTIVE_KID_FILE = "active-kid";

    private final Path keyDirectory;
    private final Path activeKidPath;
    private final Path lockPath;

    private volatile Map<String, RSAKey> keys = Collections.emptyMap();

    @Getter
    private volatile String activeKid;

    @Getter
    private volatile RSAPrivateKey privateKey;

    @Getter
    private volatile RSAPublicKey publicKey;

    public RsaKeyInitializer(@Value("${security.jwt.key-directory:./data/keys}") String keyDirectory) {
        this.keyDirectory = Path.of(keyDirectory).toAbsolutePath().normalize();
        this.activeKidPath = this.keyDirectory.resolve(ACTIVE_KID_FILE);
        this.lockPath = this.keyDirectory.resolve(".key-generation.lock");
    }

    @PostConstruct
    public synchronized void initialize() {
        try {
            Files.createDirectories(keyDirectory);
            withFileLock(() -> {
                migrateLegacyKeys();
                initializeKeys();
                loadKeys();
            });
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to initialize RSA keys.", exception);
        }
    }

    public Map<String, Object> getPublicJwkSet() {
        return new JWKSet(getPublicKeys().stream().map(key -> (JWK) key).toList()).toJSONObject();
    }

    public List<RSAKey> getAllKeys() {
        return List.copyOf(keys.values());
    }

    public List<RSAKey> getPublicKeys() {
        return keys.values().stream().map(key -> {try {
            return new RSAKey.Builder((RSAPublicKey) key.toPublicKey()).keyID(key.getKeyID()).build();
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to create public RSA key.", exception);
        }}).toList();
    }

    public synchronized boolean rotateKey(Duration rotationInterval) {
        try {
            return withFileLock(() -> {
                loadKeys();

                String oldKid = activeKid;
                Path activePrivateKeyPath = keyDirectory.resolve(oldKid + PRIVATE_SUFFIX);
                FileTime lastModified = Files.getLastModifiedTime(activePrivateKeyPath);
                Instant rotationTime = lastModified.toInstant().plus(rotationInterval);

                if (Instant.now().isBefore(rotationTime)) return false;

                RSAKey newKey = JwkSource.generateRsaKey();
                String newKid = newKey.getKeyID();

                validateKid(newKid);
                writeKey(newKey);

                writeActiveKid(newKid);
                writeRetiredAt(oldKid, Instant.now());

                loadKeys();
                return true;
            });
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to perform scheduled RSA key rotation.", exception);
        }
    }

    private void initializeKeys() throws Exception {
        boolean hasPrivateKeys = hasFiles("*" + PRIVATE_SUFFIX);
        boolean hasPublicKeys = hasFiles("*" + PUBLIC_SUFFIX);

        if (hasPrivateKeys != hasPublicKeys) throw new IllegalStateException("RSA private and public key files are inconsistent.");
        if (hasPrivateKeys) {
            if (!Files.exists(activeKidPath)) throw new IllegalStateException("RSA keys exist but active-kid is missing.");
            return;
        }

        RSAKey initialKey = JwkSource.generateRsaKey();

        writeKey(initialKey);
        writeActiveKid(initialKey.getKeyID());
    }

    private void migrateLegacyKeys() throws Exception {
        Path legacyPrivate = keyDirectory.resolve("private.pem");
        Path legacyPublic = keyDirectory.resolve("public.pem");

        boolean privateExists = Files.exists(legacyPrivate);
        boolean publicExists = Files.exists(legacyPublic);

        if (!privateExists && !publicExists) return;
        if (privateExists != publicExists) throw new IllegalStateException("Only one legacy RSA key file exists. " + "Both private.pem and public.pem are required.");
        if (hasFiles("*" + PRIVATE_SUFFIX) || hasFiles("*" + PUBLIC_SUFFIX)) throw new IllegalStateException("Both legacy and multi-key RSA files exist. " + "Manual migration is required.");

        RSAPrivateKey legacyPrivateKey = readPrivateKey(legacyPrivate);
        RSAPublicKey legacyPublicKey = readPublicKey(legacyPublic);

        if (!legacyPrivateKey.getModulus().equals(legacyPublicKey.getModulus())) throw new IllegalStateException("Legacy RSA public and private keys do not match.");

        RSAKey migratedKey = new RSAKey.Builder(legacyPublicKey).privateKey(legacyPrivateKey).keyID("springforge-auth").build();

        writeKey(migratedKey);
        writeActiveKid(migratedKey.getKeyID());

        Files.delete(legacyPrivate);
        Files.delete(legacyPublic);
    }

    private void loadKeys() throws Exception {
        Map<String, RSAKey> loadedKeys = new LinkedHashMap<>();

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(keyDirectory, "*" + PRIVATE_SUFFIX)) {
            for (Path privatePath : stream) {
                String filename = privatePath.getFileName().toString();

                String kid = filename.substring(0, filename.length() - PRIVATE_SUFFIX.length());

                validateKid(kid);

                Path publicPath = keyDirectory.resolve(kid + PUBLIC_SUFFIX);
                if (!Files.exists(publicPath)) throw new IllegalStateException("Public key is missing for kid: " + kid);

                RSAPrivateKey loadedPrivateKey = readPrivateKey(privatePath);
                RSAPublicKey loadedPublicKey = readPublicKey(publicPath);
                if (!loadedPrivateKey.getModulus().equals(loadedPublicKey.getModulus())) throw new IllegalStateException("RSA key pair does not match for kid: " + kid);

                RSAKey rsaKey = new RSAKey.Builder(loadedPublicKey).privateKey(loadedPrivateKey).keyID(kid).build();
                loadedKeys.put(kid, rsaKey);
            }
        }

        if (loadedKeys.isEmpty()) throw new IllegalStateException("No RSA keys were found.");
        if (!Files.exists(activeKidPath)) throw new IllegalStateException("Active RSA key identifier is missing.");

        String loadedActiveKid = Files.readString(activeKidPath, StandardCharsets.UTF_8).trim();
        if (!loadedKeys.containsKey(loadedActiveKid)) throw new IllegalStateException("Active RSA key does not exist: " + loadedActiveKid);

        RSAKey activeKey = loadedKeys.get(loadedActiveKid);

        this.keys = Collections.unmodifiableMap(loadedKeys);
        this.activeKid = loadedActiveKid;

        this.privateKey = (RSAPrivateKey) activeKey.toPrivateKey();
        this.publicKey = (RSAPublicKey) activeKey.toPublicKey();
    }

    private void writeKey(@NonNull RSAKey rsaKey) throws Exception {
        String kid = rsaKey.getKeyID();

        validateKid(kid);

        Path privatePath = keyDirectory.resolve(kid + PRIVATE_SUFFIX);
        Path publicPath = keyDirectory.resolve(kid + PUBLIC_SUFFIX);

        if (Files.exists(privatePath) || Files.exists(publicPath)) throw new IllegalStateException("RSA key files already exist for kid: " + kid);

        byte[] privateBytes = rsaKey.toPrivateKey().getEncoded();
        byte[] publicBytes = rsaKey.toPublicKey().getEncoded();

        String privatePem = toPem("PRIVATE KEY", privateBytes);
        String publicPem = toPem("PUBLIC KEY", publicBytes);

        Path temporaryPrivate = Files.createTempFile(keyDirectory, "private-", ".tmp");
        Path temporaryPublic = Files.createTempFile(keyDirectory, "public-", ".tmp");

        boolean privateMoved = false;
        boolean publicMoved = false;

        try {
            Files.writeString(temporaryPrivate, privatePem, StandardCharsets.US_ASCII, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
            Files.writeString(temporaryPublic, publicPem, StandardCharsets.US_ASCII, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
            Files.setPosixFilePermissions(temporaryPrivate, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));

            moveAtomically(temporaryPrivate, privatePath);
            privateMoved = true;

            moveAtomically(temporaryPublic, publicPath);
            publicMoved = true;

        } finally {
            Files.deleteIfExists(temporaryPrivate);
            Files.deleteIfExists(temporaryPublic);

            if (privateMoved != publicMoved) {
                Files.deleteIfExists(privatePath);
                Files.deleteIfExists(publicPath);
            }
        }
    }

    private void writeActiveKid(String kid) throws IOException {
        validateKid(kid);
        Path temporaryFile = Files.createTempFile(keyDirectory, "active-kid-", ".tmp");
        try {
            Files.writeString(temporaryFile, kid, StandardCharsets.UTF_8, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
            moveAtomically(temporaryFile, activeKidPath);
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    private void writeRetiredAt(String kid, Instant retiredAt) throws IOException {
        validateKid(kid);
        Path retiredAtPath = keyDirectory.resolve(kid + RETIRED_SUFFIX);

        if (Files.exists(retiredAtPath)) throw new IllegalStateException("Retirement timestamp already exists for kid: " + kid);
        Path temporaryFile = Files.createTempFile(keyDirectory, "retired-at-", ".tmp");
        try {
            Files.writeString(temporaryFile, retiredAt.toString(), StandardCharsets.UTF_8, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
            moveAtomically(temporaryFile, retiredAtPath);
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    public synchronized int cleanupRetiredKeys(Duration retentionPeriod) {
        if (retentionPeriod == null || retentionPeriod.isNegative()) throw new IllegalArgumentException("Key retention period must not be negative.");

        try {
            return withFileLock(() -> {
                loadKeys();
                Instant expirationTime = Instant.now().minus(retentionPeriod);
                int deletedKeys = 0;
                try (DirectoryStream<Path> stream = Files.newDirectoryStream(keyDirectory, "*" + RETIRED_SUFFIX)) {
                    for (Path retiredAtPath : stream) {
                        String filename = retiredAtPath.getFileName().toString();
                        String kid = filename.substring(0, filename.length() - RETIRED_SUFFIX.length());
                        validateKid(kid);

                        if (kid.equals(activeKid)) continue;

                        String retiredAtValue = Files.readString(retiredAtPath, StandardCharsets.UTF_8).trim();
                        Instant retiredAt = Instant.parse(retiredAtValue);

                        if (retiredAt.isAfter(expirationTime)) continue;
                        Path privatePath = keyDirectory.resolve(kid + PRIVATE_SUFFIX);
                        Path publicPath = keyDirectory.resolve(kid + PUBLIC_SUFFIX);

                        Files.deleteIfExists(privatePath);
                        Files.deleteIfExists(publicPath);
                        Files.deleteIfExists(retiredAtPath);
                        deletedKeys++;
                    }
                }
                if (deletedKeys > 0) loadKeys();
                return deletedKeys;
            });
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to clean up retired RSA keys.", exception);
        }
    }

    private RSAPrivateKey readPrivateKey(Path path) throws Exception {
        byte[] encoded = fromPem(Files.readString(path), "PRIVATE KEY");
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        return (RSAPrivateKey) keyFactory.generatePrivate(new PKCS8EncodedKeySpec(encoded));
    }

    private RSAPublicKey readPublicKey(Path path) throws Exception {
        byte[] encoded = fromPem(Files.readString(path), "PUBLIC KEY");
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        return (RSAPublicKey) keyFactory.generatePublic(new X509EncodedKeySpec(encoded));
    }

    private @NonNull String toPem(String type, byte[] encodedKey) {
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(encodedKey);
        return "-----BEGIN " + type + "-----\n" + base64 + "\n-----END " + type + "-----\n";
    }

    private byte[] fromPem(@NonNull String pem, String type) {
        String begin = "-----BEGIN " + type + "-----";
        String end = "-----END " + type + "-----";
        if (!pem.contains(begin) || !pem.contains(end)) throw new IllegalStateException("Invalid PEM format for " + type + ".");
        String base64 = pem.replace(begin, "").replace(end, "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(base64);
    }

    private boolean hasFiles(String pattern) throws IOException {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(keyDirectory, pattern)) {
            return stream.iterator().hasNext();
        }
    }

    private void validateKid(String kid) {
        if (kid == null || !kid.matches("[A-Za-z0-9._-]{1,128}")) throw new IllegalArgumentException("Invalid RSA key identifier.");
    }

    private void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void withFileLock(@NonNull ICheckedRunnable action) throws Exception {
        try (FileChannel channel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock ignored = channel.lock()) {
            action.run();
        }
    }

    private <T> T withFileLock(@NonNull ICheckedSupplier<T> action) throws Exception {
        try (FileChannel channel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock ignored = channel.lock()) {
            return action.get();
        }
    }
}

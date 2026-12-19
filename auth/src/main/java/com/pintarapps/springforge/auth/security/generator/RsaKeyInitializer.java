package com.pintarapps.springforge.auth.security.generator;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import jakarta.annotation.PostConstruct;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Map;
import java.util.Set;

@Component
public class RsaKeyInitializer {

    @Value("${security.jwt.issuer}")
    private String KEY_ID;

    private final Path keyDirectory;
    private final Path privateKeyPath;
    private final Path publicKeyPath;

    private RSAPrivateKey privateKey;
    private RSAPublicKey publicKey;

    public RsaKeyInitializer(@Value("${security.jwt.key-directory}") String keyDirectory) {
        this.keyDirectory = Path.of(keyDirectory).toAbsolutePath().normalize();
        this.privateKeyPath = this.keyDirectory.resolve("private.pem");
        this.publicKeyPath = this.keyDirectory.resolve("public.pem");
    }

    @PostConstruct
    public void initialize() {
        try {
            Files.createDirectories(keyDirectory);
            if (Files.exists(privateKeyPath) && Files.exists(publicKeyPath)) {
                loadKeys();
                return;
            }

            if (Files.exists(privateKeyPath) || Files.exists(publicKeyPath)) throw new IllegalStateException("Only one RSA key file exists. Both private.pem and public.pem are required.");

            generateKeys();
            loadKeys();
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to initialize RSA keys.", exception);
        }
    }

    public String getActiveKid() {
        return KEY_ID;
    }

    public Map<String, Object> getPublicJwkSet() {
        RSAKey publicRsaKey = new RSAKey.Builder(publicKey).keyID(KEY_ID).build();
        return new JWKSet(publicRsaKey).toJSONObject();
    }

    public RSAKey getRsaKey() {
        return new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .keyID(KEY_ID)
                .build();
    }

    private void generateKeys() throws Exception {
        RSAKey rsaKey = JwkSource.generateRsaKey();

        String privatePem = toPem("PRIVATE KEY", rsaKey.toPrivateKey().getEncoded());
        String publicPem = toPem("PUBLIC KEY", rsaKey.toPublicKey().getEncoded());

        Files.writeString(privateKeyPath, privatePem, StandardCharsets.US_ASCII);
        setPrivateFilePermissions(privateKeyPath);
        Files.writeString(publicKeyPath, publicPem, StandardCharsets.US_ASCII);
    }

    private void loadKeys() throws Exception {
        RSAPrivateKey loadedPrivateKey = readPrivateKey(privateKeyPath);
        RSAPublicKey loadedPublicKey = readPublicKey(publicKeyPath);

        if (!loadedPrivateKey.getModulus().equals(loadedPublicKey.getModulus())) throw new IllegalStateException("RSA public and private keys do not match.");

        this.privateKey = loadedPrivateKey;
        this.publicKey = loadedPublicKey;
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

    private void setPrivateFilePermissions(Path path) throws IOException {
        if (Files.getFileStore(keyDirectory).supportsFileAttributeView("posix")) {
            Files.setPosixFilePermissions(path, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        }
    }
}

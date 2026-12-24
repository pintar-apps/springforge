package com.pintarapps.springforge.auth.security.generator;

import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RsaKeyInitializerTest {

    @TempDir
    Path tempDir;

    private RsaKeyInitializer initializer;

    @BeforeEach
    void setUp() {
        initializer = new RsaKeyInitializer(tempDir.toString());
        ReflectionTestUtils.setField(initializer, "keyId", "test-key");
    }

    @Test
    @DisplayName("Generates RSA keys when key files do not exist")
    void initialize_shouldGenerateKeys() {
        initializer.initialize();

        assertThat(tempDir.resolve("private.pem")).exists();
        assertThat(tempDir.resolve("public.pem")).exists();
        assertThat(initializer.getPublicKey()).isNotNull();
        assertThat(initializer.getActiveKid()).isEqualTo("test-key");
    }

    @Test
    @DisplayName("Loads existing RSA keys")
    void initialize_shouldLoadExistingKeys() {
        initializer.initialize();

        RSAPublicKey originalPublicKey = initializer.getPublicKey();
        RsaKeyInitializer secondInitializer = new RsaKeyInitializer(tempDir.toString());
        ReflectionTestUtils.setField(secondInitializer, "keyId", "test-key");

        secondInitializer.initialize();

        assertThat(secondInitializer.getPublicKey()).isEqualTo(originalPublicKey);
    }

    @Test
    @DisplayName("Rejects initialization when only one key file exists")
    void initialize_shouldRejectIncompleteKeyPair() throws Exception {
        Files.writeString(tempDir.resolve("private.pem"), "invalid-key");

        assertThatThrownBy(() -> initializer.initialize()).isInstanceOf(IllegalStateException.class).hasMessageContaining("Failed to initialize RSA keys");
    }

    @Test
    @DisplayName("Rejects mismatched RSA public and private keys")
    void initialize_shouldRejectMismatchedKeys() throws Exception {
        var firstKey = JwkSource.generateRsaKey();
        var secondKey = JwkSource.generateRsaKey();

        Files.writeString(tempDir.resolve("private.pem"), toPem("PRIVATE KEY", firstKey.toPrivateKey().getEncoded()));
        Files.writeString(tempDir.resolve("public.pem"), toPem("PUBLIC KEY", secondKey.toPublicKey().getEncoded()));

        assertThatThrownBy(() -> initializer.initialize()).isInstanceOf(IllegalStateException.class).hasMessageContaining("Failed to initialize RSA keys");
    }

    @Test
    @DisplayName("Rejects invalid private key format")
    void initialize_shouldRejectInvalidPrivateKey() throws Exception {
        Files.writeString(tempDir.resolve("private.pem"), "INVALID PEM");
        Files.writeString(tempDir.resolve("public.pem"), "INVALID PEM");

        assertThatThrownBy(() -> initializer.initialize()).isInstanceOf(IllegalStateException.class).hasMessageContaining("Failed to initialize RSA keys");
    }

    @Test
    @DisplayName("Returns public JWK set")
    void getPublicJwkSet_shouldReturnPublicKeys() {
        initializer.initialize();

        var jwkSet = initializer.getPublicJwkSet();

        assertThat(jwkSet).containsKey("keys");
        assertThat(jwkSet.get("keys")).isNotNull();
    }

    @Test
    @DisplayName("Returns RSA key with active key identifier")
    void getRsaKey_shouldReturnActiveKey() {
        initializer.initialize();

        assertThat(initializer.getRsaKey().getKeyID()).isEqualTo("test-key");
        assertThat(initializer.getRsaKey().isPrivate()).isTrue();
    }

    private @NonNull String toPem(String type, byte[] encodedKey) {
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(encodedKey);
        return "-----BEGIN " + type + "-----\n" + base64 + "\n-----END " + type + "-----\n";
    }
}

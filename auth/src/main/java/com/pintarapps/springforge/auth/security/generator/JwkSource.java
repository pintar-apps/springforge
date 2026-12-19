package com.pintarapps.springforge.auth.security.generator;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.jwk.JWKSelector;
import org.jspecify.annotations.NonNull;

import java.security.KeyPair;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.List;
import java.util.UUID;

public final class JwkSource implements JWKSource<SecurityContext> {

    private final RsaKeyInitializer rsaKeyInitializer;

    public JwkSource(RsaKeyInitializer rsaKeyInitializer) {
        this.rsaKeyInitializer = rsaKeyInitializer;
    }

    public static RSAKey generateRsaKey() throws NoSuchAlgorithmException {
        KeyPair keyPair = KeyGenerator.generateRsaKey();
        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();
        RSAPrivateKey privateKey = (RSAPrivateKey) keyPair.getPrivate();
        return new RSAKey.Builder(publicKey).privateKey(privateKey).keyID(UUID.randomUUID().toString()).build();
    }

    @Override
    public List<JWK> get(@NonNull JWKSelector jwkSelector, SecurityContext context) {
        List<RSAKey> availableKeys = rsaKeyInitializer.getAllKeys();
        JWKSet jwkSet = new JWKSet(availableKeys.stream().map(key -> (JWK) key).toList());
        return jwkSelector.select(jwkSet);
    }
}

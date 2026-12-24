package com.pintarapps.springforge.core;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "security.jwt.issuer=springforge-auth",
        "security.jwt.audience=springforge-api",
        "security.jwt.jwk-set-uri=http://localhost:18089/.well-known/jwks.json"
})
class CoreApplicationTests {

    @Test
    void contextLoads() {
    }
}

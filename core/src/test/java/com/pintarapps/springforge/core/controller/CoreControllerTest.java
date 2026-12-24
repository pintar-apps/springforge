package com.pintarapps.springforge.core.controller;

import com.pintarapps.springforge.core.security.config.SecurityConfig;
import com.pintarapps.springforge.core.security.handler.JsonAccessDeniedHandler;
import com.pintarapps.springforge.core.security.handler.JsonAuthenticationEntryPoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(
        value = CoreController.class,
        properties = {
                "security.jwt.issuer=springforge-auth",
                "security.jwt.jwk-set-uri=http://localhost:8082/.well-known/jwks.json"
        }
)
@Import({
        SecurityConfig.class,
        JsonAuthenticationEntryPoint.class,
        JsonAccessDeniedHandler.class
})
class CoreControllerTest {

    private static final String BASE_URL = "/api/v1/core/me";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("GET /me returns current authenticated user")
    void getCurrentUserReturnsUser() throws Exception {
        mockMvc.perform(get(BASE_URL).with(jwt().jwt(jwt -> jwt
                                .subject("11111111-1111-1111-1111-111111111111")
                                .claim("username", "gasper")
                                .claim("email", "gasper@example.com")
                                .claim("roles", List.of("USER"))
                ))).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("11111111-1111-1111-1111-111111111111"))
                .andExpect(jsonPath("$.username").value("gasper"))
                .andExpect(jsonPath("$.email").value("gasper@example.com"))
                .andExpect(jsonPath("$.roles[0]").value("USER"))
                .andExpect(jsonPath("$.roles.length()").value(1));
    }

    @Test
    @DisplayName("GET /me returns multiple user roles")
    void getCurrentUserReturnsMultipleRoles() throws Exception {
        mockMvc.perform(get(BASE_URL).with(jwt().jwt(jwt -> jwt
                                .subject("11111111-1111-1111-1111-111111111111")
                                .claim("username", "gasper")
                                .claim("email", "gasper@example.com")
                                .claim("roles", List.of("USER", "ADMIN"))
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles.length()").value(2))
                .andExpect(jsonPath("$.roles[0]").value("USER"))
                .andExpect(jsonPath("$.roles[1]").value("ADMIN"));
    }

    @Test
    @DisplayName("GET /me returns 401 when user is unauthenticated")
    void getCurrentUserReturnsUnauthorized() throws Exception {
        mockMvc.perform(get(BASE_URL)).andExpect(status().isUnauthorized());
    }
}

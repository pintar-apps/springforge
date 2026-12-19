package com.pintarapps.springforge.auth.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(

        @NotBlank(message = "Username or email is required.")
        @Size(max = 255, message = "Username or email must not exceed 255 characters.")
        String identifier,

        @NotBlank(message = "Password is required.")
        @Size(min = 1, max = 72, message = "Password must not exceed 72 characters.")
        String password

) {
}

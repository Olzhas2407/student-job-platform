package kz.studentjobs.handler;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.nio.charset.StandardCharsets;

public record LoginRequest(
        @NotBlank(message = "username must not be blank") @Size(max = 32) String username,
        @NotBlank(message = "password must not be blank") @Size(max = 72) String password
) {
    @JsonIgnore
    @AssertTrue(message = "password must be at most 72 UTF-8 bytes")
    public boolean isPasswordByteLengthValid() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}

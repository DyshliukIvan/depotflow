package com.ivandyshliuk.depotflow.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
class AuthController {
    private final AuthService auth;

    AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/api/auth/login")
    AuthService.Tokens login(@Valid @RequestBody Login request) {
        return auth.login(request.username(), request.password());
    }

    @PostMapping("/api/auth/refresh")
    AuthService.Tokens refresh(@Valid @RequestBody Refresh request) {
        return auth.refresh(request.refreshToken());
    }

    @PostMapping("/api/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@Valid @RequestBody Refresh request) {
        auth.logout(request.refreshToken());
    }

    @PostMapping("/api/users")
    @ResponseStatus(HttpStatus.CREATED)
    void create(@Valid @RequestBody CreateUser request) {
        auth.create(request.username(), request.password(), request.role());
    }

    record Login(@NotBlank @Size(max = 64) String username, @NotBlank @Size(max = 72) String password) {}
    record Refresh(@NotBlank @Size(max = 128) String refreshToken) {}
    record CreateUser(@NotNull @Pattern(regexp = "[a-z0-9][a-z0-9._-]{2,63}") String username,
                      @NotBlank @Size(min = 12, max = 72) String password,
                      @NotNull AuthService.Role role) {}
}

package com.ivandyshliuk.depotflow.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

@Service
class AuthService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final SecureRandom random = new SecureRandom();
    private final String dummyHash;

    AuthService(JdbcTemplate jdbc, PasswordEncoder passwords, JwtEncoder encoder) {
        this.jdbc = jdbc;
        this.passwords = passwords;
        this.encoder = encoder;
        this.dummyHash = passwords.encode(randomToken());
    }

    @Bean
    ApplicationRunner bootstrapAdmin(@Value("${depotflow.auth.admin-password}") String password) {
        return args -> {
            if (password.isEmpty()) return;
            validatePassword(password);
            jdbc.update("""
                    insert into depotflow_users (username, password_hash, role) values ('admin', ?, 'ADMIN')
                    on conflict (username) do nothing
                    """, passwords.encode(password));
        };
    }

    void create(String username, String password, Role role) {
        validatePassword(password);
        try {
            jdbc.update("insert into depotflow_users (username, password_hash, role) values (?, ?, ?)",
                    username, passwords.encode(password), role.name());
        } catch (DuplicateKeyException duplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already exists");
        }
    }

    @Transactional
    public Tokens login(String username, String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) throw unauthorized();
        var user = find(username);
        if (!passwords.matches(password, user == null ? dummyHash : user.hash()) || user == null) throw unauthorized();
        return issue(user);
    }

    @Transactional
    public Tokens refresh(String token) {
        var users = jdbc.queryForList("""
                delete from refresh_sessions where token_hash = ? and expires_at > now() returning username
                """, String.class, digest(token));
        if (users.isEmpty()) throw unauthorized();
        var user = find(users.getFirst());
        if (user == null) throw unauthorized();
        return issue(user);
    }

    void logout(String token) {
        jdbc.update("delete from refresh_sessions where token_hash = ?", digest(token));
    }

    private User find(String username) {
        var users = jdbc.query("select * from depotflow_users where username = ?", (rs, row) ->
                new User(rs.getString("username"), rs.getString("password_hash"), rs.getString("role")), username);
        return users.isEmpty() ? null : users.getFirst();
    }

    private Tokens issue(User user) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(SecurityConfig.ISSUER).subject(user.username())
                .issuedAt(now).expiresAt(now.plusSeconds(900)).claim("roles", List.of(user.role())).build();
        var access = encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
        String refresh = randomToken();
        jdbc.update("delete from refresh_sessions where expires_at <= now()");
        jdbc.update("""
                insert into refresh_sessions (token_hash, username, expires_at) values (?, ?, now() + interval '7 days')
                """, digest(refresh), user.username());
        return new Tokens(access, refresh, 900);
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static void validatePassword(String password) {
        if (password.length() < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must have at least 12 characters and at most 72 UTF-8 bytes");
        }
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials or token");
    }

    enum Role { ADMIN, MANAGER, WORKER }
    private record User(String username, String hash, String role) {}
    public record Tokens(String accessToken, String refreshToken, int expiresIn) {}
}

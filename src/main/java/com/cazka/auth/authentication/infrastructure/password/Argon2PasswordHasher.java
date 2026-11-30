package com.cazka.auth.authentication.infrastructure.password;

import com.cazka.auth.authentication.application.port.PasswordHasher;
import com.cazka.auth.shared.config.AuthProperties;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class Argon2PasswordHasher implements PasswordHasher {

    @Autowired private AuthProperties authProperties;

    private Argon2PasswordEncoder encoder;

    @PostConstruct
    public void init() {
        AuthProperties.Argon2 argon2 = authProperties.getAuth().getArgon2();
        this.encoder =
                new Argon2PasswordEncoder(
                        argon2.getSaltLength(),
                        argon2.getHashLength(),
                        argon2.getParallelism(),
                        argon2.getMemoryKb(),
                        argon2.getIterations());
    }

    @Override
    public String hash(String rawPassword) {
        return encoder.encode(rawPassword);
    }

    @Override
    public boolean matches(String rawPassword, String encodedHash) {
        if (rawPassword == null || encodedHash == null || encodedHash.isBlank()) {
            return false;
        }
        return encoder.matches(rawPassword, encodedHash);
    }
}

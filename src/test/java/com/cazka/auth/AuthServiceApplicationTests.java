package com.cazka.auth;

import com.cazka.auth.support.TestRsaKeySupport;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class AuthServiceApplicationTests {

    @DynamicPropertySource
    static void registerJwtKeys(DynamicPropertyRegistry registry) {
        registry.add("cazka.security.jwt.private-key", TestRsaKeySupport::sharedPrivateKeyPem);
        registry.add("cazka.security.jwt.public-key", TestRsaKeySupport::sharedPublicKeyPem);
    }

    @Test
    void contextLoads() {}
}

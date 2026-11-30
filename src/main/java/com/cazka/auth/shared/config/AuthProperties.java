package com.cazka.auth.shared.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@ConfigurationProperties(prefix = "cazka")
public class AuthProperties {

    private final Security security = new Security();
    private final Auth auth = new Auth();

    @Getter
    public static class Security {

        private final Jwt jwt = new Jwt();
    }

    @Getter
    @Setter
    public static class Jwt {

        private String algorithm = "RS256";
        private String issuer = "cazka-auth-service";
        private long accessTokenTtlSeconds = 900;
        private long refreshTokenTtlSeconds = 604800;
        private String publicKey;
        private String privateKey;
    }

    @Getter
    @Setter
    public static class Auth {

        private final Argon2 argon2 = new Argon2();
        private final RateLimit rateLimit = new RateLimit();
        private boolean trustForwardedHeaders = false;
    }

    @Getter
    @Setter
    public static class RateLimit {

        private boolean enabled = true;
        private int maxAttempts = 10;
        private long windowSeconds = 60;
    }

    @Getter
    @Setter
    public static class Argon2 {

        private int saltLength = 16;
        private int hashLength = 32;
        private int parallelism = 1;
        private int memoryKb = 16384;
        private int iterations = 2;
    }
}

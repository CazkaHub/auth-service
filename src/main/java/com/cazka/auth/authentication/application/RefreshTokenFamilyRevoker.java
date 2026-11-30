package com.cazka.auth.authentication.application;

import com.cazka.auth.authentication.application.port.RefreshTokenRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefreshTokenFamilyRevoker {

    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeFamily(UUID tokenFamilyId, Instant revokedAt) {
        refreshTokenRepository.revokeFamily(tokenFamilyId, revokedAt);
    }
}

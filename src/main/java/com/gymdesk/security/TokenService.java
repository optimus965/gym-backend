package com.gymdesk.security;

import com.gymdesk.shared.config.AppProperties;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.stereotype.Service;

/**
 * Mints access tokens at sign-in. Deliberately the ONLY place that issues tokens,
 * so the demo HS256 scheme can be replaced by an external OIDC provider without
 * touching controllers or services. Tokens carry the user id (subject), email and
 * platform-admin flag; they do NOT carry permission claims — effective access is
 * resolved from authoritative state on every request (no long-lived grant claims).
 */
@Service
public class TokenService {

    private final JwtEncoder encoder;
    private final AppProperties props;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, AppProperties props, Clock clock) {
        this.encoder = encoder;
        this.props = props;
        this.clock = clock;
    }

    public MintedToken mint(String userId, String email, boolean platformAdmin) {
        Instant now = clock.instant();
        long ttlMinutes = props.security().jwt().ttlMinutes();
        Instant expiresAt = now.plus(ttlMinutes, ChronoUnit.MINUTES);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.security().jwt().issuer())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .subject(userId)
                .claim("email", email)
                .claim("platformAdmin", platformAdmin)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new MintedToken(token, expiresAt);
    }

    public record MintedToken(String token, Instant expiresAt) {}
}

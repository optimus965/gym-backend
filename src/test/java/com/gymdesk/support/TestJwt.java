package com.gymdesk.support;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Mints and validates Cognito-shaped RS256 JWTs locally for tests, so the suite exercises
 * the real OAuth2 Resource Server filter chain (not a disabled-security shortcut) without a
 * live AWS Cognito user pool. The matching {@link TestSecurityConfig} publishes the decoder
 * built here under the {@code test} profile, replacing the production Cognito decoder.
 */
public final class TestJwt {

    public static final String ISSUER = "https://test.issuer.gymdesk";
    public static final String CLIENT_ID = "test-client";

    private static final RSAPublicKey PUBLIC_KEY;
    private static final RSAPrivateKey PRIVATE_KEY;

    static {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            KeyPair pair = gen.generateKeyPair();
            PUBLIC_KEY = (RSAPublicKey) pair.getPublic();
            PRIVATE_KEY = (RSAPrivateKey) pair.getPrivate();
        } catch (Exception e) {
            throw new IllegalStateException("Could not generate the test signing key", e);
        }
    }

    private TestJwt() {}

    /** A decoder that validates signature (against the test key), issuer and expiry. */
    public static JwtDecoder decoder() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(PUBLIC_KEY)
                .signatureAlgorithm(org.springframework.security.oauth2.jose.jws.SignatureAlgorithm.RS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));
        return decoder;
    }

    /** A signed access token for a seeded demo account (email → {@code user.<localpart>}). */
    public static String loginToken(String email) {
        String userId = "user." + email.substring(0, email.indexOf('@'));
        return mint(userId, email, userId);
    }

    /** A signed access token for an arbitrary subject (used for not-yet-onboarded users). */
    public static String mint(String subject, String email, String name) {
        try {
            Instant now = Instant.now();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(ISSUER)
                    .subject(subject)
                    .audience(CLIENT_ID)
                    .claim("client_id", CLIENT_ID)
                    .claim("token_use", "access")
                    .claim("email", email)
                    .claim("email_verified", true)
                    .claim("name", name)
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plus(1, ChronoUnit.HOURS)))
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).build(), claims);
            jwt.sign(new RSASSASigner(PRIVATE_KEY));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException("Could not mint a test token", e);
        }
    }

    /** Convenience for asserting on a decoded token where a test needs the claims. */
    public static Jwt decode(String token) {
        return decoder().decode(token);
    }
}

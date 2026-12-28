package com.oviva.ehealthid.auth.internal;

import static org.junit.jupiter.api.Assertions.*;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.oviva.ehealthid.auth.AuthException;
import com.oviva.ehealthid.test.ECKeyGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class IdTokenVerifierTest {

  private static final String ISSUER = "https://idp.example.com";
  private static final String AUDIENCE = "https://fachdienst.example.com";
  private static final String NONCE = "n-0S6_WzA2Mj";
  private static final Instant NOW = Instant.ofEpochSecond(1_700_000_000);

  private final ECKey key = ECKeyGenerator.generate();
  private final IdTokenVerifier sut =
      new IdTokenVerifier(ISSUER, AUDIENCE, NONCE, Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void verify() throws JOSEException {
    var jws = sign(key, validClaims());

    var got = sut.verify(jws, new JWKSet(key));

    assertEquals("user-1", got.body().sub());
    assertSame(jws, got.jws());
  }

  @Test
  void verify_audienceArray() throws JOSEException {
    var claims = validClaims();
    claims.put("aud", List.of("https://other.example.com", AUDIENCE));
    var jws = sign(key, claims);

    var got = sut.verify(jws, new JWKSet(key));

    assertEquals(List.of("https://other.example.com", AUDIENCE), got.body().aud());
  }

  @Test
  void verify_audienceArrayWithoutUs() throws JOSEException {
    var claims = validClaims();
    claims.put("aud", List.of("https://other.example.com"));

    assertInvalidClaim(sut, claims, "aud");
  }

  @Test
  void verify_withinClockSkew() throws JOSEException {
    var claims = validClaims();
    claims.put("iat", NOW.getEpochSecond() + 30);
    claims.put("exp", NOW.getEpochSecond() - 29);
    var jws = sign(key, claims);

    assertDoesNotThrow(() -> sut.verify(jws, new JWKSet(key)));
  }

  @ParameterizedTest
  @CsvSource({
    "iss, https://other.example.com",
    "sub, ' '",
    "iat, 0",
    "iat, 1700000031",
    "exp, 1699999970",
    "aud, https://other.example.com",
    "nonce, other-nonce",
  })
  void verify_invalidClaim(String claim, String value) throws JOSEException {
    var claims = validClaims();
    claims.put(claim, value);

    assertInvalidClaim(sut, claims, claim);
  }

  @ParameterizedTest
  @ValueSource(strings = {"iss", "sub", "iat", "exp", "aud", "nonce"})
  void verify_missingClaim(String claim) throws JOSEException {
    var claims = validClaims();
    claims.remove(claim);

    assertInvalidClaim(sut, claims, claim);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = "other-nonce")
  void verify_unexpectedNonce(String expectedNonce) throws JOSEException {
    var verifier =
        new IdTokenVerifier(ISSUER, AUDIENCE, expectedNonce, Clock.fixed(NOW, ZoneOffset.UTC));

    assertInvalidClaim(verifier, validClaims(), "nonce");
  }

  @Test
  void verify_badSignature() throws JOSEException {
    var otherKey = ECKeyGenerator.generate();
    var jws = sign(key, validClaims());
    var keys = new JWKSet(otherKey);

    var e = assertThrows(AuthException.class, () -> sut.verify(jws, keys));

    assertEquals(AuthException.Reason.INVALID_ID_TOKEN, e.reason());
  }

  private void assertInvalidClaim(
      IdTokenVerifier verifier, Map<String, Object> claims, String claim) throws JOSEException {
    var jws = sign(key, claims);
    var keys = new JWKSet(key);

    var e = assertThrows(AuthException.class, () -> verifier.verify(jws, keys));

    assertEquals(AuthException.Reason.INVALID_ID_TOKEN, e.reason());
    assertTrue(e.getMessage().contains("'" + claim + "'"), e.getMessage());
  }

  private Map<String, Object> validClaims() {
    return new HashMap<>(
        Map.of(
            "iss",
            ISSUER,
            "sub",
            "user-1",
            "aud",
            AUDIENCE,
            "nonce",
            NONCE,
            "iat",
            NOW.getEpochSecond(),
            "exp",
            NOW.getEpochSecond() + 300));
  }

  private JWSObject sign(ECKey signingKey, Map<String, Object> claims) throws JOSEException {
    var header = new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(signingKey.getKeyID()).build();
    var jws = new JWSObject(header, new Payload(claims));
    jws.sign(new ECDSASigner(signingKey));
    return jws;
  }
}

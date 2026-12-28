package com.oviva.ehealthid.auth.internal;

import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.jwk.JWKSet;
import com.oviva.ehealthid.auth.AuthExceptions;
import com.oviva.ehealthid.auth.IdTokenJWS;
import com.oviva.ehealthid.auth.IdTokenJWS.IdToken;
import com.oviva.ehealthid.crypto.JwsVerifier;
import com.oviva.ehealthid.util.JsonCodec;
import com.oviva.ehealthid.util.JsonPayloadTransformer;
import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Verifies the signature and basic claims of a sectoral IdP's ID token according to A_23049. The
 * level of assurance is checked by {@link AuthenticationLevelVerifier}.
 *
 * <p>https://openid.net/specs/openid-connect-core-1_0.html#IDTokenValidation
 */
public class IdTokenVerifier {

  private static final Duration CLOCK_SKEW = Duration.ofSeconds(30);

  private final String issuer;
  private final String audience;
  private final String nonce;
  private final Clock clock;

  public IdTokenVerifier(
      @NonNull String issuer,
      @NonNull String audience,
      @Nullable String nonce,
      @NonNull Clock clock) {
    this.issuer = issuer;
    this.audience = audience;
    this.nonce = nonce;
    this.clock = clock;
  }

  @NonNull
  public IdTokenJWS verify(@NonNull JWSObject jws, @NonNull JWKSet issuerKeys) {

    if (!JwsVerifier.verify(issuerKeys, jws)) {
      throw AuthExceptions.badIdTokenSignature(issuer);
    }

    var token =
        jws.getPayload().toType(new JsonPayloadTransformer<>(IdToken.class, JsonCodec::readValue));
    validateClaims(token);

    return new IdTokenJWS(jws, token);
  }

  private void validateClaims(IdToken token) {

    var now = clock.instant();

    // the downstream subject is derived from `iss` and `sub`, both must be trustworthy
    if (!Objects.equals(issuer, token.iss())) {
      throw AuthExceptions.invalidIdTokenClaim(issuer, "iss");
    }
    if (token.sub() == null || token.sub().isBlank()) {
      throw AuthExceptions.invalidIdTokenClaim(issuer, "sub");
    }
    if (token.iat() <= 0 || Instant.ofEpochSecond(token.iat()).isAfter(now.plus(CLOCK_SKEW))) {
      throw AuthExceptions.invalidIdTokenClaim(issuer, "iat");
    }
    if (!Instant.ofEpochSecond(token.exp()).isAfter(now.minus(CLOCK_SKEW))) {
      throw AuthExceptions.invalidIdTokenClaim(issuer, "exp");
    }
    if (token.aud() == null || !token.aud().contains(audience)) {
      throw AuthExceptions.invalidIdTokenClaim(issuer, "aud");
    }
    if (nonce == null || !nonce.equals(token.nonce())) {
      throw AuthExceptions.invalidIdTokenClaim(issuer, "nonce");
    }
  }
}

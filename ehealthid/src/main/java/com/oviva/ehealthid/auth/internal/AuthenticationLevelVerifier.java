package com.oviva.ehealthid.auth.internal;

import com.oviva.ehealthid.auth.AuthExceptions;
import com.oviva.ehealthid.auth.IdTokenJWS.IdToken;
import edu.umd.cs.findbugs.annotations.NonNull;
import java.util.List;
import java.util.Set;

/**
 * Verifies that the user authenticated strongly enough, i.e. the {@code acr} and {@code amr} claims
 * according to A_28484. Only use it on tokens already verified by {@link IdTokenVerifier}.
 */
public class AuthenticationLevelVerifier {

  // health data requires the highest level, it is also what we request in the PAR
  private static final String REQUIRED_ACR = LevelOfAssurance.HIGH;

  // authentication methods permitted for the required level
  // https://gemspec.gematik.de/docs/gemSpec/gemSpec_IDP_Sek/latest/#A_23129-07
  private static final Set<String> ALLOWED_AMR =
      Set.of(
          "urn:telematik:auth:eGK",
          "urn:telematik:auth:eID",
          "urn:telematik:auth:guest:eGK",
          "urn:telematik:auth:eudiWallet",
          "urn:telematik:auth:gs",
          "urn:telematik:auth:other",
          "urn:telematik:auth:sso");

  public void verify(@NonNull IdToken token) {

    if (!REQUIRED_ACR.equals(token.acr())) {
      throw AuthExceptions.invalidIdTokenClaim(token.iss(), "acr");
    }
    if (!isAllowedAmr(token.amr())) {
      throw AuthExceptions.invalidIdTokenClaim(token.iss(), "amr");
    }
  }

  private boolean isAllowedAmr(List<String> amr) {
    return amr != null
        && !amr.isEmpty()
        && amr.stream().allMatch(m -> m != null && ALLOWED_AMR.contains(m));
  }
}

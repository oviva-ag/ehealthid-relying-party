package com.oviva.ehealthid.auth.internal;

import static org.junit.jupiter.api.Assertions.*;

import com.oviva.ehealthid.auth.AuthException;
import com.oviva.ehealthid.auth.IdTokenJWS.IdToken;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class AuthenticationLevelVerifierTest {

  private static final String EGK = "urn:telematik:auth:eGK";

  private final AuthenticationLevelVerifier sut = new AuthenticationLevelVerifier();

  @ParameterizedTest
  @ValueSource(
      strings = {
        EGK,
        "urn:telematik:auth:eID",
        "urn:telematik:auth:guest:eGK",
        "urn:telematik:auth:eudiWallet",
        "urn:telematik:auth:gs",
        "urn:telematik:auth:other",
        "urn:telematik:auth:sso"
      })
  void verify_allowedAmr(String amr) {
    var token = token(LevelOfAssurance.HIGH, List.of(amr));

    assertDoesNotThrow(() -> sut.verify(token));
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", LevelOfAssurance.SUBSTANTIAL})
  void verify_insufficientAcr(String acr) {
    assertInvalidClaim(token(acr, List.of(EGK)), "acr");
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(
      strings = {
        "urn:telematik:auth:mEW",
        "urn:telematik:auth:unknown",
        "urn:telematik:auth:eGK urn:telematik:auth:mEW"
      })
  void verify_disallowedAmr(String methods) {
    var amr = methods == null ? null : Arrays.asList(methods.split(" "));

    assertInvalidClaim(token(LevelOfAssurance.HIGH, amr), "amr");
  }

  @Test
  void verify_emptyAmr() {
    assertInvalidClaim(token(LevelOfAssurance.HIGH, List.of()), "amr");
  }

  private void assertInvalidClaim(IdToken token, String claim) {
    var e = assertThrows(AuthException.class, () -> sut.verify(token));

    assertEquals(AuthException.Reason.INVALID_ID_TOKEN, e.reason());
    assertTrue(e.getMessage().contains("'" + claim + "'"), e.getMessage());
  }

  private IdToken token(String acr, List<String> amr) {
    return new IdToken(
        "https://idp.example.com",
        "user-1",
        null,
        0,
        0,
        0,
        null,
        acr,
        amr,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
  }
}

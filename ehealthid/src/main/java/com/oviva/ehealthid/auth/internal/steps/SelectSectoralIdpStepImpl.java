package com.oviva.ehealthid.auth.internal.steps;

import com.oviva.ehealthid.auth.AuthExceptions;
import com.oviva.ehealthid.auth.internal.LevelOfAssurance;
import com.oviva.ehealthid.auth.steps.SelectSectoralIdpStep;
import com.oviva.ehealthid.auth.steps.TrustedSectoralIdpStep;
import com.oviva.ehealthid.crypto.KeySupplier;
import com.oviva.ehealthid.fedclient.FederationMasterClient;
import com.oviva.ehealthid.fedclient.IdpEntry;
import com.oviva.ehealthid.fedclient.api.EntityStatement;
import com.oviva.ehealthid.fedclient.api.EntityStatement.OpenidProvider;
import com.oviva.ehealthid.fedclient.api.HttpException;
import com.oviva.ehealthid.fedclient.api.OpenIdClient;
import com.oviva.ehealthid.fedclient.api.OpenIdClient.ParResponse;
import com.oviva.ehealthid.fedclient.api.ParBodyBuilder;
import com.oviva.ehealthid.util.JsonCodec;
import edu.umd.cs.findbugs.annotations.NonNull;
import jakarta.ws.rs.core.UriBuilder;
import java.net.URI;
import java.time.Clock;
import java.util.List;

/**
 * Official documentation: -
 * https://wiki.gematik.de/display/IDPKB/App-App+Flow#AppAppFlow-0-FederationMaster
 */
public class SelectSectoralIdpStepImpl implements SelectSectoralIdpStep {

  private final URI selfIssuer;
  private final FederationMasterClient fedMasterClient;
  private final OpenIdClient openIdClient;
  private final KeySupplier relyingPartyEncKeySupplier;

  private final URI callbackUri;
  private final String nonce;
  private final String codeChallengeS256;
  private final String state;
  private final List<String> scopes;

  public SelectSectoralIdpStepImpl(
      URI selfIssuer,
      FederationMasterClient fedMasterClient,
      OpenIdClient openIdClient,
      KeySupplier relyingPartyEncKeySupplier1,
      URI callbackUri,
      String nonce,
      String codeChallengeS256,
      String state,
      List<String> scopes) {
    this.selfIssuer = selfIssuer;
    this.fedMasterClient = fedMasterClient;
    this.openIdClient = openIdClient;
    this.relyingPartyEncKeySupplier = relyingPartyEncKeySupplier1;
    this.callbackUri = callbackUri;
    this.nonce = nonce;
    this.codeChallengeS256 = codeChallengeS256;
    this.state = state;
    this.scopes = scopes;
  }

  @NonNull
  @Override
  public List<IdpEntry> fetchIdpOptions() {
    return fedMasterClient.listAvailableIdps();
  }

  @Override
  public @NonNull TrustedSectoralIdpStep redirectToSectoralIdp(@NonNull String sectoralIdpIss) {

    var trustedIdpEntityStatement = fedMasterClient.establishIdpTrust(URI.create(sectoralIdpIss));

    // start PAR with sectoral IdP
    // https://datatracker.ietf.org/doc/html/rfc9126

    var parBody =
        ParBodyBuilder.create()
            .clientId(selfIssuer.toString())
            .codeChallenge(codeChallengeS256)
            .codeChallengeMethod("S256")
            .redirectUri(callbackUri)
            .nonce(nonce)
            .state(state)
            .scopes(scopes)
            .acrValues(LevelOfAssurance.HIGH)
            .responseType("code");

    ParResponse res = null;
    try {
      res = doPushedAuthorizationRequest(parBody, trustedIdpEntityStatement.body());
    } catch (HttpException | JsonCodec.JsonException e) {
      throw AuthExceptions.failedParRequest(sectoralIdpIss, e);
    }

    var redirectUri = buildAuthorizationUrl(res.requestUri(), trustedIdpEntityStatement.body());

    return new TrustedSectoralIdpStepImpl(
        openIdClient,
        selfIssuer,
        redirectUri,
        callbackUri,
        trustedIdpEntityStatement,
        relyingPartyEncKeySupplier,
        fedMasterClient,
        nonce,
        Clock.systemUTC());
  }

  private URI buildAuthorizationUrl(String parRequestUri, EntityStatement trustedEntityStatement) {

    if (parRequestUri == null || parRequestUri.isBlank()) {
      throw AuthExceptions.invalidParRequestUri(parRequestUri);
    }

    var openidConfig = getIdpOpenIdProvider(trustedEntityStatement);
    var authzEndpoint = openidConfig.authorizationEndpoint();

    if (authzEndpoint == null || authzEndpoint.isBlank()) {
      throw AuthExceptions.missingAuthorizationEndpoint(trustedEntityStatement.sub());
    }

    return UriBuilder.fromUri(authzEndpoint)
        .queryParam("request_uri", parRequestUri)
        .queryParam("client_id", selfIssuer.toString())
        .build();
  }

  private ParResponse doPushedAuthorizationRequest(
      ParBodyBuilder builder, EntityStatement trustedEntityStatement) {

    var openidConfig = getIdpOpenIdProvider(trustedEntityStatement);
    var parEndpoint = openidConfig.pushedAuthorizationRequestEndpoint();
    if (parEndpoint == null || parEndpoint.isBlank()) {
      throw AuthExceptions.missingParEndpoint(trustedEntityStatement.sub());
    }

    return openIdClient.requestPushedUri(URI.create(parEndpoint), builder);
  }

  private OpenidProvider getIdpOpenIdProvider(
      @NonNull EntityStatement trustedIdpEntityConfiguration) {

    if (trustedIdpEntityConfiguration.metadata() == null
        || trustedIdpEntityConfiguration.metadata().openidProvider() == null) {
      throw AuthExceptions.missingOpenIdConfigurationInEntityStatement(
          trustedIdpEntityConfiguration.sub());
    }

    return trustedIdpEntityConfiguration.metadata().openidProvider();
  }
}

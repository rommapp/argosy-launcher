package com.nendo.argosy.data.metadata

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class IgdbCredentialVerifier @Inject constructor(
    private val tokens: TwitchTokenSource
) {
    /**
     * Asks Twitch for a fresh client-credentials token. [IgdbCredentialResult.Invalid] means
     * Twitch refused the pair; a blank value is refused without a request.
     */
    suspend fun verify(clientId: String, secret: String): IgdbCredentialResult {
        val id = clientId.trim()
        val key = secret.trim()
        if (id.isEmpty() || key.isEmpty()) return IgdbCredentialResult.Invalid
        return when (tokens.token(IgdbCredentials(id, key), forceRefresh = true)) {
            is TwitchTokenResult.Token -> IgdbCredentialResult.Valid
            TwitchTokenResult.Rejected -> IgdbCredentialResult.Invalid
            TwitchTokenResult.NetworkError -> IgdbCredentialResult.NetworkError
        }
    }
}

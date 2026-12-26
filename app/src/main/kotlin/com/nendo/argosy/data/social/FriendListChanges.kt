package com.nendo.argosy.data.social

internal fun List<Friend>.reconciledWith(profile: UserProfileData): List<Friend> {
    val listed = firstOrNull { it.id == profile.user.id }
    return when {
        profile.relationship != UserProfileData.RELATIONSHIP_FRIEND ->
            if (listed?.isAccepted == true) withoutFriend(profile.user.id) else this
        listed != null && listed.isAccepted && listed.presence != null -> this
        else -> withoutFriend(profile.user.id) + profile.toFriend(listed)
    }
}

internal fun List<Friend>.withoutFriend(userId: String): List<Friend> =
    if (none { it.id == userId }) this else filterNot { it.id == userId }

internal fun List<Friend>.withNewFriend(user: SocialUser): List<Friend> =
    if (any { it.id == user.id && it.isAccepted }) this else withoutFriend(user.id) + user.toAcceptedFriend()

internal fun List<Friend>.withAvatar(userId: String, raster: String?, url: String?): List<Friend> =
    map { if (it.id == userId) it.copy(quayPassAvatar = raster, avatarUrl = url) else it }

internal fun List<Friend>.withPresence(update: PresenceUpdate, status: PresenceStatus): List<Friend> = map {
    if (it.id != update.userId) it else it.copy(presence = status, currentGame = update.game, deviceName = update.deviceName)
}

private fun SocialUser.toAcceptedFriend() = Friend(
    id = id,
    username = username,
    displayName = displayName,
    avatarColor = avatarColor,
    status = FriendshipStatus.ACCEPTED.value,
    avatarUrl = avatarUrl
)

private fun UserProfileData.toFriend(listed: Friend?): Friend = user.toAcceptedFriend().copy(
    presence = presence?.presenceStatus,
    currentGame = presence?.gameTitle?.takeIf { it.isNotEmpty() }?.let {
        PresenceGameInfo(title = it, igdbId = presence.gameIgdbId)
    },
    deviceName = presence?.deviceName,
    isFavorite = isFavorite,
    quayPassAvatar = listed?.quayPassAvatar
)

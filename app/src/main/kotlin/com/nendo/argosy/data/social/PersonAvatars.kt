package com.nendo.argosy.data.social

import com.nendo.argosy.data.preferences.SyncPreferences

data class PersonPicture(val pngBase64: String?, val url: String?)

/**
 * The avatars this device keeps current: the player's own drawing and every friend's picture.
 */
data class PersonAvatars(
    val ownId: String? = null,
    val ownName: String? = null,
    val ownColor: String? = null,
    val ownDoodle: String? = null,
    val friends: Map<String, PersonPicture> = emptyMap()
) {
    fun doodleOf(userId: String?): String? = ownDoodle.takeIf { userId != null && userId == ownId }

    /**
     * The picture of [userId], where [url] is the address a message about them carried. A friend's
     * own picture wins, since the message can be older than their last change.
     */
    fun pictureOf(userId: String?, url: String?): PersonPicture = when (userId) {
        null -> PersonPicture(null, url)
        ownId -> PersonPicture(null, null)
        else -> friends[userId] ?: PersonPicture(null, url)
    }

    companion object {
        fun of(prefs: SyncPreferences, friends: List<Friend>): PersonAvatars = PersonAvatars(
            ownId = prefs.socialUserId,
            ownName = prefs.socialDisplayName ?: prefs.socialUsername,
            ownColor = prefs.socialAvatarColor,
            ownDoodle = prefs.socialAvatarDoodle.takeIf { prefs.socialAvatarUseDoodle },
            friends = friends.filter { it.isAccepted }.associate { it.id to PersonPicture(it.quayPassAvatar, it.avatarUrl) }
        )
    }
}

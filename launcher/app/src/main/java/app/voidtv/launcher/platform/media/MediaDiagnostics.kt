package app.voidtv.launcher.platform.media

import android.media.MediaMetadata

/**
 * Privacy-safe, in-memory description of the last Spotify metadata VOID saw: only WHICH standard fields exist, the
 * artwork's kind/size and where the Aura colours came from. Never titles, artists, albums or URIs. Not logged,
 * not persisted; lost when the process ends. Shown in Settings › Aura › Music source (music edition).
 */
object MediaDiagnostics {
    enum class Colours { WAITING, ALBUM, GREY_ART, NO_ART, FAILED }

    @Volatile var fieldCount: Int = -1; private set
    @Volatile var fields: List<String> = emptyList(); private set
    /** e.g. "image 320×320", "link: content", "link: https (not loaded)", "none". */
    @Volatile var artwork: String = "—"; private set
    @Volatile var colours: Colours = Colours.WAITING; internal set

    private val KEYS = listOf(
        MediaMetadata.METADATA_KEY_TITLE to "title",
        MediaMetadata.METADATA_KEY_ARTIST to "artist",
        MediaMetadata.METADATA_KEY_ALBUM_ARTIST to "album artist",
        MediaMetadata.METADATA_KEY_ALBUM to "album",
        MediaMetadata.METADATA_KEY_DURATION to "duration",
        MediaMetadata.METADATA_KEY_ALBUM_ART to "album art",
        MediaMetadata.METADATA_KEY_ART to "art",
        MediaMetadata.METADATA_KEY_DISPLAY_ICON to "display icon",
        MediaMetadata.METADATA_KEY_ALBUM_ART_URI to "album art link",
        MediaMetadata.METADATA_KEY_ART_URI to "art link",
        MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI to "display icon link",
        MediaMetadata.METADATA_KEY_MEDIA_ID to "media id",
        MediaMetadata.METADATA_KEY_DISPLAY_TITLE to "display title",
        MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE to "display subtitle",
    )

    internal fun record(md: MediaMetadata?, artwork: String) {
        fieldCount = md?.size() ?: 0
        fields = if (md == null) emptyList() else KEYS.filter { md.containsKey(it.first) }.map { it.second }
        this.artwork = artwork
    }

    /** One short line for the Settings value column. */
    fun summary(): String = when (colours) {
        Colours.WAITING -> "art: $artwork"
        Colours.ALBUM -> "art: $artwork · album colours"
        Colours.GREY_ART -> "art: $artwork · art too grey"
        Colours.NO_ART -> "no artwork · grey"
        Colours.FAILED -> "art: $artwork · unreadable"
    }

    /** Longer text (field names only) for a toast. */
    fun details(): String =
        if (fieldCount < 0) "Nothing seen yet. Play Spotify, return to VOID, then open this page."
        else "Spotify sent $fieldCount fields. Standard ones present: ${fields.joinToString().ifEmpty { "none" }}. Artwork: $artwork."
}

package com.bugenzhao.mnga.model

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import com.bugenzhao.mnga.protos.datamodel.ForumId
import com.bugenzhao.mnga.util.Constants
import com.bugenzhao.mnga.util.URLs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Destinations a deep link can navigate to. */
sealed class NavigationIdentifier {
    data class TopicID(val tid: String, val fav: String?) : NavigationIdentifier()
    data class PostID(val pid: String) : NavigationIdentifier()
    data class ForumID(val id: ForumId) : NavigationIdentifier()
    data class UserID(val uid: String) : NavigationIdentifier()
    data class UserNameID(val name: String) : NavigationIdentifier()

    val isMNGAMockID: Boolean
        get() = when (this) {
            is TopicID -> tid.startsWith("mnga_")
            is PostID -> pid.startsWith("mnga_")
            is ForumID -> (if (id.hasFid()) id.fid else id.stid).startsWith("mnga_")
            is UserID -> uid.startsWith("mnga_")
            is UserNameID -> name.startsWith("mnga_")
        }

    /** The `mnga://` deep link; null for user names (not supported). */
    val mngaURL: String?
        get() = when (this) {
            is TopicID ->
                Constants.MNGA.topicBase + tid + (fav?.let { "?fav=$it" } ?: "")
            is PostID -> Constants.MNGA.postBase + pid
            is ForumID ->
                if (id.hasStid()) Constants.MNGA.forumSTBase + id.stid
                else Constants.MNGA.forumFBase + id.fid
            is UserID -> Constants.MNGA.userBase + uid
            is UserNameID -> null
        }

    /** The NGA web equivalent; null for mock ids. */
    val webpageURL: String?
        get() {
            if (isMNGAMockID) return null
            val base = URLs.base
            return when (this) {
                is TopicID -> base + "read.php?tid=" + tid + (fav?.let { "&fav=$it" } ?: "")
                is PostID -> base + "read.php?pid=" + pid
                is ForumID ->
                    if (id.hasStid()) base + "thread.php?stid=" + id.stid
                    else base + "thread.php?fid=" + id.fid
                is UserID -> base + "nuke.php?func=ucp&uid=" + uid
                is UserNameID -> base + "nuke.php?func=ucp&username=" + name
            }
        }

    companion object {
        /** Parse a `mnga://` or NGA web link; null when not navigable. */
        fun parse(url: Uri): NavigationIdentifier? {
            fun firstQuery(name: String): String? = runCatching { url.getQueryParameter(name) }.getOrNull()

            if (url.scheme == Constants.MNGA.scheme) {
                val path = url.path?.trimStart('/') ?: return null
                val full = url.toString()
                return when {
                    full.startsWith(Constants.MNGA.topicBase) ->
                        NavigationIdentifier.TopicID(path, firstQuery("fav"))
                    full.startsWith(Constants.MNGA.postBase) ->
                        NavigationIdentifier.PostID(path)
                    full.startsWith(Constants.MNGA.forumFBase) -> {
                        val fid = full.removePrefix(Constants.MNGA.forumFBase).substringBefore('?')
                        if (fid.isEmpty()) null
                        else NavigationIdentifier.ForumID(
                            ForumId.newBuilder().setFid(fid).build()
                        )
                    }
                    full.startsWith(Constants.MNGA.forumSTBase) -> {
                        val stid = full.removePrefix(Constants.MNGA.forumSTBase).substringBefore('?')
                        if (stid.isEmpty()) null
                        else NavigationIdentifier.ForumID(
                            ForumId.newBuilder().setStid(stid).build()
                        )
                    }
                    full.startsWith(Constants.MNGA.userBase) ->
                        NavigationIdentifier.UserID(path)
                    else -> null
                }
            }

            if (url.scheme?.lowercase() in listOf("http", "https") &&
                URLs.isLinkHost(url.host)
            ) {
                val tid = firstQuery("tid")?.trim()
                val pid = firstQuery("pid")?.trim()
                val stid = firstQuery("stid")?.trim()
                val fid = firstQuery("fid")?.trim()
                val uid = firstQuery("uid")?.trim()
                val username = firstQuery("username")?.trim()
                return when (url.path?.lowercase()?.trimEnd('/')) {
                    "/read.php" -> when {
                        !tid.isNullOrEmpty() -> NavigationIdentifier.TopicID(tid, firstQuery("fav"))
                        !pid.isNullOrEmpty() -> NavigationIdentifier.PostID(pid)
                        else -> null
                    }
                    "/thread.php" -> when {
                        !stid.isNullOrEmpty() -> NavigationIdentifier.ForumID(
                            ForumId.newBuilder().setStid(stid).build()
                        )
                        !fid.isNullOrEmpty() -> NavigationIdentifier.ForumID(
                            ForumId.newBuilder().setFid(fid).build()
                        )
                        else -> null
                    }
                    "/nuke.php" -> when {
                        !uid.isNullOrEmpty() -> NavigationIdentifier.UserID(uid)
                        !username.isNullOrEmpty() -> NavigationIdentifier.UserNameID(username)
                        else -> null
                    }
                    else -> null
                }
            }
            return null
        }
    }
}

/**
 * Deep-link navigation, ported from `Models/SchemesModel.swift`.
 */
class SchemesModel(
    private val scope: CoroutineScope,
    private val clipboard: ClipboardManager?,
) {

    private val _navID = MutableStateFlow<NavigationIdentifier?>(null)
    val navID: StateFlow<NavigationIdentifier?> = _navID

    private val _canTryNavigateToPasteboardURL = MutableStateFlow(false)
    val canTryNavigateToPasteboardURL: StateFlow<Boolean> = _canTryNavigateToPasteboardURL

    /** Refresh clipboard possibility on resume. */
    fun refreshPasteboardStatus() {
        _canTryNavigateToPasteboardURL.value = clipHasUrl(clipboard?.primaryClip)
    }

    /** The navigable deep link currently in the pasteboard, or null. */
    fun pasteboardLink(): String? {
        val clip = clipboard?.primaryClip?.getItemAt(0) ?: return null
        val text = clip.text?.toString()
        val uri = clip.uri ?: text?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return null
        return if (canNavigateTo(uri)) uri.toString() else null
    }

    private fun clipHasUrl(clip: android.content.ClipData?): Boolean {
        val item = clip?.getItemAt(0) ?: return false
        return item.uri != null || (item.text?.toString()?.startsWith("http") == true) ||
            (item.text?.toString()?.startsWith("mnga://") == true)
    }

    fun canNavigateTo(url: Uri): Boolean = NavigationIdentifier.parse(url) != null

    /**
     * Rewrites an NGA link whose origin differs from the configured backend
     * base to that backend base, keeping the clicked link's path, query and
     * fragment. Links already on the backend (or unrelated links) are left
     * untouched.
     */
    fun normalizeExternalLink(url: Uri): Uri {
        val scheme = url.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return url
        val path = url.path?.lowercase()?.trimEnd('/') ?: return url
        if (path !in NGA_LINK_PATHS) return url
        if (!URLs.isLinkHost(url.host)) return url
        val backend = runCatching { Uri.parse(URLs.base) }.getOrNull() ?: return url
        if (backend.scheme.isNullOrEmpty() || backend.encodedAuthority.isNullOrEmpty()) return url
        if (sameBackend(url, backend)) return url
        val basePath = backend.encodedPath?.trimEnd('/').orEmpty()
        val clickedPath = url.encodedPath.orEmpty()
        val joinedPath =
            if (basePath.isEmpty()) clickedPath else basePath + "/" + clickedPath.trimStart('/')
        return url.buildUpon()
            .scheme(backend.scheme)
            .encodedAuthority(backend.encodedAuthority)
            .encodedPath(joinedPath)
            .build()
    }

    private fun sameBackend(url: Uri, backend: Uri): Boolean {
        if (!url.scheme.equals(backend.scheme, ignoreCase = true)) return false
        if (!url.host.equals(backend.host, ignoreCase = true)) return false
        if (url.port != backend.port) return false
        val basePath = backend.encodedPath?.trimEnd('/').orEmpty()
        val path = url.encodedPath.orEmpty()
        return basePath.isEmpty() || path == basePath || path.startsWith("$basePath/")
    }

    fun navigateTo(url: Uri) {
        val normalized = normalizeExternalLink(url)
        val id = NavigationIdentifier.parse(normalized) ?: return
        ToastModel.showAuto(ToastModel.Message.OpenURL(normalized.toString()))
        present(id)
    }

    private fun present(id: NavigationIdentifier) {
        scope.launch {
            // Dismiss any current destination, then present fresh (mirrors the
            // iOS re-presentation hop; the delay also lets the toast settle).
            _navID.value = null
            delay(500)
            _navID.value = id
        }
    }

    fun navigateTo(identifier: NavigationIdentifier) {
        _navID.value = identifier
    }

    fun dismiss() {
        _navID.value = null
    }

    /** Navigate to the pasteboard link; true when a jump actually happened. */
    fun navigateToPasteboardURL(): Boolean {
        val clip = clipboard?.primaryClip?.getItemAt(0)
        val text = clip?.text?.toString()
        val uri = clip?.uri ?: text?.let { runCatching { Uri.parse(it) }.getOrNull() }
        if (uri == null) return false
        val id = NavigationIdentifier.parse(normalizeExternalLink(uri))
        if (id == null) {
            ToastModel.showAuto(
                ToastModel.Message.Error("Not a valid NGA or LumaGA link in the pasteboard.")
            )
            return false
        }
        // No "opening link" toast here: this path runs automatically on
        // resume, where a toast in the middle of the screen is noise.
        present(id)
        return true
    }

    companion object {
        private val NGA_LINK_PATHS = setOf("/read.php", "/thread.php", "/nuke.php")
    }
}

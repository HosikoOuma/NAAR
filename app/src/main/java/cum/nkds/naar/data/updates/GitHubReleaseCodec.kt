package cum.nkds.naar.data.updates

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URI

internal object GitHubReleaseCodec {
    fun read(json: String, repository: String, installedVersion: String, supportedAbis: List<String>): UpdateCheckResult {
        try {
            val root = JsonParser.parseString(json).asJsonObject
            if (root.get("draft")?.asBoolean == true || root.get("prerelease")?.asBoolean == true) {
                return UpdateCheckResult.NoPublicRelease
            }
            val tag = root.text("tag_name") ?: throw AppUpdateException(UpdateFailure.INVALID_RELEASE)
            val version = ReleaseVersion.parse(tag) ?: throw AppUpdateException(UpdateFailure.INVALID_RELEASE)
            val installed = ReleaseVersion.parse(installedVersion) ?: throw AppUpdateException(UpdateFailure.INVALID_RELEASE)
            if (version.isPrerelease) return UpdateCheckResult.NoPublicRelease
            if (version <= installed) return UpdateCheckResult.UpToDate

            val pageUrl = root.text("html_url")?.takeIf { isReleaseUrl(it, repository, "tag") }
                ?: throw AppUpdateException(UpdateFailure.INVALID_RELEASE)
            val assets = root.getAsJsonArray("assets")?.mapNotNull { element ->
                val asset = element.asJsonObject
                val name = asset.text("name") ?: return@mapNotNull null
                if (!name.endsWith(".apk", ignoreCase = true) || debugName.containsMatchIn(name)) return@mapNotNull null
                if (asset.text("state") != "uploaded") return@mapNotNull null
                val url = asset.text("browser_download_url")?.takeIf { isReleaseUrl(it, repository, "download") }
                    ?: return@mapNotNull null
                val size = asset.get("size")?.asLong?.takeIf { it > 0 } ?: return@mapNotNull null
                val digest = asset.text("digest")
                val sha256 = if (digest?.startsWith("sha256:") == true) {
                    digest.removePrefix("sha256:").takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }
                        ?: throw AppUpdateException(UpdateFailure.INVALID_RELEASE)
                } else null
                ReleaseApk(name, url, size, sha256)
            }.orEmpty()
            val apk = assets.mapNotNull { asset ->
                val abi = knownAbis.firstOrNull { (_, pattern) -> pattern.containsMatchIn(asset.name.lowercase()) }?.first
                val rank = if (abi == null) 0 else supportedAbis.indexOf(abi).takeIf { it >= 0 }?.plus(1)
                rank?.let { it to asset }
            }.sortedWith(compareBy<Pair<Int, ReleaseApk>> { it.first }.thenBy { it.second.name }).firstOrNull()?.second
            return UpdateCheckResult.Available(AppRelease(
                version = tag.trim().removePrefix("v").removePrefix("V"),
                title = root.text("name")?.takeIf(String::isNotBlank) ?: tag,
                notes = root.text("body").orEmpty().trim(),
                pageUrl = pageUrl,
                apk = apk,
            ))
        } catch (error: AppUpdateException) {
            throw error
        } catch (error: Exception) {
            throw AppUpdateException(UpdateFailure.INVALID_RELEASE, error)
        }
    }

    private val debugName = Regex("(?:^|[-_.])debug(?:[-_.]|$)", RegexOption.IGNORE_CASE)
    private val knownAbis = listOf(
        "arm64-v8a" to Regex("(?:^|[-_.])(?:arm64-v8a|arm64|aarch64)(?:[-_.]|$)"),
        "armeabi-v7a" to Regex("(?:^|[-_.])(?:armeabi-v7a|arm-v7a|armv7)(?:[-_.]|$)"),
        "x86_64" to Regex("(?:^|[-_.])(?:x86_64|x86-64|amd64)(?:[-_.]|$)"),
        "x86" to Regex("(?:^|[-_.])x86(?:[-_.]|$)"),
    )

    internal fun isReleaseUrl(value: String, repository: String, kind: String): Boolean = try {
        val uri = URI(value)
        uri.scheme == "https" && uri.host == "github.com" && uri.userInfo == null &&
            (uri.port == -1 || uri.port == 443) && uri.fragment == null &&
            uri.path.startsWith("/$repository/releases/$kind/")
    } catch (_: Exception) {
        false
    }

    private fun JsonObject.text(name: String): String? = get(name)?.takeUnless(JsonElement::isJsonNull)?.let {
        if (it.isJsonPrimitive && it.asJsonPrimitive.isString) it.asString else null
    }
}

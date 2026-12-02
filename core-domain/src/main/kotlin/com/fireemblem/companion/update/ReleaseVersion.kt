package com.fireemblem.companion.update

/**
 * Strict semantic version (`MAJOR.MINOR.PATCH` or `MAJOR.MINOR.PATCH.HOTFIX`) used for stable
 * release discovery and comparison.
 * Rejects mutable aliases (`latest`), prerelease suffixes (`-alpha`/`-rc`), and negative parts.
 */
data class ReleaseVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val hotfix: Int? = null,
) : Comparable<ReleaseVersion> {

    val versionName: String
        get() = if (hotfix != null) "$major.$minor.$patch.$hotfix" else "$major.$minor.$patch"

    val normalizedTag: String
        get() = "v$versionName"

    override fun compareTo(other: ReleaseVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.minorOrSelfCompare(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        return (hotfix ?: 0).compareTo(other.hotfix ?: 0)
    }

    private fun Int.minorOrSelfCompare(otherMinor: Int): Int = compareTo(otherMinor)

    companion object {
        private val SEMVER_REGEX = Regex("""^v?(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(?:\.(0|[1-9]\d*))?$""")

        fun parse(raw: String?): ReleaseVersion? {
            val cleaned = raw?.trim().orEmpty()
            if (cleaned.isEmpty() || cleaned.equals("latest", ignoreCase = true)) return null
            val match = SEMVER_REGEX.matchEntire(cleaned) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: return null
            val rawHotfix = match.groupValues[4]
            val hotfix = if (rawHotfix.isEmpty()) null else rawHotfix.toIntOrNull() ?: return null
            return ReleaseVersion(major = major, minor = minor, patch = patch, hotfix = hotfix)
        }
    }
}

package com.fireemblem.companion.update

/**
 * Strict semantic version (`MAJOR.MINOR.PATCH`) used for stable release discovery and comparison.
 * Rejects mutable aliases (`latest`), prerelease suffixes (`-alpha`/`-rc`), and negative parts.
 */
data class ReleaseVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<ReleaseVersion> {

    val versionName: String
        get() = "$major.$minor.$patch"

    val normalizedTag: String
        get() = "v$major.$minor.$patch"

    override fun compareTo(other: ReleaseVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.minorOrSelfCompare(other.minor)
        return patch.compareTo(other.patch)
    }

    private fun Int.minorOrSelfCompare(otherMinor: Int): Int = compareTo(otherMinor)

    companion object {
        private val SEMVER_REGEX = Regex("""^v?(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$""")

        fun parse(raw: String?): ReleaseVersion? {
            val cleaned = raw?.trim().orEmpty()
            if (cleaned.isEmpty() || cleaned.equals("latest", ignoreCase = true)) return null
            val match = SEMVER_REGEX.matchEntire(cleaned) ?: return null
            val major = match.groupValues[1].toIntOrNull() ?: return null
            val minor = match.groupValues[2].toIntOrNull() ?: return null
            val patch = match.groupValues[3].toIntOrNull() ?: return null
            return ReleaseVersion(major = major, minor = minor, patch = patch)
        }
    }
}

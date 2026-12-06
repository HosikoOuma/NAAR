package cum.nkds.naar.data.updates

/** Numeric release versions, with optional SemVer prerelease and build suffixes. */
internal class ReleaseVersion private constructor(
    private val numbers: List<Long>,
    private val prerelease: List<String>,
) : Comparable<ReleaseVersion> {
    val isPrerelease: Boolean get() = prerelease.isNotEmpty()

    override fun compareTo(other: ReleaseVersion): Int {
        repeat(maxOf(numbers.size, other.numbers.size)) { index ->
            val comparison = (numbers.getOrNull(index) ?: 0).compareTo(other.numbers.getOrNull(index) ?: 0)
            if (comparison != 0) return comparison
        }
        if (prerelease.isEmpty() && other.prerelease.isEmpty()) return 0
        if (prerelease.isEmpty()) return 1
        if (other.prerelease.isEmpty()) return -1
        repeat(minOf(prerelease.size, other.prerelease.size)) { index ->
            val left = prerelease[index]
            val right = other.prerelease[index]
            val leftNumeric = left.all(Char::isDigit)
            val rightNumeric = right.all(Char::isDigit)
            val comparison = when {
                leftNumeric && rightNumeric -> {
                    val a = left.trimStart('0').ifEmpty { "0" }
                    val b = right.trimStart('0').ifEmpty { "0" }
                    a.length.compareTo(b.length).takeIf { it != 0 } ?: a.compareTo(b)
                }
                leftNumeric -> -1
                rightNumeric -> 1
                else -> left.compareTo(right)
            }
            if (comparison != 0) return comparison
        }
        return prerelease.size.compareTo(other.prerelease.size)
    }

    companion object {
        private val pattern = Regex(
            "[vV]?([0-9]+(?:\\.[0-9]+)*)(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?",
        )

        fun parse(value: String): ReleaseVersion? {
            val match = pattern.matchEntire(value.trim()) ?: return null
            val numbers = match.groupValues[1].split('.').map { it.toLongOrNull() ?: return null }
            val prerelease = match.groupValues[2].takeIf(String::isNotEmpty)?.split('.').orEmpty()
            return ReleaseVersion(numbers, prerelease)
        }
    }
}

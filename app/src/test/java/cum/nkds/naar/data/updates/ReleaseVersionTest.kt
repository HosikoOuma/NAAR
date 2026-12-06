package cum.nkds.naar.data.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseVersionTest {
    @Test
    fun comparesNumbersAndTreatsMissingComponentsAsZero() {
        assertNewer("1.10", "1.9.9")
        assertNewer("2.0", "1.999")
        assertNewer("1.0.0.1", "1")
        assertEquals(0, version("v1.0").compareTo(version("1.0.0")))
        assertEquals(0, version(" V1.2.3+build.55 ").compareTo(version("1.2.3+build.1")))
    }

    @Test
    fun stableReleaseFollowsPrereleasesWithNumericSuffixOrdering() {
        val ordered = listOf("1.0-alpha", "1.0-alpha.1", "1.0-alpha.beta", "1.0-beta", "1.0-beta.2", "1.0-beta.11", "1.0-rc.1", "1.0")
        ordered.zipWithNext().forEach { (old, new) -> assertNewer(new, old) }
        assertNewer("1.0-rc.999999999999999999999999999999", "1.0-rc.99")
    }

    @Test
    fun rejectsUnknownTagsInsteadOfComparingThemAsText() {
        listOf("", "latest", "version1.2", "1..2", "1.2beta", "-1.0", "1.0-", "1.0+", "999999999999999999999999").forEach {
            assertNull(it, ReleaseVersion.parse(it))
        }
    }

    private fun assertNewer(new: String, old: String) = assertTrue("$new should follow $old", version(new) > version(old))
    private fun version(value: String) = requireNotNull(ReleaseVersion.parse(value))
}

package cum.nkds.naar.ui.browse

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaBrowseOptionsTest {
    @Test
    fun dateFiltersIncludeTheWholeLocalDayAcrossDaylightSavingChanges() {
        val zone = ZoneId.of("America/New_York")
        for ((date, hours) in listOf("2026-03-08" to 23, "2026-11-01" to 25)) {
            val day = LocalDate.parse(date)
            val bounds = checkNotNull(MediaBrowseOptions(date = day.toEpochDay()).dateBounds(zone))
            assertEquals(hours * 3_600_000L, bounds.last - bounds.first + 1)
            assertTrue(day.atTime(23, 59, 59).atZone(zone).toInstant().toEpochMilli() in bounds)
            assertFalse(day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() in bounds)
        }
    }

    @Test
    fun pickerDaysUseUtcAndFiltersUseTheDevicesLocalDate() {
        val day = LocalDate.of(2026, 6, 15).toEpochDay()
        assertEquals(day, pickerDay(pickerMillis(day)))
        val options = MediaBrowseOptions(date = day)
        val zone = ZoneId.of("Asia/Tokyo")
        val bounds = checkNotNull(options.dateBounds(zone))
        assertEquals(LocalDate.ofEpochDay(day).atStartOfDay(zone).toInstant().toEpochMilli(), bounds.first)
        assertEquals(86_400_000L, bounds.last - bounds.first + 1)
    }

    @Test
    fun savedOptionsRetainSortingAndFiltersAndResetKeepsTheOrder() {
        val options = MediaBrowseOptions(MediaSort.Name, true, MediaKind.Videos, 20_000)
        assertEquals(options, MediaBrowseOptions.decode(options.encode()))
        assertEquals(options, MediaBrowseOptions.decode("Name,true,Videos,20000,20010"))
        assertEquals(MediaBrowseOptions(MediaSort.Name, true), options.clearFilters())
        assertEquals(MediaBrowseOptions(), MediaBrowseOptions.decode(null))
        assertEquals(MediaSort.DateAdded, options.copy(sort = MediaSort.Count).forMedia().sort)
    }

    @Test
    fun recentMediaIsTheDefaultAndAnExplicitCaptureDateChoiceStillRestores() {
        assertEquals(MediaSort.DateAdded, MediaBrowseOptions().sort)
        assertEquals(MediaSort.DateAdded, MediaBrowseOptions.decode("unknown,false,All,").sort)
        assertEquals(MediaSort.Date, MediaBrowseOptions.decode("Date,false,All,").sort)
        val recent = MediaBrowseOptions(sort = MediaSort.DateAdded, reversed = true)
        assertEquals(recent, MediaBrowseOptions.decode(recent.encode()))
    }
}

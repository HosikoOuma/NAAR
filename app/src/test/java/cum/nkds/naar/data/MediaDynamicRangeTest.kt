package cum.nkds.naar.data

import android.media.MediaFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaDynamicRangeTest {
    @Test fun hdrIsDeterminedByTransferFunctionRatherThanWideColorPrimaries() {
        assertEquals(MediaDynamicRange.Hlg, videoDynamicRange(MediaFormat.COLOR_TRANSFER_HLG))
        assertEquals(MediaDynamicRange.Pq, videoDynamicRange(MediaFormat.COLOR_TRANSFER_ST2084))
        assertEquals(MediaDynamicRange.Sdr, videoDynamicRange(MediaFormat.COLOR_TRANSFER_SDR_VIDEO))
        assertNull(videoDynamicRange(null))
        assertNull(videoDynamicRange(-1))
    }
}

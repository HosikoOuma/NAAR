package cum.nkds.naar.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import cum.nkds.naar.R

private val Unbounded = FontFamily(
    (200..900 step 100).map { weight ->
        Font(
            resId = R.font.unbounded_variable,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

val NaarTypography = Typography(fontFamily = Unbounded)

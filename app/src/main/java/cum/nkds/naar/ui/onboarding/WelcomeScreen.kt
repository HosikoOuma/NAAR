package cum.nkds.naar.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import cum.nkds.naar.R
import cum.nkds.naar.ui.components.GalleryGlyph
import cum.nkds.naar.ui.glass.LiquidButton as Button
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.min

@Composable
internal fun WelcomeScreen(
    requestInProgress: Boolean,
    permissionDenied: Boolean,
    onRequestPermission: () -> Unit,
) {
    MaterialTheme(motionScheme = MotionScheme.expressive()) {
        WelcomeContent(requestInProgress, permissionDenied, onRequestPermission)
    }
}

@Composable
private fun WelcomeContent(
    requestInProgress: Boolean,
    permissionDenied: Boolean,
    onRequestPermission: () -> Unit,
) {
    val appName = stringResource(R.string.app_name)
    var introFinished by rememberSaveable { mutableStateOf(false) }
    val dock = remember { Animatable(if (introFinished) 1f else 0f) }
    val letters = remember(appName) { List(appName.drop(1).length) { Animatable(if (introFinished) 1f else 0f) } }
    val motion = MaterialTheme.motionScheme

    LaunchedEffect(Unit) {
        if (introFinished) return@LaunchedEffect
        // A timed animation also respects Android's animation scale, including disabled motion.
        Animatable(0f).animateTo(1f, tween(1_000, easing = LinearEasing))
        dock.animateTo(1f, motion.slowSpatialSpec())
        coroutineScope {
            letters.forEachIndexed { index, letter ->
                launch {
                    if (index > 0) Animatable(0f).animateTo(1f, tween(index * 80, easing = LinearEasing))
                    letter.animateTo(1f, motion.defaultSpatialSpec())
                }
            }
        }
        introFinished = true
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            val density = LocalDensity.current
            val textMeasurer = rememberTextMeasurer()
            val availableWidth = with(density) { maxWidth.toPx() }
            val baseBrandStyle = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.Black,
                letterSpacing = 0.sp,
            )
            val brandWidth = textMeasurer.measure(appName, baseBrandStyle).size.width
            val brandStyle = baseBrandStyle.copy(fontSize = baseBrandStyle.fontSize * min(1f, availableWidth / brandWidth))
            val brandHeight = with(density) { textMeasurer.measure(appName.take(1), brandStyle).size.height.toDp() }
            AnimatedVisibility(
                visible = introFinished,
                modifier = Modifier.fillMaxSize().padding(top = brandHeight + 36.dp),
                enter = fadeIn(motion.defaultEffectsSpec()) +
                    slideInVertically(motion.slowSpatialSpec()) { it / 8 } +
                    scaleIn(motion.slowSpatialSpec(), initialScale = 0.94f),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.welcome_title),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.widthIn(max = 480.dp).padding(top = 12.dp, bottom = 40.dp)
                            .semantics { heading() },
                    )
                    PermissionCard(
                        requestInProgress = requestInProgress,
                        permissionDenied = permissionDenied,
                        onRequestPermission = onRequestPermission,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp),
                    )
                }
            }
            WelcomeWordmark(
                appName = appName,
                dock = dock,
                letters = letters,
                style = brandStyle,
                availableWidth = availableWidth,
                availableHeight = with(density) { maxHeight.toPx() },
            )
        }
    }
}

@Composable
private fun WelcomeWordmark(
    appName: String,
    dock: Animatable<Float, *>,
    letters: List<Animatable<Float, *>>,
    style: TextStyle,
    availableWidth: Float,
    availableHeight: Float,
) {
    val textMeasurer = rememberTextMeasurer()
    val monogram = textMeasurer.measure(appName.take(1), style)
    val initialScale = min(
        availableWidth * 0.82f / monogram.size.width,
        availableHeight * 0.55f / monogram.size.height,
    ).coerceAtLeast(1f)
    val initialX = (availableWidth - monogram.size.width * initialScale) / 2f
    val initialY = (availableHeight - monogram.size.height * initialScale) / 2f

    Box(Modifier.fillMaxSize()) {
        letters.forEachIndexed { index, progress ->
            val prefixWidth = textMeasurer.measure(appName.take(index + 1), style).size.width
            Text(
                text = appName[index + 1].toString(),
                style = style,
                modifier = Modifier.clearAndSetSemantics {}.graphicsLayer {
                    translationX = prefixWidth * progress.value
                    alpha = progress.value.coerceIn(0f, 1f)
                },
            )
        }
        Text(
            text = appName.take(1),
            style = style,
            modifier = Modifier.zIndex(1f)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    val scale = lerp(initialScale, 1f, dock.value)
                    scaleX = scale
                    scaleY = scale
                    translationX = initialX * (1f - dock.value)
                    translationY = initialY * (1f - dock.value)
                }
                .clearAndSetSemantics { contentDescription = appName },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PermissionCard(
    requestInProgress: Boolean,
    permissionDenied: Boolean,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val iconRotation by animateFloatAsState(
        targetValue = if (requestInProgress) 20f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "Permission icon rotation",
    )
    Surface(
        modifier = modifier.widthIn(max = 480.dp).fillMaxWidth()
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Box(
                modifier = Modifier.size(88.dp).graphicsLayer { rotationZ = iconRotation }
                    .background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Cookie9Sided.toShape()),
                contentAlignment = Alignment.Center,
            ) {
                GalleryGlyph(MaterialTheme.colorScheme.onPrimaryContainer, Modifier.size(40.dp))
            }
            Text(
                text = stringResource(R.string.welcome_permission_message),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = stringResource(
                    if (permissionDenied) R.string.welcome_permission_denied
                    else R.string.welcome_permission_description,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onRequestPermission,
                enabled = !requestInProgress,
                modifier = Modifier.fillMaxWidth()
                    .heightIn(min = 64.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.welcome_grant_permission),
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 12.dp).size(20.dp),
                )
            }
        }
    }
}

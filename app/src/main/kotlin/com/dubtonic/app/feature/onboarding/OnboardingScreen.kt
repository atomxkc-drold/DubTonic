package com.dubtonic.app.feature.onboarding

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.dubtonic.app.ui.chrome.LocalDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.dubtonic.app.R
import com.dubtonic.app.data.local.LocalLibraryState
import com.dubtonic.app.ui.chrome.ChromeTextField
import com.dubtonic.app.ui.components.MatteFrostedCard
import com.dubtonic.app.ui.components.matteGrain
import com.dubtonic.app.ui.components.matteInk
import com.dubtonic.app.ui.components.mattePress
import com.dubtonic.app.ui.chrome.matteShadow
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.theme.MatteTokens
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The three real source types DubTonic can play from. */
private enum class MusicSource(
    val titleRes: Int,
    val subtitleRes: Int,
    val typeRes: Int,
) {
    SERVER(
        titleRes = R.string.onboarding_server,
        subtitleRes = R.string.onboarding_server_subtitle,
        typeRes = R.string.onboarding_server_type,
    ),
    YOUTUBE(
        titleRes = R.string.onboarding_youtube,
        subtitleRes = R.string.onboarding_youtube_subtitle,
        typeRes = R.string.onboarding_youtube_type,
    ),
    LOCAL(
        titleRes = R.string.onboarding_local,
        subtitleRes = R.string.onboarding_local_subtitle,
        typeRes = R.string.onboarding_local_type,
    ),
}

/**
 * First-run welcome. The mark is revealed top-down in the middle of the screen, shrinks into
 * the top-left of a brand header, then the three sources fade in. Choosing one lifts its mark
 * to the centre and the setup card unfolds underneath it.
 */
@Composable
fun OnboardingScreen(
    reducedMotion: Boolean = false,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val localState by viewModel.localState.collectAsStateWithLifecycle()
    val youtubeConnected by viewModel.youtubeConnected.collectAsStateWithLifecycle()
    val youtubeAccount by viewModel.youtubeAccount.collectAsStateWithLifecycle()
    val backdrop by viewModel.backdrop.collectAsStateWithLifecycle()

    val dark = LocalDarkTheme.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // The bundled cover is already on screen when no album was picked. A picked cover
    // reports success here so the credit line never names an image that failed to load.
    var backdropLoaded by remember(backdrop.url) { mutableStateOf(backdrop.url == null) }
    var backdropFailed by remember(backdrop.url) { mutableStateOf(false) }

    val reveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val morph = remember { Animatable(if (reducedMotion) 1f else 0f) }
    var sourcesVisible by remember { mutableStateOf(reducedMotion) }

    var selected by remember { mutableStateOf<MusicSource?>(null) }
    var overlaySource by remember { mutableStateOf<MusicSource?>(null) }
    var overlayVisible by remember { mutableStateOf(false) }
    var focusReady by remember { mutableStateOf(false) }
    var showCard by remember { mutableStateOf(false) }
    var origin by remember { mutableStateOf(Rect.Zero) }
    val focus = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        if (reducedMotion) return@LaunchedEffect
        delay(220)
        reveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1_250, easing = FastOutSlowInEasing),
        )
        delay(560)
        morph.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.62f,
                stiffness = Spring.StiffnessLow,
            ),
        )
        delay(240)
        sourcesVisible = true
    }

    fun openSource(source: MusicSource, bounds: Rect) {
        if (selected != null) return
        origin = bounds
        overlaySource = source
        overlayVisible = true
        selected = source
        focusReady = false
        showCard = false
        scope.launch {
            focus.snapTo(0f)
            if (reducedMotion) {
                focus.snapTo(1f)
                focusReady = true
                showCard = true
            } else {
                focus.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
                focusReady = true
                delay(90)
                showCard = true
            }
        }
    }

    fun closeSource() {
        if (selected == null && !overlayVisible) return
        showCard = false
        focusReady = false
        selected = null
        scope.launch {
            if (reducedMotion) {
                focus.snapTo(0f)
                overlayVisible = false
            } else {
                focus.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                )
                overlayVisible = false
            }
        }
    }

    BackHandler(enabled = selected != null) { closeSource() }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> if (uri != null) viewModel.addLocalFolder(uri) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        val topInset = insets.calculateTopPadding()
        val bottomInset = insets.calculateBottomPadding()
        val rootWidth = with(density) { maxWidth.toPx() }
        val rootHeight = with(density) { maxHeight.toPx() }
        val targetSize = 96.dp
        val targetSizePx = with(density) { targetSize.toPx() }
        val targetCenter = Offset(rootWidth / 2f, rootHeight * 0.26f)
        val contentStart = topInset + 112.dp
        val focusTop = with(density) { (targetCenter.y + targetSizePx / 2f).toDp() } + 16.dp
        val focusSpacer = (focusTop - contentStart).coerceAtLeast(0.dp)

        SplashBackdrop(
            backdrop = backdrop,
            dark = dark,
            onLoaded = { backdropLoaded = true },
            onFailed = { backdropFailed = true },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(
                    start = 22.dp,
                    end = 22.dp,
                    top = contentStart,
                    bottom = bottomInset + 28.dp,
                ),
        ) {
            AnimatedVisibility(
                visible = selected == null && sourcesVisible,
                enter = fadeIn(tween(450)) + slideInVertically(
                    initialOffsetY = { it / 5 },
                    animationSpec = tween(520, easing = FastOutSlowInEasing),
                ),
            ) {
                SourceTable(
                    visible = true,
                    dark = dark,
                    onSelect = ::openSource,
                )
            }

            if (selected != null && focusReady) {
                Spacer(Modifier.height(focusSpacer))
                FocusBody(
                    source = selected!!,
                    dark = dark,
                    state = state,
                    localState = localState,
                    youtubeConnected = youtubeConnected,
                    youtubeAccount = youtubeAccount,
                    showCard = showCard,
                    onServerUrl = viewModel::setServerUrl,
                    onUsername = viewModel::setUsername,
                    onPassword = viewModel::setPassword,
                    onConnectServer = viewModel::connectServer,
                    onYoutubeCookie = viewModel::setYoutubeCookie,
                    onConnectYoutube = viewModel::importYoutube,
                    onOpenYoutube = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/")),
                            )
                        }
                    },
                    onPickFolder = { folderPicker.launch(null) },
                    onFinish = viewModel::completeOnboarding,
                )
            }
        }

        BrandHeader(
            morph = morph.value,
            reveal = reveal.value,
            dark = dark,
            reducedMotion = reducedMotion,
        )

        if (overlayVisible && overlaySource != null) {
            val progress = focus.value
            val startCenter = if (origin == Rect.Zero) targetCenter else origin.center
            val startSize = if (origin == Rect.Zero) targetSizePx else origin.width
            val center = Offset(
                x = startCenter.x + (targetCenter.x - startCenter.x) * progress,
                y = startCenter.y + (targetCenter.y - startCenter.y) * progress,
            )
            val sizePx = startSize + (targetSizePx - startSize) * progress
            val sizeDp = with(density) { sizePx.toDp() }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (center.x - sizePx / 2f).roundToInt(),
                            y = (center.y - sizePx / 2f).roundToInt(),
                        )
                    }
                    .size(sizeDp),
            ) {
                SourceMark(source = overlaySource!!, size = sizeDp)
            }
        }

        AnimatedVisibility(
            visible = sourcesVisible,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = topInset + 4.dp, end = 8.dp),
        ) {
            TextButton(
                onClick = {
                    if (selected != null) closeSource() else viewModel.completeOnboarding()
                },
                modifier = if (dark) {
                    Modifier
                } else {
                    Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.88f))
                },
            ) {
                Text(
                    text = if (selected != null) {
                        stringResource(R.string.onboarding_back)
                    } else {
                        stringResource(R.string.onboarding_skip)
                    },
                    color = mutedInk(dark),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        val credit = when {
            backdrop.url == null -> backdrop
            backdropLoaded -> backdrop
            backdropFailed -> OnboardingBackdrop.Fallback
            else -> null
        }
        AnimatedVisibility(
            visible = sourcesVisible && selected == null && credit != null,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 22.dp, bottom = bottomInset + 12.dp),
            enter = fadeIn(tween(500)),
            exit = fadeOut(tween(200)),
        ) {
            if (credit != null) {
                BackdropCredit(backdrop = credit, dark = dark)
            }
        }
    }
}

@Composable
private fun SplashBackdrop(
    backdrop: OnboardingBackdrop,
    dark: Boolean,
    onLoaded: () -> Unit,
    onFailed: () -> Unit,
) {
    val context = LocalContext.current
    // A 512 px decode is all a blurred full-screen wash needs; it keeps the GPU blur
    // cheap and lets a server cover reuse the same image cache as the rest of the app.
    val request = remember(backdrop.url, context) {
        backdrop.url?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(512)
                .allowHardware(true)
                .build()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(if (dark) Color(0xFF07090B) else Color(0xFFF0F2F5)),
    ) {
        // The bundled cover is already blurred and sits underneath, so a remote cover
        // fades in over a finished image instead of over an empty black wall.
        Image(
            painter = painterResource(R.drawable.onboarding_backdrop),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { onLoaded() },
                onError = { onFailed() },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.16f
                        scaleY = 1.16f
                        alpha = if (dark) 0.88f else 1f
                    }
                    .blur(if (dark) 44.dp else 32.dp),
            )
        }

        // The dark scrim keeps the wordmark, the skip button and the album credit readable
        // on any cover. In light mode the backdrop stays unfiltered so no white wash hides
        // the art; text gets small white pills instead.
        if (dark) {
            val fallbackArt = backdrop.url == null
            val scrimTop = if (fallbackArt) 0.20f else 0.42f
            val scrimMid = if (fallbackArt) 0.40f else 0.50f
            val scrimBottom = 0.84f
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xFF07090B).copy(alpha = scrimTop),
                                Color(0xFF07090B).copy(alpha = scrimMid),
                                Color(0xFF07090B).copy(alpha = scrimBottom),
                            ),
                        ),
                    ),
            )
        }
        Box(Modifier.fillMaxSize().matteGrain(alpha = if (dark) 0.032f else 0.02f))
    }
}

@Composable
private fun BackdropCredit(
    backdrop: OnboardingBackdrop,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // The credit uses the same cover as the wall, decoded small for the 38 dp square.
    val thumbRequest = remember(backdrop.url, context) {
        backdrop.url?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(128)
                .allowHardware(true)
                .build()
        }
    }
    val title = backdrop.title.trim().ifBlank { backdrop.artist }
    val artist = if (title == backdrop.artist) "" else backdrop.artist.trim()
    val thumbShape = RoundedCornerShape(14.dp)
    val cardShape = RoundedCornerShape(26.dp)
    val primaryInk = if (dark) Color(0xFFF7F6F2) else Color(0xFF17191D)
    val secondaryInk = if (dark) Color.White.copy(alpha = 0.66f) else Color(0xFF4F555C)
    Row(
        modifier = modifier
            .widthIn(max = 280.dp)
            .clip(cardShape)
            .background(
                if (dark) {
                    Color(0xFF16181B).copy(alpha = 0.62f)
                } else {
                    Color.White.copy(alpha = 0.82f)
                },
            )
            .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (thumbRequest != null) {
            AsyncImage(
                model = thumbRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                error = painterResource(R.drawable.onboarding_credit_art),
                modifier = Modifier
                    .size(60.dp)
                    .clip(thumbShape),
            )
        } else {
            Image(
                painter = painterResource(R.drawable.onboarding_credit_art),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(60.dp)
                    .clip(thumbShape),
            )
        }
        Column(
            modifier = Modifier.widthIn(max = 190.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = stringResource(R.string.onboarding_background_album_label),
                color = secondaryInk,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.2.sp,
                maxLines = 1,
            )
            Text(
                text = title,
                color = primaryInk,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (artist.isNotBlank()) {
                Text(
                    text = artist,
                    color = secondaryInk,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BrandHeader(
    morph: Float,
    reveal: Float,
    dark: Boolean,
    reducedMotion: Boolean,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
        val iconSize = 152.dp + (56.dp - 152.dp) * morph
        val startX = (maxWidth - iconSize) / 2f
        val startY = (maxHeight - iconSize) / 2f - 18.dp
        val endX = 20.dp
        val endY = topInset + 16.dp
        val x = startX + (endX - startX) * morph
        val y = startY + (endY - startY) * morph

        Box(Modifier.offset(x = x, y = y).size(iconSize)) {
            AppMark(size = iconSize, reveal = reveal)
        }

        val titleProgress = ((morph - 0.62f) / 0.38f).coerceIn(0f, 1f)
        if (titleProgress > 0f) {
            Column(
                modifier = Modifier
                    .offset(x = x + iconSize + 14.dp, y = y + (iconSize - 58.dp) / 2f)
                    .widthIn(max = maxWidth - (x + iconSize + 20.dp))
                    .graphicsLayer {
                        alpha = titleProgress
                        scaleX = 0.72f + 0.28f * titleProgress
                        scaleY = 0.72f + 0.28f * titleProgress
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .then(
                        if (dark) {
                            Modifier
                        } else {
                            Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.88f))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        },
                    ),
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = Color(0xFFF2C14E))) { append("Dub") }
                        withStyle(SpanStyle(color = if (dark) Color(0xFFF5F3EC) else Color(0xFF17191D))) {
                            append("Tonic")
                        }
                    },
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.6).sp,
                    maxLines = 1,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = stringResource(R.string.onboarding_tagline),
                    color = mutedInk(dark),
                    fontSize = 13.sp,
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AppMark(size: Dp, reveal: Float) {
    // The launcher artwork itself, edge to edge. No tile, no rim, no shadow:
    // the icon already carries its black field and feathered corners.
    Image(
        painter = painterResource(R.drawable.ic_launcher_brand),
        contentDescription = stringResource(R.string.onboarding_cd_app_logo),
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(size)
            .graphicsLayer { alpha = reveal.coerceIn(0f, 1f) }
            .drawWithContent {
                clipRect(
                    right = this.size.width,
                    bottom = this.size.height * reveal.coerceIn(0f, 1f),
                ) {
                    this@drawWithContent.drawContent()
                }
            },
    )
}

@Composable
private fun SourceTable(
    visible: Boolean,
    dark: Boolean,
    onSelect: (MusicSource, Rect) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.onboarding_source_column),
                color = mutedInk(dark),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp,
                modifier = Modifier.legibleOnCover(dark, horizontal = 9.dp, vertical = 3.dp),
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = stringResource(R.string.onboarding_type_column),
                color = mutedInk(dark),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp,
                modifier = Modifier.legibleOnCover(dark, horizontal = 9.dp, vertical = 3.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        MusicSource.entries.forEachIndexed { index, source ->
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(
                    animationSpec = tween(400, delayMillis = index * 90),
                ) + slideInVertically(
                    initialOffsetY = { it / 3 },
                    animationSpec = tween(
                        durationMillis = 520,
                        delayMillis = index * 90,
                        easing = FastOutSlowInEasing,
                    ),
                ),
            ) {
                SourceRow(source = source, dark = dark, onSelect = onSelect)
            }
            if (index != MusicSource.entries.lastIndex) {
                Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.onboarding_sources_note),
            color = mutedInk(dark),
            fontSize = 12.sp,
            letterSpacing = 0.2.sp,
            modifier = Modifier
                .padding(horizontal = 5.dp)
                .legibleOnCover(dark),
        )
    }
}

@Composable
private fun SourceRow(
    source: MusicSource,
    dark: Boolean,
    onSelect: (MusicSource, Rect) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var iconBounds by remember { mutableStateOf(Rect.Zero) }
    val ink = matteInk(dark)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(74.dp)
            .mattePress(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(22.dp))
            .background(
                if (dark) {
                    ink.copy(alpha = 0.048f)
                } else {
                    Color.White.copy(alpha = 0.88f)
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = { onSelect(source, iconBounds) },
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(46.dp)
                .onGloballyPositioned { iconBounds = it.boundsInRoot() },
        ) {
            SourceMark(source = source, size = 46.dp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(source.titleRes),
                color = ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(source.subtitleRes),
                color = mutedInk(dark),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(source.typeRes),
            color = mutedInk(dark),
            fontSize = 8.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.8.sp,
            maxLines = 1,
        )
        Spacer(Modifier.width(5.dp))
        Chevron(color = mutedInk(dark).copy(alpha = 0.7f))
    }
}

@Composable
private fun Chevron(color: Color) {
    Canvas(Modifier.size(7.dp)) {
        val stroke = size.minDimension * 0.16f
        drawLine(
            color = color,
            start = Offset(size.width * 0.18f, size.height * 0.12f),
            end = Offset(size.width * 0.78f, size.height * 0.5f),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.78f, size.height * 0.5f),
            end = Offset(size.width * 0.18f, size.height * 0.88f),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
    }
}

@Composable
private fun SourceMark(source: MusicSource, size: Dp) {
    val shape = RoundedCornerShape(size * 0.32f)
    when (source) {
        MusicSource.SERVER -> Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(MatteTokens.SubsonicAmberTop, MatteTokens.SubsonicAmberBottom),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = PlayerIcons.Server,
                contentDescription = null,
                tint = Color(0xFF1A1406),
                modifier = Modifier.size(size * 0.54f),
            )
        }

        MusicSource.YOUTUBE -> Image(
            painter = painterResource(R.drawable.logo_youtube_music),
            contentDescription = null,
            modifier = Modifier.size(size),
            contentScale = ContentScale.Fit,
        )

        MusicSource.LOCAL -> Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(MatteTokens.LocalBlueTop, MatteTokens.LocalBlueBottom),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = PlayerIcons.Smartphone,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(size * 0.50f),
            )
        }
    }
}

@Composable
private fun FocusBody(
    source: MusicSource,
    dark: Boolean,
    state: OnboardingUiState,
    localState: LocalLibraryState,
    youtubeConnected: Boolean,
    youtubeAccount: String?,
    showCard: Boolean,
    onServerUrl: (String) -> Unit,
    onUsername: (String) -> Unit,
    onPassword: (String) -> Unit,
    onConnectServer: () -> Unit,
    onYoutubeCookie: (String) -> Unit,
    onConnectYoutube: () -> Unit,
    onOpenYoutube: () -> Unit,
    onPickFolder: () -> Unit,
    onFinish: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(source.titleRes),
            color = matteInk(dark),
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.legibleOnCover(dark, horizontal = 14.dp, vertical = 6.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = when (source) {
                MusicSource.SERVER -> stringResource(R.string.onboarding_server_focus_subtitle)
                MusicSource.YOUTUBE -> stringResource(R.string.onboarding_youtube_subtitle)
                MusicSource.LOCAL -> stringResource(R.string.onboarding_local_subtitle)
            },
            color = mutedInk(dark),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.legibleOnCover(dark, horizontal = 11.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(18.dp))
        AnimatedVisibility(
            visible = showCard,
            enter = expandVertically(
                expandFrom = Alignment.Top,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ) + fadeIn(tween(260)) + scaleIn(
                initialScale = 0.97f,
                transformOrigin = TransformOrigin(0.5f, 0f),
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
        ) {
            MatteFrostedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MatteTokens.CardLarge,
                dark = dark,
            ) {
                Column(Modifier.padding(18.dp)) {
                    when (source) {
                        MusicSource.SERVER -> ServerCard(
                            state = state,
                            dark = dark,
                            onServerUrl = onServerUrl,
                            onUsername = onUsername,
                            onPassword = onPassword,
                            onConnect = onConnectServer,
                            onFinish = onFinish,
                        )

                        MusicSource.YOUTUBE -> YoutubeCard(
                            state = state,
                            dark = dark,
                            connected = youtubeConnected,
                            account = youtubeAccount,
                            onCookie = onYoutubeCookie,
                            onConnect = onConnectYoutube,
                            onOpen = onOpenYoutube,
                            onFinish = onFinish,
                        )

                        MusicSource.LOCAL -> LocalCard(
                            state = localState,
                            dark = dark,
                            onPickFolder = onPickFolder,
                            onFinish = onFinish,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerCard(
    state: OnboardingUiState,
    dark: Boolean,
    onServerUrl: (String) -> Unit,
    onUsername: (String) -> Unit,
    onPassword: (String) -> Unit,
    onConnect: () -> Unit,
    onFinish: () -> Unit,
) {
    Text(
        text = stringResource(R.string.onboarding_connect_server),
        color = matteInk(dark),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.onboarding_server_body),
        color = mutedInk(dark),
        style = MaterialTheme.typography.bodySmall,
    )
    Spacer(Modifier.height(16.dp))
    ChromeTextField(
        value = state.serverUrl,
        onValueChange = onServerUrl,
        modifier = Modifier.fillMaxWidth(),
        label = stringResource(R.string.onboarding_server_url),
        placeholder = stringResource(R.string.onboarding_server_url_hint),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Next,
        ),
    )
    Spacer(Modifier.height(10.dp))
    ChromeTextField(
        value = state.username,
        onValueChange = onUsername,
        modifier = Modifier.fillMaxWidth(),
        label = stringResource(R.string.onboarding_username),
        placeholder = stringResource(R.string.onboarding_username),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
    )
    Spacer(Modifier.height(10.dp))
    ChromeTextField(
        value = state.password,
        onValueChange = onPassword,
        modifier = Modifier.fillMaxWidth(),
        label = stringResource(R.string.onboarding_password),
        placeholder = stringResource(R.string.onboarding_password),
        password = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        onImeAction = onConnect,
    )
    Spacer(Modifier.height(16.dp))
    ActionPill(
        title = if (state.serverBusy) {
            stringResource(R.string.onboarding_connecting)
        } else {
            stringResource(R.string.onboarding_connect)
        },
        onClick = onConnect,
        modifier = Modifier.fillMaxWidth(),
        colors = listOf(MatteTokens.SubsonicAmberTop, MatteTokens.SubsonicAmberBottom),
        shadow = MatteTokens.sourceShadow(MatteTokens.SubsonicAmberTop),
        contentColor = Color(0xFF1A1406),
        enabled = !state.serverBusy && !state.finishing,
        busy = state.serverBusy,
    )
    state.serverNotice?.let { notice ->
        Spacer(Modifier.height(10.dp))
        Text(
            text = notice,
            color = noticeColor(state.serverNoticeKind, dark),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    Spacer(Modifier.height(18.dp))
    Text(
        text = stringResource(R.string.onboarding_works_with),
        color = mutedInk(dark),
        fontSize = 9.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.2.sp,
    )
    Spacer(Modifier.height(8.dp))
    ServerBrands(dark = dark)
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.onboarding_works_with_note),
        color = mutedInk(dark).copy(alpha = 0.74f),
        fontSize = 11.sp,
    )
    if (state.serverConnected) {
        Spacer(Modifier.height(16.dp))
        ActionPill(
            title = stringResource(R.string.onboarding_start),
            onClick = onFinish,
            modifier = Modifier.fillMaxWidth(),
            colors = listOf(Color(0xFF1D8A63), Color(0xFF27A878)),
            shadow = Color(0xFF1D8A63).copy(alpha = 0.32f),
            contentColor = Color.White,
            enabled = !state.finishing,
        )
    }
}

@Composable
private fun YoutubeCard(
    state: OnboardingUiState,
    dark: Boolean,
    connected: Boolean,
    account: String?,
    onCookie: (String) -> Unit,
    onConnect: () -> Unit,
    onOpen: () -> Unit,
    onFinish: () -> Unit,
) {
    Text(
        text = stringResource(R.string.onboarding_youtube),
        color = matteInk(dark),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.onboarding_youtube_body),
        color = mutedInk(dark),
        style = MaterialTheme.typography.bodySmall,
    )
    if (connected) {
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(
                R.string.onboarding_signed_in_as,
                account ?: "YouTube Music",
            ),
            color = Color(0xFF2BAE7A),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(14.dp))
        ActionPill(
            title = stringResource(R.string.onboarding_start),
            onClick = onFinish,
            modifier = Modifier.fillMaxWidth(),
            colors = listOf(MatteTokens.YtMusicRedTop, MatteTokens.YtMusicRedBottom),
            shadow = MatteTokens.sourceShadow(MatteTokens.YtMusicRedTop),
            contentColor = Color.White,
            enabled = !state.finishing,
        )
    } else {
        Spacer(Modifier.height(14.dp))
        ChromeTextField(
            value = state.youtubeCookie,
            onValueChange = onCookie,
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(R.string.onboarding_youtube_cookie),
            placeholder = stringResource(R.string.onboarding_youtube_cookie_hint),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            onImeAction = onConnect,
        )
        Spacer(Modifier.height(12.dp))
        ActionPill(
            title = if (state.youtubeBusy) {
                stringResource(R.string.onboarding_youtube_checking)
            } else {
                stringResource(R.string.onboarding_youtube_connect)
            },
            onClick = onConnect,
            modifier = Modifier.fillMaxWidth(),
            colors = listOf(MatteTokens.YtMusicRedTop, MatteTokens.YtMusicRedBottom),
            shadow = MatteTokens.sourceShadow(MatteTokens.YtMusicRedTop),
            contentColor = Color.White,
            enabled = !state.youtubeBusy && state.youtubeCookie.isNotBlank(),
            busy = state.youtubeBusy,
        )
    }
    state.youtubeNotice?.let { notice ->
        Spacer(Modifier.height(10.dp))
        Text(
            text = notice,
            color = noticeColor(state.youtubeNoticeKind, dark),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    Spacer(Modifier.height(8.dp))
    TextButton(
        onClick = onOpen,
        colors = ButtonDefaults.textButtonColors(contentColor = mutedInk(dark)),
    ) {
        Text(
            text = stringResource(R.string.onboarding_youtube_open),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun LocalCard(
    state: LocalLibraryState,
    dark: Boolean,
    onPickFolder: () -> Unit,
    onFinish: () -> Unit,
) {
    Text(
        text = stringResource(R.string.onboarding_local),
        color = matteInk(dark),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.onboarding_local_body),
        color = mutedInk(dark),
        style = MaterialTheme.typography.bodySmall,
    )
    Spacer(Modifier.height(14.dp))
    val folder = state.folders.lastOrNull()
    if (folder != null) {
        Text(
            text = folder.name.ifBlank { stringResource(R.string.onboarding_music_folder) },
            color = matteInk(dark),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.scanning) {
                CircularProgressIndicator(
                    color = Color(0xFF4A7DFF),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = when {
                    state.scanning -> stringResource(R.string.onboarding_scanning)
                    state.total > 0 -> stringResource(R.string.onboarding_tracks_found, state.total)
                    else -> stringResource(R.string.onboarding_no_tracks)
                },
                color = mutedInk(dark),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.height(14.dp))
    }
    ActionPill(
        title = if (folder == null) {
            stringResource(R.string.onboarding_choose_folder)
        } else {
            stringResource(R.string.onboarding_choose_another_folder)
        },
        onClick = onPickFolder,
        modifier = Modifier.fillMaxWidth(),
        colors = listOf(MatteTokens.LocalBlueTop, MatteTokens.LocalBlueBottom),
        shadow = MatteTokens.sourceShadow(MatteTokens.LocalBlueTop),
        contentColor = Color.White,
    )
    if (folder != null) {
        Spacer(Modifier.height(10.dp))
        ActionPill(
            title = stringResource(R.string.onboarding_continue),
            onClick = onFinish,
            modifier = Modifier.fillMaxWidth(),
            colors = listOf(Color(0xFF1D8A63), Color(0xFF27A878)),
            shadow = Color(0xFF1D8A63).copy(alpha = 0.32f),
            contentColor = Color.White,
            enabled = !state.scanning,
        )
    }
}

private data class ServerBrand(
    val name: String,
    val logo: Int,
    val logoOnLight: Int = logo,
)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ServerBrands(dark: Boolean) {
    val brands = listOf(
        ServerBrand("Navidrome", R.drawable.logo_navidrome),
        ServerBrand("Airsonic", R.drawable.logo_airsonic),
        ServerBrand("Gonic", R.drawable.logo_gonic),
        ServerBrand("Ampache", R.drawable.logo_ampache),
        // Lyrion's brand mark is a pale lime waveform: keep it pale on the dark panel,
        // and use the ink variant so it stays visible on the light one.
        ServerBrand(
            name = "LMS",
            logo = R.drawable.logo_lyrion,
            logoOnLight = R.drawable.logo_lyrion_ink,
        ),
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        brands.forEach { brand ->
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(matteInk(dark).copy(alpha = 0.065f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(if (dark) brand.logo else brand.logoOnLight),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = brand.name,
                    color = matteInk(dark).copy(alpha = 0.86f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ActionPill(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: List<Color>,
    shadow: Color,
    contentColor: Color,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .height(52.dp)
            .mattePress(interaction)
            .matteShadow(MatteTokens.PillShape, 10.dp, color = shadow)
            .clip(MatteTokens.PillShape)
            .background(Brush.verticalGradient(colors))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(
                color = contentColor.copy(alpha = 0.9f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = title,
            color = contentColor.copy(alpha = if (enabled) 1f else 0.55f),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun mutedInk(dark: Boolean): Color =
    if (dark) Color.White.copy(alpha = 0.62f) else Color(0xFF4F555C)

/**
 * In light mode the cover stays visible with no white wash, so text sitting directly on it
 * gets a matte white capsule. Dark mode keeps its own scrim and needs no per-text pill.
 */
private fun Modifier.legibleOnCover(
    dark: Boolean,
    horizontal: Dp = 11.dp,
    vertical: Dp = 5.dp,
): Modifier = if (dark) {
    this
} else {
    this
        .clip(CircleShape)
        .background(Color.White.copy(alpha = 0.88f))
        .padding(horizontal = horizontal, vertical = vertical)
}

@Composable
private fun noticeColor(kind: OnboardingNotice, dark: Boolean): Color = when (kind) {
    OnboardingNotice.SUCCESS -> if (dark) Color(0xFF63D6A6) else Color(0xFF167A53)
    OnboardingNotice.ERROR -> if (dark) Color(0xFFFF9A86) else Color(0xFFB13A2B)
    OnboardingNotice.INFO -> mutedInk(dark)
    OnboardingNotice.NONE -> mutedInk(dark)
}

package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.model.CastMember
import com.example.model.MediaItem
import com.example.model.MediaReview
import com.example.model.MediaType
import com.example.model.WatchHistoryEntry
import com.example.model.WatchLink
import com.example.model.WatchStatus
import com.example.ui.DetailUiState
import com.example.ui.UiState
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.IframeStreamDialog
import com.example.ui.components.InlineIframeStreamCard
import com.example.ui.components.RatingBreakdownCard
import com.example.ui.components.TrailerPlayerDialog
import com.example.ui.components.openExternalUrl
import com.example.ui.theme.MatchEmerald
import com.example.ui.theme.StarGold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaDetailScreen(
    detailState: DetailUiState,
    existingWatchEntry: WatchHistoryEntry?,
    onBack: () -> Unit,
    onSaveWatchStatus: (MediaItem, WatchStatus, Int) -> Unit,
    onRemoveWatchEntry: (String, String) -> Unit,
    onSubmitReview: (MediaItem, Int, String, String, Boolean, () -> Unit) -> Unit,
    onDeleteReview: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showTrailerDialog by remember { mutableStateOf(false) }
    var showIframeDialog by remember { mutableStateOf(false) }
    var showReviewDialog by remember { mutableStateOf(false) }

    val media = detailState.media
    val reviews = (detailState.reviewsState as? UiState.Success)?.data.orEmpty()
    val myReview = reviews.firstOrNull()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (detailState.isLoading && media == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (media == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = detailState.errorMessage ?: "Title unavailable.",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onBack) { Text("Go Back") }
            }
        } else {
            val isWatched = existingWatchEntry?.parsedStatus() == WatchStatus.WATCHED
            val isWatchlist = existingWatchEntry?.parsedStatus() == WatchStatus.WATCHLIST

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 36.dp),
            ) {
                // Full-bleed Hero Header with Poster & Metadata
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(media.backdropUrl ?: media.posterUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = media.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.45f),
                                            MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                                            MaterialTheme.colorScheme.background,
                                        )
                                    )
                                ),
                        )

                        // Back Button
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .statusBarsPadding()
                                .padding(14.dp),
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("detail_back_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                    tint = Color.White,
                                )
                            }
                        }

                        // Poster + Title Block
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(108.dp)
                                    .height(158.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!media.posterUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(media.posterUrl)
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = media.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (media.type == MediaType.MOVIE) Icons.Filled.Movie else Icons.Filled.Tv,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        text = media.type.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = media.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val metaParts = buildList {
                                    if (media.releaseYear.isNotBlank()) add(media.releaseYear)
                                    if (media.language.isNotBlank()) add(media.language)
                                    media.runtimeMinutes?.let { add("${it}m") }
                                    media.contentRating?.takeIf { !it.equals(media.language, ignoreCase = true) }?.let { add(it) }
                                    media.directorOrNetwork?.let { add(it) }
                                }
                                if (metaParts.isNotEmpty()) {
                                    Text(
                                        text = metaParts.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                // Genres & Primary Action Buttons
                item {
                    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                        if (media.genres.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                media.genres.forEach { genre ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Text(
                                            text = genre,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        // Primary Action Button: Stream Free (Iframe) if available, otherwise Official Trailer
                        if (!media.iframeEmbedUrl.isNullOrBlank()) {
                            Button(
                                onClick = { showIframeDialog = true },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiary,
                                    contentColor = MaterialTheme.colorScheme.onTertiary,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("detail_stream_iframe_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Stream Free in App (Iframe)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { showTrailerDialog = true },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("detail_trailer_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = "Watch Official Trailer / YouTube")
                            }
                        } else {
                            Button(
                                onClick = { showTrailerDialog = true },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("detail_trailer_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (!media.officialTrailerStreamUrl.isNullOrBlank()) {
                                        "Play Official Trailer"
                                    } else {
                                        "Watch Official Trailer"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Watched & Watchlist Controls (syncs to Firestore & drives Recommendations!)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (isWatched) {
                                        onRemoveWatchEntry(media.id, media.title)
                                    } else {
                                        onSaveWatchStatus(
                                            media,
                                            WatchStatus.WATCHED,
                                            existingWatchEntry?.userRating?.toInt() ?: 0,
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (isWatched) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("mark_watched_button"),
                            ) {
                                Icon(
                                    imageVector = if (isWatched) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = if (isWatched) "Watched" else "Mark Watched")
                            }

                            OutlinedButton(
                                onClick = {
                                    if (isWatchlist) {
                                        onRemoveWatchEntry(media.id, media.title)
                                    } else {
                                        onSaveWatchStatus(
                                            media,
                                            WatchStatus.WATCHLIST,
                                            existingWatchEntry?.userRating?.toInt() ?: 0,
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("watchlist_button"),
                            ) {
                                Icon(
                                    imageVector = if (isWatchlist) Icons.Filled.BookmarkAdded else Icons.Filled.BookmarkAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = if (isWatchlist) "In Watchlist" else "Watchlist")
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }

                // Embedded Free Iframe Stream Player Section
                val embedUrl = media.iframeEmbedUrl
                if (!embedUrl.isNullOrBlank()) {
                    item {
                        val freeDlUrl = media.officialWatchLinks
                            .firstOrNull { it.isFree && it.isDirectDownload }?.url
                            ?: media.officialWatchLinks.firstOrNull { it.isFree }?.url
                        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                            EditorialSectionHeader(
                                title = "In-App Free Stream Player",
                                subtitle = "Watch directly via sandboxed HTTPS iframe or download free",
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            InlineIframeStreamCard(
                                title = media.title,
                                embedUrl = embedUrl,
                                freeDownloadUrl = freeDlUrl,
                                sourceLabel = media.freeSourceBadge ?: "Free Stream · Verified Source",
                                onExpandDialog = { showIframeDialog = true },
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }

                // Official & Free Watch / Download Links Section
                if (media.officialWatchLinks.isNotEmpty()) {
                    item {
                        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                            EditorialSectionHeader(
                                title = "Free & Official Watch / Download",
                                subtitle = "Verified legal streaming & free archival download links",
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                media.officialWatchLinks.forEachIndexed { idx, link ->
                                    OfficialWatchLinkCard(
                                        link = link,
                                        onClick = { openExternalUrl(context, link.url) },
                                        testTagName = "official_watch_link_$idx",
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }

                // Storyline Section
                item {
                    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                        EditorialSectionHeader(title = "Storyline")
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = media.storyline,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }

                // Cast & Crew Section
                item {
                    EditorialSectionHeader(
                        title = "Cast & Credits",
                        subtitle = if (detailState.isCastLoading) "Fetching cast portraits..." else null,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    when {
                        detailState.isCastLoading && media.cast.isEmpty() -> {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Loading cast information...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        media.cast.isEmpty() -> {
                            Text(
                                text = "Cast details are not listed for this release yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                        }

                        else -> {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(media.cast, key = { "${it.name}_${it.role}" }) { member ->
                                    CastMemberCard(member = member)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(26.dp))
                }

                // User Reviews & Rating Breakdown Section
                item {
                    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                        EditorialSectionHeader(
                            title = "User Reviews & Ratings",
                            subtitle = "Community score breakdown",
                            actionLabel = if (myReview != null) {
                                stringResource(R.string.action_edit_review)
                            } else {
                                stringResource(R.string.action_write_review)
                            },
                            onActionClick = { showReviewDialog = true },
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        RatingBreakdownCard(breakdown = detailState.ratingBreakdown)

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = { showReviewDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("write_review_button"),
                        ) {
                            Icon(
                                imageVector = if (myReview != null) Icons.Filled.Edit else Icons.Filled.RateReview,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (myReview != null) {
                                    stringResource(R.string.action_edit_review)
                                } else {
                                    stringResource(R.string.action_write_review)
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }

                when (val rState = detailState.reviewsState) {
                    is UiState.Loading -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    is UiState.Error -> {
                        item {
                            Text(
                                text = rState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 20.dp),
                            )
                        }
                    }

                    is UiState.Success -> {
                        if (rState.data.isEmpty()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp),
                                ) {
                                    Text(
                                        text = "Be the first to review ${media.title} and start the rating breakdown.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp),
                                    )
                                }
                            }
                        } else {
                            items(rState.data, key = { it.id }) { review ->
                                CommunityReviewCard(
                                    review = review,
                                    isOwnReview = true,
                                    onDelete = { onDeleteReview(review.id) },
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTrailerDialog && media != null) {
        TrailerPlayerDialog(
            title = media.title,
            streamUrl = media.officialTrailerStreamUrl,
            youtubeUrl = media.officialTrailerYoutubeUrl,
            onDismiss = { showTrailerDialog = false },
        )
    }

    if (showIframeDialog && media != null && !media.iframeEmbedUrl.isNullOrBlank()) {
        val freeDlUrl = media.officialWatchLinks
            .firstOrNull { it.isFree && it.isDirectDownload }?.url
            ?: media.officialWatchLinks.firstOrNull { it.isFree }?.url
        IframeStreamDialog(
            title = media.title,
            embedUrl = media.iframeEmbedUrl,
            freeDownloadUrl = freeDlUrl,
            sourceLabel = media.freeSourceBadge ?: "Free Stream · Verified Source",
            onDismiss = { showIframeDialog = false },
        )
    }

    if (showReviewDialog && media != null) {
        ReviewComposerDialog(
            mediaTitle = media.title,
            existingReview = myReview,
            isSubmitting = detailState.isSubmittingReview,
            onDismiss = { showReviewDialog = false },
            onSubmit = { rating, headline, body, spoilers ->
                onSubmitReview(media, rating, headline, body, spoilers) {
                    showReviewDialog = false
                }
            },
        )
    }
}

@Composable
private fun OfficialWatchLinkCard(
    link: WatchLink,
    onClick: () -> Unit,
    testTagName: String,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTagName),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (link.isFree) MatchEmerald.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (link.supportsDownload || link.isDirectDownload) Icons.Filled.Download else Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = if (link.isFree) MatchEmerald else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = link.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (link.isFree) {
                        Surface(
                            color = MatchEmerald.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = if (link.isDirectDownload) "FREE DL" else "FREE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MatchEmerald,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = when {
                        link.isFree && link.isDirectDownload -> "${link.provider} · Free Stream / Direct Download"
                        link.isFree -> "${link.provider} · Free Legal Source"
                        link.supportsDownload -> "${link.provider} · Official Stream / Download"
                        else -> "${link.provider} · Official Guide"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Open ${link.provider}",
                tint = if (link.isFree) MatchEmerald else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun CastMemberCard(member: CastMember) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.width(96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (!member.photoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(member.photoUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = member.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                val initials = member.name.split(" ")
                    .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                    .take(2)
                    .joinToString("")
                Text(
                    text = initials.ifBlank { "?" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = member.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = member.role,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CommunityReviewCard(
    review: MediaReview,
    isOwnReview: Boolean,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var revealSpoiler by remember(review.id) { mutableStateOf(false) }
    val displayDate = remember(review.updatedAtMillis, review.createdAtMillis) {
        val epoch = review.updatedAtMillis.takeIf { it > 0L }
            ?: review.createdAtMillis.takeIf { it > 0L }
            ?: System.currentTimeMillis()
        SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(epoch))
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = review.authorName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = displayDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for (i in 1..5) {
                        Icon(
                            imageVector = if (i <= review.rating.toInt()) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = null,
                            tint = StarGold,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    if (isOwnReview) {
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete your review",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = review.headline,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))

            if (review.containsSpoilers && !revealSpoiler) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { revealSpoiler = true },
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Contains Spoilers · Tap to reveal review",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            } else {
                Text(
                    text = review.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ReviewComposerDialog(
    mediaTitle: String,
    existingReview: MediaReview?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (rating: Int, headline: String, body: String, containsSpoilers: Boolean) -> Unit,
) {
    var rating by remember(existingReview) { mutableIntStateOf(existingReview?.rating?.toInt() ?: 5) }
    var headline by remember(existingReview) { mutableStateOf(existingReview?.headline.orEmpty()) }
    var body by remember(existingReview) { mutableStateOf(existingReview?.body.orEmpty()) }
    var containsSpoilers by remember(existingReview) { mutableStateOf(existingReview?.containsSpoilers ?: false) }

    val canSubmit = headline.trim().isNotEmpty() && body.trim().isNotEmpty() && !isSubmitting

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = if (existingReview != null) "Edit Review" else "Write a Review",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = mediaTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Your Rating ($rating / 5)",
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (star in 1..5) {
                        IconButton(
                            onClick = { rating = star },
                            modifier = Modifier.testTag("review_star_$star"),
                        ) {
                            Icon(
                                imageVector = if (star <= rating) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                contentDescription = "$star stars",
                                tint = StarGold,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = headline,
                    onValueChange = { if (it.length <= 120) headline = it },
                    label = { Text("Headline") },
                    placeholder = { Text("e.g., Unforgettable visual storytelling") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("review_headline_input"),
                )

                OutlinedTextField(
                    value = body,
                    onValueChange = { if (it.length <= 1500) body = it },
                    label = { Text("Your Review") },
                    placeholder = { Text("Share what stood out about the story, cast, and direction...") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("review_body_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Contains plot spoilers",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = containsSpoilers,
                        onCheckedChange = { containsSpoilers = it },
                        modifier = Modifier.testTag("review_spoiler_switch"),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(rating, headline, body, containsSpoilers) },
                enabled = canSubmit,
                modifier = Modifier.testTag("submit_review_button"),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("Publish")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

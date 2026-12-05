package id.movio.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.movio.app.ui.theme.MovioColors
import id.movio.app.ui.theme.MovioMotion
import id.movio.app.ui.theme.MovioRadius
import id.movio.app.ui.theme.MovioSpacing

/**
 * Skeleton yang mengikuti tata letak asli tiap layar (bukan tumpukan kotak
 * generik): Beranda membawa blok hero + rel, Detail membawa backdrop 16:9,
 * Provider membawa kartu ringkasan + baris kartu. Kilau memakai token gerak
 * shimmer (1200ms) sebagai animasi alpha sederhana; reduced-motion sistem
 * mematikan kilau menjadi permukaan statis.
 */

@Composable
private fun shimmerAlpha(): Float {
    if (movioReducedMotion()) return 0.55f
    val transition = rememberInfiniteTransition(label = "skeletonShimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(MovioMotion.ShimmerMs),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    return alpha
}

@Composable
private fun SkeletonBlock(modifier: Modifier = Modifier, corner: Dp = MovioRadius.Poster) {
    val alpha = shimmerAlpha()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(MovioColors.SurfaceRaised.copy(alpha = alpha)),
    )
}

@Composable
private fun SkeletonLine(widthFraction: Float, height: Dp = 14.dp, modifier: Modifier = Modifier) {
    SkeletonBlock(
        modifier = modifier
            .fillMaxWidth(widthFraction)
            .height(height),
        corner = MovioRadius.Chip,
    )
}

/** Skeleton Beranda: blok hero 3:2, lalu dua rel (kepala rel + kartu 124dp). */
@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = MovioSpacing.ScreenPadding),
    ) {
        SkeletonBlock(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 2f),
            corner = MovioRadius.Card,
        )
        repeat(2) {
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
            SkeletonLine(widthFraction = 0.45f, height = 18.dp)
            Spacer(modifier = Modifier.height(MovioSpacing.Xs))
            SkeletonLine(widthFraction = 0.25f, height = 11.dp)
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            Row(horizontalArrangement = Arrangement.spacedBy(MovioSpacing.RailGap)) {
                repeat(3) {
                    Column(modifier = Modifier.width(124.dp)) {
                        PosterSkeleton(modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                        SkeletonLine(widthFraction = 0.9f, height = 12.dp)
                        Spacer(modifier = Modifier.height(MovioSpacing.Xs))
                        SkeletonLine(widthFraction = 0.6f, height = 11.dp)
                    }
                }
            }
        }
    }
}

/** Skeleton Detail: backdrop 16:9, judul/meta, tombol Putar, sinopsis, episode. */
@Composable
fun DetailSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize()) {
        SkeletonBlock(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
            corner = 0.dp,
        )
        Column(
            modifier = Modifier.padding(
                horizontal = MovioSpacing.ScreenPadding,
                vertical = MovioSpacing.Lg,
            ),
        ) {
            SkeletonLine(widthFraction = 0.75f, height = 26.dp)
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            SkeletonLine(widthFraction = 0.4f, height = 13.dp)
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
            SkeletonBlock(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                corner = MovioRadius.Button,
            )
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
            SkeletonLine(widthFraction = 1f, height = 13.dp)
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            SkeletonLine(widthFraction = 1f, height = 13.dp)
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            SkeletonLine(widthFraction = 0.55f, height = 13.dp)
            Spacer(modifier = Modifier.height(MovioSpacing.Xxl))
            SkeletonLine(widthFraction = 0.35f, height = 18.dp)
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
            repeat(3) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    SkeletonBlock(
                        modifier = Modifier
                            .width(96.dp)
                            .aspectRatio(16f / 9f),
                    )
                    Spacer(modifier = Modifier.width(MovioSpacing.Md))
                    Column(modifier = Modifier.weight(1f)) {
                        SkeletonLine(widthFraction = 0.3f, height = 11.dp)
                        Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                        SkeletonLine(widthFraction = 0.85f, height = 13.dp)
                    }
                }
                Spacer(modifier = Modifier.height(MovioSpacing.Md))
            }
        }
    }
}

/** Skeleton Koleksi: baris berbentuk baris daftar sebenarnya (poster 56x84 + dua garis teks). */
@Composable
fun CollectionSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = MovioSpacing.ScreenPadding),
    ) {
        repeat(4) {
            Row(modifier = Modifier.fillMaxWidth()) {
                SkeletonBlock(modifier = Modifier.size(width = 56.dp, height = 84.dp))
                Spacer(modifier = Modifier.width(MovioSpacing.Md))
                Column(modifier = Modifier.weight(1f)) {
                    Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                    SkeletonLine(widthFraction = 0.7f, height = 14.dp)
                    Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                    SkeletonLine(widthFraction = 0.45f, height = 11.dp)
                    Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                    SkeletonLine(widthFraction = 0.55f, height = 11.dp)
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
        }
    }
}

/** Skeleton Provider: kartu ringkasan di atas, lalu baris kartu per provider. */
@Composable
fun ProviderSkeleton(modifier: Modifier = Modifier, embedded: Boolean = false) {
    Column(
        modifier = if (embedded) {
            modifier.fillMaxWidth()
        } else {
            modifier
                .fillMaxSize()
                .padding(MovioSpacing.ScreenPadding)
        },
    ) {
        if (!embedded) {
            SkeletonLine(widthFraction = 0.5f, height = 28.dp)
            Spacer(modifier = Modifier.height(MovioSpacing.Sm))
            SkeletonLine(widthFraction = 0.7f, height = 13.dp)
            Spacer(modifier = Modifier.height(MovioSpacing.Lg))
        }
        SkeletonBlock(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
            corner = MovioRadius.Card,
        )
        Spacer(modifier = Modifier.height(MovioSpacing.Lg))
        repeat(3) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(MovioRadius.Card))
                    .background(MovioColors.Surface)
                    .padding(MovioSpacing.Lg),
            ) {
                SkeletonBlock(
                    modifier = Modifier.size(44.dp),
                    corner = MovioRadius.Chip,
                )
                Spacer(modifier = Modifier.width(MovioSpacing.Md))
                Column(modifier = Modifier.weight(1f)) {
                    SkeletonLine(widthFraction = 0.6f, height = 14.dp)
                    Spacer(modifier = Modifier.height(MovioSpacing.Sm))
                    SkeletonLine(widthFraction = 0.4f, height = 11.dp)
                }
            }
            Spacer(modifier = Modifier.height(MovioSpacing.Md))
        }
    }
}

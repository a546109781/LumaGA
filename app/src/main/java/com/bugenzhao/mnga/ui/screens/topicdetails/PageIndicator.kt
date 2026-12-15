package com.bugenzhao.mnga.ui.screens.topicdetails

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LastPage
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bugenzhao.mnga.util.L
import kotlin.math.abs
import kotlin.math.roundToInt

private val CapsuleHeight = 40.dp
private val EdgeButtonWidth = 36.dp
private val HintSlotWidth = 18.dp
private val EdgeButtonIconSize = 22.dp
private val HintIconSize = 18.dp
private const val CapsuleWidthFraction = 0.8f

/**
 * 胶囊背景进度条填充比例：当前页在总页数中的位置。
 * 与 fluxdo 的 TopicProgress 保持一致：(current - 1) / (total - 1)。
 */
internal fun pageProgressFraction(currentPage: Int, totalPages: Int): Float =
    if (totalPages > 1) {
        (currentPage - 1).toFloat() / (totalPages - 1).toFloat()
    } else {
        0f
    }

/** 页码胶囊宽度：屏幕宽度的 80%。 */
internal fun pageIndicatorWidthDp(screenWidthDp: Int): Int =
    (screenWidthDp * CapsuleWidthFraction).roundToInt()

/**
 * 帖子详情页底部的页码胶囊。
 *
 * - 形态：`[首页图标] [可滑动页码] [末页图标]`，宽度为屏幕宽度的 80%；中间窗口固定
 *   3 个页码宽，当前页始终居中；左右还有更多页时各显示一个方向箭头图标提示。
 * - 中间页码条可横向滑动，吸附到居中的页码；松手停稳后直接跳到居中的那一页。
 * - 点击当前页码打开跳转弹窗（与右上角菜单的 TopicJumpSelector 同一个），
 *   点击其它页码直接跳转。
 * - 两侧图标快捷跳到首页/末页，已在首页（末页）时对应图标置灰禁用。
 * - 胶囊背景有阅读进度填充。
 */
@Composable
fun PageIndicatorOverlay(
    currentPage: Int,
    totalPages: Int,
    onJumpToPage: (Int) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        PageCapsule(
            currentPage = currentPage,
            totalPages = totalPages,
            onTap = onTap,
            onJumpToPage = onJumpToPage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 20.dp),
        )
    }
}

@Composable
private fun PageCapsule(
    currentPage: Int,
    totalPages: Int,
    onTap: () -> Unit,
    onJumpToPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val context = LocalContext.current
    val width = pageIndicatorWidthDp(screenWidthDp).dp
    val listState = rememberLazyListState()

    Surface(
        modifier = modifier.width(width).height(CapsuleHeight),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 4.dp,
    ) {
        Box {
            // 胶囊背景的进度条填充。
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(pageProgressFraction(currentPage, totalPages))
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    ),
            )
            Row(
                Modifier.fillMaxSize().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PageEdgeButton(
                    icon = Icons.Filled.FirstPage,
                    description = L.str(context, "First Page"),
                    enabled = currentPage > 1,
                    onClick = { onJumpToPage(1) },
                )
                PageNumberWindow(
                    currentPage = currentPage,
                    totalPages = totalPages,
                    listState = listState,
                    onJumpToPage = onJumpToPage,
                    onTapCurrent = onTap,
                    modifier = Modifier.weight(1f),
                )
                PageEdgeButton(
                    icon = Icons.AutoMirrored.Filled.LastPage,
                    description = L.str(context, "Last Page"),
                    enabled = currentPage < totalPages,
                    onClick = { onJumpToPage(totalPages) },
                )
            }
        }
    }
}

/**
 * 中间的可滑动页码窗口：固定显示 3 个页码宽度，当前页始终居中；
 * 左右两侧各有固定宽度的方向箭头提示槽位（还有更多页可滚向该方向时显示）。
 * 页码条滑动时吸附到居中的页码，松手停稳后直接跳转到该页。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PageNumberWindow(
    currentPage: Int,
    totalPages: Int,
    listState: LazyListState,
    onJumpToPage: (Int) -> Unit,
    onTapCurrent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentPageState = rememberUpdatedState(currentPage)
    val totalPagesState = rememberUpdatedState(totalPages)
    val jumpState = rememberUpdatedState(onJumpToPage)

    // 当前页变化时把当前页码滚到窗口中央。
    LaunchedEffect(currentPage, totalPages) {
        if (totalPages > 0) {
            listState.scrollToItem((currentPage - 1).coerceIn(0, totalPages - 1))
        }
    }
    // 滑动结束（吸附停稳）后，取离窗口中心最近的页码：不是当前页就直接跳转，
    // 是当前页但没完全居中就回正。
    LaunchedEffect(listState) {
        var wasScrolling = false
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) {
                wasScrolling = true
                return@collect
            }
            if (!wasScrolling) return@collect
            wasScrolling = false
            val info = listState.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
            val nearest = info.visibleItemsInfo.minByOrNull {
                abs(it.offset + it.size / 2f - center)
            } ?: return@collect
            val page = nearest.index + 1
            if (page != currentPageState.value) {
                if (page in 1..totalPagesState.value) jumpState.value(page)
            } else {
                val delta = nearest.offset + nearest.size / 2f - center
                if (abs(delta) > 2f) listState.scrollToItem(nearest.index)
            }
        }
    }
    val canScrollBack by remember { derivedStateOf { listState.canScrollBackward } }
    val canScrollForward by remember { derivedStateOf { listState.canScrollForward } }
    val snapFling = rememberSnapFlingBehavior(
        lazyListState = listState,
        snapPosition = SnapPosition.Center,
    )

    Row(modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
        HintSlot(icon = Icons.Filled.ChevronLeft, visible = canScrollBack)
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            val itemWidth = maxWidth / 3
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                contentPadding = PaddingValues(horizontal = itemWidth),
                flingBehavior = snapFling,
            ) {
                items(totalPages, key = { it }) { index ->
                    val page = index + 1
                    PageNumberItem(
                        page = page,
                        selected = page == currentPage,
                        onClick = {
                            if (page == currentPage) onTapCurrent() else onJumpToPage(page)
                        },
                        modifier = Modifier.width(itemWidth).fillMaxHeight(),
                    )
                }
            }
        }
        HintSlot(icon = Icons.Filled.ChevronRight, visible = canScrollForward)
    }
}

/** 页码窗口两侧的方向提示槽位：有更多页可滚向该方向时显示箭头图标，否则留空占位。 */
@Composable
private fun HintSlot(icon: ImageVector, visible: Boolean) {
    Box(
        Modifier.width(HintSlotWidth).fillMaxHeight(),
        contentAlignment = Alignment.Center,
    ) {
        if (visible) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(HintIconSize),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            )
        }
    }
}

/** 页码窗口中的单个页码：当前页用圆形高亮，点击当前页弹跳转弹窗、点击其它页直接跳转。 */
@Composable
private fun PageNumberItem(
    page: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$page",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                )
            }
        } else {
            Text(
                text = "$page",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** 胶囊两侧的首页/末页图标按钮；已在首页（末页）时对应图标置灰且不可点。 */
@Composable
private fun PageEdgeButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(EdgeButtonWidth)
            .fillMaxHeight()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(EdgeButtonIconSize),
            tint = if (enabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
            },
        )
    }
}

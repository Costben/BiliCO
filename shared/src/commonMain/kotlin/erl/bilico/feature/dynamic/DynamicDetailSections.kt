package erl.bilico.feature.dynamic

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import erl.bilico.data.model.Comment
import erl.bilico.data.model.CommentSort
import erl.bilico.data.model.DynamicImage
import erl.bilico.data.model.DynamicItemUi
import erl.bilico.data.model.DynamicVideoCard
import erl.bilico.data.util.Formatters
import erl.bilico.di.AppContainer
import erl.bilico.feature.comment.BiliCommentItem
import erl.bilico.feature.comment.CommentSortTabRow
import erl.bilico.feature.comment.CommentUiState
import erl.bilico.feature.comment.CommentViewModel
import erl.bilico.feature.comment.ReplyThreadController
import erl.bilico.platform.PlatformContext
import erl.bilico.platform.showToast
import erl.bilico.ui.LocalImageOriginRowKey
import erl.bilico.ui.NavState
import erl.bilico.ui.Route
import erl.bilico.ui.RowScrollState
import erl.bilico.ui.components.EmptyState
import erl.bilico.ui.components.ErrorState
import io.github.suqi8.coui.kmp.basic.Card
import io.github.suqi8.coui.kmp.basic.CircularProgressIndicator
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.theme.COUITheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun DynamicDetailPostCard(
    item: DynamicItemUi,
    cleanId: String,
    currentMid: Long,
    container: AppContainer,
    nav: NavState,
    context: PlatformContext,
    scope: CoroutineScope,
    rowScrollState: RowScrollState,
    onOpenImage: (List<DynamicImage>, Int) -> Unit,
    onWatchLater: (DynamicVideoCard) -> Unit,
    onUpdateItem: (DynamicItemUi) -> Unit,
) {
    CompositionLocalProvider(LocalImageOriginRowKey provides "dynamic-card") {
        DynamicCard(
            item = item,
            isDetail = true,
            onOpenUser = { mid -> nav.push(Route.Space(mid)) },
            onOpenVideo = { bvid, origin -> nav.push(Route.Video(bvid), origin) },
            onOpenImage = onOpenImage,
            onOpenDynamic = { target, origin ->
                val artId = target.article?.articleId ?: 0L
                val targetDynId = target.dynamicId.ifBlank { target.article?.dynamicId.orEmpty() }
                val video = target.video
                when {
                    artId > 0L -> nav.push(Route.Article(artId, target.title.ifBlank { target.authorName }))
                    targetDynId.isNotBlank() && targetDynId != cleanId ->
                        nav.push(Route.Opus(targetDynId, target.title.ifBlank { target.authorName }), origin)
                    video != null -> nav.push(Route.Video(video.bvid), origin)
                }
            },
            onWatchLater = onWatchLater,
            onOpenLive = { roomId -> nav.push(Route.LiveRoom(roomId)) },
            currentMid = currentMid,
            onDelete = { target ->
                scope.launch {
                    container.dynamic.deleteDynamic(target.dynamicId)
                        .onSuccess {
                            showToast(context, "已删除动态")
                            nav.pop()
                        }
                        .onFailure { err ->
                            showToast(context, err.message ?: "删除动态失败")
                        }
                }
            },
            onLike = { target ->
                val next = !target.liked
                onUpdateItem(
                    target.copy(
                        liked = next,
                        likeCount = (target.likeCount + if (next) 1 else -1).coerceAtLeast(0),
                    ),
                )
                scope.launch {
                    container.dynamic.thumbDynamic(target.dynamicId, next)
                        .onFailure { err ->
                            onUpdateItem(target)
                            showToast(context, err.message ?: "点赞失败")
                        }
                }
            },
            rowScrollState = rowScrollState,
            rowKey = "dynamic-card",
        )
    }
}

internal fun LazyListScope.dynamicDetailCommentItems(
    currentItem: DynamicItemUi,
    hasCommentArea: Boolean,
    commentViewModel: CommentViewModel?,
    commentState: CommentUiState?,
    enterSettled: Boolean,
    renderedComments: List<Comment>,
    commentAlpha: () -> Float,
    container: AppContainer,
    nav: NavState,
    replyThread: ReplyThreadController,
    currentMid: Long,
    onReply: (Comment) -> Unit,
    onOpenImage: (List<DynamicImage>, Int) -> Unit,
    headerTopPadding: Boolean,
) {
    if (!hasCommentArea) return
    item(key = "comment-header") {
        val totalComments = maxOf(commentState?.total ?: 0, currentItem.commentCount)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = if (headerTopPadding) 14.dp else 4.dp,
                    bottom = 2.dp,
                    start = 4.dp,
                    end = 4.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "评论 ${Formatters.formatStat(totalComments.toLong())}",
                style = COUITheme.textStyles.body1,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            CommentSortTabRow(
                sort = commentState?.sort ?: CommentSort.Hot,
                onSelectSort = { commentViewModel?.selectSort(it) },
            )
        }
    }

    when {
        commentViewModel == null || commentState == null || !enterSettled ||
            (commentState.isLoading && renderedComments.isEmpty()) ->
            items(
                count = 4,
                key = { "comment-skeleton-$it" },
                contentType = { "comment-skeleton" },
            ) { index ->
                CommentSkeletonCard(wideBody = index % 2 == 0)
            }

        renderedComments.isEmpty() -> item(key = "comment-empty") {
            if (commentState.error != null) {
                ErrorState(
                    commentState.error.orEmpty(),
                    onRetry = commentViewModel::refresh,
                )
            } else {
                EmptyState("还没有评论")
            }
        }

        else -> {
            items(
                items = renderedComments,
                key = { it.id },
                contentType = { "dynamic-comment" },
            ) { comment ->
                CompositionLocalProvider(LocalImageOriginRowKey provides comment.id) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .graphicsLayer { alpha = commentAlpha() },
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        onClick = { replyThread.open(comment) },
                    ) {
                        BiliCommentItem(
                            comment = comment,
                            onLike = {
                                if (!container.session.isLoggedIn()) {
                                    commentViewModel.showMessage("请先登录")
                                } else {
                                    commentViewModel.toggleLike(comment)
                                }
                            },
                            onDislike = {
                                if (!container.session.isLoggedIn()) {
                                    commentViewModel.showMessage("请先登录")
                                } else {
                                    commentViewModel.toggleDislike(comment)
                                }
                            },
                            onReply = {
                                if (!container.session.isLoggedIn()) {
                                    commentViewModel.showMessage("请先登录")
                                } else {
                                    onReply(comment)
                                }
                            },
                            onOpenReplies = { replyThread.open(it) },
                            onOpenUser = { mid -> nav.push(Route.Space(mid)) },
                            onOpenImage = onOpenImage,
                            currentMid = currentMid,
                            onDelete = { commentViewModel.deleteComment(comment) },
                            onClick = { replyThread.open(comment) },
                        )
                    }
                }
            }
            when {
                commentState.isLoadingMore -> item(key = "comment-more") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            size = 18.dp,
                        )
                    }
                }

                commentState.isEnd -> item(key = "comment-end") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .graphicsLayer { alpha = commentAlpha() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "没有更多评论了",
                            style = COUITheme.textStyles.footnote2,
                            color = COUITheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentSkeletonCard(wideBody: Boolean) {
    val blockColor = COUITheme.colorScheme.surfaceContainerHigh
    val subtleColor = COUITheme.colorScheme.surfaceContainer
    val barShape = RoundedCornerShape(6.dp)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(blockColor),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(92.dp).height(13.dp).clip(barShape).background(blockColor))
                    Box(Modifier.width(42.dp).height(11.dp).clip(barShape).background(subtleColor))
                }
                Box(Modifier.fillMaxWidth(0.94f).height(13.dp).clip(barShape).background(blockColor))
                Box(
                    Modifier
                        .fillMaxWidth(if (wideBody) 0.72f else 0.56f)
                        .height(13.dp)
                        .clip(barShape)
                        .background(blockColor),
                )
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Box(Modifier.width(36.dp).height(10.dp).clip(barShape).background(subtleColor))
                    Box(Modifier.width(36.dp).height(10.dp).clip(barShape).background(subtleColor))
                }
            }
        }
    }
}

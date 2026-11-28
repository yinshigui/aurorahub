package com.aurorahub.app.ui.feature.video

import com.aurorahub.app.core.data.ResultState
import com.aurorahub.app.core.data.VideosRepository
import com.aurorahub.app.core.data.model.MediaHistoryItem
import com.aurorahub.app.core.data.model.VideoInfo
import com.aurorahub.app.core.data.userMessage
import com.aurorahub.app.core.source.SourceManager
import com.aurorahub.app.core.store.LocalStore
import com.aurorahub.app.ui.feature.common.PresentationViewModel
import com.aurorahub.app.ui.feature.common.UiState
import com.aurorahub.app.ui.feature.common.dataOrNull
import com.aurorahub.app.ui.feature.common.failureUiState
import com.aurorahub.app.ui.feature.common.favoriteItem
import com.aurorahub.app.ui.feature.common.isFavorite
import com.aurorahub.app.ui.feature.common.toUiState
import com.aurorahub.app.ui.navigation.Routes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 视频列表 ViewModel（M3/R07）。
 *
 * R08：分类 chip 的选择状态由 ViewModel 持有，切换分类时调用
 * repo.exploreResult(sourceId, groupIndex) 重新抓取；错误态继续走 M2 的 ErrorBox。
 */
class VideoListViewModel(
    private val repo: VideosRepository,
    private val sources: SourceManager,
    parentScope: CoroutineScope? = null,
) : PresentationViewModel(parentScope) {

    private val allSources = sources.enabledSources().filter { it.video != null }

    private val _sourceIndex = MutableStateFlow(0)
    val sourceIndex: StateFlow<Int> = _sourceIndex.asStateFlow()

    private val _groupIndex = MutableStateFlow(0)
    val groupIndex: StateFlow<Int> = _groupIndex.asStateFlow()

    val sourceNames: List<String> = allSources.map { it.name }

    private val _groupNames = MutableStateFlow<List<String>>(emptyList())
    val groupNames: StateFlow<List<String>> = _groupNames.asStateFlow()

    init {
        scope.launch {
            _sourceIndex.map { index ->
                allSources.getOrNull(index)?.video?.explores?.map { it.name }.orEmpty()
            }.collect { _groupNames.value = it }
        }
    }

    private val _state = MutableStateFlow<UiState<List<VideoInfo>>>(UiState.Loading)
    val state: StateFlow<UiState<List<VideoInfo>>> = _state.asStateFlow()

    private var loadJob: Job? = null

    fun selectSource(index: Int) {
        if (index !in allSources.indices) return
        _sourceIndex.value = index
        _groupIndex.value = 0
        load()
    }

    private fun groupCount(): Int = allSources.getOrNull(_sourceIndex.value)?.video?.explores?.size ?: 0

    fun selectGroup(index: Int) {
        if (index < 0 || index >= groupCount()) return
        _groupIndex.value = index
        load()
    }

    fun load() {
        val source = allSources.getOrNull(_sourceIndex.value)
        if (source == null) {
            _state.value = UiState.Error("暂无可用的视频内容源")
            return
        }
        loadJob?.cancel()
        loadJob = scope.launch {
            _state.value = UiState.Loading
            _state.value = repo.exploreResult(source.id, _groupIndex.value).toUiState()
        }
    }

    fun reload() = load()

    private var initialized = false

    fun ensureLoaded() {
        if (initialized) return
        initialized = true
        load()
    }
}

/** 视频详情页的聚合数据：片源 + 相关推荐。 */
data class VideoDetailUi(
    val video: VideoInfo,
    val related: List<VideoInfo>,
    val relatedFallback: Boolean = false,
    val relatedMessage: String = "",
)

/** 视频详情/播放页 ViewModel：播放器状态仍保留在 Composable，业务编排迁移到此处。 */
class VideoDetailViewModel(
    private val repo: VideosRepository,
    private val store: LocalStore,
    parentScope: CoroutineScope? = null,
) : PresentationViewModel(parentScope) {

    private val _state = MutableStateFlow<UiState<VideoDetailUi>>(UiState.Loading)
    val state: StateFlow<UiState<VideoDetailUi>> = _state.asStateFlow()

    private val _target = MutableStateFlow(Pair("", ""))
    private val _favorite = MutableStateFlow(false)
    val favorite: StateFlow<Boolean> = _favorite.asStateFlow()

    init {
        scope.launch {
            combine(store.favorites, _target) { list, target ->
                isFavorite(list, MediaHistoryItem.Kind.VIDEO, target.first, target.second)
            }.collect { _favorite.value = it }
        }
    }

    fun load(sourceId: String, videoId: String) {
        _target.value = Pair(sourceId, videoId)
        _state.value = UiState.Loading
        scope.launch {
            val detail = repo.detailResult(sourceId, videoId)
            val video = detail.dataOrNull()
            if (video == null) {
                _state.value = detail.failureUiState()
                return@launch
            }
            val relatedResult: ResultState<List<VideoInfo>> = repo.exploreResult(sourceId, 0)
            val related = relatedResult.dataOrNull().orEmpty().filterNot { it.id == video.id }
            _state.value = UiState.Success(
                VideoDetailUi(
                    video = video,
                    related = related,
                    relatedFallback = relatedResult.isFallback,
                    relatedMessage = relatedResult.userMessage(),
                ),
                isFallback = detail.isFallback,
                message = detail.userMessage(),
            )
            store.addHistory(
                favoriteItem(
                    MediaHistoryItem.Kind.VIDEO, sourceId, video.id, video.name, video.cover,
                    Routes.videoDetail(sourceId, video.id),
                ),
            )
        }
    }

    fun toggleFavorite() {
        val detail = _state.value.dataOrNull() ?: return
        store.toggleFavorite(
            favoriteItem(
                MediaHistoryItem.Kind.VIDEO,
                detail.video.sourceId,
                detail.video.id,
                detail.video.name,
                detail.video.cover,
                Routes.videoDetail(detail.video.sourceId, detail.video.id),
            ),
        )
    }

    fun reload(sourceId: String, videoId: String) = load(sourceId, videoId)

    private var loadedKey: String? = null

    fun ensureLoaded(sourceId: String, videoId: String) {
        val key = "$sourceId:$videoId"
        if (loadedKey == key) return
        loadedKey = key
        load(sourceId, videoId)
    }
}

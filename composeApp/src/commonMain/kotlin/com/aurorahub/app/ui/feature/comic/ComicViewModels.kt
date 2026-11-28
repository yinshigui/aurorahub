package com.aurorahub.app.ui.feature.comic

import com.aurorahub.app.core.data.ComicsRepository
import com.aurorahub.app.core.data.model.ComicChapter
import com.aurorahub.app.core.data.model.ComicInfo
import com.aurorahub.app.core.data.model.MediaHistoryItem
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

/** 漫画列表 ViewModel：分类、来源、搜索与结果状态统一由 ViewModel 持有。 */
class ComicStoreViewModel(
    private val repo: ComicsRepository,
    private val sources: SourceManager,
    parentScope: CoroutineScope? = null,
) : PresentationViewModel(parentScope) {

    private val allSources = sources.enabledSources().filter { it.comic != null }

    private val _sourceIndex = MutableStateFlow(0)
    val sourceIndex: StateFlow<Int> = _sourceIndex.asStateFlow()

    private val _groupIndex = MutableStateFlow(0)
    val groupIndex: StateFlow<Int> = _groupIndex.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val sourceNames: List<String> = allSources.map { it.name }

    private val _groupNames = MutableStateFlow<List<String>>(emptyList())
    val groupNames: StateFlow<List<String>> = _groupNames.asStateFlow()

    init {
        scope.launch {
            _sourceIndex.map { index ->
                allSources.getOrNull(index)?.comic?.explores?.map { it.name }.orEmpty()
            }.collect { _groupNames.value = it }
        }
    }

    private val _state = MutableStateFlow<UiState<List<ComicInfo>>>(UiState.Loading)
    val state: StateFlow<UiState<List<ComicInfo>>> = _state.asStateFlow()

    private var loadJob: Job? = null

    fun setQuery(value: String) {
        _query.value = value
    }

    fun selectSource(index: Int) {
        if (index !in allSources.indices) return
        _sourceIndex.value = index
        _groupIndex.value = 0
        load()
    }

    private fun groupCount(): Int = allSources.getOrNull(_sourceIndex.value)?.comic?.explores?.size ?: 0

    fun selectGroup(index: Int) {
        if (index < 0 || index >= groupCount()) return
        _groupIndex.value = index
        load()
    }

    fun load() {
        val source = allSources.getOrNull(_sourceIndex.value)
        if (source == null) {
            _state.value = UiState.Error("暂无可用的漫画内容源")
            return
        }
        loadJob?.cancel()
        loadJob = scope.launch {
            _state.value = UiState.Loading
            _state.value = repo.exploreResult(source.id, _groupIndex.value).toUiState()
        }
    }

    fun search() {
        val key = _query.value.trim()
        if (key.isBlank()) {
            load()
            return
        }
        val source = allSources.getOrNull(_sourceIndex.value) ?: run {
            _state.value = UiState.Error("暂无可用的漫画内容源")
            return
        }
        loadJob?.cancel()
        loadJob = scope.launch {
            _state.value = UiState.Loading
            _state.value = repo.searchResult(source.id, key).toUiState()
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

/** 漫画详情聚合数据。 */
data class ComicDetailUi(
    val comic: ComicInfo,
    val chapters: List<ComicChapter>,
    val chaptersFallback: Boolean = false,
    val chaptersMessage: String = "",
)

/** 漫画详情 ViewModel：详情/章节编排、历史与收藏。 */
class ComicDetailViewModel(
    private val repo: ComicsRepository,
    private val store: LocalStore,
    parentScope: CoroutineScope? = null,
) : PresentationViewModel(parentScope) {

    private val _state = MutableStateFlow<UiState<ComicDetailUi>>(UiState.Loading)
    val state: StateFlow<UiState<ComicDetailUi>> = _state.asStateFlow()

    private val _target = MutableStateFlow(Pair("", ""))
    private val _favorite = MutableStateFlow(false)
    val favorite: StateFlow<Boolean> = _favorite.asStateFlow()

    init {
        scope.launch {
            combine(store.favorites, _target) { list, target ->
                isFavorite(list, MediaHistoryItem.Kind.COMIC, target.first, target.second)
            }.collect { _favorite.value = it }
        }
    }

    fun load(sourceId: String, comicId: String) {
        _target.value = Pair(sourceId, comicId)
        _state.value = UiState.Loading
        scope.launch {
            val detail = repo.detailResult(sourceId, comicId)
            val comic = detail.dataOrNull()
            if (comic == null) {
                _state.value = detail.failureUiState()
                return@launch
            }
            val chaptersResult = repo.chaptersResult(sourceId, comic)
            val chapters = chaptersResult.dataOrNull()
            if (chapters == null) {
                _state.value = chaptersResult.failureUiState()
                return@launch
            }
            _state.value = UiState.Success(
                ComicDetailUi(
                    comic = comic,
                    chapters = chapters,
                    chaptersFallback = chaptersResult.isFallback,
                    chaptersMessage = chaptersResult.userMessage(),
                ),
                isFallback = detail.isFallback,
                message = detail.userMessage(),
            )
            store.addHistory(
                favoriteItem(
                    MediaHistoryItem.Kind.COMIC, sourceId, comic.id, comic.name, comic.cover,
                    Routes.comicDetail(sourceId, comic.id),
                ),
            )
        }
    }

    fun toggleFavorite() {
        val detail = _state.value.dataOrNull() ?: return
        store.toggleFavorite(
            favoriteItem(
                MediaHistoryItem.Kind.COMIC,
                detail.comic.sourceId,
                detail.comic.id,
                detail.comic.name,
                detail.comic.cover,
                Routes.comicDetail(detail.comic.sourceId, detail.comic.id),
            ),
        )
    }

    fun reload(sourceId: String, comicId: String) = load(sourceId, comicId)

    private var loadedKey: String? = null

    fun ensureLoaded(sourceId: String, comicId: String) {
        val key = "$sourceId:$comicId"
        if (loadedKey == key) return
        loadedKey = key
        load(sourceId, comicId)
    }
}

/** 漫画阅读器聚合数据。 */
data class ComicReaderUi(
    val comic: ComicInfo,
    val chapters: List<ComicChapter>,
    val pages: List<String>,
    val chapterIndex: Int,
    val pagesFallback: Boolean = false,
    val pagesMessage: String = "",
)

/** 漫画阅读器 ViewModel：页图抓取与进度迁移到 ViewModel；滚动/翻页模式仍是 Composable 状态。 */
class ComicReaderViewModel(
    private val repo: ComicsRepository,
    private val store: LocalStore,
    parentScope: CoroutineScope? = null,
) : PresentationViewModel(parentScope) {

    private val _state = MutableStateFlow<UiState<ComicReaderUi>>(UiState.Loading)
    val state: StateFlow<UiState<ComicReaderUi>> = _state.asStateFlow()

    fun load(sourceId: String, comicId: String, chapterIndex: Int) {
        _state.value = UiState.Loading
        scope.launch {
            val detail = repo.detailResult(sourceId, comicId)
            val comic = detail.dataOrNull()
            if (comic == null) {
                _state.value = detail.failureUiState()
                return@launch
            }
            val chaptersResult = repo.chaptersResult(sourceId, comic)
            val chapters = chaptersResult.dataOrNull()
            if (chapters == null) {
                _state.value = chaptersResult.failureUiState()
                return@launch
            }
            val target = chapterIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
            val chapter = chapters[target]
            val pagesResult = repo.pagesResult(sourceId, comic, chapter)
            val pages = pagesResult.dataOrNull()
            if (pages == null) {
                _state.value = pagesResult.failureUiState()
                return@launch
            }
            store.setProgress("comic:$sourceId:${comic.id}", target)
            _state.value = UiState.Success(
                ComicReaderUi(
                    comic = comic,
                    chapters = chapters,
                    pages = pages,
                    chapterIndex = target,
                    pagesFallback = pagesResult.isFallback,
                    pagesMessage = pagesResult.userMessage(),
                ),
                isFallback = detail.isFallback || chaptersResult.isFallback || pagesResult.isFallback,
            )
        }
    }

    fun reload(sourceId: String, comicId: String, chapterIndex: Int) = load(sourceId, comicId, chapterIndex)

    private var loadedKey: String? = null

    fun ensureLoaded(sourceId: String, comicId: String, chapterIndex: Int) {
        val key = "$sourceId:$comicId:$chapterIndex"
        if (loadedKey == key) return
        loadedKey = key
        load(sourceId, comicId, chapterIndex)
    }
}

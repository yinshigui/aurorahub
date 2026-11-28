package com.aurorahub.app.ui.feature.novel

import com.aurorahub.app.core.data.NovelRepository
import com.aurorahub.app.core.data.ResultState
import com.aurorahub.app.core.data.model.BookInfo
import com.aurorahub.app.core.data.model.ChapterInfo
import com.aurorahub.app.core.data.model.MediaHistoryItem
import com.aurorahub.app.core.data.model.NovelChapterContent
import com.aurorahub.app.core.data.model.ReaderSettings
import com.aurorahub.app.core.data.userMessage
import com.aurorahub.app.core.source.SourceManager
import com.aurorahub.app.core.store.LocalStore
import com.aurorahub.app.ui.feature.common.PresentationViewModel
import com.aurorahub.app.ui.feature.common.UiState
import com.aurorahub.app.ui.feature.common.dataOrNull
import com.aurorahub.app.ui.feature.common.favoriteItem
import com.aurorahub.app.ui.feature.common.failureUiState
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

/** 书城页状态：列表结果 + 分页标记 + 搜索中标记。 */
data class NovelStoreViewState(
    val state: UiState<List<BookInfo>> = UiState.Loading,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    val searching: Boolean = false,
)

/**
 * 小说书城 ViewModel（M3/R07 + R08 分页）。
 *
 * 分页方案：仓储 exploreResult(sourceId, groupIndex) 没有页参数，
 * 因此采用「追加后续分组」——首屏加载当前分类，触底后依次追加后续 ExploreGroup，
 * 以 ID 去重；hasMore 由分组总数决定。这样既不改 M2 仓储 API，也能给出加载中/无更多状态。
 */
class NovelStoreViewModel(
    private val repo: NovelRepository,
    private val sources: SourceManager,
    parentScope: CoroutineScope? = null,
) : PresentationViewModel(parentScope) {

    private val allSources = sources.enabledSources().filter { it.novel != null }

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
                allSources.getOrNull(index)?.novel?.explores?.map { it.name }.orEmpty()
            }.collect { _groupNames.value = it }
        }
    }

    private val _viewState = MutableStateFlow(NovelStoreViewState())
    val viewState: StateFlow<NovelStoreViewState> = _viewState.asStateFlow()

    private var loadJob: Job? = null
    private var items: List<BookInfo> = emptyList()
    private var appendedGroups: Int = 0

    private fun currentSource() = allSources.getOrNull(_sourceIndex.value)

    private fun groupCount(): Int = currentSource()?.novel?.explores?.size ?: 0

    fun setQuery(value: String) {
        _query.value = value
    }

    fun selectSource(index: Int) {
        if (index !in allSources.indices) return
        _sourceIndex.value = index
        _groupIndex.value = 0
        load()
    }

    fun selectGroup(index: Int) {
        if (index < 0 || index >= groupCount()) return
        _groupIndex.value = index
        load()
    }

    /** 首次进入 / 重试 / 切换分类：重新加载当前分组。 */
    fun load() {
        val source = currentSource()
        if (source == null) {
            _viewState.value = NovelStoreViewState(UiState.Error("暂无可用的小说内容源"))
            return
        }
        loadJob?.cancel()
        loadJob = scope.launch {
            _viewState.value = _viewState.value.copy(state = UiState.Loading, searching = false)
            val result = repo.exploreResult(source.id, _groupIndex.value)
            items = result.dataOrNull().orEmpty()
            appendedGroups = 0
            _viewState.value = NovelStoreViewState(
                state = result.toUiState(),
                hasMore = _groupIndex.value + 1 < groupCount(),
            )
        }
    }

    /** 触底加载更多：追加后续分组。 */
    fun loadMore() {
        val current = _viewState.value
        val source = currentSource()
        if (source == null || current.loadingMore || !current.hasMore) return
        val prevSuccess = current.state as? UiState.Success<List<BookInfo>> ?: return
        val nextGroup = _groupIndex.value + 1 + appendedGroups
        if (nextGroup >= groupCount()) {
            _viewState.value = current.copy(hasMore = false)
            return
        }
        appendedGroups++
        _viewState.value = current.copy(loadingMore = true)
        scope.launch {
            val result = repo.exploreResult(source.id, nextGroup)
            val fresh = result.dataOrNull().orEmpty()
            val merged = items + fresh.filterNot { new -> items.any { it.id == new.id && it.sourceId == new.sourceId } }
            items = merged
            val fallback = prevSuccess.isFallback || result.isFallback
            val message = if (result.isFallback) result.userMessage() else prevSuccess.message
            _viewState.value = NovelStoreViewState(
                state = UiState.Success(merged, isFallback = fallback, message = message),
                hasMore = nextGroup + 1 < groupCount(),
                loadingMore = false,
            )
        }
    }

    /** 搜索：沿用 M2 的 searchResult 错误可见化。 */
    fun search() {
        val key = _query.value.trim()
        if (key.isBlank()) {
            load()
            return
        }
        val source = currentSource() ?: run {
            _viewState.value = NovelStoreViewState(UiState.Error("暂无可用的小说内容源"))
            return
        }
        loadJob?.cancel()
        loadJob = scope.launch {
            _viewState.value = NovelStoreViewState(UiState.Loading, searching = true)
            val result = repo.searchResult(source.id, key)
            items = result.dataOrNull().orEmpty()
            appendedGroups = 0
            _viewState.value = NovelStoreViewState(state = result.toUiState(), searching = false)
        }
    }

    fun reload() = load()

    private var initialized = false

    /** 配置变更（旋转）后 LaunchedEffect 会重新执行，这里防止重复抓取。 */
    fun ensureLoaded() {
        if (initialized) return
        initialized = true
        load()
    }
}

/** 小说详情页的聚合数据：书籍 + 目录。 */
data class NovelDetailUi(
    val book: BookInfo,
    val toc: List<ChapterInfo>,
    val tocFallback: Boolean = false,
    val tocMessage: String = "",
)

/** 小说详情 ViewModel：详情/目录编排、历史写入、收藏状态全部从 UI 层移出。 */
class NovelDetailViewModel(
    private val repo: NovelRepository,
    private val store: LocalStore,
    parentScope: CoroutineScope? = null,
) : PresentationViewModel(parentScope) {

    private val _uiState = MutableStateFlow<UiState<NovelDetailUi>>(UiState.Loading)
    val uiState: StateFlow<UiState<NovelDetailUi>> = _uiState.asStateFlow()

    private val _target = MutableStateFlow(Pair("", ""))
    private val _favorite = MutableStateFlow(false)
    val favorite: StateFlow<Boolean> = _favorite.asStateFlow()

    init {
        scope.launch {
            combine(store.favorites, _target) { list, target ->
                isFavorite(list, MediaHistoryItem.Kind.NOVEL, target.first, target.second)
            }.collect { _favorite.value = it }
        }
    }

    fun load(sourceId: String, bookId: String) {
        _target.value = Pair(sourceId, bookId)
        _uiState.value = UiState.Loading
        scope.launch {
            val detail = repo.detailResult(sourceId, bookId)
            val book = detail.dataOrNull()
            if (book == null) {
                _uiState.value = detail.failureUiState()
                return@launch
            }
            val tocResult = repo.tocResult(sourceId, book)
            val toc = tocResult.dataOrNull()
            if (toc == null) {
                _uiState.value = tocResult.failureUiState()
                return@launch
            }
            _uiState.value = UiState.Success(
                NovelDetailUi(
                    book = book,
                    toc = toc,
                    tocFallback = tocResult.isFallback,
                    tocMessage = tocResult.userMessage(),
                ),
                isFallback = detail.isFallback,
                message = detail.userMessage(),
            )
            store.addHistory(
                favoriteItem(
                    MediaHistoryItem.Kind.NOVEL, sourceId, book.id, book.name, book.cover,
                    Routes.novelDetail(sourceId, book.id),
                ),
            )
        }
    }

    fun toggleFavorite() {
        val detail = _uiState.value.dataOrNull() ?: return
        store.toggleFavorite(
            favoriteItem(
                MediaHistoryItem.Kind.NOVEL,
                detail.book.sourceId,
                detail.book.id,
                detail.book.name,
                detail.book.cover,
                Routes.novelDetail(detail.book.sourceId, detail.book.id),
            ),
        )
    }

    /** 读取本地阅读进度，供「开始阅读」入口定位章节。 */
    fun readingChapter(sourceId: String, bookId: String): Int =
        store.getProgress("novel:$sourceId:$bookId") ?: 0

    private var loadedKey: String? = null

    /** 旋转后保持已有状态；只有参数变化才真正加载。 */
    fun ensureLoaded(sourceId: String, bookId: String) {
        val key = "$sourceId:$bookId"
        if (loadedKey == key) return
        loadedKey = key
        load(sourceId, bookId)
    }
}

/** 小说阅读器的聚合数据。 */
data class NovelReaderUi(
    val book: BookInfo,
    val toc: List<ChapterInfo>,
    val content: NovelChapterContent,
    val chapterIndex: Int,
    val tocFallback: Boolean = false,
    val tocMessage: String = "",
    val contentFallback: Boolean = false,
    val contentMessage: String = "",
)

/** 阅读器页状态：内容数据 + 切章时的轻量加载标记。 */
data class NovelReaderViewState(
    val state: UiState<NovelReaderUi> = UiState.Loading,
    val switchingChapter: Boolean = false,
)

/** 小说阅读器 ViewModel：目录数据、章节切换、正文与阅读进度统一编排。 */
class NovelReaderViewModel(
    private val repo: NovelRepository,
    private val store: LocalStore,
    parentScope: CoroutineScope? = null,
) : PresentationViewModel(parentScope) {

    private val _viewState = MutableStateFlow(NovelReaderViewState())
    val viewState: StateFlow<NovelReaderViewState> = _viewState.asStateFlow()

    /** 阅读设置仍由 LocalStore 持久化，UI 只订阅 StateFlow。 */
    val settings: StateFlow<ReaderSettings> = store.readerSettings

    fun updateSettings(value: ReaderSettings) = store.updateReaderSettings { value }

    fun load(sourceId: String, bookId: String, chapterIndex: Int) {
        _viewState.value = NovelReaderViewState()
        scope.launch {
            val detail = repo.detailResult(sourceId, bookId)
            val book = detail.dataOrNull()
            if (book == null) {
                _viewState.value = NovelReaderViewState(detail.failureUiState())
                return@launch
            }
            val tocResult = repo.tocResult(sourceId, book)
            val toc = tocResult.dataOrNull()
            if (toc == null) {
                _viewState.value = NovelReaderViewState(tocResult.failureUiState())
                return@launch
            }
            val target = chapterIndex.coerceIn(0, (toc.size - 1).coerceAtLeast(0))
            loadContent(sourceId, book, toc, target, tocResult.isFallback, tocResult.userMessage())
        }
    }

    /** R08：目录点击跳章，设置面板不受影响。 */
    fun selectChapter(index: Int) {
        val current = _viewState.value.state.dataOrNull() ?: return
        if (index !in current.toc.indices || index == current.chapterIndex) return
        _viewState.value = _viewState.value.copy(switchingChapter = true)
        scope.launch {
            loadContent(
                current.book.sourceId,
                current.book,
                current.toc,
                index,
                current.tocFallback,
                current.tocMessage,
            )
        }
    }

    fun retry(sourceId: String, bookId: String, chapterIndex: Int) = load(sourceId, bookId, chapterIndex)

    private var loadedKey: String? = null

    /** 旋转后不重复抓取；切章只改内容，不重置整页状态。 */
    fun ensureLoaded(sourceId: String, bookId: String, chapterIndex: Int) {
        val key = "$sourceId:$bookId"
        if (loadedKey == key) return
        loadedKey = key
        load(sourceId, bookId, chapterIndex)
    }

    private suspend fun loadContent(
        sourceId: String,
        book: BookInfo,
        toc: List<ChapterInfo>,
        index: Int,
        tocFallback: Boolean,
        tocMessage: String,
    ) {
        val chapter = toc[index]
        val result = repo.contentResult(sourceId, book, chapter)
        val content = result.dataOrNull()
        if (content == null) {
            _viewState.value = NovelReaderViewState(result.failureUiState())
            return
        }
        store.setProgress("novel:$sourceId:${book.id}", index)
        _viewState.value = NovelReaderViewState(
            UiState.Success(
                NovelReaderUi(
                    book = book,
                    toc = toc,
                    content = content,
                    chapterIndex = index,
                    tocFallback = tocFallback,
                    tocMessage = tocMessage,
                    contentFallback = result.isFallback,
                    contentMessage = result.userMessage(),
                ),
                isFallback = tocFallback || result.isFallback,
                message = result.userMessage(),
            ),
            switchingChapter = false,
        )
    }
}

package com.aurorahub.app.ui.feature.live

import com.aurorahub.app.core.data.LivesRepository
import com.aurorahub.app.core.data.model.LiveRoomInfo
import com.aurorahub.app.core.data.model.MediaHistoryItem
import com.aurorahub.app.core.data.userMessage
import com.aurorahub.app.core.source.SourceManager
import com.aurorahub.app.core.store.LocalStore
import com.aurorahub.app.ui.feature.common.PresentationViewModel
import com.aurorahub.app.ui.feature.common.UiState
import com.aurorahub.app.ui.feature.common.failureUiState
import com.aurorahub.app.ui.feature.common.favoriteItem
import com.aurorahub.app.ui.feature.common.toUiState
import com.aurorahub.app.ui.navigation.Routes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 直播列表 ViewModel：默认使用第一个可用直播源。 */
class LiveListViewModel(
    private val repo: LivesRepository,
    private val sources: SourceManager,
    parentScope: CoroutineScope? = null,
) : PresentationViewModel(parentScope) {

    private val _state = MutableStateFlow<UiState<List<LiveRoomInfo>>>(UiState.Loading)
    val state: StateFlow<UiState<List<LiveRoomInfo>>> = _state.asStateFlow()

    private var loadJob: Job? = null

    fun load() {
        val source = sources.enabledSources().firstOrNull { it.live != null }
        if (source == null) {
            _state.value = UiState.Error("暂无可用的直播内容源")
            return
        }
        loadJob?.cancel()
        loadJob = scope.launch {
            _state.value = UiState.Loading
            _state.value = repo.exploreResult(source.id, 0).toUiState()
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

/** 直播间 ViewModel：房间信息编排与历史写入；弹幕/聊天为本地模拟，保留在 Composable。 */
class LiveRoomViewModel(
    private val repo: LivesRepository,
    private val store: LocalStore,
    parentScope: CoroutineScope? = null,
) : PresentationViewModel(parentScope) {

    private val _state = MutableStateFlow<UiState<LiveRoomInfo>>(UiState.Loading)
    val state: StateFlow<UiState<LiveRoomInfo>> = _state.asStateFlow()

    fun load(sourceId: String, roomId: String) {
        _state.value = UiState.Loading
        scope.launch {
            val result = repo.roomResult(sourceId, roomId)
            val room = result.dataOrNull()
            if (room == null) {
                _state.value = result.failureUiState()
                return@launch
            }
            _state.value = UiState.Success(room, isFallback = result.isFallback, message = result.userMessage())
            store.addHistory(
                favoriteItem(
                    MediaHistoryItem.Kind.LIVE, sourceId, room.id, room.name, room.cover,
                    Routes.liveRoom(sourceId, room.id),
                ),
            )
        }
    }

    fun retry(sourceId: String, roomId: String) = load(sourceId, roomId)

    private var loadedKey: String? = null

    fun ensureLoaded(sourceId: String, roomId: String) {
        val key = "$sourceId:$roomId"
        if (loadedKey == key) return
        loadedKey = key
        load(sourceId, roomId)
    }
}

package com.dubtonic.app.data.remote

import com.dubtonic.app.core.result.AppResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The server's own library name, read from getMusicFolders. Null until a refresh succeeds. */
@Singleton
class ServerLibraryRepository @Inject constructor(
    private val api: SubsonicApi,
    private val urls: SubsonicUrls,
) {
    private val _name = MutableStateFlow<String?>(null)
    val name: StateFlow<String?> = _name.asStateFlow()

    suspend fun refresh() {
        val result = subsonicCall {
            api.getMusicFolders(urls.rest("getMusicFolders")).validated().musicFolders?.musicFolder.orEmpty()
        }
        _name.value = (result as? AppResult.Success)?.value
            ?.firstOrNull { !it.name.isNullOrBlank() }
            ?.name
    }
}

package com.dubtonic.app.data.smart

import com.dubtonic.app.data.local.dao.SmartPlaylistDao
import com.dubtonic.app.data.local.entity.SmartPlaylistEntity
import com.dubtonic.app.domain.smart.SmartMixDefinition
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

data class SavedSmartMix(
    val id: String,
    val definition: SmartMixDefinition,
    val updatedAtMs: Long,
)

@Singleton
class SmartMixRepository @Inject constructor(
    private val dao: SmartPlaylistDao,
) {

    /** Live matches for [mix]. Re-emits whenever a table a rule reads changes. */
    fun observeMatches(mix: SmartMixDefinition): Flow<List<SmartRow>> {
        val nowMs = System.currentTimeMillis()
        val compiled = SmartMixCompiler.compile(mix, nowMs)
        return dao.observeRows(compiled.query).map { rows ->
            finish(rows, mix, compiled.needsKotlinFilter, compiled.maxTracks, nowMs)
        }
    }

    /** One-shot resolve used when a mix is sent to the queue. */
    suspend fun resolve(mix: SmartMixDefinition): List<SmartRow> {
        val nowMs = System.currentTimeMillis()
        val compiled = SmartMixCompiler.compile(mix, nowMs)
        val rows = dao.fetchRows(compiled.query)
        return finish(rows, mix, compiled.needsKotlinFilter, compiled.maxTracks, nowMs)
    }

    fun observeSaved(): Flow<List<SavedSmartMix>> =
        dao.observeAll().map { entities -> entities.mapNotNull { it.toSaved() } }

    suspend fun savedById(id: String): SavedSmartMix? = dao.byId(id)?.toSaved()

    /** Saves a mix. A null [id] creates a new mix; otherwise the existing row is replaced. */
    suspend fun save(id: String?, mix: SmartMixDefinition): String {
        val now = System.currentTimeMillis()
        val existing = id?.let { dao.byId(it) }
        val resolvedId = existing?.id ?: UUID.randomUUID().toString()
        dao.upsert(
            SmartPlaylistEntity(
                id = resolvedId,
                name = mix.name.ifBlank { "Smart mix" },
                definitionJson = JSON.encodeToString(SmartMixDefinition.serializer(), mix),
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now,
            )
        )
        return resolvedId
    }

    suspend fun delete(id: String) = dao.delete(id)

    private fun finish(
        rows: List<SmartRow>,
        mix: SmartMixDefinition,
        needsKotlinFilter: Boolean,
        cap: Int?,
        nowMs: Long,
    ): List<SmartRow> {
        val matched = if (needsKotlinFilter) {
            rows.asSequence().filter { SmartMixEvaluator.accepts(mix, it, nowMs) }.toList()
        } else {
            rows
        }
        return if (cap != null) matched.take(cap) else matched
    }

    private fun SmartPlaylistEntity.toSaved(): SavedSmartMix? {
        val definition = runCatching {
            JSON.decodeFromString(SmartMixDefinition.serializer(), definitionJson)
        }.getOrNull() ?: return null
        return SavedSmartMix(id = id, definition = definition, updatedAtMs = updatedAtMs)
    }

    private companion object {
        val JSON = Json { ignoreUnknownKeys = true }
    }
}

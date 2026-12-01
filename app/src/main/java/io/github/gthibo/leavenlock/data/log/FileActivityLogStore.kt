package io.github.gthibo.leavenlock.data.log

import io.github.gthibo.leavenlock.domain.ActivityLogStore
import io.github.gthibo.leavenlock.domain.LogEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** Keeps the Activity log as one JSON file in the app's private storage. */
class FileActivityLogStore(private val file: File) : ActivityLogStore {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }
    private val serializer = ListSerializer(LogEntry.serializer())

    override suspend fun load(): List<LogEntry> = withContext(Dispatchers.IO) {
        try {
            if (!file.exists()) emptyList() else json.decodeFromString(serializer, file.readText())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    override suspend fun save(entries: List<LogEntry>) = withContext(Dispatchers.IO) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(serializer, entries))
        if (!tmp.renameTo(file)) {
            file.delete()
            if (!tmp.renameTo(file)) {
                tmp.delete()
                throw java.io.IOException("Could not replace the activity log file")
            }
        }
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        file.delete()
        File(file.parentFile, file.name + ".tmp").delete()
        Unit
    }
}

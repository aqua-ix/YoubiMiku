package com.aqua_ix.youbimiku

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import companion.database.*
import com.google.firebase.analytics.FirebaseAnalytics
import companion.ui.*
import org.json.JSONArray

class AndroidStore private constructor(private val context: Context, profile: Singer) : Store {
    private val id = profile.id
    private val prefs = context.getSharedPreferences("companion" + profile.suffix, Context.MODE_PRIVATE)
    private val shared = context.getSharedPreferences("shared_chat", Context.MODE_PRIVATE)
    private var counts = emptyMap<String, Int>()
    private val analytics by lazy { FirebaseAnalytics.getInstance(context) }
    private val db = Room.databaseBuilder<CompanionDatabase>(
        context, context.getDatabasePath("companion-history.db").absolutePath
    ).setDriver(AndroidSQLiteDriver()).build()
    private val dao = db.dao()
    private var messages = emptyList<Entry>()
    private var progress = Bond()
    private var otherLevel = 1

    companion object {
        suspend fun open(context: Context, profile: Singer = Singer.MIKU): AndroidStore {
            val store = AndroidStore(context.applicationContext, profile)
            try {
                store.load()
                return store
            } catch (failure: Throwable) {
                store.close()
                throw failure
            }
        }
    }

    fun close() = db.close()

    private suspend fun load() {
        try {
            dao.importLegacy(context)
        } catch (_: android.database.SQLException) {
            importFailed = true
        }
        counts = dao.counts().associate { it.characterId to it.total }
        messages = dao.history(id).map { Entry(it.mine, it.body) }
        otherLevel = Singer.entries.filter { it.id != id }.maxOfOrNull {
            val other = context.getSharedPreferences("companion" + it.suffix, Context.MODE_PRIVATE)
            val journey = decodeJourney(other.getString("journey", null))
            Bond(journey.serverPoints ?: ((dao.progress(it.id)?.points ?: 0) + journey.bonus)).level
        } ?: 1
        dao.progress(id)?.let { progress = Bond(it.points, it.day, it.talks) }
    }

    override var importFailed = false
        private set

    override fun preferences(): Preferences {
        val notes = JSONArray(shared.getString("notes","[]"))
        return Preferences(
            name = shared.getString("chat_nickname", "").orEmpty(),
            nameSuggestion = shared.getString("name_suggestion", null)
                ?: context.getSharedPreferences(context.packageName + "_preferences", Context.MODE_PRIVATE)
                    .getString("USER_NAME", "").orEmpty().take(40),
            remember = shared.getBoolean("remember", true),
            notes = List(notes.length()) { notes.getString(it) },
            consent = shared.getBoolean("consent", false),
        )
    }

    override fun save(value: Preferences) {
        shared.edit().putString("chat_nickname", value.name)
            .putString("name_suggestion", value.nameSuggestion)
            .putBoolean("remember",value.remember)
            .putString("notes",JSONArray(value.notes).toString()).putBoolean("consent",value.consent).apply()
    }

    override fun journey() = decodeJourney(prefs.getString("journey", null))

    override fun saveJourney(journey: companion.progress.Journey) {
        prefs.edit().putString("journey", journey.encode()).apply()
    }

    override fun historyCounts(activeId: String) = counts
    override fun history() = messages
    override fun otherCharacterLevel() = otherLevel
    override fun bond() = progress

    override suspend fun append(entries: List<Entry>, bond: Bond) {
        dao.append(entries.map { Message(id, it.mine, it.text) }, Progress(id, bond.points, bond.date, bond.talks))
        messages = messages + entries
        counts = counts + (id to messages.size)
        progress = bond
        if (!prefs.getBoolean("first_chat",false)) {
            prefs.edit().putBoolean("first_chat",true).apply()
            event("first_chat_completed")
        }
    }

    override suspend fun clear(characterId: String?) {
        if (importFailed) {
            dao.importLegacy(context)
            importFailed = false
        }
        if (characterId == null) dao.clearAll() else dao.clear(characterId)
        if (characterId == null || characterId == id) messages = emptyList()
        counts = dao.counts().associate { it.characterId to it.total }
    }
    override fun event(name: String) { analytics.logEvent(name,null) }
}

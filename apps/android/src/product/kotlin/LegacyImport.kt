package com.aqua_ix.youbimiku

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import companion.database.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val transferLock = Mutex()

// Resume cleanup after a crash without copying the same messages twice.
internal suspend fun CompanionDao.importLegacy(context: Context) = withContext(Dispatchers.IO) {
    transferLock.withLock {
        val source = "youbimiku"
        val path = context.getDatabasePath(source)
        if (!path.exists()) return@withLock
        SQLiteDatabase.openDatabase(path.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            if (!pending(source)) {
                val order = if (db.version >= 2) "sendTime, id" else "id"
                val messages = db.rawQuery("SELECT userId,text FROM MessageEntity ORDER BY $order", null).use { cursor ->
                    buildList {
                        while (cursor.moveToNext()) {
                            add(Message(Singer.MIKU.id, cursor.getInt(0) == 0, cursor.getString(1)))
                        }
                    }
                }
                if (messages.isEmpty()) return@use
                importOnce(source, Singer.MIKU.id, messages)
            }
            db.delete("MessageEntity", null, null)
            finish(source)
        }
    }
}

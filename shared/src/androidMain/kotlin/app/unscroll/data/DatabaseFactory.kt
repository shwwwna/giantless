package app.unscroll.data

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers

fun createDatabase(context: Context): UnscrollDatabase {
    val app = context.applicationContext
    return Room.databaseBuilder<UnscrollDatabase>(
        context = app,
        name = app.getDatabasePath("unscroll.db").absolutePath,
    )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
        .build()
}

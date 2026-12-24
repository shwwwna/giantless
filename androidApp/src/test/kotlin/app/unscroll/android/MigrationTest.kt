package app.unscroll.android

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import app.unscroll.data.UnscrollDatabase
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Updating the app must never cost anyone their streak: opens a version 1 database with the current code. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun version1DataSurvivesTheUpdate() = runBlocking {
        val file = context.getDatabasePath("migration-test.db").apply { parentFile?.mkdirs() }
        createVersion1(file)

        val db = Room.databaseBuilder<UnscrollDatabase>(context, file.absolutePath).setDriver(AndroidSQLiteDriver()).build()
        try {
            val profile = db.settingsDao().profile()!!
            assertEquals(42, profile.streak)
            assertEquals(850L, profile.coins)
            val settings = db.settingsDao().settings()!!
            assertEquals(90, settings.dailyGoalMinutes)
            assertFalse(settings.pauseVerses)
            val rule = db.rulesDao().appRule("com.instagram.android")!!
            assertEquals(30, rule.dailyLimitMinutes)
            assertNull(rule.pauseSeconds)

            db.rulesDao().upsertAppRule(rule.copy(pauseSeconds = 10))
            assertEquals(10, db.rulesDao().appRule(rule.packageName)!!.pauseSeconds)
        } finally {
            db.close()
        }
    }

    /** Builds the database exactly as version 1 did, from its exported schema. */
    private fun createVersion1(file: File) {
        val schema = JSONObject(File("../shared/schemas/${UnscrollDatabase::class.java.name}/1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.version = 1

            insert(db, "settings", mapOf("id" to 1, "dailyGoalMinutes" to 90, "currencySymbol" to "₱", "stakeRecipient" to ""), entities)
            insert(db, "profile", mapOf("id" to 1, "streak" to 42, "coins" to 850), entities)
            insert(db, "app_rules", mapOf("packageName" to "com.instagram.android", "label" to "Instagram", "dailyLimitMinutes" to 30), entities)
        }
    }

    /** Inserts [values], with 0 for every other required column. */
    private fun insert(db: SQLiteDatabase, table: String, values: Map<String, Any>, entities: org.json.JSONArray) {
        val entity = (0 until entities.length()).map(entities::getJSONObject).first { it.getString("tableName") == table }
        val fields = entity.getJSONArray("fields")
        val row = LinkedHashMap<String, Any>()
        for (i in 0 until fields.length()) {
            val f = fields.getJSONObject(i)
            val name = f.getString("columnName")
            values[name]?.let { row[name] = it } ?: if (f.optBoolean("notNull")) row[name] = 0 else Unit
        }
        db.execSQL("INSERT INTO $table (${row.keys.joinToString { "`$it`" }}) VALUES (${row.keys.joinToString { "?" }})", row.values.toTypedArray())
    }
}

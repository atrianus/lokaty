package pl.piggo.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase

/** Ustawienia użytkownika (jeden wiersz). Kwoty jako tekst dziesiętny, nigdy Double. */
@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    val thresholdPln: String = "100.00",
    val capital: String = "10000.00",
    val horizonMonths: Int = 12,
    val maxLegs: Int = 3,
    val maxShown: Int = 4,
    val maxGapDays: Int = 7,
    /** Cel oszczędzania (opcjonalny): nazwa i kwota; pusta nazwa i 0 = brak celu. */
    val goalName: String = "",
    val goalAmount: String = "0.00",
)

/** Zatwierdzona strategia (jedna aktywna). */
@Entity(tableName = "decision")
data class DecisionEntity(
    @PrimaryKey val id: Int = 1,
    val fingerprint: String,
    val description: String,
    val finalValue: String,
    val capital: String,
    val start: String,
    val horizonEnd: String,
    val lastNotifiedDifference: String?,
    val approvedAt: String,
    /** Odcisk strategii, o której ostatnio powiadomiono (jedno powiadomienie na strategię). */
    val lastNotifiedFingerprint: String? = null,
    /** Lokaty strategii ze szczegółami do panelu „Strategia” (JSON, patrz PlanJson); pusty zapis = tylko opis. */
    val planJson: String = "[]",
)

/** Zakończona, zastąpiona albo anulowana strategia w historii. */
@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** „Zakończona”, „Zastąpiona” albo „Anulowana”. */
    val status: String,
    val archivedAt: String,
    val capital: String,
    val start: String,
    val end: String,
    val plannedValue: String,
    /** Wypłata ostatniej zawartej lokaty strategii, jeśli ją zapisano; inaczej null. */
    val actualValue: String?,
    val description: String,
    val planJson: String,
)

/** Odrzucona strategia z wartością z chwili odrzucenia. */
@Entity(tableName = "rejected")
data class RejectedEntity(
    @PrimaryKey val fingerprint: String,
    val valueAtRejection: String,
    val rejectedAt: String,
)

/** Zawarta w banku noga strategii: wynik zapisany w chwili zawarcia (nie jest przeliczany). */
@Entity(tableName = "locked_leg")
data class LockedEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val offerId: String,
    val start: String,
    val amount: String,
    val payout: String,
    val availableDate: String,
)

/** Oferta wykluczona ręcznie przez użytkownika: nie bierze udziału w szukaniu strategii. */
@Entity(tableName = "excluded_offer")
data class ExcludedEntity(
    @PrimaryKey val offerId: String,
    val excludedAt: String,
)

@Dao
interface AppDao {
    @Query("SELECT * FROM settings WHERE id = 1")
    suspend fun settings(): SettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSettings(settings: SettingsEntity)

    @Query("SELECT * FROM decision WHERE id = 1")
    suspend fun decision(): DecisionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDecision(decision: DecisionEntity)

    @Query("DELETE FROM decision")
    suspend fun clearDecision()

    @Query("SELECT * FROM history ORDER BY archivedAt DESC, id DESC")
    suspend fun history(): List<HistoryEntity>

    @Insert
    suspend fun addHistory(h: HistoryEntity)

    @Query("DELETE FROM history")
    suspend fun clearHistory()

    @Query("SELECT * FROM locked_leg ORDER BY availableDate, id")
    suspend fun lockedLegs(): List<LockedEntity>

    @Insert
    suspend fun addLocked(leg: LockedEntity)

    @Query("DELETE FROM locked_leg")
    suspend fun clearLocked()

    @Query("DELETE FROM rejected")
    suspend fun clearRejected()

    @Query("DELETE FROM settings")
    suspend fun clearSettings()

    @Query("SELECT * FROM rejected")
    suspend fun rejected(): List<RejectedEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun reject(rejected: RejectedEntity)

    @Query("SELECT * FROM excluded_offer")
    suspend fun excluded(): List<ExcludedEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun exclude(excluded: ExcludedEntity)

    @Query("DELETE FROM excluded_offer WHERE offerId = :offerId")
    suspend fun include(offerId: String)

    @Query("DELETE FROM excluded_offer")
    suspend fun clearExcluded()
}

/** 2 → 3: tabela wykluczonych ofert i odcisk ostatnio powiadomionej strategii. Dane użytkownika zostają. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `excluded_offer` (`offerId` TEXT NOT NULL, `excludedAt` TEXT NOT NULL, PRIMARY KEY(`offerId`))")
        db.execSQL("ALTER TABLE `decision` ADD COLUMN `lastNotifiedFingerprint` TEXT")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `settings` ADD COLUMN `goalName` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `settings` ADD COLUMN `goalAmount` TEXT NOT NULL DEFAULT '0.00'")
    }
}

/** 4 → 5: szczegóły lokat w decyzji (panel „Strategia”) i historia strategii. Dane użytkownika zostają. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `decision` ADD COLUMN `planJson` TEXT NOT NULL DEFAULT '[]'")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `status` TEXT NOT NULL, " +
                "`archivedAt` TEXT NOT NULL, `capital` TEXT NOT NULL, `start` TEXT NOT NULL, `end` TEXT NOT NULL, " +
                "`plannedValue` TEXT NOT NULL, `actualValue` TEXT, `description` TEXT NOT NULL, `planJson` TEXT NOT NULL)",
        )
    }
}

@Database(entities = [SettingsEntity::class, DecisionEntity::class, RejectedEntity::class, LockedEntity::class, ExcludedEntity::class, HistoryEntity::class], version = 5, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "lokaty.db")
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                // Wersja testowa: przy nieznanej zmianie schematu dane lokalne są kasowane (użytkownik może je zaimportować z eksportu).
                .fallbackToDestructiveMigration()
                .build().also { instance = it }
        }
    }
}

/** Wszystko w jednej transakcji: albo cała zmiana, albo nic. */
suspend fun AppDatabase.replaceAll(
    settings: SettingsEntity, decision: DecisionEntity?, locked: List<LockedEntity>, rejected: List<RejectedEntity>,
    excluded: List<ExcludedEntity> = emptyList(), history: List<HistoryEntity> = emptyList(),
) = withTransaction {
    val d = dao()
    d.clearSettings(); d.clearDecision(); d.clearLocked(); d.clearRejected(); d.clearExcluded(); d.clearHistory()
    d.saveSettings(settings)
    if (decision != null) d.saveDecision(decision)
    locked.forEach { d.addLocked(it.copy(id = 0)) }
    rejected.forEach { d.reject(it) }
    excluded.forEach { d.exclude(it) }
    history.forEach { d.addHistory(it.copy(id = 0)) }
}

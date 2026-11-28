package com.luizfb.myapplication.finance.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.luizfb.myapplication.R
import com.luizfb.myapplication.finance.domain.model.EntityKind

/**
 * Banco local do módulo financeiro (offline, só no aparelho).
 *
 * Não entra no backup em nuvem: as regras de backup em `res/xml` incluem apenas
 * as preferências. Ao mudar o esquema, incremente [version] e adicione uma
 * migração — o esquema exportado fica em `app/schemas`.
 */
@Database(
    entities = [
        FinancialEntityRecord::class,
        InvoiceCycleRecord::class,
        ExpenseRecord::class,
        MonthlyEntryRecord::class,
    ],
    version = 3,
    exportSchema = true,
)
@TypeConverters(FinanceConverters::class)
abstract class FinanceDatabase : RoomDatabase() {

    abstract fun entityDao(): FinancialEntityDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun monthlyEntryDao(): MonthlyEntryDao

    companion object {
        private const val NAME = "murus_finance.db"

        fun create(context: Context): FinanceDatabase {
            val appContext = context.applicationContext
            return Room.databaseBuilder(appContext, FinanceDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .addCallback(SeedCallback(appContext))
                .build()
        }
    }

    /** v2: rendas e investimentos mensais (salário, outros, investimento). */
    internal object MIGRATION_1_2 : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `monthly_entries` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `series_id` TEXT NOT NULL, " +
                    "`description` TEXT NOT NULL, `amount_cents` INTEGER NOT NULL, `kind` TEXT NOT NULL, " +
                    "`month` INTEGER NOT NULL, `is_recurring` INTEGER NOT NULL, " +
                    "`created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_monthly_entries_month` ON `monthly_entries` (`month`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_monthly_entries_series_id` ON `monthly_entries` (`series_id`)")
        }
    }

    /** v3: cor de cada pessoa, para diferenciar os gastos visualmente. */
    internal object MIGRATION_2_3 : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `financial_entities` ADD COLUMN `color_index` INTEGER")
        }
    }

    /** Instituições e responsáveis iniciais, com nomes no idioma do aparelho. */
    private class SeedCallback(private val context: Context) : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()
            fun insert(name: String, kind: EntityKind, closingDay: Int? = null, dueDay: Int? = null) {
                val values = ContentValues().apply {
                    put("name", name)
                    put("kind", kind.name)
                    put("closing_day", closingDay)
                    put("due_day", dueDay)
                    put("archived", 0)
                    put("created_at", now)
                    put("updated_at", now)
                }
                db.insert("financial_entities", SQLiteDatabase.CONFLICT_ABORT, values)
            }
            insert("Nubank", EntityKind.CARD, closingDay = 20, dueDay = 27)
            insert("Mercado Pago", EntityKind.CARD, closingDay = 20, dueDay = 27)
            insert(context.getString(R.string.finance_seed_mother), EntityKind.PERSON)
            insert(context.getString(R.string.finance_seed_father), EntityKind.PERSON)
        }
    }
}

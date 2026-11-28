package com.luizfb.myapplication.finance.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import androidx.room.TypeConverter
import com.luizfb.myapplication.finance.domain.model.EntityKind
import com.luizfb.myapplication.finance.domain.model.InvoiceStatus
import com.luizfb.myapplication.finance.domain.model.MonthlyEntryKind
import java.time.LocalDate
import java.time.YearMonth

/** Tabelas do Room. Ficam isoladas na camada de dados e são convertidas em modelos de domínio. */

@Entity(
    tableName = "financial_entities",
    indices = [Index("kind"), Index("archived")],
)
data class FinancialEntityRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: EntityKind,
    @ColumnInfo(name = "closing_day") val closingDay: Int?,
    @ColumnInfo(name = "due_day") val dueDay: Int?,
    val archived: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    /** Índice da cor da pessoa (v3). */
    @ColumnInfo(name = "color_index") val colorIndex: Int? = null,
)

@Entity(
    tableName = "invoice_cycles",
    foreignKeys = [
        ForeignKey(
            entity = FinancialEntityRecord::class,
            parentColumns = ["id"],
            childColumns = ["institution_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["institution_id", "month"], unique = true),
        Index("month"),
        Index("status"),
    ],
)
data class InvoiceCycleRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "institution_id") val institutionId: Long,
    val month: YearMonth,
    @ColumnInfo(name = "closing_date") val closingDate: LocalDate,
    @ColumnInfo(name = "due_date") val dueDate: LocalDate,
    val status: InvoiceStatus,
)

@Entity(
    tableName = "expenses",
    foreignKeys = [
        // Instituições com gastos não podem ser apagadas (são arquivadas).
        ForeignKey(
            entity = FinancialEntityRecord::class,
            parentColumns = ["id"],
            childColumns = ["institution_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = FinancialEntityRecord::class,
            parentColumns = ["id"],
            childColumns = ["person_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["billing_month", "institution_id"]),
        Index("installment_group_id"),
        Index("institution_id"),
        Index("person_id"),
    ],
)
data class ExpenseRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "installment_group_id") val installmentGroupId: String,
    val description: String,
    @ColumnInfo(name = "total_amount_cents") val totalAmountCents: Long,
    @ColumnInfo(name = "installment_amount_cents") val installmentAmountCents: Long,
    @ColumnInfo(name = "purchase_date") val purchaseDate: LocalDate,
    @ColumnInfo(name = "institution_id") val institutionId: Long,
    @ColumnInfo(name = "person_id") val personId: Long?,
    @ColumnInfo(name = "current_installment") val currentInstallment: Int,
    @ColumnInfo(name = "total_installments") val totalInstallments: Int,
    @ColumnInfo(name = "billing_month") val billingMonth: YearMonth,
    @ColumnInfo(name = "is_paid") val isPaid: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** Renda ou investimento de um mês. Séries recorrentes têm uma linha por mês. */
@Entity(
    tableName = "monthly_entries",
    indices = [Index("month"), Index("series_id")],
)
data class MonthlyEntryRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "series_id") val seriesId: String,
    val description: String,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    val kind: MonthlyEntryKind,
    val month: YearMonth,
    @ColumnInfo(name = "is_recurring") val isRecurring: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** Linha de [LedgerDao.observeMonthlyTotals]. */
data class MonthlyPersonTotalRow(
    val month: YearMonth,
    @ColumnInfo(name = "person_id") val personId: Long?,
    @ColumnInfo(name = "total_cents") val totalCents: Long,
)

/** Parcela com a instituição pagadora e o responsável resolvidos via @Relation. */
data class ExpenseWithParties(
    @Embedded val expense: ExpenseRecord,
    @Relation(parentColumn = "institution_id", entityColumn = "id")
    val institution: FinancialEntityRecord,
    @Relation(parentColumn = "person_id", entityColumn = "id")
    val person: FinancialEntityRecord?,
)

/** Datas como dia epoch e meses como `AAAAMM` — ordenáveis e indexáveis no SQLite. */
class FinanceConverters {
    @TypeConverter
    fun localDateToLong(value: LocalDate?): Long? = value?.toEpochDay()

    @TypeConverter
    fun longToLocalDate(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun yearMonthToInt(value: YearMonth?): Int? = value?.let { it.year * 100 + it.monthValue }

    @TypeConverter
    fun intToYearMonth(value: Int?): YearMonth? = value?.let { YearMonth.of(it / 100, it % 100) }
}

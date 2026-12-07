package pl.lokaty.engine

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class ReminderStage { SOON, DUE }

/** Przypomnienie o lokacie: SOON (kończy się za `daysLeft` dni) albo DUE (termin minął lub jest dziś; `daysLeft` ≤ 0). */
data class MaturityReminder(val key: String, val leg: LockedLeg, val stage: ReminderStage, val daysLeft: Long)

/**
 * Przypomnienia o kończących się lokatach i potrzebie założenia kolejnej. Czysta logika: dostaje daty, nie czyta zegara.
 * Każda lokata dostaje najwyżej dwa przypomnienia (SOON, potem DUE), każde tylko raz (klucze już wysłanych przychodzą z zewnątrz).
 */
object Maturity {
    /** Po tylu dniach od końca lokaty przestajemy przypominać (użytkownik prawdopodobnie już zdecydował). */
    const val OVERDUE_DAYS = 7L

    fun key(leg: LockedLeg, stage: ReminderStage) = "${leg.offerId}|${leg.start}|${leg.availableDate}#${stage.name}"

    fun reminders(legs: List<LockedLeg>, today: LocalDate, daysBefore: Int, alreadySent: Set<String>): List<MaturityReminder> =
        legs.mapNotNull { leg ->
            // Jeśli po tej lokacie zawarto już kolejną (start nie wcześniej niż jej koniec), nic nie przypominamy.
            if (legs.any { it !== leg && it.start >= leg.availableDate }) return@mapNotNull null
            val left = ChronoUnit.DAYS.between(today, leg.availableDate)
            val stage = when {
                left < -OVERDUE_DAYS -> return@mapNotNull null
                left <= 0 -> ReminderStage.DUE
                left <= daysBefore -> ReminderStage.SOON
                else -> return@mapNotNull null
            }
            val k = key(leg, stage)
            // Gdy wysłano już DUE, zaległe SOON nie ma sensu; to samo, gdy dane przypomnienie już poszło.
            if (k in alreadySent || key(leg, ReminderStage.DUE) in alreadySent) null else MaturityReminder(k, leg, stage, left)
        }.sortedBy { it.leg.availableDate }
}

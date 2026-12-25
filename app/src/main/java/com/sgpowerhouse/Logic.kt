package com.sgpowerhouse
import java.time.LocalDate

val PLANS = listOf(1, 2, 3, 6, 8, 10, 12)
data class Member(val id: Long = 0, val name: String, val phone: String, val batch: String,
    val plan: Int, val joined: LocalDate, val expiry: LocalDate, val pending: Int, val deleted: Boolean = false)
data class Payment(val id: Long = 0, val memberId: Long, val amount: Int, val months: Int,
    val date: LocalDate, val mode: String, val notes: String)
enum class Status(val label: String) { EXPIRED("Expired"), TODAY("Expiring Today"), SOON("Expiring Soon"), ACTIVE("Active") }

fun status(expiry: LocalDate, today: LocalDate, window: Int = 7) = when {
    expiry < today -> Status.EXPIRED
    expiry == today -> Status.TODAY
    expiry <= today.plusDays(window.toLong()) -> Status.SOON
    else -> Status.ACTIVE
}
/** Calendar months: 31 Jan + 1 month = last day of February. */
fun renewedExpiry(current: LocalDate, today: LocalDate, months: Int): LocalDate =
    maxOf(current, today).plusMonths(months.toLong())
fun newPending(oldPending: Int, fee: Int, paid: Int) = (oldPending + fee - paid).coerceAtLeast(0)
fun totalPending(members: List<Member>) = members.filter { !it.deleted }.sumOf { it.pending }
fun collected(payments: List<Payment>, today: LocalDate, months: Int) =
    payments.filter { it.date > today.minusMonths(months.toLong()) && it.date <= today }.sumOf { it.amount }
fun byMonth(payments: List<Payment>) = payments.groupBy { it.date.toString().take(7) }
    .mapValues { e -> e.value.sumOf { it.amount } }.toSortedMap(reverseOrder())
fun indianPhone(raw: String): String? {
    val d = raw.filter { it.isDigit() }
    return when {
        d.length == 10 -> "91$d"
        d.length == 11 && d.startsWith("0") -> "91" + d.drop(1)
        d.length == 12 && d.startsWith("91") -> d
        else -> null
    }
}

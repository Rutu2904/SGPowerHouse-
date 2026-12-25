package com.sgpowerhouse
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class LogicTest {
    private val t = LocalDate.parse("2026-12-25")
    private fun pay(date: LocalDate, amount: Int) = Payment(0, 1, amount, 1, date, "Cash", "")

    @Test fun boundaries() {
        assertEquals(Status.EXPIRED, status(t.minusDays(1), t))
        assertEquals(Status.TODAY, status(t, t))
        assertEquals(Status.SOON, status(t.plusDays(1), t))
        assertEquals(Status.SOON, status(t.plusDays(7), t))
        assertEquals(Status.ACTIVE, status(t.plusDays(8), t))
    }
    @Test fun renewal() {
        assertEquals(t.plusMonths(1), renewedExpiry(t.minusDays(30), t, 1))
        assertEquals(LocalDate.parse("2027-04-05"), renewedExpiry(LocalDate.parse("2027-01-05"), t, 3))
        assertEquals(LocalDate.parse("2027-02-28"), renewedExpiry(LocalDate.parse("2027-01-31"), t, 1))
    }
    @Test fun fees() {
        assertEquals(700, newPending(200, 1000, 500))
        assertEquals(0, newPending(0, 500, 600))
        val m = Member(1, "A", "9876543210", "Morning", 1, t, t, 300)
        assertEquals(300, totalPending(listOf(m, m.copy(pending = 900, deleted = true))))
    }
    @Test fun collections() {
        for (n in PLANS) {
            val edge = t.minusMonths(n.toLong())
            val list = listOf(pay(t, 100), pay(edge.plusDays(1), 10), pay(edge, 1), pay(t.plusDays(1), 5))
            assertEquals("$n months", 110, collected(list, t, n))
        }
    }
    @Test fun phone() {
        assertEquals("919876543210", indianPhone("98765 43210"))
        assertEquals("919876543210", indianPhone("+91-9876543210"))
        assertNull(indianPhone("12345"))
    }
}

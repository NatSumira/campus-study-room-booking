package edu.study;

import java.time.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class BookingTest {
    final LocalDate day=LocalDate.of(2026,12,22);
    final LocalDateTime start=day.atTime(8,0);
    final Booking b=new Booking(new Account(),new Room(),1,day,Slot.AM,start.minusHours(2));

    @Test void earlyBoundary() {
        assertFalse(b.canCheckIn(start.minusMinutes(15).minusSeconds(1)));
        assertTrue(b.canCheckIn(start.minusMinutes(15)));
    }
    @Test void deadline() {
        assertTrue(b.canCheckIn(start.plusMinutes(15).minusSeconds(1)));
        assertFalse(b.canCheckIn(start.plusMinutes(15)));
        b.advance(start.plusMinutes(15));
        assertEquals("MISSED",b.status);
        assertNull(b.active);
    }
    @Test void occupiedUntilEnd() {
        b.checkIn(start);
        b.advance(day.atTime(11,59,59));
        assertEquals("IN_USE",b.status);
        b.advance(day.atTime(12,0));
        assertEquals("DONE",b.status);
        assertNull(b.active);
    }
    @Test void walkIn() {
        var w=new Booking(b.owner,b.room,2,day,Slot.AM,start);
        assertEquals("IN_USE",w.status);
        assertEquals(start,w.checkedAt);
    }
    @Test void cancelledRemainsCancelled() {
        b.close("CANCELLED");
        b.advance(day.atTime(13,0));
        assertEquals("CANCELLED",b.status);
        assertFalse(b.canCheckIn(start));
        assertNull(b.active);
    }
}

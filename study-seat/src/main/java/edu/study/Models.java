package edu.study;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.springframework.data.jpa.repository.*;

@Entity
class Account {
    @Id String username; @Version Long revision;
    String password;
    String role;
    protected Account() {}
    Account(String username, String password, String role) {
        this.username = username;
        this.password = password;
        this.role = role;
    }
}

@Entity
class Room {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(unique=true) String name;
    String location;
    int capacity;
    boolean enabled = true;
    protected Room() {}
    Room(String name, String location, int capacity) {
        this.name = name;
        this.location = location;
        this.capacity = capacity;
    }
}

enum Slot {
    AM(8,12,"上午"), PM(13,17,"下午"), EV(18,22,"晚间");
    final int start, end;
    final String label;
    Slot(int start, int end, String label) {
        this.start=start;
        this.end=end;
        this.label=label;
    }
    LocalDateTime begins(LocalDate day) { return day.atTime(start,0); }
    LocalDateTime ends(LocalDate day) { return day.atTime(end,0); }
}

@Entity
@Table(uniqueConstraints={
    @UniqueConstraint(name="uk_seat",columnNames={"room_id","seat_no","study_day","slot","active"}),
    @UniqueConstraint(name="uk_user",columnNames={"owner_name","study_day","slot","active"})
}, indexes=@Index(name="ix_day",columnList="study_day,slot"))
class Booking {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @ManyToOne(optional=false) @JoinColumn(name="room_id") Room room;
    @ManyToOne(optional=false) @JoinColumn(name="owner_name") Account owner;
    @Column(name="seat_no") int seat;
    @Column(name="study_day") LocalDate day;
    @Enumerated(EnumType.STRING) Slot slot;
    String status;
    // 两组唯一键仅约束有效占用。终态写 NULL，可保留多条历史。
    Boolean active = true;
    @Version long version;
    LocalDateTime createdAt;
    LocalDateTime checkedAt;
    protected Booking() {}
    Booking(Account owner, Room room, int seat, LocalDate day, Slot slot, LocalDateTime now) {
        this.owner=owner;
        this.room=room;
        this.seat=seat;
        this.day=day;
        this.slot=slot;
        this.createdAt=now;
        status="BOOKED";
        if (!now.isBefore(slot.begins(day))) checkIn(now);
    }

    boolean canCheckIn(LocalDateTime now) {
        return status.equals("BOOKED") && !now.isBefore(slot.begins(day).minusMinutes(15))
            && now.isBefore(slot.begins(day).plusMinutes(15));
    }
    void checkIn(LocalDateTime now) {
        checkedAt=now;
        status="IN_USE";
    }
    void close(String reason) {
        status=reason;
        active=null;
    }
    void advance(LocalDateTime now) {
        if (status.equals("BOOKED") && !now.isBefore(slot.begins(day).plusMinutes(15))) close("MISSED");
        if (status.equals("IN_USE") && !now.isBefore(slot.ends(day))) close("DONE");
    }
}

interface Accounts extends JpaRepository<Account,String> {}
interface Rooms extends JpaRepository<Room,Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select r from Room r where r.id=?1")
    Optional<Room> lock(long id);
}
interface Bookings extends JpaRepository<Booking,Long> {
    List<Booking> findByDayOrderByIdDesc(LocalDate day);
    List<Booking> findByOwnerUsernameOrderByIdDesc(String username);
    List<Booking> findByActiveTrueAndDayLessThanEqual(LocalDate day);
    boolean existsByRoomIdAndActiveTrue(long id);
}



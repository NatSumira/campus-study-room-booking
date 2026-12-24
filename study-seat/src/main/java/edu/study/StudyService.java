package edu.study;

import java.time.*;
import java.util.*;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional
class StudyService {
    private final Accounts users;
    private final Rooms rooms;
    private final Bookings records;
    private final Clock clock;

    StudyService(Accounts users, Rooms rooms, Bookings records, Clock clock) {
        this.users=users;
        this.rooms=rooms;
        this.records=records;
        this.clock=clock;
    }

    record Receipt(long id, String username, String room, String location, int seat, LocalDate day,
                   Slot slot, String status, boolean canCheckIn, LocalDateTime createdAt, LocalDateTime checkedAt) {}
    record Place(long id, String name, String location, int capacity, boolean enabled,
                 List<Integer> taken, int dailyCount, int arrivals, int missed) {}

    private Receipt view(Booking b, LocalDateTime now) {
        return new Receipt(b.id,b.owner.username,b.room.name,b.room.location,b.seat,b.day,b.slot,
            b.status,b.canCheckIn(now),b.createdAt,b.checkedAt);
    }

    @Scheduled(fixedDelay=60000)
    public void sweep() {
        refresh(LocalDateTime.now(clock));
    }
    private void refresh(LocalDateTime now) {
        records.findByActiveTrueAndDayLessThanEqual(now.toLocalDate()).forEach(b->b.advance(now));
        records.flush();
    }
    private Room locked(long id) {
        return rooms.lock(id).orElseThrow(()->new ResponseStatusException(NOT_FOUND,"找不到自习室"));
    }
    private void checkDay(LocalDate day, LocalDate today) {
        if(day.isBefore(today)||day.isAfter(today.plusDays(6)))
            throw new ResponseStatusException(BAD_REQUEST,"仅能预约今天起七天内的座位");
    }

    public Receipt reserve(String user, long id, int seat, LocalDate day, Slot slot) {
        var room=locked(id);
        var now=LocalDateTime.now(clock);
        checkDay(day,now.toLocalDate());
        if(!room.enabled) throw new ResponseStatusException(CONFLICT,"该自习室暂停开放");
        if(seat<1||seat>room.capacity) throw new ResponseStatusException(BAD_REQUEST,"座号超出范围");
        if(!now.isBefore(slot.ends(day))) throw new ResponseStatusException(CONFLICT,"时段已结束");
        refresh(now);
        var b=new Booking(users.findById(user).orElseThrow(),room,seat,day,slot,now);
        return view(records.saveAndFlush(b),now);
    }

    public Receipt change(String user, long id, String action) {
        var b=records.findById(id).orElseThrow(()->new ResponseStatusException(NOT_FOUND,"记录不存在"));
        if(!b.owner.username.equals(user)) throw new ResponseStatusException(FORBIDDEN,"仅本人可操作");
        var now=LocalDateTime.now(clock);
        b.advance(now);
        if("check-in".equals(action) && b.canCheckIn(now)) b.checkIn(now);
        else if("cancel".equals(action) && b.status.equals("BOOKED")) b.close("CANCELLED");
        else if("leave".equals(action) && b.status.equals("IN_USE")) b.close("DONE");
        else throw new ResponseStatusException(CONFLICT,"当前状态或时间不允许此操作，请刷新");
        return view(b,now);
    }

    public List<Receipt> history(String user,LocalDate day) {
        var now=LocalDateTime.now(clock);
        refresh(now);
        var list=user==null?records.findByDayOrderByIdDesc(day):records.findByOwnerUsernameOrderByIdDesc(user);
        return list.stream().map(b->view(b,now)).toList();
    }

    public List<Place> places(LocalDate day, Slot slot, boolean admin) {
        var now=LocalDateTime.now(clock);
        if(!admin) checkDay(day,now.toLocalDate());
        refresh(now);
        var all=records.findByDayOrderByIdDesc(day);
        return rooms.findAll(Sort.by("id")).stream().filter(r->admin||r.enabled).map(r->{
            var rows=all.stream().filter(b->b.room.id.equals(r.id)).toList();
            var taken=rows.stream().filter(b->b.slot==slot && Boolean.TRUE.equals(b.active)).map(b->b.seat).toList();
            int count=0,arrivals=0,missed=0;
            if(admin) for(var b:rows) {
                if(!b.status.equals("CANCELLED")) count++;
                if(b.checkedAt!=null) arrivals++;
                if(b.status.equals("MISSED")) missed++;
            }
            return new Place(r.id,r.name,r.location,r.capacity,r.enabled,taken,count,arrivals,missed);
        }).toList();
    }

    public void create(String name,String location,int capacity) {
        rooms.saveAndFlush(new Room(name.strip(),location.strip(),capacity));
    }
    public void toggle(long id,boolean enabled) {
        Room room=locked(id);
        sweep();
        if(!enabled && records.existsByRoomIdAndActiveTrue(id))
            throw new ResponseStatusException(CONFLICT,"仍有有效预约，暂不能停用");
        room.enabled=enabled;
    }
}

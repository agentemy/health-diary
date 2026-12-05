package com.example.healthdiary.history;

import com.example.healthdiary.Records;
import java.security.Principal;
import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
@EnableScheduling
@RequestMapping("/api/reminders")
public class Reminders {
    public record Schedule(@NotBlank @Size(max=150) String medicine,@NotNull LocalTime time,
        @NotNull LocalDate start,@NotNull LocalDate end,@NotBlank String zone){}
    public record Notice(String medicine, LocalDateTime time,String delivery){}
    private final RemindersQueries queries;
    private final Records<Schedule> schedules;
    private final ReminderNotifications notifications;
    private final ApplicationEventPublisher events;

    public Reminders(RemindersQueries queries, ReminderNotifications notifications, ApplicationEventPublisher events) {
        this.queries = queries;
        this.schedules = queries.schedules;
        this.notifications = notifications;
        this.events = events;
    }
    @GetMapping public List<Records.Row<Schedule>> list(Principal p){return queries.list(p.getName());}
    @PostMapping public synchronized void add(Principal p,@Valid @RequestBody Schedule s){
        try { ZoneId.of(s.zone()); } catch(DateTimeException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST);}
        if(s.end().isBefore(s.start())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        schedules.save(p.getName(),null,s);
    }
    @DeleteMapping("/{id}") public synchronized void remove(Principal p,@PathVariable UUID id){
        schedules.remove(p.getName(),id);
    }
    @GetMapping("/notices") public synchronized List<Notice> notices(Principal p){
        return notifications.latest(p.getName());
    }
    @Scheduled(fixedDelay=5000) public synchronized void tick(){
        for(String owner:schedules.owners()) for(var row:schedules.all(owner)){
            var s=row.data(); var now=ZonedDateTime.now(ZoneId.of(s.zone())); var day=now.toLocalDate();
            if(day.isBefore(s.start()) || day.isAfter(s.end())
                || !now.toLocalTime().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).equals(s.time().withSecond(0).withNano(0))) continue;
            events.publishEvent(new ReminderDue(owner, row.id(), day, s.medicine(), now.toLocalDateTime()));
        }
    }
}

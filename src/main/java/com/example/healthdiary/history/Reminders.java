package com.example.healthdiary.history;

import com.example.healthdiary.Records;
import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.history.api.MedicationSchedules.Schedule;
import com.example.healthdiary.notifications.api.ReminderDue;
import java.security.Principal;
import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
@EnableScheduling
@RequestMapping("/api/reminders")
public class Reminders {
    private final RemindersQueries queries;
    private final Records<Schedule> schedules;
    private final ApplicationEventPublisher events;

    public Reminders(RemindersQueries queries, ApplicationEventPublisher events) {
        this.queries = queries;
        this.schedules = queries.schedules;
        this.events = events;
    }
    @GetMapping public List<Row<Schedule>> list(Principal p){return queries.list(p.getName());}
    @PostMapping public synchronized void add(Principal p,@Valid @RequestBody Schedule s){
        try { ZoneId.of(s.zone()); } catch(DateTimeException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST);}
        if(s.end().isBefore(s.start())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        schedules.save(p.getName(),null,s);
    }
    @DeleteMapping("/{id}") public synchronized void remove(Principal p,@PathVariable UUID id){
        schedules.remove(p.getName(),id);
    }
    @Scheduled(fixedDelay=5000) public synchronized void tick(){
        Instant instant = Instant.now();
        LocalDate utcDate = LocalDate.ofInstant(instant, ZoneOffset.UTC);
        for(var row : schedules.scheduledCandidates("start_date <= ? AND end_date >= ?",
                utcDate.plusDays(1), utcDate.minusDays(1))){
            var s=row.data(); var now=instant.atZone(ZoneId.of(s.zone())); var day=now.toLocalDate();
            if(day.isBefore(s.start()) || day.isAfter(s.end())
                || !now.toLocalTime().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).equals(s.time().withSecond(0).withNano(0))) continue;
            events.publishEvent(new ReminderDue(row.owner(), row.id(), day, s.medicine(), now.toLocalDateTime()));
        }
    }
}

package com.example.healthdiary.history;

import com.example.healthdiary.Records;
import java.security.Principal;
import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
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
    private final Records<Schedule> schedules = new Records<>();
    private final Map<UUID,LocalDate> last = new HashMap<>();
    private final Map<String,Deque<Notice>> notices = new HashMap<>();
    private final Set<String> owners = new HashSet<>();
    private final ObjectProvider<JavaMailSender> sender;
    private final String recipient;
    public Reminders(ObjectProvider<JavaMailSender> sender,@Value("${diary.email:}") String recipient){
        this.sender=sender; this.recipient=recipient;
    }
    @GetMapping public List<Records.Row<Schedule>> list(Principal p){return schedules.all(p.getName());}
    @PostMapping public synchronized void add(Principal p,@Valid @RequestBody Schedule s){
        try { ZoneId.of(s.zone()); } catch(DateTimeException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST);}
        if(s.end().isBefore(s.start())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        owners.add(p.getName()); schedules.save(p.getName(),null,s);
    }
    @DeleteMapping("/{id}") public synchronized void remove(Principal p,@PathVariable UUID id){
        schedules.remove(p.getName(),id); last.remove(id);
    }
    @GetMapping("/notices") public synchronized List<Notice> notices(Principal p){
        return List.copyOf(notices.getOrDefault(p.getName(),new ArrayDeque<>()));
    }
    @Scheduled(fixedDelay=5000) public synchronized void tick(){
        for(String owner:owners) for(var row:schedules.all(owner)){
            var s=row.data(); var now=ZonedDateTime.now(ZoneId.of(s.zone())); var day=now.toLocalDate();
            if(day.isBefore(s.start()) || day.isAfter(s.end()) || day.equals(last.get(row.id()))
                || !now.toLocalTime().truncatedTo(java.time.temporal.ChronoUnit.MINUTES).equals(s.time().withSecond(0).withNano(0))) continue;
            last.put(row.id(),day);
            String delivery="В приложении";
            var mail=sender.getIfAvailable();
            if(mail!=null && !recipient.isBlank()){
                var msg=new SimpleMailMessage(); msg.setTo(recipient); msg.setSubject("Дневник здоровья");
                msg.setText("Запланировано напоминание. Подробности в личном дневнике.");
                try {mail.send(msg); delivery="Отправлено по почте";} catch(MailException e){delivery="Ошибка отправки письма";}
            }
            var queue=notices.computeIfAbsent(owner,k->new ArrayDeque<>());
            queue.addFirst(new Notice(s.medicine(),now.toLocalDateTime(),delivery));
            if(queue.size()>100) queue.removeLast();
        }
    }
}

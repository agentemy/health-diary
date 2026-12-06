package com.example.healthdiary.history;

import com.example.healthdiary.Records;
import com.example.healthdiary.shared.api.Row;
import com.example.healthdiary.history.HistoryQueries.Entry;
import com.example.healthdiary.history.api.Visits.Visit;
import java.io.IOException;
import java.security.Principal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/visits")
public class History {
    private final HistoryQueries queries;
    private final Records<Entry> entries;

    public History(HistoryQueries queries) {
        this.queries = queries;
        this.entries = queries.entries;
    }

    @GetMapping public List<Row<Visit>> list(Principal user) {
        return queries.list(user.getName());
    }
    @PostMapping public synchronized void save(Principal user, @RequestParam(required=false) UUID id,
            @RequestParam LocalDate date, @RequestParam String doctor, @RequestParam String note,
            @RequestParam(required=false) MultipartFile file) throws IOException {
        if (doctor.isBlank() || doctor.length()>160 || note.length()>4000)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        byte[] pdf = id == null ? null : entries.get(user.getName(), id).pdf();
        if (file != null && !file.isEmpty()) {
            pdf = file.getBytes();
            if (pdf.length < 5 || !new String(pdf,0,5,java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-"))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Требуется PDF");
        }
        entries.save(user.getName(), id, new Entry(new Visit(date, doctor.strip(), note.strip(), pdf != null), pdf));
    }
    @GetMapping("/{id}/pdf") public ResponseEntity<byte[]> file(Principal user, @PathVariable UUID id) {
        byte[] pdf = entries.get(user.getName(),id).pdf();
        if (pdf == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
            .header("Content-Disposition","attachment; filename=visit.pdf").body(pdf);
    }
    @DeleteMapping("/{id}") public void delete(Principal p,@PathVariable UUID id){ entries.remove(p.getName(),id); }
}

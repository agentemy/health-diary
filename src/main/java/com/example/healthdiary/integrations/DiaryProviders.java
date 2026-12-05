package com.example.healthdiary.integrations;

import com.example.healthdiary.monitoring.Monitoring;
import com.example.healthdiary.nutrition.Nutrition;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/providers")
public class DiaryProviders {
    public record Food(String food, double grams, double kcal, double protein, double fat, double carbs) {}
    public record Description(@NotBlank @Size(max=1000) String text) {}
    private final ObjectMapper json;
    private final Monitoring monitoring;
    private final Nutrition nutrition;
    private final HttpClient http = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(6)).build();
    private final String key, scope, model, agent, searchUrl, oauthUrl, chatUrl;
    private String token;
    private long expires;
    private final Deque<Instant> searches = new ArrayDeque<>();

    public DiaryProviders(ObjectMapper json, Monitoring monitoring, Nutrition nutrition,
            @Value("${GIGACHAT_AUTH_KEY:}") String key,
            @Value("${GIGACHAT_SCOPE:GIGACHAT_API_PERS}") String scope,
            @Value("${GIGACHAT_MODEL:GigaChat-2}") String model,
            @Value("${OFF_USER_AGENT:HealthDiary/1.1 (local coursework)}") String agent,
            @Value("${diary.providers.search-url:https://world.openfoodfacts.org/cgi/search.pl}") String searchUrl,
            @Value("${diary.providers.oauth-url:https://ngw.devices.sberbank.ru:9443/api/v2/oauth}") String oauthUrl,
            @Value("${diary.providers.chat-url:https://api.giga.chat/v1/chat/completions}") String chatUrl) {
        this.searchUrl=searchUrl; this.oauthUrl=oauthUrl; this.chatUrl=chatUrl;
        this.json=json; this.monitoring=monitoring; this.nutrition=nutrition;
        this.key=key; this.scope=scope; this.model=model; this.agent=agent;
    }

    private JsonNode send(HttpRequest.Builder request) {
        try {
            var response=http.send(request.timeout(Duration.ofSeconds(25)).build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode()==429) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
            if (response.statusCode()/100!=2) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
            return json.readTree(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        } catch (java.io.IOException | tools.jackson.core.JacksonException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        }
    }

    private synchronized void reserveSearch() {
        var now=Instant.now();
        while (!searches.isEmpty() && !searches.peekFirst().isAfter(now.minusSeconds(60))) searches.removeFirst();
        if (searches.size()>=10) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        searches.addLast(now);
    }

    @GetMapping("/products")
    public List<Food> products(@RequestParam String q) {
        if (q.isBlank() || q.length()>100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        reserveSearch();
        String url=searchUrl+"?action=process&search_simple=1&json=1&page_size=24&fields=product_name,brands,nutriments&search_terms="
                +URLEncoder.encode(q.strip(),StandardCharsets.UTF_8);
        var data=send(HttpRequest.newBuilder(URI.create(url)).header("User-Agent",agent).GET());
        if (!data.path("products").isArray()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        List<Food> list=new ArrayList<>();
        for (var item:data.path("products")) {
            var n=item.path("nutriments");
            String name=item.path("product_name").asString("").strip();
            String brand=item.path("brands").asString("").strip();
            if (!brand.isEmpty()) name=name+" · "+brand;
            if (item.path("product_name").asString("").isBlank()) continue;
            try {
                list.add(new Food(name.substring(0,Math.min(150,name.length())),100,
                    number(n,"energy-kcal_100g"),number(n,"proteins_100g"),number(n,"fat_100g"),number(n,"carbohydrates_100g")));
            } catch (IllegalArgumentException incomplete) { /* Only offer complete labels. */ }
        }
        return list;
    }

    private static double number(JsonNode node,String field) {
        double n=node.path(field).asDouble(Double.NaN);
        if (!Double.isFinite(n) || n<0) throw new IllegalArgumentException(field);
        return n;
    }

    private synchronized String accessToken() {
        if (key.isBlank()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        if (token!=null && System.currentTimeMillis()+60000<expires) return token;
        var auth=send(HttpRequest.newBuilder(URI.create(oauthUrl))
            .header("Authorization","Basic "+key).header("RqUID",UUID.randomUUID().toString())
            .header("Accept","application/json").header("Content-Type","application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString("scope="+URLEncoder.encode(scope,StandardCharsets.UTF_8))));
        String issued=auth.path("access_token").asString("");
        long expiration=auth.path("expires_at").asLong(0);
        // The API documentation shows Unix seconds; accept milliseconds as well.
        if (expiration < 100_000_000_000L) expiration *= 1000;
        if (issued.isBlank() || expiration <= System.currentTimeMillis())
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        token=issued;
        expires=expiration;
        return token;
    }

    private String chat(String instruction, String input) {
        var messages=List.of(Map.of("role","system","content",instruction),Map.of("role","user","content",input));
        var answer=send(HttpRequest.newBuilder(URI.create(chatUrl))
            .header("Authorization","Bearer "+accessToken()).header("Content-Type","application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("model",model,"messages",messages,"max_tokens",400)))));
        String content=answer.path("choices").path(0).path("message").path("content").asString("").strip();
        if (content.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        return content;
    }

    @PostMapping("/estimate")
    public Food estimate(@Valid @RequestBody Description body) {
        String reply=chat("Оцени один приём пищи. Верни только JSON с названием food (до 150 символов), "
            +"общей массой порции grams и числами kcal, protein, fat, carbs строго НА 100 Г всего блюда. "
            +"Если описание не содержит еды или оценка невозможна, верни {}.", body.text());
        try {
            var n=json.readTree(reply.replaceFirst("^" + "```(?:json)?\\s*","").replaceFirst("\\s*```$",""));
            String food=n.path("food").asString("").strip();
            var result=new Food(food,number(n,"grams"),number(n,"kcal"),number(n,"protein"),number(n,"fat"),number(n,"carbs"));
            if (food.isEmpty() || food.length()>150 || result.grams()<=0 || result.kcal()>1000 ||
                result.protein()>100 || result.fat()>100 || result.carbs()>100) throw new IllegalArgumentException();
            return result;
        } catch (RuntimeException e) { throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY); }
    }

    @PostMapping("/summary")
    public Map<String,String> summary(Principal user,@RequestParam LocalDate from,@RequestParam LocalDate to) {
        if (from.isAfter(to)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var stats=new TreeMap<String,DoubleSummaryStatistics>();
        for (var row:monitoring.list(user)) {
            var m=row.data();
            if (!m.time().toLocalDate().isBefore(from) && !m.time().toLocalDate().isAfter(to))
                stats.computeIfAbsent(m.metric().name(),k->new DoubleSummaryStatistics()).accept(m.value());
        }
        List<String> facts=new ArrayList<>();
        stats.forEach((metric,s)->facts.add(String.format(Locale.ROOT,"%s count=%d min=%.2f max=%.2f mean=%.2f",
            metric,s.getCount(),s.getMin(),s.getMax(),s.getAverage())));
        int meals=0; double[] totals=new double[4];
        for (var row:nutrition.list(user)) {
            var date=row.data().portion().time().toLocalDate();
            if (date.isBefore(from) || date.isAfter(to)) continue;
            meals++;
            for (int i=0;i<4;i++) totals[i]+=row.data().totals()[i];
        }
        if (meals>0) facts.add("Порций: "+meals+", сумма ккал, белков, жиров, углеводов за период: "+Arrays.toString(totals));
        if (facts.isEmpty()) return Map.of("text","За период нет измерений и записей питания.");
        return Map.of("text",chat("На русском кратко перескажи агрегаты дневника за период в 2–3 предложениях. "
            +"PULSE — уд/мин, SYS и DIA — мм рт. ст., GLUCOSE — ммоль/л. Описывай только зарегистрированные числа. "
            +"Без медицинских выводов, норм, диагнозов, тенденций и рекомендаций.",String.join("\n",facts)));
    }
}

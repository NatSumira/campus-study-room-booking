package edu.study;

import java.security.Principal;
import java.time.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.converter.HttpMessageNotReadableException;

@RestController
@RequestMapping("/api")
class Api {
    private final StudyService service;
    private final Accounts users;
    private final PasswordEncoder passwords;
    private final Clock clock;

    Api(StudyService service,Accounts users,PasswordEncoder passwords,Clock clock) {
        this.service=service;
        this.users=users;
        this.passwords=passwords;
        this.clock=clock;
    }

    record Signup(@NotNull @Pattern(regexp="[a-zA-Z0-9_]{3,24}") String username,
                  @NotNull @Pattern(regexp="[!-~]{8,64}") String password) {}
    record Request(@Positive long roomId,@Positive int seat,@NotNull LocalDate day,@NotNull Slot slot) {}
    record NewRoom(@NotBlank @Size(max=30) String name,@NotBlank @Size(max=50) String location,
                   @Min(6) @Max(120) int capacity) {}
    record Switch(@NotNull Boolean enabled) {}

    @GetMapping("/token") Object token(CsrfToken token) { return Map.of("token",token.getToken()); }
    @GetMapping("/me") Object me(Principal p) {
        var a=users.findById(p.getName()).orElseThrow();
        return Map.of("username",a.username,"role",a.role,"now",LocalDateTime.now(clock),
            "slots",Arrays.stream(Slot.values()).map(s->Map.of("key",s,"label",s.label,"start",s.start,"end",s.end)).toList());
    }

    @PostMapping("/register") Object register(@Valid @RequestBody Signup s) {
        var name=s.username.toLowerCase(Locale.ROOT);
        if(users.existsById(name)) throw new ResponseStatusException(HttpStatus.CONFLICT,"账号已存在");
        users.saveAndFlush(new Account(name,passwords.encode(s.password),"STUDENT"));
        return Map.of("message","注册成功");
    }

    @GetMapping("/rooms") Object rooms(@RequestParam LocalDate day,@RequestParam Slot slot) {
        return service.places(day,slot,false);
    }
    @PostMapping("/bookings") Object reserve(Principal p,@Valid @RequestBody Request r) {
        return service.reserve(p.getName(),r.roomId,r.seat,r.day,r.slot);
    }
    @GetMapping("/bookings") Object mine(Principal p) { return service.history(p.getName(),null); }
    @PostMapping("/bookings/{id}/{action}") Object change(Principal p,@PathVariable long id,@PathVariable String action) {
        return service.change(p.getName(),id,action);
    }

    @GetMapping("/admin/rooms") Object stats(@RequestParam LocalDate day,@RequestParam Slot slot) {
        return service.places(day,slot,true);
    }
    @GetMapping("/admin/bookings") Object list(@RequestParam LocalDate day) {
        return service.history(null,day);
    }
    @PostMapping("/admin/rooms") Object add(@Valid @RequestBody NewRoom room) {
        service.create(room.name,room.location,room.capacity);
        return Map.of("message","已添加自习室");
    }
    @PatchMapping("/admin/rooms/{id}") Object toggle(@PathVariable long id,@Valid @RequestBody Switch s) {
        service.toggle(id,s.enabled);
        return Map.of("message","开放状态已更新");
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> business(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("message",e.getReason()));
    }
    @ExceptionHandler({MethodArgumentNotValidException.class,MethodArgumentTypeMismatchException.class,
        HttpMessageNotReadableException.class,org.springframework.web.bind.MissingServletRequestParameterException.class})
    ResponseEntity<?> invalid() {
        return ResponseEntity.badRequest().body(Map.of("message","请检查必填项、日期、时段或取值范围"));
    }
    @ExceptionHandler({DataIntegrityViolationException.class,ConcurrencyFailureException.class})
    ResponseEntity<?> conflict(Exception e) {
        String msg=e instanceof ConcurrencyFailureException?"数据刚刚变更，请刷新后重试":"座位已被占用、同一时段已有预约或名称重复";
        return ResponseEntity.status(409).body(Map.of("message",msg));
    }
}

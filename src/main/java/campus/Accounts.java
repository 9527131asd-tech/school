package campus;
import java.security.*;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api")
public class Accounts {
    final JdbcTemplate db;
    private final String invite;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();
    Accounts(JdbcTemplate db,@Value("${ORGANIZER_INVITE:}") String invite) { this.db=db; this.invite=invite; }
    record Login(@NotBlank @Pattern(regexp="[a-zA-Z0-9_]{3,40}") String username,
                 @NotNull @Pattern(regexp="[ -~]{8,64}") String password, String invite) {}
    public record User(long id,String username,boolean organizer,String tags) {}
    static ResponseStatusException error(HttpStatus code,String msg) { return new ResponseStatusException(code,msg); }
    static long now() { return System.currentTimeMillis()/1000; }
    private static String digest(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
        catch(NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    @PostMapping("/register") @Transactional
    public Map<String,Object> register(@Valid @RequestBody Login form) {
        boolean organizer = form.invite()!=null && !form.invite().isBlank();
        if (organizer && !form.invite().equals(invite)) throw error(HttpStatus.FORBIDDEN,"组织者邀请码无效");
        try { db.update("INSERT INTO users(username,password_hash,organizer) VALUES(?,?,?)",form.username(),passwords.encode(form.password()),organizer); }
        catch(DuplicateKeyException e) { throw error(HttpStatus.CONFLICT,"账号已存在"); }
        return login(form);
    }
    @PostMapping("/login")
    public Map<String,Object> login(@Valid @RequestBody Login f) {
        var rows=db.queryForList("SELECT * FROM users WHERE username=?",f.username());
        if(rows.isEmpty() || !passwords.matches(f.password(),(String)rows.get(0).get("password_hash"))) throw error(HttpStatus.UNAUTHORIZED,"账号或密码有误");
        byte[] bytes=new byte[32]; new SecureRandom().nextBytes(bytes);
        String token=HexFormat.of().formatHex(bytes);
        db.update("INSERT INTO sessions VALUES(?,?,?)",digest(token),rows.get(0).get("id"),now()+86400);
        return Map.of("token",token,"user",user("Bearer "+token));
    }
    @GetMapping("/me")
    public User user(@RequestHeader(value="Authorization",defaultValue="") String header) {
        if(!header.startsWith("Bearer ")) throw error(HttpStatus.UNAUTHORIZED,"请登录");
        return db.query("SELECT u.* FROM users u JOIN sessions s ON u.id=s.user_id WHERE token=? AND expires>?",
            (r,n)->new User(r.getLong("id"),r.getString("username"),r.getBoolean("organizer"),r.getString("tags")),
            digest(header.substring(7)),now()).stream().findFirst().orElseThrow(()->error(HttpStatus.UNAUTHORIZED,"请重新登录"));
    }
    record Interests(@NotNull @Size(max=250) String tags) {}
    @PutMapping("/me/interests")
    public User interests(@RequestHeader("Authorization") String h,@Valid @RequestBody Interests f) {
        db.update("UPDATE users SET tags=? WHERE id=?",Rules.tags(f.tags()),user(h).id()); return user(h);
    }
    @PostMapping("/logout")
    public void logout(@RequestHeader("Authorization") String h) {
        user(h);db.update("DELETE FROM sessions WHERE token=?",digest(h.substring(7)));
    }
}

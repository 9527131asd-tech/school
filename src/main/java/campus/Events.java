package campus;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static campus.Accounts.*;

@RestController @RequestMapping("/api/events")
public class Events {
    private final Accounts accounts;
    private final Activities activities;
    private final JdbcTemplate db;
    Events(Accounts accounts, Activities activities, JdbcTemplate db) {
        this.accounts=accounts; this.activities=activities; this.db=db;
    }
    record Form(@NotBlank @Size(max=100) String title,@NotNull @Size(max=1500) String details,
                @NotBlank @Size(max=100) String venue,@NotNull @Size(max=250) String tags,
                @NotNull Long starts,@NotNull Long closes,@NotNull Long opens,@NotNull Long ends,
                @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
                @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng,
                @Min(1) @Max(2000) int radius,@Min(1) @Max(10000) int capacity) {}
    record Point(@NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
                 @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng) {}

    private Activity require(long id) {
        var a=activities.selectById(id);
        if(a==null) throw error(HttpStatus.NOT_FOUND,"活动不存在");
        return a;
    }
    private Activity lock(long id) {
        if(db.queryForList("SELECT id FROM activities WHERE id=? FOR UPDATE",Long.class,id).isEmpty())
            throw error(HttpStatus.NOT_FOUND,"活动不存在");
        return require(id);
    }
    private void owner(Activity a, User u) {
        if(a.owner!=u.id() || !u.organizer()) throw error(HttpStatus.FORBIDDEN,"仅活动组织者可操作");
    }
    private int count(long event) {
        return db.queryForObject("SELECT COUNT(*) FROM enrollments WHERE event_id=?",Integer.class,event);
    }
    @PostMapping @Transactional
    public Activity create(@RequestHeader("Authorization") String h,@Valid @RequestBody Form f) {
        User u=accounts.user(h);
        if(!u.organizer()) throw error(HttpStatus.FORBIDDEN,"需要组织者权限");
        if(f.closes()<now() || f.closes()>f.starts() || f.opens()>f.starts() || f.starts()>f.ends())
            throw error(HttpStatus.BAD_REQUEST,"请核对报名截止、开始时间与签到时段");
        var a=new Activity(); a.owner=u.id(); a.title=f.title().trim(); a.venue=f.venue().trim();
        a.details=f.details(); a.tags=Rules.tags(f.tags()); a.capacity=f.capacity(); a.radius=f.radius();
        a.starts=f.starts(); a.closes=f.closes(); a.opens=f.opens(); a.ends=f.ends();
        a.lat=f.lat(); a.lng=f.lng(); a.listed=true;
        activities.insert(a); return a;
    }
    @GetMapping
    public List<Map<String,Object>> list(@RequestHeader("Authorization") String h,@RequestParam(defaultValue="recommended") String mode) {
        User u=accounts.user(h);
        String where=switch(mode) {
            case "recommended" -> " WHERE a.listed=1 AND a.closes>=? AND a.starts>=? AND mine.user_id IS NULL";
            case "mine" -> " WHERE mine.user_id IS NOT NULL";
            case "managed" -> " WHERE a.owner=?";
            default -> throw error(HttpStatus.BAD_REQUEST,"未知列表类型");
        };
        long time=now();
        var args=new ArrayList<Object>();args.add(u.id());
        if(mode.equals("recommended")) {args.add(time);args.add(time);}
        if(mode.equals("managed")) args.add(u.id());
        var rows=db.queryForList("SELECT a.*, a.capacity-(SELECT COUNT(*) FROM enrollments e WHERE e.event_id=a.id) AS remaining, mine.checked FROM activities a LEFT JOIN enrollments mine ON mine.event_id=a.id AND mine.user_id=?"+where+" ORDER BY a.starts,a.id",args.toArray());
        if(mode.equals("recommended")) {
            rows.removeIf(row->((Number)row.get("remaining")).intValue()<=0);
            rows.forEach(row->row.put("matches",Rules.matches(u.tags(),(String)row.get("tags"))));
            rows.sort(Comparator.comparingLong((Map<String,Object> row)->(Long)row.get("matches")).reversed());
        }
        return rows;
    }
    @GetMapping("/{id}")
    public Map<String,Object> detail(@RequestHeader("Authorization") String h,@PathVariable long id) {
        User u=accounts.user(h);Activity a=require(id);
        var rows=db.queryForList("SELECT checked FROM enrollments WHERE event_id=? AND user_id=?",id,u.id());
        if(!a.listed && rows.isEmpty() && a.owner!=u.id()) throw error(HttpStatus.NOT_FOUND,"活动已下架");
        return Map.of("event",a,"remaining",a.capacity-count(id),"registered",!rows.isEmpty(),"checked",!rows.isEmpty() && rows.get(0).get("checked")!=null,"owned",u.id()==a.owner);
    }
    // Mutations serialize on the activity row before reading enrollment state.
    @PostMapping("/{id}/register") @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void register(@RequestHeader("Authorization") String h,@PathVariable long id) {
        User u=accounts.user(h);Activity a=lock(id);
        if(!a.listed || now()>a.closes) throw error(HttpStatus.CONFLICT,"报名已截止或活动已下架");
        if(!db.queryForList("SELECT 1 FROM enrollments WHERE event_id=? AND user_id=?",id,u.id()).isEmpty()) return;
        if(count(id)>=a.capacity) throw error(HttpStatus.CONFLICT,"活动名额已满");
        db.update("INSERT INTO enrollments(event_id,user_id,enrolled) VALUES(?,?,?)",id,u.id(),now());
    }
    @DeleteMapping("/{id}/register") @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void cancel(@RequestHeader("Authorization") String h,@PathVariable long id) {
        User u=accounts.user(h);Activity a=lock(id);
        if(now()>a.closes) throw error(HttpStatus.CONFLICT,"已过取消期限");
        if(db.update("DELETE FROM enrollments WHERE event_id=? AND user_id=? AND checked IS NULL",id,u.id())==0)
            throw error(HttpStatus.CONFLICT,"无可取消的报名");
    }
    @PostMapping("/{id}/checkin") @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Map<String,Object> checkin(@RequestHeader("Authorization") String h,@PathVariable long id,@Valid @RequestBody Point p) {
        User u=accounts.user(h);Activity a=lock(id);
        var rows=db.queryForList("SELECT checked,distance_m FROM enrollments WHERE event_id=? AND user_id=?",id,u.id());
        if(rows.isEmpty()) throw error(HttpStatus.CONFLICT,"请先报名");
        if(rows.get(0).get("checked")!=null) return rows.get(0);
        long time=now();
        if(!a.listed || time<a.opens || time>a.ends) throw error(HttpStatus.CONFLICT,"当前不可签到");
        double distance=Rules.meters(p.lat(),p.lng(),a.lat,a.lng);
        if(!Rules.within(distance,a.radius)) throw error(HttpStatus.CONFLICT,"超出签到范围，距中心约 "+Math.round(distance)+" 米");
        db.update("UPDATE enrollments SET checked=?,distance_m=? WHERE event_id=? AND user_id=?",time,distance,id,u.id());
        return Map.of("checked",time,"distance_m",distance);
    }
    @GetMapping("/{id}/roster")
    public List<Map<String,Object>> roster(@RequestHeader("Authorization") String h,@PathVariable long id) {
        owner(require(id),accounts.user(h));
        return db.queryForList("SELECT u.username,e.checked,e.enrolled FROM enrollments e JOIN users u ON u.id=e.user_id WHERE event_id=? ORDER BY e.enrolled,u.id",id);
    }
    @PostMapping("/{id}/withdraw") @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public void withdraw(@RequestHeader("Authorization") String h,@PathVariable long id) {
        User u=accounts.user(h);owner(lock(id),u);db.update("UPDATE activities SET listed=0 WHERE id=?",id);
    }
}

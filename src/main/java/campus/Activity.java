package campus;
import com.baomidou.mybatisplus.annotation.*;
@TableName("activities")
public class Activity {
    @TableId(type=IdType.AUTO) public Long id;
    public Long owner, starts, closes, opens, ends;
    public String title, details, venue, tags;
    public Double lat, lng;
    public Integer radius, capacity;
    public Boolean listed;
}

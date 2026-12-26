package campus;
import java.util.*;
public class Rules {
    public static String tags(String value) {
        var tags = new LinkedHashSet<String>();
        for (String tag : value.split("[,，、]")) {
            if (!tag.isBlank()) tags.add(tag.trim());
        }
        return String.join(",", tags);
    }
    public static long matches(String interests, String categories) {
        if (interests.isEmpty() || categories.isEmpty()) return 0;
        var wanted = new HashSet<>(Arrays.asList(interests.split(",")));
        return Arrays.stream(categories.split(",")).distinct().filter(wanted::contains).count();
    }
    public static double meters(double lat, double lng, double centerLat, double centerLng) {
        double dy = Math.toRadians(centerLat-lat), dx = Math.toRadians(centerLng-lng);
        double a = Math.pow(Math.sin(dy/2),2) + Math.cos(Math.toRadians(lat))
            * Math.cos(Math.toRadians(centerLat)) * Math.pow(Math.sin(dx/2),2);
        return 12742000 * Math.asin(Math.sqrt(Math.min(1, a)));
    }
    public static boolean within(double distance, double radius) { return distance <= radius; }
}

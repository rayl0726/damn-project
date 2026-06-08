package meet.login.util;

public final class UserIdUtil {

    private static long lastTimestamp = -1L;
    private static int sequence = 0;

    private UserIdUtil() {
    }

    public static synchronized long nextUserId() {
        long currentTimestamp = System.currentTimeMillis();
        if (currentTimestamp == lastTimestamp) {
            sequence++;
        } else {
            lastTimestamp = currentTimestamp;
            sequence = 0;
        }
        return currentTimestamp * 1000 + sequence;
    }
}

package meet.login;

import meet.login.util.UserIdUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UserIdUtilTest {

    @Test
    void nextUserId_shouldReturnPositive() {
        long userId = UserIdUtil.nextUserId();
        assertTrue(userId > 0);
    }

    @Test
    void nextUserId_shouldReturnUniqueValues() {
        long id1 = UserIdUtil.nextUserId();
        long id2 = UserIdUtil.nextUserId();
        assertNotEquals(id1, id2);
    }
}
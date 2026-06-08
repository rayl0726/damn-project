package meet.login;

import meet.login.util.PasswordUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordUtilTest {

    @Test
    void encode_shouldReturnSHA256Hex() {
        String encoded = PasswordUtil.encode("123456");
        assertNotNull(encoded);
        assertEquals(64, encoded.length());
    }

    @Test
    void encode_sameInput_shouldReturnSameHash() {
        String raw = "myPassword123";
        assertEquals(PasswordUtil.encode(raw), PasswordUtil.encode(raw));
    }

    @Test
    void encode_differentInput_shouldReturnDifferentHash() {
        assertNotEquals(
                PasswordUtil.encode("password1"),
                PasswordUtil.encode("password2"));
    }

    @Test
    void matches_correctPassword_shouldReturnTrue() {
        String raw = "testPass";
        String encoded = PasswordUtil.encode(raw);
        assertTrue(PasswordUtil.matches(raw, encoded));
    }

    @Test
    void matches_wrongPassword_shouldReturnFalse() {
        String encoded = PasswordUtil.encode("rightPass");
        assertFalse(PasswordUtil.matches("wrongPass", encoded));
    }
}
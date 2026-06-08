package meet.login.dao;

import meet.login.model.User;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.Optional;

@Repository
public class UserDao {

    private static final RowMapper<User> USER_ROW_MAPPER = (rs, rowNum) -> {
        User user = new User();
        user.setId(rs.getLong("id"));
        user.setUserId(rs.getLong("user_id"));
        user.setUsername(rs.getString("username"));
        user.setPhone(rs.getString("phone"));
        user.setPassword(rs.getString("password"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        Timestamp updatedAt = rs.getTimestamp("updated_at");
        if (createdAt != null) {
            user.setCreatedAt(createdAt.toLocalDateTime());
        }
        if (updatedAt != null) {
            user.setUpdatedAt(updatedAt.toLocalDateTime());
        }
        return user;
    };

    private final JdbcTemplate jdbcTemplate;

    public UserDao(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<User> findByUsername(String username) {
        return queryOne(
                "SELECT id, user_id, username, phone, password, created_at, updated_at FROM `user` WHERE username = ? LIMIT 1",
                username);
    }

    public Optional<User> findByPhone(String phone) {
        return queryOne(
                "SELECT id, user_id, username, phone, password, created_at, updated_at FROM `user` WHERE phone = ? LIMIT 1",
                phone);
    }

    public Optional<User> findByAccount(String account) {
        return queryOne(
                "SELECT id, user_id, username, phone, password, created_at, updated_at FROM `user` WHERE username = ? OR phone = ? LIMIT 1",
                account,
                account);
    }

    public Optional<User> findById(Long userId) {
        return queryOne(
                "SELECT id, user_id, username, phone, password, created_at, updated_at FROM `user` WHERE user_id = ? LIMIT 1",
                userId);
    }

    public User save(User user) {
        String sql = "INSERT INTO `user` (user_id, username, phone, password) VALUES (?, ?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement preparedStatement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            preparedStatement.setLong(1, user.getUserId());
            preparedStatement.setString(2, user.getUsername());
            preparedStatement.setString(3, user.getPhone());
            preparedStatement.setString(4, user.getPassword());
            return preparedStatement;
        }, keyHolder);
        if (!keyHolder.getKeyList().isEmpty()) {
            Object id = keyHolder.getKeyList().get(0).get("ID");
            if (id instanceof Number) {
                user.setId(((Number) id).longValue());
            }
        }
        return user;
    }

    public void updatePassword(Long userId, String hashedPassword) {
        jdbcTemplate.update(
                "UPDATE `user` SET password = ?, updated_at = NOW() WHERE user_id = ?",
                hashedPassword, userId);
    }

    private Optional<User> queryOne(String sql, Object... args) {
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(sql, USER_ROW_MAPPER, args));
        } catch (EmptyResultDataAccessException ex) {
            return Optional.empty();
        }
    }
}

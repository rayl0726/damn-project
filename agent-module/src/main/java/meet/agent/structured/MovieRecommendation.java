package meet.agent.structured;

import java.util.List;

/**
 * 电影推荐结构化输出 POJO。
 * <p>
 * 用于 M7 结构化输出示例：用户输入自然语言查询，LLM 返回严格格式的电影列表。
 * 每个电影包含标题、年份、导演和推荐理由。
 * <p>
 * 字段均为基本类型，便于 Jackson 直接反序列化。
 */
public class MovieRecommendation {

    private String title;
    private int year;
    private String director;
    private String reason;

    public MovieRecommendation() {
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public int getYear() {
        return year;
    }

    public void setYear(int year) {
        this.year = year;
    }

    public String getDirector() {
        return director;
    }

    public void setDirector(String director) {
        this.director = director;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    /**
     * 包装类：用于接收 Jackson 反序列化的列表。
     */
    public static class MovieList {
        private List<MovieRecommendation> movies;

        public List<MovieRecommendation> getMovies() {
            return movies;
        }

        public void setMovies(List<MovieRecommendation> movies) {
            this.movies = movies;
        }
    }
}

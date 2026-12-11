package org.dmatprep.practice.data;

import androidx.annotation.NonNull;
import androidx.room.Dao;
import androidx.room.Database;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.PrimaryKey;
import androidx.room.Query;
import androidx.room.RoomDatabase;
import java.util.List;

@Database(
    entities = {
        PrepDatabase.Attempt.class, PrepDatabase.Lesson.class, PrepDatabase.CachedQuestion.class,
        PrepDatabase.ApiCall.class, PrepDatabase.FrozenDay.class
    },
    version = 2,
    exportSchema = false
)
public abstract class PrepDatabase extends RoomDatabase {
    public abstract Store store();

    @Entity(tableName = "attempts")
    public static class Attempt {
        @PrimaryKey @NonNull public String id = "";
        @NonNull public String course = "";
        @NonNull public String topic = "";
        @NonNull public String mode = "";
        public long day;
        public long time;
        public long duration;
        public boolean correct;
    }

    @Entity(tableName = "lessons")
    public static class Lesson {
        @PrimaryKey @NonNull public String id = "";
        @NonNull public String course = "";
        public int points;
        public int pathIndex;
        public long day;
    }

    @Entity(tableName = "cached_questions", indices = @Index({"topic", "lastUsedAt", "generatedAt"}))
    public static class CachedQuestion {
        @PrimaryKey @NonNull public String id = "";
        @NonNull public String payload = "";
        @NonNull @ColumnInfo(defaultValue = "''") public String topic = "";
        public long generatedAt;
        public long lastUsedAt;
    }

    public static class TopicCount {
        @NonNull public String topic = "";
        public int count;
    }

    @Entity(tableName = "api_calls")
    public static class ApiCall {
        @PrimaryKey @NonNull public String id = "";
        @NonNull public String provider = "";
        public long day;
        public int tokens;
    }

    @Entity(tableName = "frozen_days")
    public static class FrozenDay {
        @PrimaryKey public long day;
    }

    @Dao
    public interface Store {
        @Insert(onConflict = OnConflictStrategy.IGNORE)
        long addAttempt(Attempt attempt);
        @Insert(onConflict = OnConflictStrategy.IGNORE)
        long addLesson(Lesson lesson);
        @Insert(onConflict = OnConflictStrategy.IGNORE)
        void addQuestions(List<CachedQuestion> questions);
        @Insert(onConflict = OnConflictStrategy.IGNORE)
        void addFrozenDay(FrozenDay day);
        @Insert
        void addCall(ApiCall call);
        @Query("UPDATE api_calls SET tokens = :tokens WHERE id = :id")
        void addTokens(String id, int tokens);
        @Query("SELECT * FROM attempts ORDER BY time DESC")
        List<Attempt> attempts();
        @Query("SELECT * FROM attempts WHERE course = :course AND mode = 'practice' ORDER BY time DESC LIMIT 20")
        List<Attempt> adaptation(String course);
        @Query("SELECT * FROM lessons")
        List<Lesson> lessons();
        @Query("SELECT day FROM frozen_days ORDER BY day DESC")
        List<Long> frozenDays();
        @Query("SELECT * FROM cached_questions WHERE topic = :topic ORDER BY lastUsedAt, generatedAt, id LIMIT :count")
        List<CachedQuestion> questionsForTopic(String topic, int count);
        @Query("SELECT * FROM cached_questions WHERE id = :id")
        CachedQuestion cachedQuestion(String id);
        @Query("SELECT payload FROM cached_questions WHERE topic = :topic ORDER BY generatedAt DESC, id LIMIT :count")
        List<String> recentPayloads(String topic, int count);
        @Query("SELECT topic, count(*) AS count FROM cached_questions GROUP BY topic")
        List<TopicCount> topicCounts();
        @Query("SELECT count(*) FROM cached_questions WHERE lastUsedAt = 0")
        int bufferedCount();
        @Query("UPDATE cached_questions SET lastUsedAt = :time WHERE id IN (:ids)")
        void touchQuestions(List<String> ids, long time);
        @Query("SELECT count(*) FROM api_calls WHERE provider = :provider AND day = :day")
        int requestCount(String provider, long day);
        @Query("SELECT coalesce(sum(tokens), 0) FROM api_calls WHERE provider = :provider AND day = :day")
        long tokenCount(String provider, long day);
    }
}

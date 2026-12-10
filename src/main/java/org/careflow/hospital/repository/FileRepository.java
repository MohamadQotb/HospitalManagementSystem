package org.careflow.hospital.repository;

import org.careflow.hospital.exception.DataPersistenceException;
import org.careflow.hospital.model.Identifiable;
import com.google.gson.*;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class FileRepository<T extends Identifiable> implements DataRepository<T> {

    private final Path filePath;
    private final Type listType;
    private final Gson gson;
    private final List<T> cache; // نسخة في الميموري لسرعة القراءة والبحث

    public FileRepository(String filePath, Class<T> clazz) {
        this.filePath = Path.of(filePath);
        // بناء نوع List<T> ديناميكياً لتجنب مشكلة Type Erasure
        this.listType = TypeToken.getParameterized(List.class, clazz).getType();
        this.gson = createGson();
        this.cache = loadFromFile();
    }

    // إعداد Gson لدعم تواريخ الجافا الحديثة (LocalDate, LocalTime, LocalDateTime)
    private Gson createGson() {
        return new GsonBuilder()
                .setPrettyPrinting() // يخلي شكل ملف الـ JSON منسق ومقروء
                .registerTypeAdapter(LocalDate.class,
                        (JsonSerializer<LocalDate>) (src, type, ctx) -> new JsonPrimitive(src.toString()))
                .registerTypeAdapter(LocalDate.class,
                        (JsonDeserializer<LocalDate>) (json, type, ctx) -> LocalDate.parse(json.getAsString()))
                .registerTypeAdapter(LocalTime.class,
                        (JsonSerializer<LocalTime>) (src, type, ctx) -> new JsonPrimitive(src.toString()))
                .registerTypeAdapter(LocalTime.class,
                        (JsonDeserializer<LocalTime>) (json, type, ctx) -> LocalTime.parse(json.getAsString()))
                .registerTypeAdapter(LocalDateTime.class,
                        (JsonSerializer<LocalDateTime>) (src, type, ctx) -> new JsonPrimitive(src.toString()))
                .registerTypeAdapter(LocalDateTime.class,
                        (JsonDeserializer<LocalDateTime>) (json, type, ctx) -> LocalDateTime.parse(json.getAsString()))
                .create();
    }

    @Override
    public synchronized void save(T entity) {
        if (entity == null || entity.getId() == null) {
            throw new IllegalArgumentException("Entity and its ID cannot be null");
        }
        // لو العنصر موجود قبل كده بنحدثه، ولو جديد بنضيفه
        cache.removeIf(item -> item.getId().equals(entity.getId()));
        cache.add(entity);
        persistToFile();
    }

    @Override
    public synchronized Optional<T> findById(String id) {
        return cache.stream()
                .filter(item -> item.getId().equals(id))
                .findFirst();
    }

    @Override
    public synchronized List<T> findAll() {
        // بنرجع نسخة جديدة عشان محدش يعدل في الليستة من بره من غير ما يعمل save
        return new ArrayList<>(cache);
    }

    @Override
    public synchronized boolean deleteById(String id) {
        boolean removed = cache.removeIf(item -> item.getId().equals(id));
        if (removed) {
            persistToFile();
        }
        return removed;
    }

    // قراءة البيانات من الملف عند تشغيل البرنامج
    private List<T> loadFromFile() {
        try {
            if (Files.notExists(filePath)) {
                if (filePath.getParent() != null) {
                    Files.createDirectories(filePath.getParent());
                }
                Files.writeString(filePath, "[]", StandardCharsets.UTF_8);
                return new ArrayList<>();
            }

            try (Reader reader = Files.newBufferedReader(filePath, StandardCharsets.UTF_8)) {
                List<T> loaded = gson.fromJson(reader, listType);
                return loaded != null ? new ArrayList<>(loaded) : new ArrayList<>();
            }
        } catch (IOException | JsonParseException e) {
            // يغطي Scenario 2 لو الملف بايظ أو مش مقروء
            throw new DataPersistenceException("Failed to load data from file: " + filePath, e);
        }
    }

    // الحفظ الآمن (Atomic Save) لضمان عدم تلف الملف الأصلي لو حصل Error أثناء الكتابة
    private void persistToFile() {
        try {
            if (filePath.getParent() != null) {
                Files.createDirectories(filePath.getParent());
            }
            // 1. بنحول الداتا لنص JSON في الميموري الأول
            String json = gson.toJson(cache, listType);

            // 2. بنكتب في ملف مؤقت .tmp
            Path tempFile = Path.of(filePath.toString() + ".tmp");
            Files.writeString(tempFile, json, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

            // 3. بننقل الملف المؤقت مكان الأصلي في خطوة واحدة آمنة
            Files.move(tempFile, filePath, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new DataPersistenceException("Failed to save data to file: " + filePath, e);
        }
    }
}
package com.debatespot;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonParseException;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.sql.*;
import java.util.*;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "${FRONTEND_URL:http://localhost:5500}", allowCredentials = "true")
public class AppServer {
  private final Database database;
  private final AIService aiService;
  private final ObjectMapper objectMapper;

  public AppServer(Database database, AIService aiService, ObjectMapper objectMapper) {
    this.database = database;
    this.aiService = aiService;
    this.objectMapper = objectMapper;
  }

  @PostMapping("/auth/register")
  public ResponseEntity<?> register(@RequestBody Map<String, Object> body, HttpSession session) throws Exception {
    String username = required(body, "username");
    String name = required(body, "full_name");
    String email = required(body, "email").toLowerCase(Locale.ROOT);
    String password = required(body, "password");
    if (username.isEmpty() || name.isEmpty() || email.isEmpty() || password.isEmpty()) {
      return error(HttpStatus.BAD_REQUEST, "Username, full name, email, and password are required.");
    }
    if (username.length() > 50) return error(HttpStatus.BAD_REQUEST, "Username must be 50 characters or fewer.");
    if (name.length() > 100) return error(HttpStatus.BAD_REQUEST, "Full name must be 100 characters or fewer.");
    if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) return error(HttpStatus.BAD_REQUEST, "Invalid email format.");
    if (password.length() < 8) return error(HttpStatus.BAD_REQUEST, "Password must be at least 8 characters.");

    try (Connection connection = database.getConnection();
         PreparedStatement statement = connection.prepareStatement(
           "INSERT INTO users(username,full_name,email,password_hash) VALUES(?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
      statement.setString(1, username.toLowerCase(Locale.ROOT));
      statement.setString(2, name);
      statement.setString(3, email);
      statement.setString(4, PasswordUtil.hash(password));
      statement.executeUpdate();
      try (ResultSet keys = statement.getGeneratedKeys()) {
        if (!keys.next()) throw new SQLException("Database did not return a user ID.");
        session.setAttribute("userId", keys.getLong(1));
      }
      return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", "Account created successfully."));
    } catch (SQLIntegrityConstraintViolationException exception) {
      return error(HttpStatus.CONFLICT, "This username or email is already registered.");
    }
  }

  @PostMapping("/auth/login")
  public ResponseEntity<?> login(@RequestBody Map<String, Object> body, HttpSession session) throws Exception {
    String email = required(body, "email").toLowerCase(Locale.ROOT);
    String password = required(body, "password");
    try (Connection connection = database.getConnection();
         PreparedStatement statement = connection.prepareStatement("SELECT id,password_hash FROM users WHERE email=?")) {
      statement.setString(1, email);
      try (ResultSet row = statement.executeQuery()) {
        if (!row.next() || !PasswordUtil.verify(password, row.getString("password_hash"))) {
          return error(HttpStatus.UNAUTHORIZED, "Invalid email or password.");
        }
        session.setAttribute("userId", row.getLong("id"));
        return ResponseEntity.ok(Map.of());
      }
    }
  }

  @PostMapping("/auth/logout")
  public ResponseEntity<?> logout(HttpSession session) {
    session.invalidate();
    return ResponseEntity.ok(Map.of());
  }

  @GetMapping("/auth/current")
  public ResponseEntity<?> currentUser(HttpSession session) throws Exception {
    Long userId = authenticatedUser(session);
    if (userId == null) return error(HttpStatus.UNAUTHORIZED, "Please login.");
    try (Connection connection = database.getConnection();
         PreparedStatement statement = connection.prepareStatement("SELECT id,full_name,email FROM users WHERE id=?")) {
      statement.setLong(1, userId);
      try (ResultSet row = statement.executeQuery()) {
        if (!row.next()) return error(HttpStatus.UNAUTHORIZED, "Please login.");
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", row.getLong("id"));
        user.put("fullName", row.getString("full_name"));
        user.put("email", row.getString("email"));
        return ResponseEntity.ok(Map.of("user", user));
      }
    }
  }

  @GetMapping("/topics")
  public ResponseEntity<?> getTopics(
      @RequestParam(defaultValue = "") String search,
      @RequestParam(defaultValue = "") String category) throws Exception {
    String sql = "SELECT t.*, " +
      "(SELECT COUNT(*) FROM debates d JOIN debate_participants p ON p.debate_id=d.id WHERE d.topic_id=t.id AND p.side='FOR') for_count, " +
      "(SELECT COUNT(*) FROM debates d JOIN debate_participants p ON p.debate_id=d.id WHERE d.topic_id=t.id AND p.side='AGAINST') against_count " +
      "FROM topics t WHERE (?='' OR LOWER(t.title) LIKE ? OR LOWER(t.description) LIKE ?) " +
      "AND (?='' OR t.category=?) ORDER BY t.id";
    try (Connection connection = database.getConnection();
         PreparedStatement statement = connection.prepareStatement(sql)) {
      String normalizedSearch = search.toLowerCase(Locale.ROOT);
      String like = "%" + normalizedSearch + "%";
      statement.setString(1, normalizedSearch);
      statement.setString(2, like);
      statement.setString(3, like);
      statement.setString(4, category);
      statement.setString(5, category);
      try (ResultSet rows = statement.executeQuery()) {
        List<Map<String, Object>> topics = new ArrayList<>();
        while (rows.next()) {
          Map<String, Object> topic = new LinkedHashMap<>();
          topic.put("id", rows.getLong("id"));
          topic.put("title", rows.getString("title"));
          topic.put("category", rows.getString("category"));
          topic.put("description", rows.getString("description"));
          topic.put("durationMinutes", rows.getInt("duration_minutes"));
          topic.put("forCount", rows.getInt("for_count"));
          topic.put("againstCount", rows.getInt("against_count"));
          topics.add(topic);
        }
        return ResponseEntity.ok(topics);
      }
    }
  }

  @GetMapping("/topics/{topicId}")
  public ResponseEntity<?> getTopic(@PathVariable long topicId) throws Exception {
    try (Connection connection = database.getConnection();
         PreparedStatement statement = connection.prepareStatement("SELECT * FROM topics WHERE id=?")) {
      statement.setLong(1, topicId);
      try (ResultSet row = statement.executeQuery()) {
        if (!row.next()) return error(HttpStatus.NOT_FOUND, "Topic not found.");
        Map<String, Object> topic = new LinkedHashMap<>();
        topic.put("id", row.getLong("id"));
        topic.put("title", row.getString("title"));
        topic.put("category", row.getString("category"));
        topic.put("description", row.getString("description"));
        topic.put("durationMinutes", row.getInt("duration_minutes"));
        return ResponseEntity.ok(topic);
      }
    }
  }

  @GetMapping("/debates")
  public ResponseEntity<?> getDebates() throws Exception {
    String sql = "SELECT d.*,t.title,t.category,t.duration_minutes FROM debates d " +
      "JOIN topics t ON t.id=d.topic_id ORDER BY d.created_at DESC";
    try (Connection connection = database.getConnection();
         PreparedStatement statement = connection.prepareStatement(sql);
         ResultSet rows = statement.executeQuery()) {
      List<Map<String, Object>> debates = new ArrayList<>();
      while (rows.next()) {
        Map<String, Object> debate = new LinkedHashMap<>();
        debate.put("id", rows.getLong("id"));
        debate.put("topicId", rows.getLong("topic_id"));
        debate.put("title", rows.getString("title"));
        debate.put("category", rows.getString("category"));
        debate.put("status", rows.getString("status"));
        debate.put("durationMinutes", rows.getInt("duration_minutes"));
        Timestamp startedAt = rows.getTimestamp("started_at");
        Timestamp endsAt = rows.getTimestamp("ends_at");
        debate.put("startedAt", startedAt == null ? null : startedAt.toInstant().toString());
        debate.put("endsAt", endsAt == null ? null : endsAt.toInstant().toString());
        debates.add(debate);
      }
      return ResponseEntity.ok(debates);
    }
  }

  @PostMapping("/debates")
  public ResponseEntity<?> createDebate(@RequestBody Map<String, Object> body, HttpSession session) throws Exception {
    if (authenticatedUser(session) == null) return error(HttpStatus.UNAUTHORIZED, "Please login.");
    Long topicId = number(body.get("topicId"));
    if (topicId == null || topicId < 1) return error(HttpStatus.BAD_REQUEST, "A valid topic is required.");
    try (Connection connection = database.getConnection();
         PreparedStatement statement = connection.prepareStatement(
           "INSERT INTO debates(topic_id,status) VALUES(?, 'UPCOMING')", Statement.RETURN_GENERATED_KEYS)) {
      statement.setLong(1, topicId);
      statement.executeUpdate();
      try (ResultSet keys = statement.getGeneratedKeys()) {
        if (!keys.next()) throw new SQLException("Database did not return a debate ID.");
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", keys.getLong(1)));
      }
    }
  }

  @PostMapping("/debates/{debateId}/join")
  public ResponseEntity<?> joinDebate(@PathVariable long debateId, @RequestBody Map<String, Object> body,
                                      HttpSession session) throws Exception {
    Long userId = authenticatedUser(session);
    if (userId == null) return error(HttpStatus.UNAUTHORIZED, "Please login.");
    String side = required(body, "side").toUpperCase(Locale.ROOT);
    if (!side.equals("FOR") && !side.equals("AGAINST")) return error(HttpStatus.BAD_REQUEST, "Please select FOR or AGAINST.");
    try (Connection connection = database.getConnection();
         PreparedStatement statement = connection.prepareStatement(
           "INSERT INTO debate_participants(debate_id,user_id,side) VALUES(?,?,?) ON DUPLICATE KEY UPDATE side=VALUES(side)")) {
      statement.setLong(1, debateId);
      statement.setLong(2, userId);
      statement.setString(3, side);
      statement.executeUpdate();
      return ResponseEntity.ok(Map.of());
    }
  }

  @PostMapping("/debates/{debateId}/start")
  public ResponseEntity<?> startDebate(@PathVariable long debateId, HttpSession session) throws Exception {
    if (authenticatedUser(session) == null) return error(HttpStatus.UNAUTHORIZED, "Please login.");
    try (Connection connection = database.getConnection();
         PreparedStatement statement = connection.prepareStatement(
           "UPDATE debates d JOIN topics t ON t.id=d.topic_id SET d.status='LIVE'," +
             "d.started_at=COALESCE(d.started_at,NOW())," +
             "d.ends_at=COALESCE(d.ends_at,DATE_ADD(NOW(),INTERVAL t.duration_minutes MINUTE)) WHERE d.id=?")) {
      statement.setLong(1, debateId);
      statement.executeUpdate();
      return ResponseEntity.ok(Map.of());
    }
  }

  @PostMapping("/debates/{debateId}/end")
  public ResponseEntity<?> endDebate(@PathVariable long debateId, HttpSession session) throws Exception {
    if (authenticatedUser(session) == null) return error(HttpStatus.UNAUTHORIZED, "Please login.");
    try (Connection connection = database.getConnection();
         PreparedStatement statement = connection.prepareStatement(
           "UPDATE debates SET status='FINISHED',ends_at=NOW() WHERE id=?")) {
      statement.setLong(1, debateId);
      statement.executeUpdate();
      return ResponseEntity.ok(Map.of());
    }
  }

  @GetMapping("/debates/{debateId}/arguments")
  public ResponseEntity<?> getArguments(@PathVariable long debateId) throws Exception {
    String sql = "SELECT a.*,u.full_name,(SELECT COUNT(*) FROM argument_support s " +
      "WHERE s.argument_id=a.id) support_count FROM arguments a JOIN users u ON u.id=a.user_id " +
      "WHERE a.debate_id=? ORDER BY a.created_at";
    try (Connection connection = database.getConnection();
         PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setLong(1, debateId);
      try (ResultSet rows = statement.executeQuery()) {
        List<Map<String, Object>> arguments = new ArrayList<>();
        while (rows.next()) {
          Map<String, Object> argument = new LinkedHashMap<>();
          argument.put("id", rows.getLong("id"));
          argument.put("side", rows.getString("side"));
          argument.put("content", rows.getString("content"));
          argument.put("name", rows.getBoolean("anonymous") ? "Anonymous User" : rows.getString("full_name"));
          argument.put("supportCount", rows.getInt("support_count"));
          argument.put("createdAt", rows.getTimestamp("created_at").toInstant().toString());
          arguments.add(argument);
        }
        return ResponseEntity.ok(arguments);
      }
    }
  }

  @PostMapping("/debates/{debateId}/arguments")
  public ResponseEntity<?> postArgument(@PathVariable long debateId, @RequestBody Map<String, Object> body,
                                        HttpSession session) throws Exception {
    Long userId = authenticatedUser(session);
    if (userId == null) return error(HttpStatus.UNAUTHORIZED, "Please login.");
    String side = required(body, "side").toUpperCase(Locale.ROOT);
    String content = required(body, "content");
    if (!side.equals("FOR") && !side.equals("AGAINST")) return error(HttpStatus.BAD_REQUEST, "Please select FOR or AGAINST.");
    if (content.isEmpty()) return error(HttpStatus.BAD_REQUEST, "Please enter an argument.");
    try (Connection connection = database.getConnection()) {
      ResponseEntity<?> debateError = checkDebateIsLive(connection, debateId);
      if (debateError != null) return debateError;
      try (PreparedStatement statement = connection.prepareStatement(
        "INSERT INTO arguments(debate_id,user_id,side,content,anonymous) VALUES(?,?,?,?,?)")) {
        statement.setLong(1, debateId);
        statement.setLong(2, userId);
        statement.setString(3, side);
        statement.setString(4, content);
        statement.setBoolean(5, Boolean.TRUE.equals(body.get("anonymous")));
        statement.executeUpdate();
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of());
      }
    }
  }

  @PostMapping("/debates/{debateId}/replies")
  public ResponseEntity<?> postReply(@PathVariable long debateId, @RequestBody Map<String, Object> body,
                                     HttpSession session) throws Exception {
    Long userId = authenticatedUser(session);
    if (userId == null) return error(HttpStatus.UNAUTHORIZED, "Please login.");
    Long argumentId = number(body.get("argumentId"));
    String content = required(body, "content");
    if (argumentId == null || argumentId < 1) return error(HttpStatus.BAD_REQUEST, "A valid argument is required.");
    if (content.isEmpty()) return error(HttpStatus.BAD_REQUEST, "Please enter a reply.");
    try (Connection connection = database.getConnection()) {
      try (PreparedStatement check = connection.prepareStatement(
        "SELECT d.status,d.ends_at FROM debates d JOIN arguments a ON a.debate_id=d.id " +
          "WHERE d.id=? AND a.id=?")) {
        check.setLong(1, debateId);
        check.setLong(2, argumentId);
        try (ResultSet row = check.executeQuery()) {
          if (!row.next()) return error(HttpStatus.NOT_FOUND, "Argument not found.");
          if (!isLive(row.getString("status"), row.getTimestamp("ends_at"))) {
            return error(HttpStatus.CONFLICT, "Debate has already ended.");
          }
        }
      }
      try (PreparedStatement statement = connection.prepareStatement(
        "INSERT INTO replies(argument_id,user_id,content,anonymous) VALUES(?,?,?,?)")) {
        statement.setLong(1, argumentId);
        statement.setLong(2, userId);
        statement.setString(3, content);
        statement.setBoolean(4, Boolean.TRUE.equals(body.get("anonymous")));
        statement.executeUpdate();
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of());
      }
    }
  }

  @PostMapping("/debates/{debateId}/arguments/{argumentId}/support")
  public ResponseEntity<?> supportArgument(@PathVariable long argumentId, HttpSession session) throws Exception {
    Long userId = authenticatedUser(session);
    if (userId == null) return error(HttpStatus.UNAUTHORIZED, "Please login.");
    try (Connection connection = database.getConnection();
         PreparedStatement statement = connection.prepareStatement(
           "INSERT IGNORE INTO argument_support(argument_id,user_id) VALUES(?,?)")) {
      statement.setLong(1, argumentId);
      statement.setLong(2, userId);
      statement.executeUpdate();
      return ResponseEntity.ok(Map.of());
    }
  }

  @PostMapping("/debates/{debateId}/summary")
  public ResponseEntity<?> generateSummary(@PathVariable long debateId) throws Exception {
    if (debateId < 1) return error(HttpStatus.BAD_REQUEST, "A valid debate is required.");
    ensureAiSummariesTable();
    JsonArray forPoints = new JsonArray();
    JsonArray againstPoints = new JsonArray();
    JsonArray replyPoints = new JsonArray();
    String topicTitle;
    String topicDescription;
    try (Connection connection = database.getConnection();
         PreparedStatement arguments = connection.prepareStatement(
           "SELECT side,content FROM arguments WHERE debate_id=?");
         PreparedStatement replies = connection.prepareStatement(
           "SELECT r.content FROM replies r JOIN arguments a ON a.id=r.argument_id WHERE a.debate_id=?")) {
      try (PreparedStatement debate = connection.prepareStatement("SELECT 1 FROM debates WHERE id=?")) {
        debate.setLong(1, debateId);
        try (ResultSet row = debate.executeQuery()) {
          if (!row.next()) return error(HttpStatus.NOT_FOUND, "Debate not found.");
        }
      }
      try (PreparedStatement topic = connection.prepareStatement(
          "SELECT t.title,t.description FROM debates d JOIN topics t ON t.id=d.topic_id WHERE d.id=?")) {
        topic.setLong(1, debateId);
        try (ResultSet row = topic.executeQuery()) {
          if (!row.next()) return error(HttpStatus.NOT_FOUND, "Debate not found.");
          topicTitle = row.getString("title");
          topicDescription = row.getString("description");
        }
      }
      arguments.setLong(1, debateId);
      replies.setLong(1, debateId);
      try (ResultSet rows = arguments.executeQuery()) {
        while (rows.next()) (rows.getString("side").equals("FOR") ? forPoints : againstPoints).add(rows.getString("content"));
      }
      try (ResultSet rows = replies.executeQuery()) {
        while (rows.next()) replyPoints.add(rows.getString("content"));
      }
      JsonObject promptData = new JsonObject();
      promptData.addProperty("topic", topicTitle);
      promptData.addProperty("topicDescription", topicDescription);
      promptData.add("for", forPoints);
      promptData.add("against", againstPoints);
      promptData.add("replies", replyPoints);
      String aiResponse;
      try {
        aiResponse = aiService.summarize(promptData.toString());
      } catch (AIService.ProviderException exception) {
        String message = exception.getStatusCode() == null
          ? "AI summary provider is unavailable. Check OPENAI_API_KEY and network connectivity."
          : "AI summary provider returned HTTP " + exception.getStatusCode() + ". Check OPENAI_API_KEY and provider access.";
        return error(HttpStatus.BAD_GATEWAY, message);
      }
      JsonObject summary;
      try {
        JsonObject apiResponse = JsonParser.parseString(aiResponse).getAsJsonObject();
        if (apiResponse.has("choices")) {
          JsonElement choicesElement = apiResponse.get("choices");
          if (!choicesElement.isJsonArray() || choicesElement.getAsJsonArray().isEmpty()) {
            return error(HttpStatus.BAD_GATEWAY, "AI summary provider returned an invalid response.");
          }
          JsonObject choice = choicesElement.getAsJsonArray().get(0).getAsJsonObject();
          summary = JsonParser.parseString(choice.getAsJsonObject("message").get("content").getAsString())
            .getAsJsonObject();
        } else {
          summary = apiResponse;
        }
      } catch (JsonParseException | IllegalStateException exception) {
        return error(HttpStatus.BAD_GATEWAY, "AI summary provider returned an invalid response.");
      }
      try (PreparedStatement save = connection.prepareStatement(
        "INSERT INTO ai_summaries(debate_id,summary_json) VALUES(?,?) " +
          "ON DUPLICATE KEY UPDATE summary_json=VALUES(summary_json)")) {
        save.setLong(1, debateId);
        save.setString(2, summary.toString());
        save.executeUpdate();
      }
      JsonNode response = objectMapper.readTree(summary.toString());
      return ResponseEntity.ok(response);
    }
  }

  @GetMapping("/debates/{debateId}/summary")
  public ResponseEntity<?> getSummary(@PathVariable long debateId) throws Exception {
    ensureAiSummariesTable();
    try (Connection connection = database.getConnection();
         PreparedStatement statement = connection.prepareStatement(
           "SELECT s.summary_json FROM ai_summaries s JOIN debates d ON d.id=s.debate_id WHERE s.debate_id=?")) {
      statement.setLong(1, debateId);
      try (ResultSet row = statement.executeQuery()) {
        if (!row.next()) return error(HttpStatus.NOT_FOUND, "No summary has been generated yet.");
        JsonNode response = objectMapper.readTree(row.getString("summary_json"));
        return ResponseEntity.ok(response);
      }
    }
  }

  private void ensureAiSummariesTable() throws SQLException {
    String sql = "CREATE TABLE IF NOT EXISTS ai_summaries (" +
      "id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY," +
      "debate_id BIGINT UNSIGNED NOT NULL UNIQUE," +
      "summary_json JSON NOT NULL," +
      "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP," +
      "CONSTRAINT fk_summary_debate FOREIGN KEY (debate_id) REFERENCES debates(id))";
    try (Connection connection = database.getConnection();
         Statement statement = connection.createStatement()) {
      statement.execute(sql);
    }
  }

  private ResponseEntity<?> checkDebateIsLive(Connection connection, long debateId) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement("SELECT status,ends_at FROM debates WHERE id=?")) {
      statement.setLong(1, debateId);
      try (ResultSet row = statement.executeQuery()) {
        if (!row.next()) return error(HttpStatus.NOT_FOUND, "Debate not found.");
        if (!isLive(row.getString("status"), row.getTimestamp("ends_at"))) {
          return error(HttpStatus.CONFLICT, "Debate has already ended.");
        }
        return null;
      }
    }
  }

  private boolean isLive(String status, Timestamp endsAt) {
    return "LIVE".equals(status) && (endsAt == null || !endsAt.before(new Timestamp(System.currentTimeMillis())));
  }

  private Long authenticatedUser(HttpSession session) {
    Object userId = session.getAttribute("userId");
    return userId instanceof Number ? ((Number) userId).longValue() : null;
  }

  private String required(Map<String, Object> body, String field) {
    Object value = body.get(field);
    return value == null ? "" : value.toString().trim();
  }

  private Long number(Object value) {
    if (value instanceof Number) return ((Number) value).longValue();
    if (value instanceof String) {
      try { return Long.parseLong((String) value); } catch (NumberFormatException ignored) { return null; }
    }
    return null;
  }

  private ResponseEntity<Map<String, String>> error(HttpStatus status, String message) {
    return ResponseEntity.status(status).body(Map.of("error", message));
  }
}

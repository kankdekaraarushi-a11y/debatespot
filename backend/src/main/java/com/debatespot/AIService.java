package com.debatespot;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AIService {
  private static final Pattern WORD_PATTERN = Pattern.compile("[\\p{L}\\p{N}']+");
  private static final Set<String> STOP_WORDS = Set.of(
    "about", "after", "also", "and", "are", "because", "been", "being", "both", "but",
    "can", "could", "did", "does", "for", "from", "had", "has", "have", "how", "into",
    "its", "just", "like", "many", "more", "most", "much", "not", "our", "people",
    "point", "points", "really", "should", "side", "sides", "some", "such", "than",
    "that", "the", "their", "them", "there", "these", "they", "thing", "things", "this",
    "those", "through", "topic", "two", "use", "using", "very", "was", "were", "what",
    "when", "which", "while", "who", "why", "will", "with", "would", "you", "your"
  );
  private static final int MAX_POINTS_PER_SIDE = 5;
  private static final int MAX_POINT_LENGTH = 280;

  private final String apiKey;
  private final String apiUrl;
  private final String model;
  private final HttpClient httpClient = HttpClient.newHttpClient();
  private final Gson gson = new Gson();

  public AIService(
      @Value("${ai.api.key:${OPENAI_API_KEY:}}") String apiKey,
      @Value("${ai.api.url:}") String apiUrl,
      @Value("${ai.model:gpt-4o-mini}") String model) {
    this.apiKey = apiKey;
    this.apiUrl = apiUrl;
    this.model = model;
  }

  public String summarize(String prompt) throws Exception {
    JsonObject debate = JsonParser.parseString(prompt).getAsJsonObject();
    if (apiKey == null || apiKey.isBlank() || apiUrl == null || apiUrl.isBlank()
        || !hasContributions(debate)) {
      return gson.toJson(summarizeLocally(debate));
    }

    JsonObject body = new JsonObject();
    body.addProperty("model", model);
    JsonArray messages = new JsonArray();
    JsonObject systemMessage = new JsonObject();
    systemMessage.addProperty("role", "system");
    systemMessage.addProperty("content", "Return concise JSON with keys mainDiscussion, forPoints, againstPoints, insights, overallSummary. Arrays for forPoints, againstPoints, insights.");
    messages.add(systemMessage);
    JsonObject userMessage = new JsonObject();
    userMessage.addProperty("role", "user");
    userMessage.addProperty("content", prompt);
    messages.add(userMessage);
    body.add("messages", messages);
    JsonObject responseFormat = new JsonObject();
    responseFormat.addProperty("type", "json_object");
    body.add("response_format", responseFormat);

    HttpRequest request = HttpRequest.newBuilder(URI.create(apiUrl))
      .header("Authorization", "Bearer " + apiKey)
      .header("Content-Type", "application/json")
      .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body))).build();
    HttpResponse<String> response;
    try {
      response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    } catch (IOException exception) {
      throw new ProviderException(null, exception);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new ProviderException(null, exception);
    }
    if (response.statusCode() >= 300) throw new ProviderException(response.statusCode());
    return response.body();
  }

  private JsonObject summarizeLocally(JsonObject debate) {
    String topic = value(debate, "topic", "the selected debate");
    String description = value(debate, "topicDescription", "");
    List<String> forArguments = values(debate, "for");
    List<String> againstArguments = values(debate, "against");
    List<String> replies = values(debate, "replies");
    List<String> forPoints = uniquePoints(forArguments);
    List<String> againstPoints = uniquePoints(againstArguments);

    JsonObject summary = new JsonObject();
    summary.addProperty("summaryMode", "LOCAL");
    summary.addProperty("mainDiscussion", "Local summary for \"" + topic + "\"."
      + (description.isBlank() ? "" : " " + description));
    summary.add("forPoints", displayPoints(forPoints, "FOR"));
    summary.add("againstPoints", displayPoints(againstPoints, "AGAINST"));
    summary.add("insights", commonPoints(forArguments, againstArguments, replies));
    summary.addProperty("overallSummary", balancedConclusion(topic, forPoints, againstPoints, replies));
    return summary;
  }

  private boolean hasContributions(JsonObject debate) {
    return !values(debate, "for").isEmpty()
      || !values(debate, "against").isEmpty()
      || !values(debate, "replies").isEmpty();
  }

  private String balancedConclusion(
      String topic, List<String> forPoints, List<String> againstPoints, List<String> replies) {
    if (forPoints.isEmpty() && againstPoints.isEmpty() && replies.isEmpty()) {
      return "No arguments or replies have been submitted for \"" + topic
        + "\" yet, so a balanced conclusion cannot be drawn. Invite contributions from both sides.";
    }
    if (forPoints.isEmpty() || againstPoints.isEmpty()) {
      String representedSide = forPoints.isEmpty() ? "AGAINST" : "FOR";
      String missingSide = forPoints.isEmpty() ? "FOR" : "AGAINST";
      return "Only " + representedSide + " arguments are currently represented. A balanced conclusion about \""
        + topic + "\" needs arguments from the " + missingSide + " side as well.";
    }
    return "The FOR side emphasizes \"" + forPoints.get(0) + "\" while the AGAINST side emphasizes \""
      + againstPoints.get(0) + "\". A balanced conclusion about \"" + topic
      + "\" should weigh both arguments and consider the common themes raised in replies.";
  }

  private JsonArray commonPoints(List<String> forArguments, List<String> againstArguments, List<String> replies) {
    JsonArray insights = new JsonArray();
    Map<String, Integer> repeatedStatements = new LinkedHashMap<>();
    Map<String, String> statementText = new HashMap<>();
    countStatements(forArguments, repeatedStatements, statementText);
    countStatements(againstArguments, repeatedStatements, statementText);
    countStatements(replies, repeatedStatements, statementText);

    repeatedStatements.entrySet().stream()
      .filter(entry -> entry.getValue() > 1)
      .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
      .limit(3)
      .forEach(entry -> insights.add("Repeated point: " + clip(statementText.get(entry.getKey()))));

    Map<String, Integer> forTerms = termCounts(forArguments);
    Map<String, Integer> againstTerms = termCounts(againstArguments);
    Map<String, Integer> allTerms = termCounts(concat(forArguments, againstArguments, replies));
    allTerms.entrySet().stream()
      .filter(entry -> entry.getValue() > 1
        && forTerms.containsKey(entry.getKey())
        && againstTerms.containsKey(entry.getKey()))
      .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
      .limit(3)
      .forEach(entry -> insights.add("Both sides discuss \"" + entry.getKey() + "\"."));

    if (insights.isEmpty()) {
      insights.add(forArguments.isEmpty() && againstArguments.isEmpty() && replies.isEmpty()
        ? "No common or repeated points yet because the debate has no contributions."
        : "No repeated points were detected in the submitted arguments and replies.");
    }
    return insights;
  }

  private void countStatements(
      List<String> statements, Map<String, Integer> counts, Map<String, String> displayText) {
    for (String statement : statements) {
      String key = statement.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
      if (!key.isEmpty()) {
        counts.merge(key, 1, Integer::sum);
        displayText.putIfAbsent(key, statement);
      }
    }
  }

  private Map<String, Integer> termCounts(List<String> texts) {
    Map<String, Integer> counts = new HashMap<>();
    for (String text : texts) {
      Set<String> seen = new HashSet<>();
      Matcher matcher = WORD_PATTERN.matcher(text.toLowerCase(Locale.ROOT));
      while (matcher.find()) {
        String word = matcher.group();
        if (word.length() > 3 && !STOP_WORDS.contains(word)) seen.add(word);
      }
      for (String word : seen) counts.merge(word, 1, Integer::sum);
    }
    return counts;
  }

  private List<String> concat(List<String> first, List<String> second, List<String> third) {
    List<String> combined = new ArrayList<>(first);
    combined.addAll(second);
    combined.addAll(third);
    return combined;
  }

  private JsonArray displayPoints(List<String> points, String side) {
    JsonArray result = new JsonArray();
    if (points.isEmpty()) {
      result.add("No " + side + " arguments were submitted.");
    } else {
      for (String point : points) result.add(point);
    }
    return result;
  }

  private List<String> uniquePoints(List<String> points) {
    Map<String, String> unique = new LinkedHashMap<>();
    for (String point : points) {
      String cleaned = point.replaceAll("\\s+", " ").trim();
      if (!cleaned.isEmpty()) {
        String key = cleaned.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        unique.putIfAbsent(key, clip(cleaned));
      }
    }
    return unique.values().stream().limit(MAX_POINTS_PER_SIDE).toList();
  }

  private String clip(String text) {
    String cleaned = text.replaceAll("\\s+", " ").trim();
    return cleaned.length() <= MAX_POINT_LENGTH
      ? cleaned
      : cleaned.substring(0, MAX_POINT_LENGTH - 1).trim() + "…";
  }

  private String value(JsonObject object, String key, String fallback) {
    JsonElement element = object.get(key);
    return element == null || element.isJsonNull() ? fallback : element.getAsString().trim();
  }

  private List<String> values(JsonObject object, String key) {
    List<String> result = new ArrayList<>();
    JsonElement element = object.get(key);
    if (element == null || !element.isJsonArray()) return result;
    for (JsonElement item : element.getAsJsonArray()) {
      if (item.isJsonPrimitive()) {
        String value = item.getAsString().trim();
        if (!value.isEmpty()) result.add(value);
      }
    }
    return result;
  }

  public static class ProviderException extends Exception {
    private final Integer statusCode;

    public ProviderException(Integer statusCode) {
      super("AI provider request failed.");
      this.statusCode = statusCode;
    }

    public ProviderException(Integer statusCode, Throwable cause) {
      super("AI provider request failed.", cause);
      this.statusCode = statusCode;
    }

    public Integer getStatusCode() {
      return statusCode;
    }
  }
}

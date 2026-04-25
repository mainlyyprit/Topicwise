package com.byteforce.topicwise.service;

import com.byteforce.topicwise.model.ApiQuestionResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ExternalQuizFetcherService {

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${gemini.api.key:YOUR_API_KEY_HERE}")
    private String geminiApiKey;

    @Autowired
    public ExternalQuizFetcherService(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    public List<ApiQuestionResponse.Question> fetchDynamicQuestions(String topic, int amount) {
        if (geminiApiKey == null || geminiApiKey.equals("YOUR_API_KEY_HERE") || geminiApiKey.trim().isEmpty()) {
            System.out.println("Gemini API Key is not set or is generic. Falling back to offline DB for topic: " + topic);
            return null; // Signals to fallback to offline DB
        }

        System.out.println("Attempting to generate highly specific questions from Google Gemini AI for topic: " + topic);
        try {
            String url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + geminiApiKey;

            String prompt = "Generate exactly " + amount + " high-level multiple choice questions on the extremely specific topic '" + topic + "'. Provide the answer strictly as a JSON array of objects. Each object must have the following keys: 'difficulty' (string), 'category' (string), 'question' (string), 'correct_answer' (string), 'incorrect_answers' (an array of exactly 3 strings), and 'explanation' (a detailed 2-3 sentence string). Do not include markdown formatting like ```json or any other text before or after the JSON array.";


            // Constructing request body for Gemini API natively
            Map<String, Object> textPart = new HashMap<>();
            textPart.put("text", prompt);
            
            Map<String, Object> partsMap = new HashMap<>();
            partsMap.put("parts", new Object[]{textPart});
            
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("contents", new Object[]{partsMap});

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

            String responseString = restTemplate.postForObject(url, entity, String.class);
            if (responseString != null) {
                return parseGeminiResponse(responseString);
            }
        } catch (Exception e) {
            System.err.println("Gemini API failed: " + e.getMessage());
            e.printStackTrace();
        }
        return null;
    }

    private List<ApiQuestionResponse.Question> parseGeminiResponse(String responseBody) throws JsonProcessingException {
        JsonNode rootNode = objectMapper.readTree(responseBody);
        JsonNode candidates = rootNode.path("candidates");
        if (candidates.isArray() && candidates.size() > 0) {
            JsonNode textNode = candidates.get(0).path("content").path("parts").get(0).path("text");
            String jsonArrayString = textNode.asText().trim();
            
            // Bulletproof cleanup: Extract only the valid JSON structural array
            int startIndex = jsonArrayString.indexOf("[");
            int endIndex = jsonArrayString.lastIndexOf("]");
            if (startIndex != -1 && endIndex != -1 && endIndex > startIndex) {
                jsonArrayString = jsonArrayString.substring(startIndex, endIndex + 1);
            }
            
            return objectMapper.readValue(jsonArrayString, new TypeReference<List<ApiQuestionResponse.Question>>() {});
        }
        return null;
    }
}

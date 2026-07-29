package com.email.writer.service;

import com.email.writer.entity.EmailRequest;
import lombok.Data;
import lombok.extern.log4j.Log4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import reactor.core.publisher.Mono;

import java.util.Map;
@Data
@Service
public class EmailGeneratorService {

    private final WebClient webClient;

    public EmailGeneratorService(WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder.build();
    }

    @Value("${gemini.api.url}")
    private String geminiApiUrl;

    @Value("${gemini.api.key}")
    private String geminiApiKey;

    public String getgeminiApiUrl() {
        return geminiApiUrl;
    }

    public String getgeminiApiKey() {
        return geminiApiKey;
    }

    public String generateEmailReply(EmailRequest emailRequest) {
        //Build the prompt
        String prompt=buildPrompt(emailRequest);
        //Craft a Request
        Map<String, Object> requestBody = Map.of(
                "contents", new Object[] {
                        Map.of("parts", new Object[]{
                                Map.of("text", prompt)
                        })
                }
        );
        //Do request and get response
        String response = webClient.post()
                .uri(geminiApiUrl +"?key="+  geminiApiKey)
                .header("Content-Type", "application/json")
                .bodyValue(requestBody)
                .retrieve()
                .onStatus(
                        status -> status.isError(),
                        clientResponse -> clientResponse.bodyToMono(String.class)
                                .flatMap(error -> {
                                    System.out.println("Error Response: " + error);
                                    return Mono.error(new RuntimeException(error));
                                })
                )
                .bodyToMono(String.class)
                .retry(3)
                .block();
        //Extract response and Return response
        return extractResponseContent(response);
    }

    private String extractResponseContent(String response) {
        try {
            ObjectMapper objectMapper = new ObjectMapper();
            JsonNode rootNode = objectMapper.readTree(response);
            return rootNode
                    .path("candidates")
                    .get(0)
                    .path("content")
                    .path("parts")
                    .get(0)
                    .path("text")
                    .asText();
        }catch (Exception e){
            return "Error processing response+ "+ e.getMessage();
        }
    }

    private String buildPrompt(EmailRequest emailRequest) {
         StringBuilder prompt=new StringBuilder();
         prompt.append("Generate a Professional email reply for the following email, Please don't generate the subject line ");
         if(emailRequest.getTone() != null && !emailRequest.getTone().isEmpty()) {
             prompt.append("Use a ").append(emailRequest.getTone()).append(" tone");
         }
         prompt.append("\nOriginal Email: \n ").append(emailRequest.getEmailContent());
         return  prompt.toString();
    }

}

package com.rlogistics.service;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

@Service
public class FeedbackAnalysisService {

    private final ChatModel chatModel;

    // Constructor Injection
    public FeedbackAnalysisService(ChatModel chatModel) {
        this.chatModel = chatModel;
    }

    public String analyzeFeedback(String feedbackText) {
        String promptText = """
                Hãy phân tích ý kiến khách hàng dưới đây.

                Yêu cầu:
                1. Xác định cảm xúc của khách hàng.
                2. Xác định vấn đề chính.
                3. Đề xuất hướng xử lý phù hợp.

                Phản hồi khách hàng:
                %s
                """.formatted(feedbackText);

        Prompt prompt = new Prompt(promptText);

        ChatResponse response = chatModel.call(prompt);

        return response.getResult()
                .getOutput()
                .getText();
    }
}
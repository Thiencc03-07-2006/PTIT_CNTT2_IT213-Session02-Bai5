# 2. Vì sao đây là Loosely Coupled?

Nếu viết:

```java
private final OllamaChatModel chatModel;
```

thì Service bị phụ thuộc trực tiếp vào implementation:

```text
FeedbackAnalysisService
        ↓
OllamaChatModel
        ↓
Ollama
```

Khi chuyển sang OpenAI/OpenRouter, phải sửa code:

```java
private final OpenAiChatModel chatModel;
```

Đây là **tight coupling**.

---

Ngược lại, code:

```java
private final ChatModel chatModel;
```

chỉ phụ thuộc vào **interface**.

```text
FeedbackAnalysisService
        ↓
    ChatModel
    /      \
   /        \
Ollama     OpenAI
```

Implementation cụ thể được Spring **Dependency Injection (DI)** cung cấp lúc runtime.

Do đó:

```text
Profile = local
     ↓
ChatModel → OllamaChatModel

Profile = cloud
     ↓
ChatModel → OpenAiChatModel
```

Nhưng:

```text
FeedbackAnalysisService.java
```

**không thay đổi**.

Đây chính là:

> **Programming to Interface** — lập trình dựa trên abstraction/interface thay vì implementation cụ thể.

### Lợi ích

* Giảm **coupling**.
* Dễ thay đổi AI provider.
* Dễ test/mock Service.
* Không phải sửa business logic khi chuyển Local ↔ Cloud.
* Phù hợp kiến trúc **Hybrid AI Runtime** của Session 02.

---

# 3. Xử lý xung đột khi có cả Ollama và OpenAI starter

Nếu project có:

```gradle
implementation 'org.springframework.ai:spring-ai-starter-model-ollama'
implementation 'org.springframework.ai:spring-ai-starter-model-openai'
```

Spring AI có thể tạo nhiều implementation của `ChatModel`.

Khi đó:

```java
public FeedbackAnalysisService(ChatModel chatModel)
```

có thể không xác định được phải inject bean nào.

Có thể gặp lỗi dạng:

```text
NoUniqueBeanDefinitionException
expected single matching bean but found 2
```

Có hai cách xử lý phù hợp với bài học.

---

## Cách 1 — `@Profile` + `@Primary`

Đây là cách phù hợp nhất với kiến trúc **local/cloud**.

Tạo:

```java
package com.rlogistics.config;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;

@Configuration
public class ChatModelConfig {

    @Bean
    @Primary
    @Profile("local")
    public ChatModel localChatModel(
            OllamaChatModel ollamaChatModel) {

        return ollamaChatModel;
    }

    @Bean
    @Primary
    @Profile("cloud")
    public ChatModel cloudChatModel(
            OpenAiChatModel openAiChatModel) {

        return openAiChatModel;
    }
}
```

### Khi chạy local

```properties
spring.profiles.active=local
```

Spring kích hoạt:

```text
localChatModel
      ↓
OllamaChatModel
      ↓
FeedbackAnalysisService
```

### Khi chạy cloud

```properties
spring.profiles.active=cloud
```

Spring kích hoạt:

```text
cloudChatModel
      ↓
OpenAiChatModel
      ↓
FeedbackAnalysisService
```

Service vẫn giữ nguyên:

```java
public FeedbackAnalysisService(ChatModel chatModel) {
    this.chatModel = chatModel;
}
```

---

# 4. Có thể kết hợp tắt provider không sử dụng

Trong `application-local.properties`:

```properties
spring.ai.ollama.base-url=http://localhost:11434
spring.ai.ollama.chat.options.model=qwen2.5-coder:7b

spring.ai.openai.chat.enabled=false
```

Trong `application-cloud.properties`:

```properties
spring.ai.openai.api-key=${OPENROUTER_API_KEY}
spring.ai.openai.base-url=https://openrouter.ai/api/v1
spring.ai.openai.chat.options.model=google/gemini-2.5-flash

spring.ai.ollama.chat.enabled=false
```

Như vậy:

```text
LOCAL
Ollama ON
OpenAI OFF

CLOUD
Ollama OFF
OpenAI ON
```

Điều này giúp giảm khả năng phát sinh **multi-bean conflict**.

---

# 5. Cách 2 — Dùng `@Primary`

Nếu trong application có nhiều `ChatModel` nhưng muốn một bean được ưu tiên:

```java
@Bean
@Primary
public ChatModel primaryChatModel(...) {
    return ...;
}
```

Spring sẽ ưu tiên bean có `@Primary` khi Service yêu cầu:

```java
ChatModel chatModel
```

Tuy nhiên, nếu mục tiêu là **switch local/cloud**, chỉ dùng `@Primary` không linh hoạt bằng `@Profile`.

### So sánh

| Giải pháp             | Mục đích                             |
| --------------------- | ------------------------------------ |
| `@Profile`            | Chọn implementation theo môi trường  |
| `@Primary`            | Chọn bean mặc định khi có nhiều bean |
| `@Profile + @Primary` | **Phù hợp nhất cho Hybrid AI**       |

---

# 6. Kiến trúc hoàn chỉnh

```text
                   ┌──────────────────────────┐
                   │ FeedbackAnalysisService  │
                   │                          │
                   │ ChatModel chatModel      │
                   └────────────┬─────────────┘
                                │
                         ChatModel interface
                                │
                     ┌──────────┴──────────┐
                     │                     │
               profile=local         profile=cloud
                     │                     │
                     ▼                     ▼
             OllamaChatModel        OpenAiChatModel
                     │                     │
                     ▼                     ▼
              Ollama :11434          OpenRouter
                                          │
                                          ▼
                                      Gemini
```

## Đáp án trọng tâm để học

> **1.** `FeedbackAnalysisService` inject `ChatModel` interface và gọi `chatModel.call(new Prompt(...))`.

> **2.** Inject `ChatModel` giúp Service phụ thuộc vào **abstraction**, không phụ thuộc implementation cụ thể → đạt **Loose Coupling / Programming to Interface**.

> **3.** Khi có cả Ollama và OpenAI starter, có thể xảy ra **NoUniqueBeanDefinitionException**. Dùng `@Profile("local")` cho Ollama và `@Profile("cloud")` cho OpenAI, kết hợp `@Primary` để xác định bean ưu tiên.

**Công thức kiến trúc cần nhớ:**

> **Controller/Service → `ChatModel` interface → Provider implementation → Ollama/OpenRouter/OpenAI**

Đây là điểm cốt lõi của Lesson 02.

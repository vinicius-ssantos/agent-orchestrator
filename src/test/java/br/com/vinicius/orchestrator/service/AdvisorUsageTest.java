package br.com.vinicius.orchestrator.service;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.advisor.UsageAccumulator;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatResponse;
import static org.junit.jupiter.api.Assertions.*;

/** Contrato offline da biblioteca fixada. Não há provider nem reserva financeira. */
class AdvisorUsageTest {
    private static ChatResponse round(int prompt,int completion){
        return new ChatResponse(List.of(),ChatResponseMetadata.builder()
            .usage(new DefaultUsage(prompt,completion)).build());
    }
    @Test void cumulativeAdvisorResponseIsNotAnotherDelta(){
        var rounds=new UsageAccumulator();
        assertNull(rounds.accumulatedResponse());
        rounds.addRoundResponse(round(7,2));
        rounds.addRoundResponse(round(5,3));
        var usage=rounds.accumulatedResponse().getMetadata().getUsage();
        assertEquals(12,usage.getPromptTokens());
        assertEquals(5,usage.getCompletionTokens());
        assertEquals(17,usage.getTotalTokens());
        assertEquals(17,rounds.accumulatedResponse().getMetadata().getUsage().getTotalTokens());
        assertNull(new UsageAccumulator().accumulatedResponse());
    }
}

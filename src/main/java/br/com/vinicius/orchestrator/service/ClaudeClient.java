package br.com.vinicius.orchestrator.service;

import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/**
 * Fala com o executor Claude (runner/claude) no mesmo pod. O token da assinatura fica só
 * no executor. Outro provedor (Codex, Ollama) é outro executor com o mesmo contrato.
 */
final class ClaudeClient {
    record Answer(String outcome,String sessionId,String text,String usage){}
    private final String base;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final ObjectMapper json=new ObjectMapper();
    ClaudeClient(String base){
        var uri=URI.create(base);
        // Sem autenticação própria: só dentro do pod.
        if(!"http".equals(uri.getScheme())||!"127.0.0.1".equals(uri.getHost()))throw new IllegalArgumentException("executor apenas em 127.0.0.1");
        this.base=base;
    }
    /** false com franquia esgotada, credencial recusada ou executor fora: nada é reivindicado. */
    boolean ready(){
        try{return send(HttpRequest.newBuilder(URI.create(base+"/ready")).timeout(Duration.ofSeconds(3)).build(),HttpResponse.BodyHandlers.discarding()).statusCode()==200;}
        catch(java.io.IOException e){return false;}
    }
    Answer ask(String prompt,String sessionId){
        var in=new HashMap<String,String>();
        in.put("prompt",prompt);
        if(sessionId!=null)in.put("session_id",sessionId);
        var request=HttpRequest.newBuilder(URI.create(base+"/run")).timeout(Duration.ofSeconds(115))
            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(in))).build();
        try{
            var response=send(request,HttpResponse.BodyHandlers.ofLines());
            try(var lines=response.body()){
                if(response.statusCode()!=200)return new Answer("unavailable",null,null,null);
                // Os eventos intermediários são progresso; só o último decide.
                var last=lines.filter(l->!l.isBlank()).reduce((a,b)->b).map(json::readTree).orElse(null);
                if(last==null)return new Answer("failed",null,null,null);
                if("result".equals(last.path("type").asString("")))
                    return new Answer("ok",last.path("session_id").asString(""),last.path("text").asString(""),last.path("usage").toString());
                return new Answer(last.path("kind").asString("failed"),null,null,null);
            }
        }catch(java.io.IOException|java.io.UncheckedIOException e){return new Answer("unavailable",null,null,null);}
    }
    private <T> HttpResponse<T> send(HttpRequest r,HttpResponse.BodyHandler<T> h) throws java.io.IOException {
        try{return http.send(r,h);}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException("interrompido",e);}
    }
}

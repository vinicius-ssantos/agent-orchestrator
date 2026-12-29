package br.com.vinicius.orchestrator.service;

import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;
import tools.jackson.databind.DeserializationFeature;

/**
 * Fala com o executor Claude (runner/claude) no mesmo pod. O token da assinatura fica só
 * no executor. Outro provedor (Codex, Ollama) é outro executor com o mesmo contrato.
 */
final class ClaudeClient {
    record Answer(String outcome,String sessionId,String text,String usage){}
    private final String base;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).build();
    private final ObjectMapper json=new ObjectMapper();
    private final Duration deadline;
    ClaudeClient(String base){this(base,Duration.ofSeconds(115));}
    ClaudeClient(String base,Duration deadline){
        this.deadline=deadline;
        var uri=URI.create(base);
        // Sem autenticação própria: só dentro do pod.
        if(!"http".equals(uri.getScheme())||!"127.0.0.1".equals(uri.getHost()))throw new IllegalArgumentException("executor apenas em 127.0.0.1");
        this.base=base;
    }
    /** false com franquia esgotada, credencial recusada ou executor fora: nada é reivindicado. */
    boolean ready(){
        var request=HttpRequest.newBuilder(URI.create(base+"/ready")).timeout(Duration.ofSeconds(3)).build();
        try{return exchange(request,1024).statusCode()==200;}
        catch(TimeoutException|ExecutionException e){return false;}
    }
    Answer ask(String prompt,String sessionId){
        var in=new HashMap<String,String>();
        in.put("prompt",prompt);
        if(sessionId!=null)in.put("session_id",sessionId);
        var request=HttpRequest.newBuilder(URI.create(base+"/run")).timeout(deadline)
            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(in))).build();
        try{
            var response=exchange(request,4*1024*1024);
            if(response.statusCode()!=200)return failure("unavailable");
            return decode(response.body());
        }catch(TimeoutException e){return failure("timeout");}
        catch(ExecutionException e){return failure(e.getCause() instanceof HttpTimeoutException?"timeout":"unavailable");}
    }

    private HttpResponse<byte[]> exchange(HttpRequest request,int limit) throws ExecutionException,TimeoutException {
        var pending=http.sendAsync(request,info->new LimitedBody(limit));
        try{return pending.get(request.timeout().orElseThrow().toMillis(),TimeUnit.MILLISECONDS);}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException("interrompido",e);}
        finally{if(!pending.isDone())pending.cancel(true);}
    }

    private static Answer failure(String kind){return new Answer(kind,null,null,null);}

    /** O runner encerra cada evento com LF. EOF parcial ou dois terminais são ambíguos. */
    private Answer decode(byte[] bytes){
        if(bytes.length==0||bytes[bytes.length-1]!='\n')return failure("failed");
        Answer terminal=null;
        var reader=json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY);
        try{
            var lines=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes))
                .toString().lines().iterator();
            while(lines.hasNext()){
                if(terminal!=null)return failure("failed");
                var event=reader.readTree(lines.next());
                if(event==null||!event.isObject())return failure("failed");
                switch(event.path("type").asString("")){
                    case "start","text","quota" -> { /* Progresso sem efeito no resultado. */ }
                    case "error" -> {
                        var kind=event.path("kind").asString("");
                        terminal=failure(switch(kind){
                            case "auth","billing","limit","timeout" -> kind;
                            default -> "failed";
                        });
                    }
                    case "result" -> {
                        var session=event.path("session_id").asString("");
                        var text=event.path("text");
                        var usage=event.path("usage");
                        if(!event.path("session_id").isString()||!session.matches("[A-Za-z0-9_-]{1,64}")
                                ||!text.isString()||text.asString().indexOf(0)>=0
                                ||text.asString().getBytes(StandardCharsets.UTF_8).length>262144
                                ||!usage.isObject()||usage.toString().length()>200)return failure("failed");
                        var fields=Set.of("input_tokens","output_tokens");
                        if(!fields.containsAll(usage.propertyNames()))return failure("failed");
                        for(var key:fields){
                            var n=usage.path(key);
                            if(!n.isMissingNode()&&!n.isNull()&&(!n.isIntegralNumber()||!n.canConvertToLong()||n.asLong()<0))
                                return failure("failed");
                        }
                        terminal=new Answer("ok",session,text.asString(),usage.toString());
                    }
                    default -> {return failure("failed");}
                }
            }
            return terminal==null?failure("failed"):terminal;
        }catch(tools.jackson.core.JacksonException|java.nio.charset.CharacterCodingException e){
            return failure("failed");
        }
    }
}

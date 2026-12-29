package br.com.vinicius.orchestrator.service;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class ClaudeClientTest {
    private static final String RESULT="""
        {"type":"result","session_id":"s-1","text":"olá","usage":{"input_tokens":2}}
        """;
    private HttpServer server;
    private ClaudeClient client;
    private volatile String body;
    private volatile boolean stall;
    private final CountDownLatch release=new CountDownLatch(1);

    @BeforeEach void start() throws Exception {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/run",x->{
            try(x){
                x.getRequestBody().readAllBytes();
                x.sendResponseHeaders(200,0);
                var out=x.getResponseBody();
                out.write(body.getBytes(StandardCharsets.UTF_8));
                out.flush();
                if(stall)try{release.await(5,java.util.concurrent.TimeUnit.SECONDS);}
                catch(InterruptedException e){Thread.currentThread().interrupt();}
            }
        });
        server.start();
        client=new ClaudeClient("http://127.0.0.1:"+server.getAddress().getPort(),Duration.ofMillis(750));
    }
    @AfterEach void stop(){release.countDown();server.stop(0);}

    @Test void onlyAcceptsOneTerminalResult(){
        body="""
            {"type":"start"}
            {"type":"quota"}
            {"type":"text","text":"parcial"}
            """+RESULT;
        assertEquals("olá",client.ask("p",null).text());
        for(var invalid:List.of(RESULT+RESULT,RESULT+"{}",RESULT.trim(),"{malformado}\n"+RESULT,
                "{\"type\":\"error\",\"kind\":\"ok\"}\n","{\"type\":\"text\"}\n",
                "{\"type\":\"result\"}\n",RESULT.replace("s-1",""),RESULT.replace("2","-1"),RESULT.replace("input_tokens","extra"),
                RESULT.replace("olá","a".repeat(262145)),"\n"+RESULT)){
            body=invalid;
            var answer=client.ask("p",null);
            assertEquals("failed",answer.outcome());
            assertNull(answer.text());
            assertNull(answer.sessionId());
        }
    }
    @Test void deadlineCoversBodyEvenAfterResult(){
        stall=true;body=RESULT;
        assertTimeoutPreemptively(Duration.ofSeconds(3),()->assertEquals("timeout",client.ask("p",null).outcome()));
    }
    @Test void excessiveResponseIsDiscarded(){
        body=" ".repeat(4*1024*1024)+RESULT;
        assertNotEquals("ok",client.ask("p",null).outcome());
    }
}

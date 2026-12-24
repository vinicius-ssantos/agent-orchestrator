package br.com.vinicius.orchestrator.service;

import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Pergunta ao Claude; resume é o objetivo anterior cuja sessão deve continuar ("" = sessão nova). */
record ClaudeRequest(String goal,String prompt,String resume){
    private static final Pattern GOAL=Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,95}");
    private static final ObjectMapper JSON=new ObjectMapper();
    ClaudeRequest {
        if(goal==null||!GOAL.matcher(goal).matches())throw new IllegalArgumentException("objetivo invalido");
        if(resume==null||!resume.isEmpty()&&!GOAL.matcher(resume).matches())throw new IllegalArgumentException("objetivo anterior invalido");
        if(prompt==null||prompt.isBlank())throw new IllegalArgumentException("pergunta vazia");
    }
    String body(){
        var body=JSON.writeValueAsString(this);
        if(body.getBytes(StandardCharsets.UTF_8).length>4096)throw new IllegalArgumentException("pergunta acima de 4096 bytes");
        return body;
    }
    static ClaudeRequest parse(String body){return JSON.readValue(body,ClaudeRequest.class);}
}

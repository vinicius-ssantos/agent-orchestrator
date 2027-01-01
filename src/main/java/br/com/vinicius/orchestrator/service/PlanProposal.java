package br.com.vinicius.orchestrator.service;

import br.com.vinicius.orchestrator.domain.Contracts.*;
import br.com.vinicius.orchestrator.domain.Dag;
import java.util.*;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * AO-23: valida um plano proposto por modelo antes de qualquer admissão. O modelo só escolhe nomes e
 * dependências; fonte, recurso, prioridade e tentativas vêm do chamador. Não há cliente de modelo aqui.
 */
public final class PlanProposal {
    private PlanProposal(){}
    private static final int MAX_BYTES=16_384, MAX_TASKS=32;
    private static final ObjectMapper JSON=new ObjectMapper();

    public static Plan parse(String json,Goal goal,String resource,long remainingUnits){
        if(json==null||json.length()>MAX_BYTES)throw invalid("tamanho");
        JsonNode root;
        try{
            root=JSON.reader().with(tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .with(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).readTree(json);
        }catch(JacksonException e){throw invalid("JSON");}
        fields(root,Set.of("tasks"));
        var array=root.get("tasks");
        if(!array.isArray()||array.isEmpty()||array.size()>MAX_TASKS)throw invalid("tarefas");
        if(goal.sources().size()!=1)throw invalid("fonte");
        var tasks=new ArrayList<Task>();
        for(var node:array){
            fields(node,Set.of("id","dependencies"));
            var dependencies=node.get("dependencies");
            if(!node.get("id").isString()||!dependencies.isArray())throw invalid("tarefa");
            var names=new LinkedHashSet<String>();
            for(var d:dependencies)if(!d.isString()||!names.add(d.asString()))throw invalid("dependência");
            tasks.add(new Task(1,node.get("id").asString(),goal.sources().getFirst(),resource,names,50,1));
        }
        if(tasks.size()>remainingUnits)throw invalid("orçamento");
        var plan=new Plan(1,goal.goalId(),1,tasks);
        Dag.validate(goal,plan);
        return plan;
    }
    private static void fields(JsonNode node,Set<String> expected){
        if(node==null||!node.isObject()||!new HashSet<>(node.propertyNames()).equals(expected))throw invalid("campos");
    }
    private static IllegalArgumentException invalid(String what){return new IllegalArgumentException("proposta inválida: "+what);}
}

package br.com.vinicius.orchestrator.domain;

import java.util.*;
import static br.com.vinicius.orchestrator.domain.Contracts.*;

/** Validação e ordenação determinística, sem LLM. */
public final class Dag {
    private Dag() {}
    public record Analysis(List<String> order,int criticalPathTasks) {}
    public static Analysis validate(Goal goal,Plan plan) {
        Objects.requireNonNull(goal); Objects.requireNonNull(plan);
        if(!goal.goalId().equals(plan.goalId())) throw new IllegalArgumentException("goal divergente");
        var tasks=new TreeMap<String,Task>();
        for(var t:plan.tasks()){
            if(!goal.sources().contains(t.source())) throw new IllegalArgumentException("fonte fora do objetivo");
            tasks.put(t.taskId(),t);
        }
        var indegree=new HashMap<String,Integer>();
        var children=new HashMap<String,List<String>>();
        for(var t:tasks.values()){
            indegree.put(t.taskId(),t.dependencies().size());
            for(var p:t.dependencies()){
                if(!tasks.containsKey(p)) throw new IllegalArgumentException("dependencia ausente");
                children.computeIfAbsent(p,k->new ArrayList<>()).add(t.taskId());
            }
        }
        var ready=new PriorityQueue<String>();
        var depth=new HashMap<String,Integer>();
        indegree.forEach((k,v)->{if(v==0){ready.add(k);depth.put(k,1);}});
        var order=new ArrayList<String>();
        int longest=0;
        while(!ready.isEmpty()){
            var id=ready.remove(); order.add(id);
            int level=depth.get(id); longest=Math.max(longest,level);
            for(var c:children.getOrDefault(id,List.of())){
                depth.merge(c,level+1,Math::max);
                if(indegree.merge(c,-1,Integer::sum)==0) ready.add(c);
            }
        }
        if(order.size()!=tasks.size()) throw new IllegalArgumentException("ciclo no DAG");
        return new Analysis(List.copyOf(order),longest);
    }
}

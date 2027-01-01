package br.com.vinicius.orchestrator.domain;

import java.util.*;

/** AO-32: condições para integrar no SHA esperado. Não faz merge e não concede autoridade. */
public final class Integration {
    private Integration(){}
    public enum Blocker { HEAD_DRIFT, BASE_STALE, CHECKS_MISSING, CHECKS_FAILED, REVIEW_MISSING, AUTHORITY_DENIED }
    public record Check(String name,String sha,boolean success){}
    /** authorityGranted vem da Git Authority ou da política externa, nunca do plano ou do modelo. */
    public record Request(String expectedHead,String actualHead,boolean baseCurrent,Set<String> requiredChecks,
                          List<Check> checks,boolean reviewed,boolean authorityGranted){
        public Request{
            requiredChecks=Set.copyOf(requiredChecks);checks=List.copyOf(checks);
            if(expectedHead==null||!expectedHead.matches("[0-9a-f]{40}")||requiredChecks.isEmpty())
                throw new IllegalArgumentException("pedido inválido");
        }
    }
    public static Set<Blocker> blockers(Request r){
        var found=EnumSet.noneOf(Blocker.class);
        if(!r.expectedHead().equals(r.actualHead()))found.add(Blocker.HEAD_DRIFT);
        if(!r.baseCurrent())found.add(Blocker.BASE_STALE);
        for(var name:r.requiredChecks()){
            var atHead=r.checks().stream().filter(c->c.name().equals(name)&&c.sha().equals(r.expectedHead())).toList();
            if(atHead.isEmpty())found.add(Blocker.CHECKS_MISSING);
            else if(atHead.stream().anyMatch(c->!c.success()))found.add(Blocker.CHECKS_FAILED);
        }
        if(!r.reviewed())found.add(Blocker.REVIEW_MISSING);
        if(!r.authorityGranted())found.add(Blocker.AUTHORITY_DENIED);
        return Collections.unmodifiableSet(found);
    }
}

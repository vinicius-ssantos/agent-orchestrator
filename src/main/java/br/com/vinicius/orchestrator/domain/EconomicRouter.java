package br.com.vinicius.orchestrator.domain;

import java.util.*;

/**
 * AO-21: escolha determinística de executor. É só uma proposta: não concede grant, não reserva
 * orçamento e não despacha. A admissão continua sendo a barreira.
 */
public final class EconomicRouter {
    private EconomicRouter(){}
    /** Ordem de preferência, do mais barato ao mais caro. */
    public enum Tier { DETERMINISTIC, LOCAL, REMOTE, PREMIUM }
    public enum Rejection { UNAVAILABLE, TOOL_NOT_GRANTED, QUALITY, ALREADY_FAILED, PREMIUM_NOT_ALLOWED, BUDGET }

    /** Consumo observado. knownUnits soma só as execuções medidas; as sem medida nunca valem zero. */
    public record History(long successes,long measuredRuns,long unmeasuredRuns,long knownUnits){
        public History{
            if(successes<0||measuredRuns<0||unmeasuredRuns<0||knownUnits<0||successes>measuredRuns+unmeasuredRuns)
                throw new IllegalArgumentException("histórico inválido");
        }
        public static final History NONE=new History(0,0,0,0);
    }
    public record Candidate(String id,Tier tier,String tool,int qualifiedLevel,boolean available,
                            long worstCaseUnits,History history){
        public Candidate{
            Contracts.id(id);Objects.requireNonNull(tier);Objects.requireNonNull(tool);Objects.requireNonNull(history);
            if(qualifiedLevel<0||worstCaseUnits<0)throw new IllegalArgumentException("candidato inválido");
        }
        /** Sem sucesso medido, ou com consumo faltando, vale o pior caso declarado. */
        double expectedUnitsPerSuccess(){
            if(history.successes()==0||history.unmeasuredRuns()>0)return worstCaseUnits;
            return (double)history.knownUnits()/history.successes();
        }
    }
    public record Task(int requiredLevel,Set<String> grantedTools,long remainingUnits,Set<String> failed,
                       int maxAttempts,boolean premiumAllowed){
        public Task{
            grantedTools=Set.copyOf(grantedTools);failed=Set.copyOf(failed);
            if(requiredLevel<0||remainingUnits<0||maxAttempts<1)throw new IllegalArgumentException("tarefa inválida");
        }
    }
    public record Decision(Optional<String> chosen,Map<String,Rejection> rejected){}

    public static Decision route(Task task,List<Candidate> candidates){
        var rejected=new TreeMap<String,Rejection>();
        var eligible=new ArrayList<Candidate>();
        var seen=new HashSet<String>();
        for(var c:candidates){
            if(!seen.add(c.id()))throw new IllegalArgumentException("candidato repetido");
            Rejection why=rejection(task,c);
            if(why==null)eligible.add(c);else rejected.put(c.id(),why);
        }
        // Escalonamento limitado: esgotadas as tentativas, ninguém é escolhido.
        var chosen=task.failed().size()>=task.maxAttempts()?Optional.<String>empty():eligible.stream()
            .min(Comparator.comparing(Candidate::tier).thenComparingDouble(Candidate::expectedUnitsPerSuccess)
                .thenComparing(Candidate::id)).map(Candidate::id);
        return new Decision(chosen,Collections.unmodifiableMap(rejected));
    }
    private static Rejection rejection(Task task,Candidate c){
        if(!task.grantedTools().contains(c.tool()))return Rejection.TOOL_NOT_GRANTED;
        if(!c.available())return Rejection.UNAVAILABLE;
        if(task.failed().contains(c.id()))return Rejection.ALREADY_FAILED;
        if(c.qualifiedLevel()<task.requiredLevel())return Rejection.QUALITY;
        if(c.tier()==Tier.PREMIUM&&!task.premiumAllowed())return Rejection.PREMIUM_NOT_ALLOWED;
        if(c.worstCaseUnits()>task.remainingUnits())return Rejection.BUDGET;
        return null;
    }
}

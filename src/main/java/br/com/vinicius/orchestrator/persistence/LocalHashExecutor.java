package br.com.vinicius.orchestrator.persistence;

import br.com.vinicius.orchestrator.domain.ExecutionContracts.*;
import java.util.*;

/**
 * Executor sob admissão. Por padrão só faz o hash dos bytes. Um runner com efeito externo
 * deve ser idempotente e devolver o hash da entrada só depois de confirmar o efeito.
 */
public final class LocalHashExecutor implements ExecutorPort {
    @FunctionalInterface public interface HashRunner {String hash(byte[] bytes);}
    private final JdbcAdmissionStore admission;
    private final HashRunner runner;
    public LocalHashExecutor(JdbcAdmissionStore admission){this(admission,Migration::sha256);}
    // Escolhido pelo processo (nunca pelo pedido).
    public LocalHashExecutor(JdbcAdmissionStore admission,HashRunner runner){
        this.admission=Objects.requireNonNull(admission);this.runner=Objects.requireNonNull(runner);
    }
    @Override public Result reserve(String credential,Request request){return admission.reserve(credential,request);}
    @Override public Result start(String credential,Request request,byte[] input){
        if(input==null||input.length>request.maxInputBytes())throw new JdbcAdmissionStore.Denied();
        byte[] copy=input.clone();
        if(!Migration.sha256(copy).equals(request.inputDigest()))throw new JdbcAdmissionStore.Denied();
        var ticket=admission.begin(credential,request);
        try{return admission.complete(credential,request,ticket,runner.hash(copy));}
        catch(RuntimeException e){
            admission.unknown(ticket);
            // Nunca retornar digest/uso se a credencial deixou de ser válida.
            return admission.inspect(credential,request.operationId());
        }finally{Arrays.fill(copy,(byte)0);}
    }
    @Override public Result status(String credential,UUID operationId){return admission.inspect(credential,operationId);}
    @Override public Result inspect(String credential,UUID operationId){return admission.inspect(credential,operationId);}
    @Override public List<Event> events(String credential,UUID operationId,long after){return admission.events(credential,operationId,after);}
    @Override public Result cancel(String credential,UUID operationId){return admission.cancel(credential,operationId);}
}

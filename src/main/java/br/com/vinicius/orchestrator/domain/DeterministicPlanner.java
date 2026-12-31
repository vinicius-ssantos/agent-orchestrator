package br.com.vinicius.orchestrator.domain;

import java.util.*;
import static br.com.vinicius.orchestrator.domain.Contracts.*;

/** Somente planos candidatos. A fila, os grants e o orçamento pertencem ao motor. */
public final class DeterministicPlanner {
    private DeterministicPlanner() {}

    public static final int MAX_REPLANS = 3;
    public enum Template { SIMPLE, OPENSPEC, ADR, OPENSPEC_ADR }
    public enum Cause { CONTRACT_CHANGED, EVIDENCE_REJECTED, NO_PROGRESS }

    /** Evento do chamador confiável, vinculado ao estado observado antes da decisão. */
    public record Change(UUID eventId, long revision, long journalSeq, Cause cause, String taskId) {
        public Change {
            Objects.requireNonNull(eventId);
            Objects.requireNonNull(cause);
            Contracts.id(taskId);
            if (revision < 1 || journalSeq < 1) throw new IllegalArgumentException("revisão ou sequência inválida");
        }
    }

    /** Os nomes das etapas são fixos. Nem a descrição do objetivo nem o texto do repositório são comandos. */
    public static Plan initial(Goal goal, Template template, String resource) {
        Objects.requireNonNull(template);
        if (goal.sources().size() != 1 || !goal.requestedCapabilities().contains(Capability.READ))
            throw new IllegalArgumentException("template requer uma fonte e leitura");
        var source = goal.sources().getFirst();
        var tasks = new ArrayList<Task>();
        var inputs = new TreeSet<String>();
        if (template == Template.OPENSPEC || template == Template.OPENSPEC_ADR) {
            tasks.add(step("openspec.proposal", source, resource, Set.of()));
            tasks.add(step("openspec.spec", source, resource, Set.of("openspec.proposal")));
            inputs.add("openspec.spec");
        }
        if (template == Template.ADR || template == Template.OPENSPEC_ADR) {
            tasks.add(step("adr.context", source, resource, Set.of()));
            tasks.add(step("adr.decision", source, resource, Set.of("adr.context")));
            inputs.add("adr.decision");
        }
        if (inputs.isEmpty()) {
            tasks.add(step("verify", source, resource, Set.of()));
        } else {
            tasks.add(step("validate", source, resource, inputs));
            tasks.add(step("verify", source, resource, Set.of("validate")));
        }
        return validated(goal, new Plan(VERSION, goal.goalId(), 1, tasks));
    }

    private static Task step(String id, Source source, String resource, Set<String> dependencies) {
        return new Task(VERSION, id, source, resource, dependencies, 50, 3);
    }

    /** A hierarquia restringe o escopo do filho. Não delega autoridade nem cria orçamento. */
    public static void validateChild(Goal parent, Goal child) {
        if (!parent.goalId().equals(child.parentGoalId()) || child.deadline().isAfter(parent.deadline())
                || !parent.sources().containsAll(child.sources())
                || !parent.requestedCapabilities().containsAll(child.requestedCapabilities())
                || !parent.policyRef().equals(child.policyRef()) || !parent.budgetRef().equals(child.budgetRef()))
            throw new IllegalArgumentException("objetivo filho fora do escopo");
    }

    private static Plan validated(Goal goal, Plan plan) {
        var dag = Dag.validate(goal, plan);
        if (dag.criticalPathTasks() > 64) throw new IllegalArgumentException("profundidade excessiva");
        var fanOut = new HashMap<String, Integer>();
        for (var task : plan.tasks()) for (var dep : task.dependencies())
            if (fanOut.merge(dep, 1, Integer::sum) > 32) throw new IllegalArgumentException("dependentes em excesso");
        return plan;
    }

    /**
     * Revalida o alvo e seus consumidores já concluídos em novas tarefas.
     * Apenas a fronteira ainda pendente ganha pré-requisitos. O histórico é imutável.
     */
    public static Plan revise(Goal goal, Plan plan, Change change, Map<String, TaskState> states,
                              Set<String> stalled) {
        if (plan.revision() != change.revision() || plan.revision() > MAX_REPLANS)
            throw new IllegalStateException("revisão obsoleta ou limite atingido");
        var order = Dag.validate(goal, plan).order();
        var tasks = new TreeMap<String, Task>();
        for (Task task : plan.tasks()) tasks.put(task.taskId(), task);
        if (!tasks.keySet().equals(states.keySet()) || !tasks.containsKey(change.taskId()))
            throw new IllegalArgumentException("alvo ou fotografia inválida");
        var target = states.get(change.taskId());
        if (change.cause() == Cause.NO_PROGRESS && (target != TaskState.READY || !stalled.contains(change.taskId())))
            throw new IllegalStateException("sem estagnação comprovada");
        if (change.cause() == Cause.EVIDENCE_REJECTED && target != TaskState.COMPLETED)
            throw new IllegalStateException("sem evidência anterior");

        long revision = plan.revision() + 1;
        var replacements = new HashMap<String, String>();
        var added = new ArrayList<Task>();
        for (String id : order) {
            Task original = tasks.get(id);
            var extra = new TreeSet<String>();
            for (var dep : original.dependencies()) {
                if (replacements.containsKey(dep)) extra.add(replacements.get(dep));
            }
            boolean root = id.equals(change.taskId());
            if (!root && extra.isEmpty()) continue;
            TaskState state = states.get(id);
            if (state != TaskState.COMPLETED && state != TaskState.READY && state != TaskState.PLANNED)
                throw new IllegalStateException("reconciliar antes de replanejar");
            if (state == TaskState.COMPLETED || root) {
                var check = "recheck.r" + revision + "." + (added.size() + 1);
                if (tasks.containsKey(check)) throw new IllegalArgumentException("identificador reservado em uso");
                if (state == TaskState.COMPLETED) extra.add(id);
                else extra.addAll(original.dependencies());
                added.add(new Task(VERSION, check, original.source(), original.resourceId(), extra,
                        original.priority(), original.maxAttempts()));
                if (state == TaskState.COMPLETED) {
                    replacements.put(id, check);
                    continue;
                }
                extra = new TreeSet<>(Set.of(check));
            }
            extra.addAll(original.dependencies());
            tasks.put(id, new Task(VERSION, id, original.source(), original.resourceId(), extra,
                    original.priority(), original.maxAttempts()));
        }
        var next = new ArrayList<>(tasks.values());
        next.addAll(added);
        return validated(goal, new Plan(VERSION, goal.goalId(), revision, next));
    }
}

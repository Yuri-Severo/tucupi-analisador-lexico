package br.edu.cesupa.tucupi.gramatica;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Conjuntos FIRST e FOLLOW de uma gramatica, por ponto fixo.
 *
 * <ul>
 *   <li><b>nulavel(A)</b>: A deriva a cadeia vazia.</li>
 *   <li><b>FIRST(X)</b>: terminais que podem iniciar uma cadeia derivada de X.</li>
 *   <li><b>FOLLOW(A)</b>: terminais que podem vir logo depois de A numa
 *       forma sentencial; contem {@code $} para o simbolo inicial.</li>
 * </ul>
 *
 * <p>Regras usadas (Dragon Book, cap. 4.4):</p>
 * <pre>
 *   FIRST(a) = {a}                              para terminal a
 *   FIRST(A) = uniao de FIRST(corpo) de cada producao A -> corpo
 *   para A -> X1..Xn: adiciona FIRST(X_{i+1}..X_n) - {eps} em FOLLOW(X_i),
 *                     e FOLLOW(A) em FOLLOW(X_i) se X_{i+1}..X_n anulaveis
 * </pre>
 */
public final class ConjuntosFirstFollow {

    private final Gramatica gramatica;
    private final Set<String> anulaveis = new HashSet<>();
    private final Map<String, Set<Simbolo>> first = new HashMap<>();
    private final Map<String, Set<Simbolo>> follow = new HashMap<>();

    public ConjuntosFirstFollow(Gramatica gramatica) {
        this.gramatica = gramatica;
        calcularAnulaveis();
        calcularFirst();
        calcularFollow();
    }

    private void calcularAnulaveis() {
        boolean mudou = true;
        while (mudou) {
            mudou = false;
            for (Producao p : gramatica.producoes()) {
                if (!anulaveis.contains(p.cabeca().nome()) && anulavelSequencia(p.corpo())) {
                    anulaveis.add(p.cabeca().nome());
                    mudou = true;
                }
            }
        }
    }

    private void calcularFirst() {
        for (String a : gramatica.naoTerminais()) {
            first.put(a, new LinkedHashSet<>());
        }
        boolean mudou = true;
        while (mudou) {
            mudou = false;
            for (Producao p : gramatica.producoes()) {
                Set<Simbolo> alvo = first.get(p.cabeca().nome());
                if (alvo.addAll(firstSequencia(p.corpo()))) {
                    mudou = true;
                }
            }
        }
    }

    private void calcularFollow() {
        for (String a : gramatica.naoTerminais()) {
            follow.put(a, new LinkedHashSet<>());
        }
        follow.get(gramatica.inicial().nome()).add(Simbolo.FIM);
        boolean mudou = true;
        while (mudou) {
            mudou = false;
            for (Producao p : gramatica.producoes()) {
                List<Simbolo> corpo = p.corpo();
                for (int i = 0; i < corpo.size(); i++) {
                    Simbolo x = corpo.get(i);
                    if (x.ehTerminal()) {
                        continue;
                    }
                    List<Simbolo> beta = corpo.subList(i + 1, corpo.size());
                    Set<Simbolo> alvo = follow.get(x.nome());
                    if (alvo.addAll(firstSequencia(beta))) {
                        mudou = true;
                    }
                    if (anulavelSequencia(beta) && alvo.addAll(follow.get(p.cabeca().nome()))) {
                        mudou = true;
                    }
                }
            }
        }
    }

    /** FIRST de uma sequencia de simbolos (sem eps). */
    public Set<Simbolo> firstSequencia(List<Simbolo> sequencia) {
        Set<Simbolo> resultado = new LinkedHashSet<>();
        for (Simbolo s : sequencia) {
            if (s.ehTerminal()) {
                resultado.add(s);
                return resultado;
            }
            resultado.addAll(first.get(s.nome()));
            if (!anulaveis.contains(s.nome())) {
                return resultado;
            }
        }
        return resultado;
    }

    /** Uma sequencia e anulavel se todos os seus simbolos forem anulaveis (vazia: sim). */
    public boolean anulavelSequencia(List<Simbolo> sequencia) {
        for (Simbolo s : sequencia) {
            if (s.ehTerminal() || !anulaveis.contains(s.nome())) {
                return false;
            }
        }
        return true;
    }

    public boolean anulavel(String naoTerminal) {
        return anulaveis.contains(naoTerminal);
    }

    public Set<Simbolo> first(String naoTerminal) {
        return first.get(naoTerminal);
    }

    public Set<Simbolo> follow(String naoTerminal) {
        return follow.get(naoTerminal);
    }

    /** Imprime FIRST e FOLLOW de cada nao-terminal, na ordem de aparicao. */
    public void imprimir(PrintStream out) {
        out.println("FIRST:");
        for (String a : ordem()) {
            out.printf("  FIRST(%s)%s = { %s }%n", a, anulavel(a) ? " [anulável]" : "", rotulos(first(a)));
        }
        out.println();
        out.println("FOLLOW:");
        for (String a : ordem()) {
            out.printf("  FOLLOW(%s) = { %s }%n", a, rotulos(follow(a)));
        }
    }

    private List<String> ordem() {
        List<String> nomes = new ArrayList<>();
        for (Producao p : gramatica.producoes()) {
            if (!nomes.contains(p.cabeca().nome())) {
                nomes.add(p.cabeca().nome());
            }
        }
        return nomes;
    }

    private static String rotulos(Set<Simbolo> simbolos) {
        return simbolos.stream().map(Simbolo::toString).collect(Collectors.joining(", "));
    }
}

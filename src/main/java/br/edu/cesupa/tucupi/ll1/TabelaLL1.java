package br.edu.cesupa.tucupi.ll1;

import br.edu.cesupa.tucupi.TokenType;
import br.edu.cesupa.tucupi.gramatica.ConjuntosFirstFollow;
import br.edu.cesupa.tucupi.gramatica.GramaticasTucupi;
import br.edu.cesupa.tucupi.gramatica.Gramatica;
import br.edu.cesupa.tucupi.gramatica.Producao;
import br.edu.cesupa.tucupi.gramatica.Simbolo;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tabela de analise sintatica LL(1): {@code M[A, a]} = producao a usar quando
 * o nao-terminal {@code A} esta no topo da pilha e o lookahead e {@code a}.
 *
 * <p>Construcao (Dragon Book, Algoritmo 4.31): para cada producao
 * {@code A -> alpha}:</p>
 * <ol>
 *   <li>para cada terminal {@code a} em FIRST(alpha): {@code M[A, a] = A -> alpha};</li>
 *   <li>se alpha e anulavel: para cada {@code b} em FOLLOW(A):
 *       {@code M[A, b] = A -> alpha} (inclusive {@code $}).</li>
 * </ol>
 * <p>Se alguma casela recebe duas producoes, a gramatica <b>nao e LL(1)</b>;
 * os conflitos sao guardados para o relatorio.</p>
 */
public final class TabelaLL1 {

    private final Gramatica gramatica;
    private final Map<String, Map<TokenType, Producao>> tabela = new LinkedHashMap<>();
    private final List<String> conflitos = new ArrayList<>();

    private TabelaLL1(Gramatica gramatica) {
        this.gramatica = gramatica;
    }

    public static TabelaLL1 construir(Gramatica gramatica, ConjuntosFirstFollow conjuntos) {
        TabelaLL1 t = new TabelaLL1(gramatica);
        for (String a : gramatica.naoTerminais()) {
            t.tabela.put(a, new LinkedHashMap<>());
        }
        for (Producao p : gramatica.producoes()) {
            String a = p.cabeca().nome();
            for (Simbolo s : conjuntos.firstSequencia(p.corpo())) {
                t.colocar(a, s.tipo(), p);
            }
            if (conjuntos.anulavelSequencia(p.corpo())) {
                for (Simbolo b : conjuntos.follow(a)) {
                    t.colocar(a, b.tipo(), p);
                }
            }
        }
        return t;
    }

    private void colocar(String a, TokenType terminal, Producao p) {
        Map<TokenType, Producao> linha = tabela.get(a);
        Producao existente = linha.get(terminal);
        if (existente == null) {
            linha.put(terminal, p);
        } else if (!existente.equals(p)) {
            conflitos.add(String.format("M[%s, %s]: \"%s\" x \"%s\"",
                    a, rotulo(terminal), existente, p));
        }
    }

    /** Producao da casela {@code M[naoTerminal, terminal]}, ou {@code null} se vazia (erro). */
    public Producao producao(String naoTerminal, TokenType terminal) {
        return tabela.getOrDefault(naoTerminal, Map.of()).get(terminal);
    }

    /** Terminais com casela preenchida na linha do nao-terminal (o que seria aceito). */
    public Set<TokenType> esperados(String naoTerminal) {
        return tabela.getOrDefault(naoTerminal, Map.of()).keySet();
    }

    public boolean ehLL1() {
        return conflitos.isEmpty();
    }

    public List<String> conflitos() {
        return conflitos;
    }

    /** Imprime a tabela: uma linha por nao-terminal, colunas com as casela preenchidas. */
    public void imprimir(PrintStream out) {
        out.println("Tabela LL(1)  (linha = nao-terminal, coluna = lookahead; numero = producao)");
        for (String a : tabela.keySet()) {
            Map<TokenType, Producao> linha = tabela.get(a);
            if (linha.isEmpty()) {
                continue;
            }
            out.printf("  %s:%n", a);
            for (Map.Entry<TokenType, Producao> e : linha.entrySet()) {
                out.printf("      %-22s -> (%d) %s%n", rotulo(e.getKey()), e.getValue().id(), e.getValue());
            }
        }
        out.println();
        if (ehLL1()) {
            out.println("Resultado: nenhuma casela com dois valores -> a gramatica E LL(1).");
        } else {
            out.println("Resultado: " + conflitos.size() + " conflito(s) -> a gramatica NAO e LL(1):");
            conflitos.forEach(c -> out.println("  " + c));
        }
    }

    private static String rotulo(TokenType t) {
        return GramaticasTucupi.rotulo(t);
    }

    public Gramatica gramatica() {
        return gramatica;
    }
}

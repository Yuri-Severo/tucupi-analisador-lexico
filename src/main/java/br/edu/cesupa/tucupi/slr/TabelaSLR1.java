package br.edu.cesupa.tucupi.slr;

import br.edu.cesupa.tucupi.TokenType;
import br.edu.cesupa.tucupi.gramatica.ConjuntosFirstFollow;
import br.edu.cesupa.tucupi.gramatica.GramaticasTucupi;
import br.edu.cesupa.tucupi.gramatica.Producao;
import br.edu.cesupa.tucupi.gramatica.Simbolo;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tabela de analise SLR(1): tabela ACTION (por terminal e lookahead) e GOTO
 * (por nao-terminal), construida a partir da colecao LR(0) e dos conjuntos
 * FOLLOW (Dragon Book, Algoritmo 4.46).
 *
 * <ul>
 *   <li>{@code A -> alpha . a beta} e {@code goto(Ii, a) = Ij}: ACTION[i, a] = deslocar j;</li>
 *   <li>{@code A -> alpha .} (item completo), para cada {@code a} em FOLLOW(A):
 *       ACTION[i, a] = reduzir pela producao;</li>
 *   <li>{@code S' -> S .} com lookahead {@code $}: ACTION = aceitar;</li>
 *   <li>{@code goto(Ii, A) = Ij}: GOTO[i, A] = j.</li>
 * </ul>
 * <p>Se alguma casela recebe duas acoes, a gramatica <b>nao e SLR(1)</b>.</p>
 */
public final class TabelaSLR1 {

    public enum Tipo { DESLOCA, REDUZ, ACEITA }

    /** Acao na tabela: {@code DESLOCA j}, {@code REDUZ p} ou {@code ACEITA}. */
    public record Acao(Tipo tipo, int valor) {
        @Override
        public String toString() {
            return switch (tipo) {
                case DESLOCA -> "s" + valor;
                case REDUZ -> "r" + valor;
                case ACEITA -> "acc";
            };
        }
    }

    private final ColecaoLR0 colecao;
    private final Map<Integer, Map<TokenType, Acao>> acoes = new LinkedHashMap<>();
    private final Map<Integer, Map<String, Integer>> desvios = new LinkedHashMap<>();
    private final List<String> conflitos = new ArrayList<>();

    private TabelaSLR1(ColecaoLR0 colecao) {
        this.colecao = colecao;
    }

    public static TabelaSLR1 construir(ColecaoLR0 colecao, ConjuntosFirstFollow conjuntos) {
        TabelaSLR1 t = new TabelaSLR1(colecao);
        for (int i = 0; i < colecao.quantidadeDeEstados(); i++) {
            t.acoes.put(i, new LinkedHashMap<>());
            t.desvios.put(i, new LinkedHashMap<>());

            for (Map.Entry<Simbolo, Integer> e : colecao.transicoes(i).entrySet()) {
                Simbolo x = e.getKey();
                if (x.ehTerminal()) {
                    t.colocar(i, x.tipo(), new Acao(Tipo.DESLOCA, e.getValue()));
                } else {
                    t.desvios.get(i).put(x.nome(), e.getValue());
                }
            }

            for (Item it : colecao.itens(i)) {
                Producao p = colecao.producao(it.producao());
                if (it.ponto() < p.corpo().size()) {
                    continue; // item nao completo: so desloca (tratado acima)
                }
                if (it.producao() == 0) {
                    t.colocar(i, TokenType.EOF, new Acao(Tipo.ACEITA, 0));
                    continue;
                }
                Set<Simbolo> seguidores = conjuntos.follow(p.cabeca().nome());
                for (Simbolo a : seguidores) {
                    t.colocar(i, a.tipo(), new Acao(Tipo.REDUZ, p.id()));
                }
            }
        }
        return t;
    }

    private void colocar(int estado, TokenType terminal, Acao acao) {
        Map<TokenType, Acao> linha = acoes.get(estado);
        Acao existente = linha.get(terminal);
        if (existente == null) {
            linha.put(terminal, acao);
        } else if (!existente.equals(acao)) {
            conflitos.add(String.format("estado I%d, lookahead %s: %s x %s",
                    estado, GramaticasTucupi.rotulo(terminal), existente, acao));
        }
    }

    /** ACTION[estado, terminal], ou {@code null} se vazia (erro). */
    public Acao acao(int estado, TokenType terminal) {
        return acoes.get(estado).get(terminal);
    }

    /** GOTO[estado, naoTerminal], ou {@code -1} se nao existir. */
    public int desvio(int estado, String naoTerminal) {
        Integer j = desvios.get(estado).get(naoTerminal);
        return j == null ? -1 : j;
    }

    /** Terminais com acao no estado (o que seria aceito ali). */
    public Set<TokenType> esperados(int estado) {
        return acoes.get(estado).keySet();
    }

    public boolean ehSLR1() {
        return conflitos.isEmpty();
    }

    public List<String> conflitos() {
        return conflitos;
    }

    public ColecaoLR0 colecao() {
        return colecao;
    }

    /** Imprime a tabela ACTION|GOTO, uma linha por estado. */
    public void imprimir(PrintStream out) {
        out.println("Tabela SLR(1)  (sN = deslocar para N, rN = reduzir pela producao N, acc = aceitar)");
        for (int i = 0; i < colecao.quantidadeDeEstados(); i++) {
            out.printf("  I%-4d", i);
            for (Map.Entry<TokenType, Acao> e : acoes.get(i).entrySet()) {
                out.printf(" %s=%s", GramaticasTucupi.rotulo(e.getKey()), e.getValue());
            }
            for (Map.Entry<String, Integer> e : desvios.get(i).entrySet()) {
                out.printf(" %s->I%d", e.getKey(), e.getValue());
            }
            out.println();
        }
        out.println();
        if (ehSLR1()) {
            out.println("Resultado: nenhuma casela com duas acoes -> a gramatica E SLR(1).");
        } else {
            out.println("Resultado: " + conflitos.size() + " conflito(s) -> a gramatica NAO e SLR(1):");
            conflitos.forEach(c -> out.println("  " + c));
        }
    }
}

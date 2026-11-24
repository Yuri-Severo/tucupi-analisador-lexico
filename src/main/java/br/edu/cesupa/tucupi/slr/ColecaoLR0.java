package br.edu.cesupa.tucupi.slr;

import br.edu.cesupa.tucupi.gramatica.Gramatica;
import br.edu.cesupa.tucupi.gramatica.Producao;
import br.edu.cesupa.tucupi.gramatica.Simbolo;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Colecao canonica de itens LR(0) (Dragon Book, Algoritmo 4.53).
 *
 * <p>A gramatica e aumentada com {@code S' -> S}, que e a producao 0. Cada
 * estado e um conjunto de itens fechado ({@link #fechamento}); as transicoes
 * sao {@code goto(I, X)} para cada simbolo X logo apos um ponto.</p>
 */
public final class ColecaoLR0 {

    /** Producoes aumentadas: [0] = S' -> S, depois as producoes da gramatica. */
    private final List<Producao> producoes = new ArrayList<>();
    private final List<Set<Item>> estados = new ArrayList<>();
    private final List<Map<Simbolo, Integer>> transicoes = new ArrayList<>();

    private ColecaoLR0(Gramatica gramatica) {
        Simbolo inicialAumentado = Simbolo.naoTerminal(gramatica.inicial().nome() + "'");
        producoes.add(new Producao(0, inicialAumentado, List.of(gramatica.inicial())));
        for (Producao p : gramatica.producoes()) {
            producoes.add(new Producao(producoes.size(), p.cabeca(), p.corpo()));
        }
    }

    public static ColecaoLR0 construir(Gramatica gramatica) {
        ColecaoLR0 c = new ColecaoLR0(gramatica);
        Map<Set<Item>, Integer> indice = new HashMap<>();

        Set<Item> i0 = c.fechamento(Set.of(new Item(0, 0)));
        c.estados.add(i0);
        c.transicoes.add(new LinkedHashMap<>());
        indice.put(i0, 0);

        // fila de trabalho: estados ainda sem transicoes calculadas
        for (int i = 0; i < c.estados.size(); i++) {
            for (Simbolo x : c.simbolosAposPonto(c.estados.get(i))) {
                Set<Item> j = c.goto_(c.estados.get(i), x);
                Integer destino = indice.get(j);
                if (destino == null) {
                    destino = c.estados.size();
                    c.estados.add(j);
                    c.transicoes.add(new LinkedHashMap<>());
                    indice.put(j, destino);
                }
                c.transicoes.get(i).put(x, destino);
            }
        }
        return c;
    }

    /** Fecha um conjunto de itens: se o ponto precede um nao-terminal B, inclui B -> . gama. */
    private Set<Item> fechamento(Set<Item> itens) {
        Set<Item> fechado = new LinkedHashSet<>(itens);
        List<Item> pilha = new ArrayList<>(itens);
        while (!pilha.isEmpty()) {
            Item it = pilha.remove(pilha.size() - 1);
            Simbolo b = simboloAposPonto(it);
            if (b != null && !b.ehTerminal()) {
                for (Producao p : producoes) {
                    if (p.cabeca().equals(b)) {
                        Item novo = new Item(p.id(), 0);
                        if (fechado.add(novo)) {
                            pilha.add(novo);
                        }
                    }
                }
            }
        }
        return fechado;
    }

    /** goto(I, X): avanca o ponto sobre X em todos os itens de I e fecha. */
    private Set<Item> goto_(Set<Item> itens, Simbolo x) {
        Set<Item> movidos = new LinkedHashSet<>();
        for (Item it : itens) {
            if (x.equals(simboloAposPonto(it))) {
                movidos.add(it.avancar());
            }
        }
        return fechamento(movidos);
    }

    private Simbolo simboloAposPonto(Item it) {
        List<Simbolo> corpo = producoes.get(it.producao()).corpo();
        return it.ponto() < corpo.size() ? corpo.get(it.ponto()) : null;
    }

    private Set<Simbolo> simbolosAposPonto(Set<Item> itens) {
        Set<Simbolo> s = new LinkedHashSet<>();
        for (Item it : itens) {
            Simbolo x = simboloAposPonto(it);
            if (x != null) {
                s.add(x);
            }
        }
        return s;
    }

    public List<Producao> producoes() {
        return producoes;
    }

    public Producao producao(int id) {
        return producoes.get(id);
    }

    public int quantidadeDeEstados() {
        return estados.size();
    }

    public Set<Item> itens(int estado) {
        return estados.get(estado);
    }

    /** Destino de {@code estado} sobre {@code x}, ou {@code null}. */
    public Integer transicao(int estado, Simbolo x) {
        return transicoes.get(estado).get(x);
    }

    public Map<Simbolo, Integer> transicoes(int estado) {
        return transicoes.get(estado);
    }

    /** Lista os estados com seus itens e transicoes. */
    public void imprimir(PrintStream out) {
        out.printf("Colecao de itens LR(0): %d estados%n", estados.size());
        for (int i = 0; i < estados.size(); i++) {
            out.printf("%nI%d:%n", i);
            for (Item it : estados.get(i)) {
                out.println("    " + formatar(it));
            }
            for (Map.Entry<Simbolo, Integer> e : transicoes.get(i).entrySet()) {
                out.printf("    goto(I%d, %s) = I%d%n", i, e.getKey(), e.getValue());
            }
        }
    }

    public String formatar(Item it) {
        Producao p = producoes.get(it.producao());
        StringBuilder sb = new StringBuilder(p.cabeca() + " ->");
        List<Simbolo> corpo = p.corpo();
        for (int k = 0; k <= corpo.size(); k++) {
            if (k == it.ponto()) {
                sb.append(" .");
            }
            if (k < corpo.size()) {
                sb.append(' ').append(corpo.get(k));
            }
        }
        return sb.toString();
    }
}

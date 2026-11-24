package br.edu.cesupa.tucupi.gramatica;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Uma regra {@code A -> X1 X2 ... Xn}. Corpo vazio significa {@code A -> eps}.
 *
 * @param id     numero da producao (usado nas tabelas e nas derivacoes)
 * @param cabeca nao-terminal do lado esquerdo
 * @param corpo  simbolos do lado direito, na ordem
 */
public record Producao(int id, Simbolo cabeca, List<Simbolo> corpo) {

    public Producao {
        corpo = List.copyOf(corpo);
    }

    public boolean vazia() {
        return corpo.isEmpty();
    }

    @Override
    public String toString() {
        String lado = vazia() ? "eps"
                : corpo.stream().map(Simbolo::toString).collect(Collectors.joining(" "));
        return cabeca + " -> " + lado;
    }
}

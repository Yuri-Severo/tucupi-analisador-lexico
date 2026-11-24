package br.edu.cesupa.tucupi.slr;

/**
 * Item LR(0): uma producao com um ponto marcando ate onde ela ja foi reconhecida.
 *
 * <p>{@code A -> alpha . beta} com {@code alpha} ja lida e {@code beta} ainda
 * por ler.</p>
 *
 * @param producao indice da producao (na lista da {@link ColecaoLR0})
 * @param ponto    quantos simbolos do corpo ja foram lidos (0 .. |corpo|)
 */
public record Item(int producao, int ponto) {

    public Item avancar() {
        return new Item(producao, ponto + 1);
    }
}

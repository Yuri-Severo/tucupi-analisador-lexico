package br.edu.cesupa.tucupi.gramatica;

import br.edu.cesupa.tucupi.NoSintatico;

import java.util.Map;

/**
 * Veredito de um dos tres metodos da AV2 sobre uma {@link CadeiaDeTokens}.
 *
 * @param metodo       nome curto do metodo ("Preditivo", "Backtracking", "CYK")
 * @param aceito       {@code true} se a cadeia inteira foi reconhecida
 * @param posicaoErro  indice do token onde o erro foi percebido (0..n, n = $);
 *                     {@code -1} quando aceito
 * @param mensagem     explicacao curta do veredito, em portugues
 * @param arvore       arvore de derivacao (pode ser {@code null} se rejeitado)
 * @param estatisticas numeros do metodo, na ordem de exibicao
 *                     (ex.: "funcoes chamadas" -> 87, "retrocessos" -> 2)
 */
public record ResultadoAnalise(String metodo, boolean aceito, int posicaoErro, String mensagem,
                               NoSintatico arvore, Map<String, Object> estatisticas) {

    public ResultadoAnalise {
        // LinkedHashMap preserva a ordem de exibicao escolhida pelo metodo
        estatisticas = java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(estatisticas));
    }
}

package br.edu.cesupa.tucupi.slr;

import br.edu.cesupa.tucupi.ErroSintatico;
import br.edu.cesupa.tucupi.NoSintatico;
import br.edu.cesupa.tucupi.TucupiLexer;
import br.edu.cesupa.tucupi.TokenType;
import br.edu.cesupa.tucupi.gramatica.ArvoreDerivacao;
import br.edu.cesupa.tucupi.gramatica.FluxoDeTokens;
import br.edu.cesupa.tucupi.gramatica.GramaticasTucupi;
import br.edu.cesupa.tucupi.gramatica.Producao;
import br.edu.cesupa.tucupi.gramatica.Simbolo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Analisador sintatico SLR(1) ascendente (Dragon Book, Algoritmo 4.44).
 *
 * <pre>
 *   pilha de estados := [ 0 ];  a := lookahead
 *   repita:
 *     acao := ACTION[topo, a]
 *     DESLOCA j: empilha j, empilha o token, consome a
 *     REDUZ A -> beta: desempilha |beta| estados e |beta| nos (viram filhos
 *                      de um novo no A); empilha GOTO[topo, A]; emite a producao
 *     ACEITA:  a arvore esta completa
 *     vazia:   ERRO
 * </pre>
 */
public final class AnalisadorSLR1 {

    private final ColecaoLR0 colecao;
    private final TabelaSLR1 tabela;
    private final FluxoDeTokens tokens;
    private final List<Producao> derivacao = new ArrayList<>();

    public AnalisadorSLR1(TucupiLexer lexer, TabelaSLR1 tabela) {
        if (!tabela.ehSLR1()) {
            throw new IllegalStateException("a gramatica nao e SLR(1): " + tabela.conflitos());
        }
        this.colecao = tabela.colecao();
        this.tabela = tabela;
        this.tokens = new FluxoDeTokens(lexer);
    }

    /** Producoes reduzidas, na ordem (derivacao mais a direita, lida de tras para frente). */
    public List<Producao> derivacao() {
        return derivacao;
    }

    /** Analisa a entrada e devolve a raiz da arvore de derivacao. */
    public NoSintatico analisar() {
        Deque<Integer> estados = new ArrayDeque<>();
        Deque<ArvoreDerivacao> nos = new ArrayDeque<>();
        estados.push(0);

        while (true) {
            int estado = estados.peek();
            TokenType a = tokens.atual().tipo();
            TabelaSLR1.Acao acao = tabela.acao(estado, a);

            if (acao == null) {
                throw erro(estado);
            }
            switch (acao.tipo()) {
                case DESLOCA -> {
                    ArvoreDerivacao folha = new ArvoreDerivacao(Simbolo.terminal(a, a.name()));
                    folha.token(tokens.atual());
                    nos.push(folha);
                    estados.push(acao.valor());
                    tokens.consumir();
                }
                case REDUZ -> {
                    Producao p = colecao.producao(acao.valor());
                    ArvoreDerivacao no = new ArvoreDerivacao(p.cabeca());
                    for (int i = 0; i < p.corpo().size(); i++) {
                        estados.pop();
                    }
                    List<ArvoreDerivacao> filhos = new ArrayList<>();
                    for (int i = 0; i < p.corpo().size(); i++) {
                        filhos.add(0, nos.pop());
                    }
                    no.filhos().addAll(filhos);
                    nos.push(no);
                    derivacao.add(p);
                    estados.push(tabela.desvio(estados.peek(), p.cabeca().nome()));
                }
                case ACEITA -> {
                    return nos.pop().paraNoSintatico();
                }
            }
        }
    }

    private ErroSintatico erro(int estado) {
        List<String> esperados = tabela.esperados(estado).stream()
                .map(GramaticasTucupi::rotulo)
                .collect(Collectors.toList());
        return new ErroSintatico("token inesperado",
                tokens.atual(), String.join(", ", esperados), tokens.anterior(),
                "estado LR(0) I" + estado);
    }
}

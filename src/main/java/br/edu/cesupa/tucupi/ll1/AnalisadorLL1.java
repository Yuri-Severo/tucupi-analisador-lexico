package br.edu.cesupa.tucupi.ll1;

import br.edu.cesupa.tucupi.ErroSintatico;
import br.edu.cesupa.tucupi.NoSintatico;
import br.edu.cesupa.tucupi.TucupiLexer;
import br.edu.cesupa.tucupi.TokenType;
import br.edu.cesupa.tucupi.gramatica.ArvoreDerivacao;
import br.edu.cesupa.tucupi.gramatica.FluxoDeTokens;
import br.edu.cesupa.tucupi.gramatica.GramaticasTucupi;
import br.edu.cesupa.tucupi.gramatica.Gramatica;
import br.edu.cesupa.tucupi.gramatica.Producao;
import br.edu.cesupa.tucupi.gramatica.Simbolo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Analisador sintatico LL(1) <b>dirigido por tabela e pilha</b>
 * (Dragon Book, Algoritmo 4.34).
 *
 * <pre>
 *   pilha := [ simbolo inicial ]
 *   enquanto a pilha nao estiver vazia:
 *     X := topo;  a := lookahead
 *     se X e terminal:
 *         se X == a:  desempilha X, consome a          (MATCH)
 *         senao:      ERRO
 *     se X e nao-terminal:
 *         se M[X, a] = X -> Y1..Yn:  desempilha X, empilha Yn..Y1
 *         senao:                     ERRO
 *   aceita se a entrada estiver no fim ($)
 * </pre>
 *
 * <p>Monta a arvore de derivacao e a lista de producoes usadas (derivacao
 * mais a esquerda). Nao ha recursao: toda a decisao vem da tabela.</p>
 */
public final class AnalisadorLL1 {

    private final Gramatica gramatica;
    private final TabelaLL1 tabela;
    private final FluxoDeTokens tokens;
    private final List<Producao> derivacao = new ArrayList<>();

    public AnalisadorLL1(TucupiLexer lexer, Gramatica gramatica, TabelaLL1 tabela) {
        if (!tabela.ehLL1()) {
            throw new IllegalStateException("a gramatica nao e LL(1): " + tabela.conflitos());
        }
        this.gramatica = gramatica;
        this.tabela = tabela;
        this.tokens = new FluxoDeTokens(lexer);
    }

    /** Producoes aplicadas, na ordem (derivacao mais a esquerda). */
    public List<Producao> derivacao() {
        return derivacao;
    }

    /**
     * Analisa a entrada. Devolve a raiz da arvore de derivacao.
     *
     * @throws ErroSintatico na primeira casela vazia ou MATCH que falha
     */
    public NoSintatico analisar() {
        ArvoreDerivacao raiz = new ArvoreDerivacao(gramatica.inicial());
        Deque<ArvoreDerivacao> pilha = new ArrayDeque<>();
        pilha.push(raiz);

        while (!pilha.isEmpty()) {
            ArvoreDerivacao topo = pilha.peek();
            Simbolo x = topo.simbolo();
            TokenType a = tokens.atual().tipo();

            if (x.ehTerminal()) {
                if (x.tipo() != a) {
                    throw erroMatch(x);
                }
                topo.token(tokens.atual());
                pilha.pop();
                tokens.consumir();
            } else {
                Producao p = tabela.producao(x.nome(), a);
                if (p == null) {
                    throw erroTabela(x);
                }
                pilha.pop();
                derivacao.add(p);
                List<ArvoreDerivacao> filhos = new ArrayList<>();
                for (Simbolo s : p.corpo()) {
                    filhos.add(new ArvoreDerivacao(s));
                }
                topo.filhos().addAll(filhos);
                for (int i = filhos.size() - 1; i >= 0; i--) {
                    pilha.push(filhos.get(i));
                }
            }
        }

        if (tokens.atual().tipo() != TokenType.EOF) {
            throw new ErroSintatico("conteúdo inesperado após o fim do programa",
                    tokens.atual(), "EOF (fim do arquivo)", tokens.anterior(), "pilha vazia");
        }
        return raiz.paraNoSintatico();
    }

    /** MATCH falhou: o terminal esperado no topo nao e o lookahead. */
    private ErroSintatico erroMatch(Simbolo esperado) {
        return new ErroSintatico("token inesperado",
                tokens.atual(), GramaticasTucupi.rotulo(esperado.tipo()), tokens.anterior(),
                "MATCH na pilha LL(1): " + esperado.nome());
    }

    /** Casela vazia M[X, a]: o nao-terminal nao tem regra para este token. */
    private ErroSintatico erroTabela(Simbolo x) {
        List<String> esperados = tabela.esperados(x.nome()).stream()
                .map(GramaticasTucupi::rotulo)
                .collect(Collectors.toList());
        String lista = esperados.isEmpty() ? "(nenhum)" : String.join(", ", esperados);
        return new ErroSintatico(
                "token inesperado para \"" + x.nome() + "\"",
                tokens.atual(), lista, tokens.anterior(),
                "M[" + x.nome() + ", " + tokens.atual().tipo().name() + "] vazia");
    }

}

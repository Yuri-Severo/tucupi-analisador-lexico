package br.edu.cesupa.tucupi.preditivo;

import br.edu.cesupa.tucupi.Token;
import br.edu.cesupa.tucupi.TokenType;
import br.edu.cesupa.tucupi.gramatica.ArvoreDerivacao;
import br.edu.cesupa.tucupi.gramatica.CadeiaDeTokens;
import br.edu.cesupa.tucupi.gramatica.Gramatica;
import br.edu.cesupa.tucupi.gramatica.GramaticasTucupi;
import br.edu.cesupa.tucupi.gramatica.Producao;
import br.edu.cesupa.tucupi.gramatica.Rastro;
import br.edu.cesupa.tucupi.gramatica.ResultadoAnalise;
import br.edu.cesupa.tucupi.gramatica.Simbolo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static br.edu.cesupa.tucupi.TokenType.*;

/**
 * Analisador sintatico <b>descendente recursivo preditivo</b> para a
 * gramatica {@link GramaticasTucupi#LL1} (AV2, primeiro metodo).
 *
 * <p>Fonte conceitual: Aho, Lam, Sethi e Ullman, <i>Compiladores: principios,
 * tecnicas e ferramentas</i>, 2a ed., secao 4.4.1 ("Analise descendente
 * recursiva" / analisadores preditivos). O codigo e autoral.</p>
 *
 * <h2>Como funciona</h2>
 * <ul>
 *   <li>Ha <b>um metodo Java por nao terminal</b> (61 ao todo), com o mesmo
 *       nome em camelCase: {@code resto_soma} vira {@link #restoSoma}.</li>
 *   <li>Cada metodo olha <b>apenas o token atual</b> (lookahead de 1) e
 *       escolhe a alternativa com um {@code switch}, <b>sem retroceder</b>:
 *       a alternativa {@code A -> alfa} e escolhida quando o token esta em
 *       FIRST(alfa); a alternativa vazia {@code A -> eps} e escolhida quando o
 *       token esta em FOLLOW(A). O comentario de cada {@code case} mostra o
 *       conjunto que justifica a decisao.</li>
 *   <li>Isso so e possivel porque a gramatica ja foi preparada: sem recursao
 *       a esquerda (as listas e os niveis de expressao usam {@code resto_*} /
 *       {@code mais_*}) e fatorada a esquerda ({@code resto_ident},
 *       {@code senao_opt}, {@code chamada_opt}, {@code pot_opt}).</li>
 *   <li>A decisao e escrita a mao; a {@code TabelaLL1} nao e consultada.
 *       Os numeros das producoes vem da propria {@link Gramatica} lida de
 *       {@link GramaticasTucupi#LL1}, logo coincidem com os da tabela LL(1).</li>
 * </ul>
 *
 * <p>O primeiro token que nao serve para nenhuma alternativa encerra a
 * analise (sem recuperacao de erro). A excecao interna nunca escapa:
 * {@link #analisar} devolve um {@link ResultadoAnalise} rejeitado.</p>
 */
public final class AnalisadorPreditivo {

    /** Nome curto do metodo, usado em {@link ResultadoAnalise#metodo()}. */
    public static final String METODO = "Preditivo";

    // ------------------------------------------------------------------
    // Conjuntos FIRST e FOLLOW usados nas decisoes (calculados a mao a partir
    // da gramatica LL1; conferidos contra ConjuntosFirstFollow no teste).
    // ------------------------------------------------------------------

    /** FIRST(declaracao) = { "var", "constante" }. */
    private static final Set<TokenType> FIRST_DECLARACAO = EnumSet.of(PR_VAR, PR_CONSTANTE);

    /** FIRST(comando) = { "var", "constante", "se", "enquanto", "para", "leia", "escreva", "retorne", IDENTIFICADOR }. */
    private static final Set<TokenType> FIRST_COMANDO = EnumSet.of(PR_VAR, PR_CONSTANTE, PR_SE,
            PR_ENQUANTO, PR_PARA, PR_LEIA, PR_ESCREVA, PR_RETORNE, IDENTIFICADOR);

    /** FIRST(primario) = FIRST(potencia) = FIRST(posfixo) = literais, "nulo", IDENTIFICADOR, "(". */
    private static final Set<TokenType> FIRST_PRIMARIO = EnumSet.of(LIT_INTEIRO, LIT_REAL,
            LIT_TEXTO, LIT_CARACTERE, LIT_LOGICO, PR_NULO, IDENTIFICADOR, DEL_ABRE_PAR);

    /** FIRST(op_unario) = { "!", "+", "-" }. */
    private static final Set<TokenType> FIRST_OP_UNARIO = EnumSet.of(OP_NAO_LOGICO, OP_MAIS, OP_MENOS);

    /** FIRST(expressao) = FIRST(op_unario) U FIRST(primario) (vale para todos os niveis ate unario). */
    private static final Set<TokenType> FIRST_EXPRESSAO = uniao(FIRST_OP_UNARIO, FIRST_PRIMARIO);

    /** FIRST(op_atribuicao) = { "=", "+=", "-=", "*=", "/=", "%=", "<<=", ">>=" }. */
    private static final Set<TokenType> FIRST_OP_ATRIBUICAO = EnumSet.of(OP_ATRIBUI, OP_MAIS_ATRIBUI,
            OP_MENOS_ATRIBUI, OP_VEZES_ATRIBUI, OP_DIVIDE_ATRIBUI, OP_RESTO_ATRIBUI,
            OP_DESLOCA_ESQ_ATRIBUI, OP_DESLOCA_DIR_ATRIBUI);

    /** FIRST(sufixo) = { "[", "." }. */
    private static final Set<TokenType> FIRST_SUFIXO = EnumSet.of(DEL_ABRE_COL, DEL_PONTO);

    /** FOLLOW(decls) = { "funcao", $ }. */
    private static final Set<TokenType> FOLLOW_DECLS = EnumSet.of(PR_FUNCAO, EOF);

    /** FOLLOW(funcoes) = { $ }. */
    private static final Set<TokenType> FOLLOW_FUNCOES = EnumSet.of(EOF);

    /** FOLLOW(decl_tipo) = { "=", ";" }. */
    private static final Set<TokenType> FOLLOW_DECL_TIPO = EnumSet.of(OP_ATRIBUI, DEL_PONTO_VIRGULA);

    /** FOLLOW(decl_valor) = FOLLOW(expr_opt) = { ";" }. */
    private static final Set<TokenType> SO_PONTO_VIRGULA = EnumSet.of(DEL_PONTO_VIRGULA);

    /** FOLLOW de params_opt, mais_params, mais_alvos, args_opt e mais_args = { ")" }. */
    private static final Set<TokenType> SO_FECHA_PAR = EnumSet.of(DEL_FECHA_PAR);

    /** FOLLOW(comandos) = { "}" }. */
    private static final Set<TokenType> FOLLOW_COMANDOS = EnumSet.of(DEL_FECHA_CHA);

    /** FOLLOW(senao_opt) = FOLLOW(comando) = FIRST(comando) U { "}" }. */
    private static final Set<TokenType> FOLLOW_SENAO_OPT = uniao(FIRST_COMANDO, DEL_FECHA_CHA);

    /** FOLLOW(passo_opt) = { "{" }. */
    private static final Set<TokenType> FOLLOW_PASSO_OPT = EnumSet.of(DEL_ABRE_CHA);

    /** FOLLOW(expressao) = FOLLOW(resto_ou) = { ";", ")", "..", "passo", "{", ",", "]" }. */
    private static final Set<TokenType> FOLLOW_RESTO_OU = EnumSet.of(DEL_PONTO_VIRGULA,
            DEL_FECHA_PAR, OP_INTERVALO, PR_PASSO, DEL_ABRE_CHA, DEL_VIRGULA, DEL_FECHA_COL);

    // Cada nivel de precedencia herda o FOLLOW do nivel de baixo e acrescenta
    // os operadores do nivel imediatamente abaixo dele (FIRST de resto_*).

    /** FOLLOW(resto_e) = FOLLOW(resto_ou) U { "||" }. */
    private static final Set<TokenType> FOLLOW_RESTO_E = uniao(FOLLOW_RESTO_OU, OP_OU_LOGICO);

    /** FOLLOW(resto_igual) = FOLLOW(resto_e) U { "&&" }. */
    private static final Set<TokenType> FOLLOW_RESTO_IGUAL = uniao(FOLLOW_RESTO_E, OP_E_LOGICO);

    /** FOLLOW(resto_rel) = FOLLOW(resto_igual) U { "==", "!=" }. */
    private static final Set<TokenType> FOLLOW_RESTO_REL = uniao(FOLLOW_RESTO_IGUAL, OP_IGUAL, OP_DIFERENTE);

    /** FOLLOW(resto_desl) = FOLLOW(resto_rel) U { "<", "<=", ">", ">=" }. */
    private static final Set<TokenType> FOLLOW_RESTO_DESL = uniao(FOLLOW_RESTO_REL,
            OP_MENOR, OP_MENOR_IGUAL, OP_MAIOR, OP_MAIOR_IGUAL);

    /** FOLLOW(resto_soma) = FOLLOW(resto_desl) U { "<<", ">>" }. */
    private static final Set<TokenType> FOLLOW_RESTO_SOMA = uniao(FOLLOW_RESTO_DESL, OP_DESLOCA_ESQ, OP_DESLOCA_DIR);

    /** FOLLOW(resto_prod) = FOLLOW(resto_soma) U { "+", "-" }. */
    private static final Set<TokenType> FOLLOW_RESTO_PROD = uniao(FOLLOW_RESTO_SOMA, OP_MAIS, OP_MENOS);

    /** FOLLOW(pot_opt) = FOLLOW(unario) = FOLLOW(resto_prod) U { "*", "/", "%" }. */
    private static final Set<TokenType> FOLLOW_POT_OPT = uniao(FOLLOW_RESTO_PROD, OP_VEZES, OP_DIVIDE, OP_RESTO);

    /** FOLLOW(posfixo) = FOLLOW(pot_opt) U { "**" }. */
    private static final Set<TokenType> FOLLOW_POSFIXO = uniao(FOLLOW_POT_OPT, OP_POTENCIA);

    /** FOLLOW(sufixos) = FOLLOW(posfixo) U FIRST(op_atribuicao) (sufixos tambem aparece em alvo e resto_ident). */
    private static final Set<TokenType> FOLLOW_SUFIXOS = uniao(FOLLOW_POSFIXO, FIRST_OP_ATRIBUICAO);

    /** FOLLOW(chamada_opt) = FOLLOW(primario) = FOLLOW(posfixo) U FIRST(sufixo). */
    private static final Set<TokenType> FOLLOW_CHAMADA_OPT = uniao(FOLLOW_POSFIXO, FIRST_SUFIXO);

    // ------------------------------------------------------------------
    // Estado de uma analise
    // ------------------------------------------------------------------

    private final Gramatica gramatica;
    private final List<Producao> derivacao = new ArrayList<>();
    private final Deque<String> ativas = new ArrayDeque<>();   // pilha de funcoes ativas

    private CadeiaDeTokens cadeia;
    private Rastro rastro;
    private int pos;
    private int chamadas;
    private int profundidadeMaxima;

    /** Erro interno que desfaz a descida; nunca sai de {@link #analisar}. */
    private static final class Rejeicao extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final int posicao;

        Rejeicao(String mensagem, int posicao) {
            super(mensagem, null, false, false);
            this.posicao = posicao;
        }
    }

    public AnalisadorPreditivo() {
        this.gramatica = Gramatica.ler(GramaticasTucupi.LL1, GramaticasTucupi.LEXEMAS);
    }

    /** Producoes aplicadas, na ordem (derivacao mais a esquerda). */
    public List<Producao> derivacao() {
        return Collections.unmodifiableList(derivacao);
    }

    /**
     * Analisa a cadeia inteira: chama {@code programa()} e exige que a
     * entrada termine em {@code $} logo depois.
     *
     * @param cadeia tokens do arquivo (posicao {@code n} = {@code $})
     * @param rastro onde registrar o passo a passo (pode estar desligado)
     */
    public ResultadoAnalise analisar(CadeiaDeTokens cadeia, Rastro rastro) {
        this.cadeia = cadeia;
        this.rastro = rastro != null ? rastro : Rastro.desligado();
        this.pos = 0;
        this.chamadas = 0;
        this.profundidadeMaxima = 0;
        derivacao.clear();
        ativas.clear();

        ArvoreDerivacao raiz = new ArvoreDerivacao(gramatica.inicial());
        try {
            programa(raiz);
            if (atual() != EOF) {
                // prefixo valido seguido de tokens extras
                throw rejeita("depois de programa(): esperava $ (fim do arquivo)");
            }
            this.rastro.linha(0, this.rastro.ok() + " fim da entrada ($) alcançado: cadeia ACEITA");
            return new ResultadoAnalise(METODO, true, -1,
                    "cadeia aceita: " + derivacao.size() + " produções aplicadas, "
                            + pos + " tokens consumidos",
                    raiz.paraNoSintatico(), estatisticas());
        } catch (Rejeicao r) {
            this.rastro.linha(ativas.size(), this.rastro.falha() + " " + r.getMessage());
            return new ResultadoAnalise(METODO, false, r.posicao, r.getMessage(), null, estatisticas());
        } catch (StackOverflowError e) {
            String msg = "entrada aninhada demais para a pilha de chamadas (posição " + pos + ")";
            return new ResultadoAnalise(METODO, false, pos, msg, null, estatisticas());
        }
    }

    private Map<String, Object> estatisticas() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tokens", cadeia.tamanho());
        m.put("funções chamadas", chamadas);
        m.put("produções aplicadas", derivacao.size());
        m.put("tokens consumidos", pos);
        m.put("profundidade máxima", profundidadeMaxima);
        return m;
    }

    // ==================================================================
    // Um metodo por nao terminal (61). O comentario de cada case mostra o
    // conjunto FIRST (ou FOLLOW, para eps) que justifica a escolha.
    // ==================================================================

    // ---- estrutura geral ----

    /** programa -> "programa" IDENTIFICADOR ";" decls funcoes  (0) */
    private void programa(ArvoreDerivacao no) {
        entra(no, "programa");
        switch (atual()) {
            case PR_PROGRAMA -> {                        // FIRST = { "programa" }
                ArvoreDerivacao[] f = escolhe(no, 0);
                consome(f[0]);
                consome(f[1]);
                consome(f[2]);
                decls(f[3]);
                funcoes(f[4]);
            }
            default -> erro(EnumSet.of(PR_PROGRAMA));
        }
        sai();
    }

    /** decls -> declaracao decls (1) | eps (2) */
    private void decls(ArvoreDerivacao no) {
        entra(no, "decls");
        switch (atual()) {
            case PR_VAR, PR_CONSTANTE -> {               // FIRST(declaracao decls) = { "var", "constante" }
                ArvoreDerivacao[] f = escolhe(no, 1);
                declaracao(f[0]);
                decls(f[1]);
            }
            case PR_FUNCAO, EOF -> vazia(no, 2);         // FOLLOW(decls) = { "funcao", $ }
            default -> erro(FIRST_DECLARACAO, FOLLOW_DECLS);
        }
        sai();
    }

    /** funcoes -> funcao funcoes (3) | eps (4) */
    private void funcoes(ArvoreDerivacao no) {
        entra(no, "funcoes");
        switch (atual()) {
            case PR_FUNCAO -> {                          // FIRST(funcao funcoes) = { "funcao" }
                ArvoreDerivacao[] f = escolhe(no, 3);
                funcao(f[0]);
                funcoes(f[1]);
            }
            case EOF -> vazia(no, 4);                    // FOLLOW(funcoes) = { $ }
            default -> erro(EnumSet.of(PR_FUNCAO), FOLLOW_FUNCOES);
        }
        sai();
    }

    /** declaracao -> "var" IDENTIFICADOR decl_tipo decl_valor ";" (5) | "constante" ... (6) */
    private void declaracao(ArvoreDerivacao no) {
        entra(no, "declaracao");
        int id;
        switch (atual()) {
            case PR_VAR -> id = 5;                       // FIRST = { "var" }
            case PR_CONSTANTE -> id = 6;                 // FIRST = { "constante" }
            default -> throw erro(FIRST_DECLARACAO);
        }
        // as duas alternativas tem o mesmo formato depois do primeiro token
        ArvoreDerivacao[] f = escolhe(no, id);
        consome(f[0]);
        consome(f[1]);
        declTipo(f[2]);
        declValor(f[3]);
        consome(f[4]);
        sai();
    }

    /** decl_tipo -> ":" tipo (7) | eps (8) */
    private void declTipo(ArvoreDerivacao no) {
        entra(no, "decl_tipo");
        switch (atual()) {
            case DEL_DOIS_PONTOS -> {                    // FIRST = { ":" }
                ArvoreDerivacao[] f = escolhe(no, 7);
                consome(f[0]);
                tipo(f[1]);
            }
            case OP_ATRIBUI, DEL_PONTO_VIRGULA -> vazia(no, 8);   // FOLLOW(decl_tipo) = { "=", ";" }
            default -> erro(EnumSet.of(DEL_DOIS_PONTOS), FOLLOW_DECL_TIPO);
        }
        sai();
    }

    /** decl_valor -> "=" expressao (9) | eps (10) */
    private void declValor(ArvoreDerivacao no) {
        entra(no, "decl_valor");
        switch (atual()) {
            case OP_ATRIBUI -> {                         // FIRST = { "=" }
                ArvoreDerivacao[] f = escolhe(no, 9);
                consome(f[0]);
                expressao(f[1]);
            }
            case DEL_PONTO_VIRGULA -> vazia(no, 10);     // FOLLOW(decl_valor) = { ";" }
            default -> erro(EnumSet.of(OP_ATRIBUI), SO_PONTO_VIRGULA);
        }
        sai();
    }

    /** tipo -> "inteiro" (11) | "real" (12) | "texto" (13) | "caractere" (14) | "logico" (15) */
    private void tipo(ArvoreDerivacao no) {
        entra(no, "tipo");
        switch (atual()) {
            case PR_INTEIRO -> consome(escolhe(no, 11)[0]);      // FIRST = { "inteiro" }
            case PR_REAL -> consome(escolhe(no, 12)[0]);         // FIRST = { "real" }
            case PR_TEXTO -> consome(escolhe(no, 13)[0]);        // FIRST = { "texto" }
            case PR_CARACTERE -> consome(escolhe(no, 14)[0]);    // FIRST = { "caractere" }
            case PR_LOGICO -> consome(escolhe(no, 15)[0]);       // FIRST = { "logico" }
            default -> erro(EnumSet.of(PR_INTEIRO, PR_REAL, PR_TEXTO, PR_CARACTERE, PR_LOGICO));
        }
        sai();
    }

    /** funcao -> "funcao" IDENTIFICADOR "(" params_opt ")" "->" tipo bloco  (16) */
    private void funcao(ArvoreDerivacao no) {
        entra(no, "funcao");
        switch (atual()) {
            case PR_FUNCAO -> {                          // FIRST = { "funcao" }
                ArvoreDerivacao[] f = escolhe(no, 16);
                consome(f[0]);
                consome(f[1]);
                consome(f[2]);
                paramsOpt(f[3]);
                consome(f[4]);
                consome(f[5]);
                tipo(f[6]);
                bloco(f[7]);
            }
            default -> erro(EnumSet.of(PR_FUNCAO));
        }
        sai();
    }

    /** params_opt -> parametros (17) | eps (18) */
    private void paramsOpt(ArvoreDerivacao no) {
        entra(no, "params_opt");
        switch (atual()) {
            case IDENTIFICADOR -> parametros(escolhe(no, 17)[0]);   // FIRST(parametros) = { IDENTIFICADOR }
            case DEL_FECHA_PAR -> vazia(no, 18);                    // FOLLOW(params_opt) = { ")" }
            default -> erro(EnumSet.of(IDENTIFICADOR), SO_FECHA_PAR);
        }
        sai();
    }

    /** parametros -> parametro mais_params  (19) */
    private void parametros(ArvoreDerivacao no) {
        entra(no, "parametros");
        switch (atual()) {
            case IDENTIFICADOR -> {                      // FIRST(parametro) = { IDENTIFICADOR }
                ArvoreDerivacao[] f = escolhe(no, 19);
                parametro(f[0]);
                maisParams(f[1]);
            }
            default -> erro(EnumSet.of(IDENTIFICADOR));
        }
        sai();
    }

    /** mais_params -> "," parametro mais_params (20) | eps (21) */
    private void maisParams(ArvoreDerivacao no) {
        entra(no, "mais_params");
        switch (atual()) {
            case DEL_VIRGULA -> {                        // FIRST = { "," }
                ArvoreDerivacao[] f = escolhe(no, 20);
                consome(f[0]);
                parametro(f[1]);
                maisParams(f[2]);
            }
            case DEL_FECHA_PAR -> vazia(no, 21);         // FOLLOW(mais_params) = { ")" }
            default -> erro(EnumSet.of(DEL_VIRGULA), SO_FECHA_PAR);
        }
        sai();
    }

    /** parametro -> IDENTIFICADOR ":" tipo  (22) */
    private void parametro(ArvoreDerivacao no) {
        entra(no, "parametro");
        switch (atual()) {
            case IDENTIFICADOR -> {                      // FIRST = { IDENTIFICADOR }
                ArvoreDerivacao[] f = escolhe(no, 22);
                consome(f[0]);
                consome(f[1]);
                tipo(f[2]);
            }
            default -> erro(EnumSet.of(IDENTIFICADOR));
        }
        sai();
    }

    /** bloco -> "{" comandos "}"  (23) */
    private void bloco(ArvoreDerivacao no) {
        entra(no, "bloco");
        switch (atual()) {
            case DEL_ABRE_CHA -> {                       // FIRST = { "{" }
                ArvoreDerivacao[] f = escolhe(no, 23);
                consome(f[0]);
                comandos(f[1]);
                consome(f[2]);
            }
            default -> erro(EnumSet.of(DEL_ABRE_CHA));
        }
        sai();
    }

    // ---- comandos ----

    /** comandos -> comando comandos (24) | eps (25) */
    private void comandos(ArvoreDerivacao no) {
        entra(no, "comandos");
        switch (atual()) {
            // FIRST(comando comandos) = FIRST(comando)
            case PR_VAR, PR_CONSTANTE, PR_SE, PR_ENQUANTO, PR_PARA,
                 PR_LEIA, PR_ESCREVA, PR_RETORNE, IDENTIFICADOR -> {
                ArvoreDerivacao[] f = escolhe(no, 24);
                comando(f[0]);
                comandos(f[1]);
            }
            case DEL_FECHA_CHA -> vazia(no, 25);         // FOLLOW(comandos) = { "}" }
            default -> erro(FIRST_COMANDO, FOLLOW_COMANDOS);
        }
        sai();
    }

    /** comando -> declaracao (26) | condicional (27) | enquanto (28) | para (29)
     *           | leitura ";" (30) | escrita ";" (31) | retorno ";" (32)
     *           | IDENTIFICADOR resto_ident ";" (33) */
    private void comando(ArvoreDerivacao no) {
        entra(no, "comando");
        switch (atual()) {
            case PR_VAR, PR_CONSTANTE ->                 // FIRST(declaracao) = { "var", "constante" }
                    declaracao(escolhe(no, 26)[0]);
            case PR_SE -> condicional(escolhe(no, 27)[0]);       // FIRST(condicional) = { "se" }
            case PR_ENQUANTO -> enquanto(escolhe(no, 28)[0]);    // FIRST(enquanto) = { "enquanto" }
            case PR_PARA -> para(escolhe(no, 29)[0]);            // FIRST(para) = { "para" }
            case PR_LEIA -> {                            // FIRST(leitura) = { "leia" }
                ArvoreDerivacao[] f = escolhe(no, 30);
                leitura(f[0]);
                consome(f[1]);
            }
            case PR_ESCREVA -> {                         // FIRST(escrita) = { "escreva" }
                ArvoreDerivacao[] f = escolhe(no, 31);
                escrita(f[0]);
                consome(f[1]);
            }
            case PR_RETORNE -> {                         // FIRST(retorno) = { "retorne" }
                ArvoreDerivacao[] f = escolhe(no, 32);
                retorno(f[0]);
                consome(f[1]);
            }
            case IDENTIFICADOR -> {                      // FIRST = { IDENTIFICADOR } (chamada ou atribuicao,
                ArvoreDerivacao[] f = escolhe(no, 33);   //  fatoradas: resto_ident decide depois)
                consome(f[0]);
                restoIdent(f[1]);
                consome(f[2]);
            }
            default -> erro(FIRST_COMANDO);
        }
        sai();
    }

    /** resto_ident -> "(" args_opt ")" (34) | sufixos op_atribuicao expressao (35) */
    private void restoIdent(ArvoreDerivacao no) {
        entra(no, "resto_ident");
        switch (atual()) {
            case DEL_ABRE_PAR -> {                       // FIRST = { "(" }: chamada de funcao
                ArvoreDerivacao[] f = escolhe(no, 34);
                consome(f[0]);
                argsOpt(f[1]);
                consome(f[2]);
            }
            // FIRST(sufixos op_atribuicao expressao) = FIRST(sufixo) U FIRST(op_atribuicao)
            //   (sufixos e anulavel): atribuicao
            case DEL_ABRE_COL, DEL_PONTO,
                 OP_ATRIBUI, OP_MAIS_ATRIBUI, OP_MENOS_ATRIBUI, OP_VEZES_ATRIBUI,
                 OP_DIVIDE_ATRIBUI, OP_RESTO_ATRIBUI, OP_DESLOCA_ESQ_ATRIBUI, OP_DESLOCA_DIR_ATRIBUI -> {
                ArvoreDerivacao[] f = escolhe(no, 35);
                sufixos(f[0]);
                opAtribuicao(f[1]);
                expressao(f[2]);
            }
            default -> erro(EnumSet.of(DEL_ABRE_PAR), FIRST_SUFIXO, FIRST_OP_ATRIBUICAO);
        }
        sai();
    }

    /** op_atribuicao -> "=" (36) | "+=" (37) | "-=" (38) | "*=" (39) | "/=" (40)
     *                 | "%=" (41) | "<<=" (42) | ">>=" (43) */
    private void opAtribuicao(ArvoreDerivacao no) {
        entra(no, "op_atribuicao");
        switch (atual()) {                               // cada alternativa: FIRST = { o proprio operador }
            case OP_ATRIBUI -> consome(escolhe(no, 36)[0]);
            case OP_MAIS_ATRIBUI -> consome(escolhe(no, 37)[0]);
            case OP_MENOS_ATRIBUI -> consome(escolhe(no, 38)[0]);
            case OP_VEZES_ATRIBUI -> consome(escolhe(no, 39)[0]);
            case OP_DIVIDE_ATRIBUI -> consome(escolhe(no, 40)[0]);
            case OP_RESTO_ATRIBUI -> consome(escolhe(no, 41)[0]);
            case OP_DESLOCA_ESQ_ATRIBUI -> consome(escolhe(no, 42)[0]);
            case OP_DESLOCA_DIR_ATRIBUI -> consome(escolhe(no, 43)[0]);
            default -> erro(FIRST_OP_ATRIBUICAO);
        }
        sai();
    }

    /** condicional -> "se" "(" expressao ")" bloco senao_opt  (44) */
    private void condicional(ArvoreDerivacao no) {
        entra(no, "condicional");
        switch (atual()) {
            case PR_SE -> {                              // FIRST = { "se" }
                ArvoreDerivacao[] f = escolhe(no, 44);
                consome(f[0]);
                consome(f[1]);
                expressao(f[2]);
                consome(f[3]);
                bloco(f[4]);
                senaoOpt(f[5]);
            }
            default -> erro(EnumSet.of(PR_SE));
        }
        sai();
    }

    /** senao_opt -> "senao" ramo_senao (45) | eps (46) */
    private void senaoOpt(ArvoreDerivacao no) {
        entra(no, "senao_opt");
        switch (atual()) {
            case PR_SENAO -> {                           // FIRST = { "senao" }
                ArvoreDerivacao[] f = escolhe(no, 45);
                consome(f[0]);
                ramoSenao(f[1]);
            }
            // FOLLOW(senao_opt) = FIRST(comando) U { "}" }
            case PR_VAR, PR_CONSTANTE, PR_SE, PR_ENQUANTO, PR_PARA,
                 PR_LEIA, PR_ESCREVA, PR_RETORNE, IDENTIFICADOR, DEL_FECHA_CHA -> vazia(no, 46);
            default -> erro(EnumSet.of(PR_SENAO), FOLLOW_SENAO_OPT);
        }
        sai();
    }

    /** ramo_senao -> condicional (47) | bloco (48) */
    private void ramoSenao(ArvoreDerivacao no) {
        entra(no, "ramo_senao");
        switch (atual()) {
            case PR_SE -> condicional(escolhe(no, 47)[0]);       // FIRST(condicional) = { "se" }
            case DEL_ABRE_CHA -> bloco(escolhe(no, 48)[0]);      // FIRST(bloco) = { "{" }
            default -> erro(EnumSet.of(PR_SE, DEL_ABRE_CHA));
        }
        sai();
    }

    /** enquanto -> "enquanto" "(" expressao ")" bloco  (49) */
    private void enquanto(ArvoreDerivacao no) {
        entra(no, "enquanto");
        switch (atual()) {
            case PR_ENQUANTO -> {                        // FIRST = { "enquanto" }
                ArvoreDerivacao[] f = escolhe(no, 49);
                consome(f[0]);
                consome(f[1]);
                expressao(f[2]);
                consome(f[3]);
                bloco(f[4]);
            }
            default -> erro(EnumSet.of(PR_ENQUANTO));
        }
        sai();
    }

    /** para -> "para" IDENTIFICADOR "=" expressao ".." expressao passo_opt bloco  (50) */
    private void para(ArvoreDerivacao no) {
        entra(no, "para");
        switch (atual()) {
            case PR_PARA -> {                            // FIRST = { "para" }
                ArvoreDerivacao[] f = escolhe(no, 50);
                consome(f[0]);
                consome(f[1]);
                consome(f[2]);
                expressao(f[3]);
                consome(f[4]);
                expressao(f[5]);
                passoOpt(f[6]);
                bloco(f[7]);
            }
            default -> erro(EnumSet.of(PR_PARA));
        }
        sai();
    }

    /** passo_opt -> "passo" expressao (51) | eps (52) */
    private void passoOpt(ArvoreDerivacao no) {
        entra(no, "passo_opt");
        switch (atual()) {
            case PR_PASSO -> {                           // FIRST = { "passo" }
                ArvoreDerivacao[] f = escolhe(no, 51);
                consome(f[0]);
                expressao(f[1]);
            }
            case DEL_ABRE_CHA -> vazia(no, 52);          // FOLLOW(passo_opt) = { "{" }
            default -> erro(EnumSet.of(PR_PASSO), FOLLOW_PASSO_OPT);
        }
        sai();
    }

    /** leitura -> "leia" "(" alvo mais_alvos ")"  (53) */
    private void leitura(ArvoreDerivacao no) {
        entra(no, "leitura");
        switch (atual()) {
            case PR_LEIA -> {                            // FIRST = { "leia" }
                ArvoreDerivacao[] f = escolhe(no, 53);
                consome(f[0]);
                consome(f[1]);
                alvo(f[2]);
                maisAlvos(f[3]);
                consome(f[4]);
            }
            default -> erro(EnumSet.of(PR_LEIA));
        }
        sai();
    }

    /** mais_alvos -> "," alvo mais_alvos (54) | eps (55) */
    private void maisAlvos(ArvoreDerivacao no) {
        entra(no, "mais_alvos");
        switch (atual()) {
            case DEL_VIRGULA -> {                        // FIRST = { "," }
                ArvoreDerivacao[] f = escolhe(no, 54);
                consome(f[0]);
                alvo(f[1]);
                maisAlvos(f[2]);
            }
            case DEL_FECHA_PAR -> vazia(no, 55);         // FOLLOW(mais_alvos) = { ")" }
            default -> erro(EnumSet.of(DEL_VIRGULA), SO_FECHA_PAR);
        }
        sai();
    }

    /** alvo -> IDENTIFICADOR sufixos  (56) */
    private void alvo(ArvoreDerivacao no) {
        entra(no, "alvo");
        switch (atual()) {
            case IDENTIFICADOR -> {                      // FIRST = { IDENTIFICADOR }
                ArvoreDerivacao[] f = escolhe(no, 56);
                consome(f[0]);
                sufixos(f[1]);
            }
            default -> erro(EnumSet.of(IDENTIFICADOR));
        }
        sai();
    }

    /** escrita -> "escreva" "(" args_opt ")"  (57) */
    private void escrita(ArvoreDerivacao no) {
        entra(no, "escrita");
        switch (atual()) {
            case PR_ESCREVA -> {                         // FIRST = { "escreva" }
                ArvoreDerivacao[] f = escolhe(no, 57);
                consome(f[0]);
                consome(f[1]);
                argsOpt(f[2]);
                consome(f[3]);
            }
            default -> erro(EnumSet.of(PR_ESCREVA));
        }
        sai();
    }

    /** retorno -> "retorne" expr_opt  (58) */
    private void retorno(ArvoreDerivacao no) {
        entra(no, "retorno");
        switch (atual()) {
            case PR_RETORNE -> {                         // FIRST = { "retorne" }
                ArvoreDerivacao[] f = escolhe(no, 58);
                consome(f[0]);
                exprOpt(f[1]);
            }
            default -> erro(EnumSet.of(PR_RETORNE));
        }
        sai();
    }

    /** expr_opt -> expressao (59) | eps (60) */
    private void exprOpt(ArvoreDerivacao no) {
        entra(no, "expr_opt");
        TokenType a = atual();
        if (FIRST_EXPRESSAO.contains(a)) {               // FIRST(expressao)
            expressao(escolhe(no, 59)[0]);
        } else if (a == DEL_PONTO_VIRGULA) {             // FOLLOW(expr_opt) = { ";" }
            vazia(no, 60);
        } else {
            erro(FIRST_EXPRESSAO, SO_PONTO_VIRGULA);
        }
        sai();
    }

    /** args_opt -> argumentos (61) | eps (62) */
    private void argsOpt(ArvoreDerivacao no) {
        entra(no, "args_opt");
        TokenType a = atual();
        if (FIRST_EXPRESSAO.contains(a)) {               // FIRST(argumentos) = FIRST(expressao)
            argumentos(escolhe(no, 61)[0]);
        } else if (a == DEL_FECHA_PAR) {                 // FOLLOW(args_opt) = { ")" }
            vazia(no, 62);
        } else {
            erro(FIRST_EXPRESSAO, SO_FECHA_PAR);
        }
        sai();
    }

    /** argumentos -> expressao mais_args  (63) */
    private void argumentos(ArvoreDerivacao no) {
        entra(no, "argumentos");
        if (FIRST_EXPRESSAO.contains(atual())) {         // FIRST(expressao)
            ArvoreDerivacao[] f = escolhe(no, 63);
            expressao(f[0]);
            maisArgs(f[1]);
        } else {
            erro(FIRST_EXPRESSAO);
        }
        sai();
    }

    /** mais_args -> "," expressao mais_args (64) | eps (65) */
    private void maisArgs(ArvoreDerivacao no) {
        entra(no, "mais_args");
        switch (atual()) {
            case DEL_VIRGULA -> {                        // FIRST = { "," }
                ArvoreDerivacao[] f = escolhe(no, 64);
                consome(f[0]);
                expressao(f[1]);
                maisArgs(f[2]);
            }
            case DEL_FECHA_PAR -> vazia(no, 65);         // FOLLOW(mais_args) = { ")" }
            default -> erro(EnumSet.of(DEL_VIRGULA), SO_FECHA_PAR);
        }
        sai();
    }

    /** sufixos -> sufixo sufixos (66) | eps (67) */
    private void sufixos(ArvoreDerivacao no) {
        entra(no, "sufixos");
        TokenType a = atual();
        if (a == DEL_ABRE_COL || a == DEL_PONTO) {       // FIRST(sufixo) = { "[", "." }
            ArvoreDerivacao[] f = escolhe(no, 66);
            sufixo(f[0]);
            sufixos(f[1]);
        } else if (FOLLOW_SUFIXOS.contains(a)) {         // FOLLOW(sufixos): operadores, "=" ..., ";", ")" ...
            vazia(no, 67);
        } else {
            erro(FIRST_SUFIXO, FOLLOW_SUFIXOS);
        }
        sai();
    }

    /** sufixo -> "[" expressao "]" (68) | "." IDENTIFICADOR (69) */
    private void sufixo(ArvoreDerivacao no) {
        entra(no, "sufixo");
        switch (atual()) {
            case DEL_ABRE_COL -> {                       // FIRST = { "[" }
                ArvoreDerivacao[] f = escolhe(no, 68);
                consome(f[0]);
                expressao(f[1]);
                consome(f[2]);
            }
            case DEL_PONTO -> {                          // FIRST = { "." }
                ArvoreDerivacao[] f = escolhe(no, 69);
                consome(f[0]);
                consome(f[1]);
            }
            default -> erro(FIRST_SUFIXO);
        }
        sai();
    }

    // ---- expressoes: um nivel por precedencia (menor -> maior) ----
    // Os niveis "X -> Y resto_X" tem uma so alternativa: basta conferir que o
    // token esta em FIRST(expressao) = { "!", "+", "-", literais, "nulo", IDENTIFICADOR, "(" }.
    // Os "resto_X" decidem entre o operador do nivel (FIRST) e eps (FOLLOW).

    /** expressao -> ou_logico  (70) */
    private void expressao(ArvoreDerivacao no) {
        entra(no, "expressao");
        if (FIRST_EXPRESSAO.contains(atual())) {         // FIRST(ou_logico)
            ouLogico(escolhe(no, 70)[0]);
        } else {
            erro(FIRST_EXPRESSAO);
        }
        sai();
    }

    /** ou_logico -> e_logico resto_ou  (71) */
    private void ouLogico(ArvoreDerivacao no) {
        entra(no, "ou_logico");
        if (FIRST_EXPRESSAO.contains(atual())) {         // FIRST(e_logico)
            ArvoreDerivacao[] f = escolhe(no, 71);
            eLogico(f[0]);
            restoOu(f[1]);
        } else {
            erro(FIRST_EXPRESSAO);
        }
        sai();
    }

    /** resto_ou -> "||" e_logico resto_ou (72) | eps (73) */
    private void restoOu(ArvoreDerivacao no) {
        entra(no, "resto_ou");
        TokenType a = atual();
        if (a == OP_OU_LOGICO) {                         // FIRST = { "||" }
            ArvoreDerivacao[] f = escolhe(no, 72);
            consome(f[0]);
            eLogico(f[1]);
            restoOu(f[2]);
        } else if (FOLLOW_RESTO_OU.contains(a)) {        // FOLLOW(resto_ou) = { ";", ")", "..", "passo", "{", ",", "]" }
            vazia(no, 73);
        } else {
            erro(EnumSet.of(OP_OU_LOGICO), FOLLOW_RESTO_OU);
        }
        sai();
    }

    /** e_logico -> igualdade resto_e  (74) */
    private void eLogico(ArvoreDerivacao no) {
        entra(no, "e_logico");
        if (FIRST_EXPRESSAO.contains(atual())) {         // FIRST(igualdade)
            ArvoreDerivacao[] f = escolhe(no, 74);
            igualdade(f[0]);
            restoE(f[1]);
        } else {
            erro(FIRST_EXPRESSAO);
        }
        sai();
    }

    /** resto_e -> "&&" igualdade resto_e (75) | eps (76) */
    private void restoE(ArvoreDerivacao no) {
        entra(no, "resto_e");
        TokenType a = atual();
        if (a == OP_E_LOGICO) {                          // FIRST = { "&&" }
            ArvoreDerivacao[] f = escolhe(no, 75);
            consome(f[0]);
            igualdade(f[1]);
            restoE(f[2]);
        } else if (FOLLOW_RESTO_E.contains(a)) {         // FOLLOW(resto_e) = FOLLOW(resto_ou) U { "||" }
            vazia(no, 76);
        } else {
            erro(EnumSet.of(OP_E_LOGICO), FOLLOW_RESTO_E);
        }
        sai();
    }

    /** igualdade -> relacional resto_igual  (77) */
    private void igualdade(ArvoreDerivacao no) {
        entra(no, "igualdade");
        if (FIRST_EXPRESSAO.contains(atual())) {         // FIRST(relacional)
            ArvoreDerivacao[] f = escolhe(no, 77);
            relacional(f[0]);
            restoIgual(f[1]);
        } else {
            erro(FIRST_EXPRESSAO);
        }
        sai();
    }

    /** resto_igual -> op_igual relacional resto_igual (78) | eps (79) */
    private void restoIgual(ArvoreDerivacao no) {
        entra(no, "resto_igual");
        TokenType a = atual();
        if (a == OP_IGUAL || a == OP_DIFERENTE) {        // FIRST(op_igual) = { "==", "!=" }
            ArvoreDerivacao[] f = escolhe(no, 78);
            opIgual(f[0]);
            relacional(f[1]);
            restoIgual(f[2]);
        } else if (FOLLOW_RESTO_IGUAL.contains(a)) {     // FOLLOW(resto_igual) = FOLLOW(resto_e) U { "&&" }
            vazia(no, 79);
        } else {
            erro(EnumSet.of(OP_IGUAL, OP_DIFERENTE), FOLLOW_RESTO_IGUAL);
        }
        sai();
    }

    /** op_igual -> "==" (80) | "!=" (81) */
    private void opIgual(ArvoreDerivacao no) {
        entra(no, "op_igual");
        switch (atual()) {
            case OP_IGUAL -> consome(escolhe(no, 80)[0]);        // FIRST = { "==" }
            case OP_DIFERENTE -> consome(escolhe(no, 81)[0]);    // FIRST = { "!=" }
            default -> erro(EnumSet.of(OP_IGUAL, OP_DIFERENTE));
        }
        sai();
    }

    /** relacional -> deslocamento resto_rel  (82) */
    private void relacional(ArvoreDerivacao no) {
        entra(no, "relacional");
        if (FIRST_EXPRESSAO.contains(atual())) {         // FIRST(deslocamento)
            ArvoreDerivacao[] f = escolhe(no, 82);
            deslocamento(f[0]);
            restoRel(f[1]);
        } else {
            erro(FIRST_EXPRESSAO);
        }
        sai();
    }

    /** resto_rel -> op_rel deslocamento resto_rel (83) | eps (84) */
    private void restoRel(ArvoreDerivacao no) {
        entra(no, "resto_rel");
        switch (atual()) {
            case OP_MENOR, OP_MENOR_IGUAL, OP_MAIOR, OP_MAIOR_IGUAL -> {   // FIRST(op_rel) = { "<", "<=", ">", ">=" }
                ArvoreDerivacao[] f = escolhe(no, 83);
                opRel(f[0]);
                deslocamento(f[1]);
                restoRel(f[2]);
            }
            default -> {
                if (FOLLOW_RESTO_REL.contains(atual())) {   // FOLLOW(resto_rel) = FOLLOW(resto_igual) U { "==", "!=" }
                    vazia(no, 84);
                } else {
                    erro(EnumSet.of(OP_MENOR, OP_MENOR_IGUAL, OP_MAIOR, OP_MAIOR_IGUAL), FOLLOW_RESTO_REL);
                }
            }
        }
        sai();
    }

    /** op_rel -> "<" (85) | "<=" (86) | ">" (87) | ">=" (88) */
    private void opRel(ArvoreDerivacao no) {
        entra(no, "op_rel");
        switch (atual()) {
            case OP_MENOR -> consome(escolhe(no, 85)[0]);        // FIRST = { "<" }
            case OP_MENOR_IGUAL -> consome(escolhe(no, 86)[0]);  // FIRST = { "<=" }
            case OP_MAIOR -> consome(escolhe(no, 87)[0]);        // FIRST = { ">" }
            case OP_MAIOR_IGUAL -> consome(escolhe(no, 88)[0]);  // FIRST = { ">=" }
            default -> erro(EnumSet.of(OP_MENOR, OP_MENOR_IGUAL, OP_MAIOR, OP_MAIOR_IGUAL));
        }
        sai();
    }

    /** deslocamento -> soma resto_desl  (89) */
    private void deslocamento(ArvoreDerivacao no) {
        entra(no, "deslocamento");
        if (FIRST_EXPRESSAO.contains(atual())) {         // FIRST(soma)
            ArvoreDerivacao[] f = escolhe(no, 89);
            soma(f[0]);
            restoDesl(f[1]);
        } else {
            erro(FIRST_EXPRESSAO);
        }
        sai();
    }

    /** resto_desl -> op_desl soma resto_desl (90) | eps (91) */
    private void restoDesl(ArvoreDerivacao no) {
        entra(no, "resto_desl");
        TokenType a = atual();
        if (a == OP_DESLOCA_ESQ || a == OP_DESLOCA_DIR) {    // FIRST(op_desl) = { "<<", ">>" }
            ArvoreDerivacao[] f = escolhe(no, 90);
            opDesl(f[0]);
            soma(f[1]);
            restoDesl(f[2]);
        } else if (FOLLOW_RESTO_DESL.contains(a)) {      // FOLLOW(resto_desl) = FOLLOW(resto_rel) U { "<", "<=", ">", ">=" }
            vazia(no, 91);
        } else {
            erro(EnumSet.of(OP_DESLOCA_ESQ, OP_DESLOCA_DIR), FOLLOW_RESTO_DESL);
        }
        sai();
    }

    /** op_desl -> "<<" (92) | ">>" (93) */
    private void opDesl(ArvoreDerivacao no) {
        entra(no, "op_desl");
        switch (atual()) {
            case OP_DESLOCA_ESQ -> consome(escolhe(no, 92)[0]);  // FIRST = { "<<" }
            case OP_DESLOCA_DIR -> consome(escolhe(no, 93)[0]);  // FIRST = { ">>" }
            default -> erro(EnumSet.of(OP_DESLOCA_ESQ, OP_DESLOCA_DIR));
        }
        sai();
    }

    /** soma -> produto resto_soma  (94) */
    private void soma(ArvoreDerivacao no) {
        entra(no, "soma");
        if (FIRST_EXPRESSAO.contains(atual())) {         // FIRST(produto)
            ArvoreDerivacao[] f = escolhe(no, 94);
            produto(f[0]);
            restoSoma(f[1]);
        } else {
            erro(FIRST_EXPRESSAO);
        }
        sai();
    }

    /** resto_soma -> op_soma produto resto_soma (95) | eps (96) */
    private void restoSoma(ArvoreDerivacao no) {
        entra(no, "resto_soma");
        TokenType a = atual();
        if (a == OP_MAIS || a == OP_MENOS) {             // FIRST(op_soma) = { "+", "-" }
            ArvoreDerivacao[] f = escolhe(no, 95);
            opSoma(f[0]);
            produto(f[1]);
            restoSoma(f[2]);
        } else if (FOLLOW_RESTO_SOMA.contains(a)) {      // FOLLOW(resto_soma) = FOLLOW(resto_desl) U { "<<", ">>" }
            vazia(no, 96);
        } else {
            erro(EnumSet.of(OP_MAIS, OP_MENOS), FOLLOW_RESTO_SOMA);
        }
        sai();
    }

    /** op_soma -> "+" (97) | "-" (98) */
    private void opSoma(ArvoreDerivacao no) {
        entra(no, "op_soma");
        switch (atual()) {
            case OP_MAIS -> consome(escolhe(no, 97)[0]);         // FIRST = { "+" }
            case OP_MENOS -> consome(escolhe(no, 98)[0]);        // FIRST = { "-" }
            default -> erro(EnumSet.of(OP_MAIS, OP_MENOS));
        }
        sai();
    }

    /** produto -> unario resto_prod  (99) */
    private void produto(ArvoreDerivacao no) {
        entra(no, "produto");
        if (FIRST_EXPRESSAO.contains(atual())) {         // FIRST(unario)
            ArvoreDerivacao[] f = escolhe(no, 99);
            unario(f[0]);
            restoProd(f[1]);
        } else {
            erro(FIRST_EXPRESSAO);
        }
        sai();
    }

    /** resto_prod -> op_prod unario resto_prod (100) | eps (101) */
    private void restoProd(ArvoreDerivacao no) {
        entra(no, "resto_prod");
        TokenType a = atual();
        if (a == OP_VEZES || a == OP_DIVIDE || a == OP_RESTO) {   // FIRST(op_prod) = { "*", "/", "%" }
            ArvoreDerivacao[] f = escolhe(no, 100);
            opProd(f[0]);
            unario(f[1]);
            restoProd(f[2]);
        } else if (FOLLOW_RESTO_PROD.contains(a)) {      // FOLLOW(resto_prod) = FOLLOW(resto_soma) U { "+", "-" }
            vazia(no, 101);
        } else {
            erro(EnumSet.of(OP_VEZES, OP_DIVIDE, OP_RESTO), FOLLOW_RESTO_PROD);
        }
        sai();
    }

    /** op_prod -> "*" (102) | "/" (103) | "%" (104) */
    private void opProd(ArvoreDerivacao no) {
        entra(no, "op_prod");
        switch (atual()) {
            case OP_VEZES -> consome(escolhe(no, 102)[0]);       // FIRST = { "*" }
            case OP_DIVIDE -> consome(escolhe(no, 103)[0]);      // FIRST = { "/" }
            case OP_RESTO -> consome(escolhe(no, 104)[0]);       // FIRST = { "%" }
            default -> erro(EnumSet.of(OP_VEZES, OP_DIVIDE, OP_RESTO));
        }
        sai();
    }

    /** unario -> op_unario unario (105) | potencia (106) */
    private void unario(ArvoreDerivacao no) {
        entra(no, "unario");
        switch (atual()) {
            case OP_NAO_LOGICO, OP_MAIS, OP_MENOS -> {   // FIRST(op_unario) = { "!", "+", "-" }
                ArvoreDerivacao[] f = escolhe(no, 105);
                opUnario(f[0]);
                unario(f[1]);
            }
            // FIRST(potencia) = FIRST(primario) = { literais, "nulo", IDENTIFICADOR, "(" }
            case LIT_INTEIRO, LIT_REAL, LIT_TEXTO, LIT_CARACTERE, LIT_LOGICO,
                 PR_NULO, IDENTIFICADOR, DEL_ABRE_PAR -> potencia(escolhe(no, 106)[0]);
            default -> erro(FIRST_OP_UNARIO, FIRST_PRIMARIO);
        }
        sai();
    }

    /** op_unario -> "!" (107) | "+" (108) | "-" (109) */
    private void opUnario(ArvoreDerivacao no) {
        entra(no, "op_unario");
        switch (atual()) {
            case OP_NAO_LOGICO -> consome(escolhe(no, 107)[0]);  // FIRST = { "!" }
            case OP_MAIS -> consome(escolhe(no, 108)[0]);        // FIRST = { "+" }
            case OP_MENOS -> consome(escolhe(no, 109)[0]);       // FIRST = { "-" }
            default -> erro(FIRST_OP_UNARIO);
        }
        sai();
    }

    /** potencia -> posfixo pot_opt  (110) */
    private void potencia(ArvoreDerivacao no) {
        entra(no, "potencia");
        if (FIRST_PRIMARIO.contains(atual())) {          // FIRST(posfixo) = FIRST(primario)
            ArvoreDerivacao[] f = escolhe(no, 110);
            posfixo(f[0]);
            potOpt(f[1]);
        } else {
            erro(FIRST_PRIMARIO);
        }
        sai();
    }

    /** pot_opt -> "**" unario (111) | eps (112) */
    private void potOpt(ArvoreDerivacao no) {
        entra(no, "pot_opt");
        TokenType a = atual();
        if (a == OP_POTENCIA) {                          // FIRST = { "**" }
            ArvoreDerivacao[] f = escolhe(no, 111);
            consome(f[0]);
            unario(f[1]);                                // "**" associa a direita
        } else if (FOLLOW_POT_OPT.contains(a)) {         // FOLLOW(pot_opt) = FOLLOW(resto_prod) U { "*", "/", "%" }
            vazia(no, 112);
        } else {
            erro(EnumSet.of(OP_POTENCIA), FOLLOW_POT_OPT);
        }
        sai();
    }

    /** posfixo -> primario sufixos  (113) */
    private void posfixo(ArvoreDerivacao no) {
        entra(no, "posfixo");
        if (FIRST_PRIMARIO.contains(atual())) {          // FIRST(primario)
            ArvoreDerivacao[] f = escolhe(no, 113);
            primario(f[0]);
            sufixos(f[1]);
        } else {
            erro(FIRST_PRIMARIO);
        }
        sai();
    }

    /** primario -> LIT_INTEIRO (114) | LIT_REAL (115) | LIT_TEXTO (116) | LIT_CARACTERE (117)
     *            | LIT_LOGICO (118) | "nulo" (119) | IDENTIFICADOR chamada_opt (120)
     *            | "(" expressao ")" (121) */
    private void primario(ArvoreDerivacao no) {
        entra(no, "primario");
        switch (atual()) {
            case LIT_INTEIRO -> consome(escolhe(no, 114)[0]);    // FIRST = { LIT_INTEIRO }
            case LIT_REAL -> consome(escolhe(no, 115)[0]);       // FIRST = { LIT_REAL }
            case LIT_TEXTO -> consome(escolhe(no, 116)[0]);      // FIRST = { LIT_TEXTO }
            case LIT_CARACTERE -> consome(escolhe(no, 117)[0]);  // FIRST = { LIT_CARACTERE }
            case LIT_LOGICO -> consome(escolhe(no, 118)[0]);     // FIRST = { LIT_LOGICO }
            case PR_NULO -> consome(escolhe(no, 119)[0]);        // FIRST = { "nulo" }
            case IDENTIFICADOR -> {                      // FIRST = { IDENTIFICADOR } (variavel ou chamada,
                ArvoreDerivacao[] f = escolhe(no, 120);  //  fatoradas: chamada_opt decide depois)
                consome(f[0]);
                chamadaOpt(f[1]);
            }
            case DEL_ABRE_PAR -> {                       // FIRST = { "(" }
                ArvoreDerivacao[] f = escolhe(no, 121);
                consome(f[0]);
                expressao(f[1]);
                consome(f[2]);
            }
            default -> erro(FIRST_PRIMARIO);
        }
        sai();
    }

    /** chamada_opt -> "(" args_opt ")" (122) | eps (123) */
    private void chamadaOpt(ArvoreDerivacao no) {
        entra(no, "chamada_opt");
        TokenType a = atual();
        if (a == DEL_ABRE_PAR) {                         // FIRST = { "(" }
            ArvoreDerivacao[] f = escolhe(no, 122);
            consome(f[0]);
            argsOpt(f[1]);
            consome(f[2]);
        } else if (FOLLOW_CHAMADA_OPT.contains(a)) {     // FOLLOW(chamada_opt) = FOLLOW(posfixo) U { "[", "." }
            vazia(no, 123);
        } else {
            erro(EnumSet.of(DEL_ABRE_PAR), FOLLOW_CHAMADA_OPT);
        }
        sai();
    }

    // ==================================================================
    // Infraestrutura: lookahead, consumo, escolha de producao, rastro, erro
    // ==================================================================

    /** Tipo do token atual (lookahead); na posicao n e EOF ($). */
    private TokenType atual() {
        return cadeia.get(pos).tipo();
    }

    /** Entrada em uma funcao: conta, empilha e registra a chamada. */
    private void entra(ArvoreDerivacao no, String naoTerminal) {
        if (!no.simbolo().nome().equals(naoTerminal) || no.simbolo().ehTerminal()) {
            throw new IllegalStateException("funcao " + naoTerminal + "() chamada para " + no.simbolo());
        }
        chamadas++;
        int nivel = ativas.size();
        ativas.push(naoTerminal);
        profundidadeMaxima = Math.max(profundidadeMaxima, ativas.size());
        if (rastro.ativo()) {
            String chamada = rastro.chama() + " " + naoTerminal + "()";
            rastro.linha(nivel, alinha(nivel, chamada) + "próximo: " + proximo(cadeia.get(pos)));
        }
    }

    private void sai() {
        ativas.pop();
    }

    /**
     * Aplica a producao {@code id} (com corpo nao vazio) ao no: registra a
     * escolha e cria um filho por simbolo do corpo, na ordem.
     */
    private ArvoreDerivacao[] escolhe(ArvoreDerivacao no, int id) {
        Producao p = producao(no, id);
        derivacao.add(p);
        rastro.linha(ativas.size(), rastro.escolhe() + " (" + p.id() + ") " + p);
        ArvoreDerivacao[] filhos = new ArvoreDerivacao[p.corpo().size()];
        for (int i = 0; i < filhos.length; i++) {
            filhos[i] = new ArvoreDerivacao(p.corpo().get(i));
            no.filhos().add(filhos[i]);
        }
        return filhos;
    }

    /** Aplica a producao vazia {@code id}: o lookahead esta no FOLLOW da cabeca. */
    private void vazia(ArvoreDerivacao no, int id) {
        Producao p = producao(no, id);
        if (!p.vazia()) {
            throw new IllegalStateException("producao " + id + " nao e vazia: " + p);
        }
        derivacao.add(p);
        if (rastro.ativo()) {
            rastro.linha(ativas.size(), rastro.escolhe() + " (" + p.id() + ") " + p + "   ("
                    + rotuloTipo(atual()) + " está no FOLLOW(" + p.cabeca() + "))");
        }
    }

    private Producao producao(ArvoreDerivacao no, int id) {
        Producao p = gramatica.producoes().get(id);
        if (!p.cabeca().equals(no.simbolo())) {
            throw new IllegalStateException("producao " + id + " (" + p + ") nao e de " + no.simbolo());
        }
        return p;
    }

    /** Consome o terminal da folha, que tem de ser igual ao token atual. */
    private void consome(ArvoreDerivacao folha) {
        Simbolo esperado = folha.simbolo();
        Token t = cadeia.get(pos);
        if (t.tipo() != esperado.tipo()) {
            throw rejeita("em " + ativas.peek() + "(): esperava " + rotuloTipo(esperado.tipo()));
        }
        folha.token(t);
        if (rastro.ativo()) {
            String texto = rastro.ok() + " consome " + descreve(t);
            rastro.linha(ativas.size(), alinha(ativas.size(), texto) + "[pos " + pos + "]");
        }
        pos++;
    }

    /** Nenhuma alternativa serve para o token atual: monta a mensagem com o que era esperado. */
    @SafeVarargs
    private Rejeicao erro(Set<TokenType>... conjuntos) {
        Set<TokenType> esperados = EnumSet.noneOf(TokenType.class);
        for (Set<TokenType> c : conjuntos) {
            esperados.addAll(c);
        }
        StringBuilder sb = new StringBuilder();
        Iterator<TokenType> it = esperados.iterator();
        int i = 0;
        while (it.hasNext()) {
            TokenType t = it.next();
            if (i > 0) {
                sb.append(it.hasNext() ? ", " : " ou ");
            }
            sb.append(rotuloTipo(t));
            i++;
        }
        throw rejeita("em " + ativas.peek() + "(): esperava " + sb);
    }

    /** Completa a mensagem com o token encontrado e as funcoes ativas. */
    private Rejeicao rejeita(String inicio) {
        Token t = cadeia.get(pos);
        String onde = t.tipo() == EOF ? "$ (fim do arquivo)"
                : descreve(t) + " (linha " + t.linha() + ", coluna " + t.coluna() + ")";
        List<String> pilha = new ArrayList<>(ativas);
        Collections.reverse(pilha);
        String ativasTexto = pilha.isEmpty() ? "(nenhuma)" : String.join(" > ", pilha);
        return new Rejeicao(inicio + " mas encontrou " + onde
                + "; funções ativas: " + ativasTexto, pos);
    }

    // ---- textos ----

    /** {@code ";"} para tokens de lexema fixo, {@code IDENTIFICADOR} para classes, {@code $} no fim. */
    private static String rotuloTipo(TokenType tipo) {
        return GramaticasTucupi.rotulo(tipo);
    }

    private static boolean lexemaFixo(TokenType tipo) {
        return tipo != EOF && rotuloTipo(tipo).startsWith("\"");
    }

    /** Token para o rastro/mensagem: {@code ";"} ou {@code IDENTIFICADOR "mostrar"}. */
    private static String descreve(Token t) {
        if (t.tipo() == EOF) {
            return "$";
        }
        if (lexemaFixo(t.tipo())) {
            return rotuloTipo(t.tipo());
        }
        return t.tipo().name() + " \"" + t.lexemaVisivel() + "\"";
    }

    /** Lookahead na linha da chamada: {@code (}, {@code mostrar (IDENTIFICADOR)} ou {@code $}. */
    private static String proximo(Token t) {
        if (t.tipo() == EOF || lexemaFixo(t.tipo())) {
            return CadeiaDeTokens.rotulo(t);
        }
        return t.lexemaVisivel() + " (" + t.tipo().name() + ")";
    }

    /** Completa com espacos para alinhar a segunda coluna do rastro. */
    private static String alinha(int nivel, String texto) {
        int largura = 40 - 2 * nivel;
        return texto.length() < largura ? texto + " ".repeat(largura - texto.length()) : texto + "   ";
    }

    private static Set<TokenType> uniao(Set<TokenType> base, TokenType... extras) {
        Set<TokenType> r = EnumSet.copyOf(base);
        Collections.addAll(r, extras);
        return Collections.unmodifiableSet(r);
    }

    private static Set<TokenType> uniao(Set<TokenType> a, Set<TokenType> b) {
        Set<TokenType> r = EnumSet.copyOf(a);
        r.addAll(b);
        return Collections.unmodifiableSet(r);
    }
}

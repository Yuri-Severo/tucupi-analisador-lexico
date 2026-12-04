package br.edu.cesupa.tucupi.gramatica;

import br.edu.cesupa.tucupi.TokenType;

import java.util.Map;

/**
 * As gramaticas da linguagem Tucupi usadas pelos dois analisadores.
 *
 * <p>{@link #LL1} e a gramatica FINAL para o analisador LL(1): ja passou por
 * eliminacao de ambiguidade, precedencia/associatividade, remocao da
 * recursao a esquerda e fatoracao. Veja {@code docs/transformacao_gramatica.md}.</p>
 *
 * <p>{@link #SLR1} e a MESMA linguagem, reescrita para o analisador SLR(1):
 * gramatica ascendente aceita recursao a esquerda (ela e natural para LR),
 * entao as listas e os niveis de expressao usam recursao a esquerda.</p>
 *
 * <p>Ambas usam o simbolo {@code eps} para a producao vazia. O fim do
 * arquivo e o simbolo {@code $} (token EOF), que nao aparece nas regras.</p>
 */
public final class GramaticasTucupi {

    private GramaticasTucupi() {
    }

    /**
     * Texto para mensagens e tabelas: o lexema entre aspas quando o token
     * tem um lexema fixo ({@code ";"}, {@code "programa"}), o nome do token
     * caso contrario ({@code IDENTIFICADOR}), e {@code $} para o fim.
     */
    public static String rotulo(TokenType tipo) {
        if (tipo == TokenType.EOF) {
            return "$";
        }
        for (Map.Entry<String, TokenType> e : LEXEMAS.entrySet()) {
            if (e.getValue() == tipo) {
                return "\"" + e.getKey() + "\"";
            }
        }
        return tipo.name();
    }

    /** Lexema (entre aspas na gramatica) -> classe de token do lexer. */
    public static final Map<String, TokenType> LEXEMAS = Map.ofEntries(
            Map.entry("programa", TokenType.PR_PROGRAMA),
            Map.entry("var", TokenType.PR_VAR),
            Map.entry("constante", TokenType.PR_CONSTANTE),
            Map.entry("inteiro", TokenType.PR_INTEIRO),
            Map.entry("real", TokenType.PR_REAL),
            Map.entry("texto", TokenType.PR_TEXTO),
            Map.entry("caractere", TokenType.PR_CARACTERE),
            Map.entry("logico", TokenType.PR_LOGICO),
            Map.entry("se", TokenType.PR_SE),
            Map.entry("senao", TokenType.PR_SENAO),
            Map.entry("enquanto", TokenType.PR_ENQUANTO),
            Map.entry("para", TokenType.PR_PARA),
            Map.entry("passo", TokenType.PR_PASSO),
            Map.entry("funcao", TokenType.PR_FUNCAO),
            Map.entry("retorne", TokenType.PR_RETORNE),
            Map.entry("leia", TokenType.PR_LEIA),
            Map.entry("escreva", TokenType.PR_ESCREVA),
            Map.entry("nulo", TokenType.PR_NULO),
            Map.entry("=", TokenType.OP_ATRIBUI),
            Map.entry("+=", TokenType.OP_MAIS_ATRIBUI),
            Map.entry("-=", TokenType.OP_MENOS_ATRIBUI),
            Map.entry("*=", TokenType.OP_VEZES_ATRIBUI),
            Map.entry("/=", TokenType.OP_DIVIDE_ATRIBUI),
            Map.entry("%=", TokenType.OP_RESTO_ATRIBUI),
            Map.entry("<<=", TokenType.OP_DESLOCA_ESQ_ATRIBUI),
            Map.entry(">>=", TokenType.OP_DESLOCA_DIR_ATRIBUI),
            Map.entry("+", TokenType.OP_MAIS),
            Map.entry("-", TokenType.OP_MENOS),
            Map.entry("*", TokenType.OP_VEZES),
            Map.entry("/", TokenType.OP_DIVIDE),
            Map.entry("%", TokenType.OP_RESTO),
            Map.entry("**", TokenType.OP_POTENCIA),
            Map.entry("==", TokenType.OP_IGUAL),
            Map.entry("!=", TokenType.OP_DIFERENTE),
            Map.entry("<", TokenType.OP_MENOR),
            Map.entry("<=", TokenType.OP_MENOR_IGUAL),
            Map.entry(">", TokenType.OP_MAIOR),
            Map.entry(">=", TokenType.OP_MAIOR_IGUAL),
            Map.entry("<<", TokenType.OP_DESLOCA_ESQ),
            Map.entry(">>", TokenType.OP_DESLOCA_DIR),
            Map.entry("&&", TokenType.OP_E_LOGICO),
            Map.entry("||", TokenType.OP_OU_LOGICO),
            Map.entry("!", TokenType.OP_NAO_LOGICO),
            Map.entry("->", TokenType.OP_SETA),
            Map.entry("..", TokenType.OP_INTERVALO),
            Map.entry("(", TokenType.DEL_ABRE_PAR),
            Map.entry(")", TokenType.DEL_FECHA_PAR),
            Map.entry("[", TokenType.DEL_ABRE_COL),
            Map.entry("]", TokenType.DEL_FECHA_COL),
            Map.entry("{", TokenType.DEL_ABRE_CHA),
            Map.entry("}", TokenType.DEL_FECHA_CHA),
            Map.entry(",", TokenType.DEL_VIRGULA),
            Map.entry(".", TokenType.DEL_PONTO),
            Map.entry(";", TokenType.DEL_PONTO_VIRGULA),
            Map.entry(":", TokenType.DEL_DOIS_PONTOS));

    /** Gramatica LL(1) final (fatorada, sem recursao a esquerda). */
    public static final String LL1 = """
            # ---- estrutura geral ----
            programa      -> "programa" IDENTIFICADOR ";" decls funcoes
            decls         -> declaracao decls | eps
            funcoes       -> funcao funcoes | eps

            declaracao    -> "var" IDENTIFICADOR decl_tipo decl_valor ";"
                           | "constante" IDENTIFICADOR decl_tipo decl_valor ";"
            decl_tipo     -> ":" tipo | eps
            decl_valor    -> "=" expressao | eps
            tipo          -> "inteiro" | "real" | "texto" | "caractere" | "logico"

            funcao        -> "funcao" IDENTIFICADOR "(" params_opt ")" "->" tipo bloco
            params_opt    -> parametros | eps
            parametros    -> parametro mais_params
            mais_params   -> "," parametro mais_params | eps
            parametro     -> IDENTIFICADOR ":" tipo
            bloco         -> "{" comandos "}"

            # ---- comandos ----
            comandos      -> comando comandos | eps
            comando       -> declaracao
                           | condicional
                           | enquanto
                           | para
                           | leitura ";"
                           | escrita ";"
                           | retorno ";"
                           | IDENTIFICADOR resto_ident ";"
            resto_ident   -> "(" args_opt ")"
                           | sufixos op_atribuicao expressao
            op_atribuicao -> "=" | "+=" | "-=" | "*=" | "/=" | "%=" | "<<=" | ">>="

            condicional   -> "se" "(" expressao ")" bloco senao_opt
            senao_opt     -> "senao" ramo_senao | eps
            ramo_senao    -> condicional | bloco
            enquanto      -> "enquanto" "(" expressao ")" bloco
            para          -> "para" IDENTIFICADOR "=" expressao ".." expressao passo_opt bloco
            passo_opt     -> "passo" expressao | eps
            leitura       -> "leia" "(" alvo mais_alvos ")"
            mais_alvos    -> "," alvo mais_alvos | eps
            alvo          -> IDENTIFICADOR sufixos
            escrita       -> "escreva" "(" args_opt ")"
            retorno       -> "retorne" expr_opt
            expr_opt      -> expressao | eps

            args_opt      -> argumentos | eps
            argumentos    -> expressao mais_args
            mais_args     -> "," expressao mais_args | eps
            sufixos       -> sufixo sufixos | eps
            sufixo        -> "[" expressao "]" | "." IDENTIFICADOR

            # ---- expressoes: um nivel por precedencia (menor -> maior) ----
            expressao     -> ou_logico
            ou_logico     -> e_logico resto_ou
            resto_ou      -> "||" e_logico resto_ou | eps
            e_logico      -> igualdade resto_e
            resto_e       -> "&&" igualdade resto_e | eps
            igualdade     -> relacional resto_igual
            resto_igual   -> op_igual relacional resto_igual | eps
            op_igual      -> "==" | "!="
            relacional    -> deslocamento resto_rel
            resto_rel     -> op_rel deslocamento resto_rel | eps
            op_rel        -> "<" | "<=" | ">" | ">="
            deslocamento  -> soma resto_desl
            resto_desl    -> op_desl soma resto_desl | eps
            op_desl       -> "<<" | ">>"
            soma          -> produto resto_soma
            resto_soma    -> op_soma produto resto_soma | eps
            op_soma       -> "+" | "-"
            produto       -> unario resto_prod
            resto_prod    -> op_prod unario resto_prod | eps
            op_prod       -> "*" | "/" | "%"
            unario        -> op_unario unario | potencia
            op_unario     -> "!" | "+" | "-"
            potencia      -> posfixo pot_opt
            pot_opt       -> "**" unario | eps
            posfixo       -> primario sufixos
            primario      -> LIT_INTEIRO | LIT_REAL | LIT_TEXTO | LIT_CARACTERE | LIT_LOGICO
                           | "nulo"
                           | IDENTIFICADOR chamada_opt
                           | "(" expressao ")"
            chamada_opt   -> "(" args_opt ")" | eps
            """;

    /**
     * Gramatica para o analisador descendente <b>com backtracking</b>: a mesma
     * linguagem de {@link #LL1}, com uma unica adaptacao, a <b>desfatoracao</b>.
     *
     * <p>Partindo de {@link #LL1}, os nao-terminais criados pela fatoracao a
     * esquerda ({@code resto_ident}, {@code senao_opt}, {@code passo_opt},
     * {@code expr_opt}, {@code chamada_opt}) foram substituidos de volta nas
     * regras que os usavam. Assim reaparecem alternativas com PREFIXO COMUM:</p>
     * <pre>
     *   comando     -> IDENTIFICADOR sufixos op_atribuicao expressao ";"   (atribuicao primeiro)
     *                | IDENTIFICADOR "(" args_opt ")" ";"                  (chamada depois)
     *   condicional -> "se" "(" expressao ")" bloco "senao" ramo_senao    (com senao primeiro)
     *                | "se" "(" expressao ")" bloco
     *   para        -> ... expressao "passo" expressao bloco | ... expressao bloco
     *   retorno     -> "retorne" expressao | "retorne"
     *   primario    -> ... | IDENTIFICADOR "(" args_opt ")" | IDENTIFICADOR | ...
     * </pre>
     *
     * <p>A ordem das alternativas foi escolhida para PROVOCAR retrocesso: a
     * alternativa mais longa vem primeiro, consome tokens e, quando a entrada
     * nao a completa, falha e devolve esses tokens. Ex.: {@code mostrar(x);}
     * tenta a atribuicao (consome {@code mostrar}, falha no {@code "("});
     * {@code se (...) {...}} sem senao tenta primeiro a versao com senao.</p>
     *
     * <p>O que foi mantido de {@link #LL1}: sem recursao a esquerda (a descida
     * recursiva entraria em laco), sem ciclos que derivem o proprio
     * nao-terminal sem consumir token, e as alternativas vazias ({@code eps})
     * sempre por ultimo, para que as listas tentem primeiro consumir mais
     * um elemento.</p>
     *
     * <p>Mesma linguagem: substituir {@code B} pelas suas alternativas em
     * {@code A -> alfa B} (o inverso da fatoracao a esquerda) nao muda as
     * cadeias derivaveis; e a ordem das alternativas so afeta a ordem da
     * busca, nao o conjunto de cadeias, porque o backtracking e completo.</p>
     */
    public static final String BACKTRACKING = """
            # ---- estrutura geral ----
            programa      -> "programa" IDENTIFICADOR ";" decls funcoes
            decls         -> declaracao decls | eps
            funcoes       -> funcao funcoes | eps

            declaracao    -> "var" IDENTIFICADOR decl_tipo decl_valor ";"
                           | "constante" IDENTIFICADOR decl_tipo decl_valor ";"
            decl_tipo     -> ":" tipo | eps
            decl_valor    -> "=" expressao | eps
            tipo          -> "inteiro" | "real" | "texto" | "caractere" | "logico"

            funcao        -> "funcao" IDENTIFICADOR "(" params_opt ")" "->" tipo bloco
            params_opt    -> parametros | eps
            parametros    -> parametro mais_params
            mais_params   -> "," parametro mais_params | eps
            parametro     -> IDENTIFICADOR ":" tipo
            bloco         -> "{" comandos "}"

            # ---- comandos (desfatorados: alternativas com prefixo comum) ----
            comandos      -> comando comandos | eps
            comando       -> declaracao
                           | condicional
                           | enquanto
                           | para
                           | leitura ";"
                           | escrita ";"
                           | retorno ";"
                           | IDENTIFICADOR sufixos op_atribuicao expressao ";"
                           | IDENTIFICADOR "(" args_opt ")" ";"
            op_atribuicao -> "=" | "+=" | "-=" | "*=" | "/=" | "%=" | "<<=" | ">>="

            condicional   -> "se" "(" expressao ")" bloco "senao" ramo_senao
                           | "se" "(" expressao ")" bloco
            ramo_senao    -> condicional | bloco
            enquanto      -> "enquanto" "(" expressao ")" bloco
            para          -> "para" IDENTIFICADOR "=" expressao ".." expressao "passo" expressao bloco
                           | "para" IDENTIFICADOR "=" expressao ".." expressao bloco
            leitura       -> "leia" "(" alvo mais_alvos ")"
            mais_alvos    -> "," alvo mais_alvos | eps
            alvo          -> IDENTIFICADOR sufixos
            escrita       -> "escreva" "(" args_opt ")"
            retorno       -> "retorne" expressao | "retorne"

            args_opt      -> argumentos | eps
            argumentos    -> expressao mais_args
            mais_args     -> "," expressao mais_args | eps
            sufixos       -> sufixo sufixos | eps
            sufixo        -> "[" expressao "]" | "." IDENTIFICADOR

            # ---- expressoes: um nivel por precedencia (menor -> maior) ----
            expressao     -> ou_logico
            ou_logico     -> e_logico resto_ou
            resto_ou      -> "||" e_logico resto_ou | eps
            e_logico      -> igualdade resto_e
            resto_e       -> "&&" igualdade resto_e | eps
            igualdade     -> relacional resto_igual
            resto_igual   -> op_igual relacional resto_igual | eps
            op_igual      -> "==" | "!="
            relacional    -> deslocamento resto_rel
            resto_rel     -> op_rel deslocamento resto_rel | eps
            op_rel        -> "<" | "<=" | ">" | ">="
            deslocamento  -> soma resto_desl
            resto_desl    -> op_desl soma resto_desl | eps
            op_desl       -> "<<" | ">>"
            soma          -> produto resto_soma
            resto_soma    -> op_soma produto resto_soma | eps
            op_soma       -> "+" | "-"
            produto       -> unario resto_prod
            resto_prod    -> op_prod unario resto_prod | eps
            op_prod       -> "*" | "/" | "%"
            unario        -> op_unario unario | potencia
            op_unario     -> "!" | "+" | "-"
            potencia      -> posfixo pot_opt
            pot_opt       -> "**" unario | eps
            posfixo       -> primario sufixos
            primario      -> LIT_INTEIRO | LIT_REAL | LIT_TEXTO | LIT_CARACTERE | LIT_LOGICO
                           | "nulo"
                           | IDENTIFICADOR "(" args_opt ")"
                           | IDENTIFICADOR
                           | "(" expressao ")"
            """;

    /**
     * Gramatica SLR(1): a mesma linguagem, com recursao a esquerda nas listas
     * e nos niveis de expressao (adequada a analise ascendente).
     */
    public static final String SLR1 = """
            # ---- estrutura geral ----
            programa      -> "programa" IDENTIFICADOR ";" decls funcoes
            decls         -> decls declaracao | eps
            funcoes       -> funcoes funcao | eps

            declaracao    -> "var" IDENTIFICADOR decl_tipo decl_valor ";"
                           | "constante" IDENTIFICADOR decl_tipo decl_valor ";"
            decl_tipo     -> ":" tipo | eps
            decl_valor    -> "=" expressao | eps
            tipo          -> "inteiro" | "real" | "texto" | "caractere" | "logico"

            funcao        -> "funcao" IDENTIFICADOR "(" params_opt ")" "->" tipo bloco
            params_opt    -> parametros | eps
            parametros    -> parametros "," parametro | parametro
            parametro     -> IDENTIFICADOR ":" tipo
            bloco         -> "{" comandos "}"

            # ---- comandos ----
            comandos      -> comandos comando | eps
            comando       -> declaracao
                           | condicional
                           | enquanto
                           | para
                           | leitura ";"
                           | escrita ";"
                           | retorno ";"
                           | IDENTIFICADOR "(" args_opt ")" ";"
                           | IDENTIFICADOR sufixos op_atribuicao expressao ";"
            op_atribuicao -> "=" | "+=" | "-=" | "*=" | "/=" | "%=" | "<<=" | ">>="

            condicional   -> "se" "(" expressao ")" bloco
                           | "se" "(" expressao ")" bloco "senao" condicional
                           | "se" "(" expressao ")" bloco "senao" bloco
            enquanto      -> "enquanto" "(" expressao ")" bloco
            para          -> "para" IDENTIFICADOR "=" expressao ".." expressao bloco
                           | "para" IDENTIFICADOR "=" expressao ".." expressao "passo" expressao bloco
            leitura       -> "leia" "(" alvos ")"
            alvos         -> alvos "," alvo | alvo
            alvo          -> IDENTIFICADOR sufixos
            escrita       -> "escreva" "(" args_opt ")"
            retorno       -> "retorne" | "retorne" expressao

            args_opt      -> argumentos | eps
            argumentos    -> argumentos "," expressao | expressao
            sufixos       -> sufixos sufixo | eps
            sufixo        -> "[" expressao "]" | "." IDENTIFICADOR

            # ---- expressoes: recursao a esquerda; um nivel por precedencia ----
            expressao     -> expressao "||" e_logico | e_logico
            e_logico      -> e_logico "&&" igualdade | igualdade
            igualdade     -> igualdade "==" relacional
                           | igualdade "!=" relacional
                           | relacional
            relacional    -> relacional "<" deslocamento
                           | relacional "<=" deslocamento
                           | relacional ">" deslocamento
                           | relacional ">=" deslocamento
                           | deslocamento
            deslocamento  -> deslocamento "<<" soma
                           | deslocamento ">>" soma
                           | soma
            soma          -> soma "+" produto | soma "-" produto | produto
            produto       -> produto "*" unario
                           | produto "/" unario
                           | produto "%" unario
                           | unario
            unario        -> "!" unario | "+" unario | "-" unario | potencia
            potencia      -> posfixo "**" unario | posfixo
            posfixo       -> posfixo sufixo | primario
            primario      -> LIT_INTEIRO | LIT_REAL | LIT_TEXTO | LIT_CARACTERE | LIT_LOGICO
                           | "nulo"
                           | IDENTIFICADOR
                           | IDENTIFICADOR "(" args_opt ")"
                           | "(" expressao ")"
            """;
}

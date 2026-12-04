package br.edu.cesupa.tucupi.gramatica;

import br.edu.cesupa.tucupi.ErroLexico;
import br.edu.cesupa.tucupi.Token;
import br.edu.cesupa.tucupi.TokenType;
import br.edu.cesupa.tucupi.TucupiLexer;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * A cadeia de tokens de UM arquivo, lida por inteiro antes da analise.
 *
 * <p>Os tres metodos da AV2 (descendente preditivo, descendente com
 * backtracking e CYK) recebem exatamente esta mesma lista. O lexer roda uma
 * unica vez; nenhum analisador volta a ler o texto-fonte.</p>
 *
 * <p>As posicoes sao indices 0..n-1 em {@link #tokens()}; a posicao
 * {@code n} representa o fim da entrada ({@code $}, token EOF).</p>
 */
public final class CadeiaDeTokens {

    private final List<Token> tokens;
    private final Token fim;
    private final List<ErroLexico> errosLexicos;

    private CadeiaDeTokens(List<Token> tokens, Token fim, List<ErroLexico> errosLexicos) {
        this.tokens = List.copyOf(tokens);
        this.fim = fim;
        this.errosLexicos = List.copyOf(errosLexicos);
    }

    /** Roda o lexer sobre o texto inteiro e guarda todos os tokens (sem o EOF). */
    public static CadeiaDeTokens deTexto(String fonte) {
        TucupiLexer lexer = new TucupiLexer(new StringReader(fonte));
        List<Token> lidos = new ArrayList<>();
        Token t;
        try {
            while ((t = lexer.proximoToken()).tipo() != TokenType.EOF) {
                lidos.add(t);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new CadeiaDeTokens(lidos, t, lexer.erros());
    }

    /** Cadeia montada diretamente (usada nos testes e nos casos sinteticos). */
    public static CadeiaDeTokens deLista(List<Token> tokens) {
        int linha = tokens.isEmpty() ? 1 : tokens.get(tokens.size() - 1).linha();
        return new CadeiaDeTokens(tokens, new Token(TokenType.EOF, "", null, linha, 1), List.of());
    }

    /** Tokens na ordem, sem o EOF. */
    public List<Token> tokens() {
        return tokens;
    }

    public int tamanho() {
        return tokens.size();
    }

    /** Token na posicao {@code i}; para {@code i == tamanho()} devolve o EOF ({@code $}). */
    public Token get(int i) {
        return i < tokens.size() ? tokens.get(i) : fim;
    }

    /** Token EOF ({@code $}). */
    public Token fim() {
        return fim;
    }

    public boolean vazia() {
        return tokens.isEmpty();
    }

    /** Erros registrados pelo lexer (inclui os que nao viram token ERRO). */
    public List<ErroLexico> errosLexicos() {
        return errosLexicos;
    }

    /** {@code true} se o lexer nao registrou nenhum erro. */
    public boolean lexicamenteValida() {
        return errosLexicos.isEmpty() && tokens.stream().noneMatch(t -> t.tipo() == TokenType.ERRO);
    }

    /** Rotulo curto de um token para os rastros: o lexema, ou {@code $} no fim. */
    public static String rotulo(Token t) {
        return t.tipo() == TokenType.EOF ? "$" : t.lexemaVisivel();
    }

    /** Texto da cadeia em uma linha: {@code programa P ; funcao ...}. */
    public String emLinha() {
        StringBuilder sb = new StringBuilder();
        for (Token t : tokens) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(rotulo(t));
        }
        return sb.toString();
    }

    /** Tabela numerada: posicao, lexema, classe do token, linha:coluna. */
    public String comoTabela() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("  %4s  %-16s %-22s %s%n", "pos", "lexema", "token", "linha:col"));
        for (int i = 0; i < tokens.size(); i++) {
            Token t = tokens.get(i);
            sb.append(String.format("  %4d  %-16s %-22s %d:%d%n", i,
                    corta(t.lexemaVisivel(), 16), t.tipo().name(), t.linha(), t.coluna()));
        }
        sb.append(String.format("  %4d  %-16s %-22s %s%n", tokens.size(), "$", "EOF", "(fim)"));
        return sb.toString();
    }

    private static String corta(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}

package br.edu.cesupa.tucupi.gramatica;

import br.edu.cesupa.tucupi.TokenType;

import java.util.Objects;

/**
 * Simbolo de uma gramatica: ou um <b>terminal</b> (uma classe de token do
 * lexer) ou um <b>nao-terminal</b> (uma categoria sintatica, como
 * {@code expressao}).
 *
 * <p>Terminais sao comparados pelo {@link TokenType}: os simbolos {@code "+"}
 * da soma e da unaria sao o mesmo terminal {@code OP_MAIS}.</p>
 */
public final class Simbolo {

    /** Marcador de fim de entrada ({@code $}); e o mesmo token EOF do lexer. */
    public static final Simbolo FIM = new Simbolo(TokenType.EOF, "$");

    private final TokenType tipo;      // != null apenas para terminais
    private final String nome;         // nome do nao-terminal ou rotulo do terminal

    private Simbolo(TokenType tipo, String nome) {
        this.tipo = tipo;
        this.nome = nome;
    }

    /** Terminal: {@code rotulo} e o texto usado em mensagens (ex.: {@code ";"}). */
    public static Simbolo terminal(TokenType tipo, String rotulo) {
        return new Simbolo(Objects.requireNonNull(tipo), rotulo);
    }

    /** Nao-terminal: nome em minusculas, ex.: {@code expressao}. */
    public static Simbolo naoTerminal(String nome) {
        return new Simbolo(null, nome);
    }

    public boolean ehTerminal() {
        return tipo != null;
    }

    /** Tipo do token (apenas para terminais; {@code null} nos nao-terminais). */
    public TokenType tipo() {
        return tipo;
    }

    /** Nome do nao-terminal, ou rotulo do terminal. */
    public String nome() {
        return nome;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Simbolo)) {
            return false;
        }
        Simbolo s = (Simbolo) o;
        if (ehTerminal() != s.ehTerminal()) {
            return false;
        }
        return ehTerminal() ? tipo == s.tipo : nome.equals(s.nome);
    }

    @Override
    public int hashCode() {
        return ehTerminal() ? tipo.hashCode() : nome.hashCode() * 31 + 7;
    }

    @Override
    public String toString() {
        return nome;
    }
}

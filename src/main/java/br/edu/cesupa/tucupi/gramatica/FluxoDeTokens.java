package br.edu.cesupa.tucupi.gramatica;

import br.edu.cesupa.tucupi.ErroSintatico;
import br.edu.cesupa.tucupi.TucupiLexer;
import br.edu.cesupa.tucupi.Token;
import br.edu.cesupa.tucupi.TokenType;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Entrega os tokens do {@link TucupiLexer} ao analisador, um de cada vez,
 * com um token de lookahead. Os dois analisadores (LL(1) e SLR(1)) usam esta
 * mesma classe, para que a integracao com o lexer seja identica.
 */
public final class FluxoDeTokens {

    private final TucupiLexer lexer;
    private Token atual;
    private Token anterior;

    public FluxoDeTokens(TucupiLexer lexer) {
        this.lexer = lexer;
        ler();
    }

    /** Token de lookahead (ainda nao consumido). */
    public Token atual() {
        return atual;
    }

    /** Ultimo token consumido; {@code null} antes do primeiro consumo. */
    public Token anterior() {
        return anterior;
    }

    /** Consome o token atual. Nunca passa do EOF. */
    public void consumir() {
        if (atual.tipo() == TokenType.EOF) {
            return;
        }
        anterior = atual;
        ler();
    }

    private void ler() {
        try {
            atual = lexer.proximoToken();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (atual.tipo() == TokenType.ERRO) {
            throw new ErroSintatico("símbolo inválido: o analisador léxico não reconheceu este trecho",
                    atual, "um token válido da linguagem", anterior, "(léxico)");
        }
    }
}

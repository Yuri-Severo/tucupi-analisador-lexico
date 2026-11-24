package br.edu.cesupa.tucupi.gramatica;

import br.edu.cesupa.tucupi.NoSintatico;
import br.edu.cesupa.tucupi.Token;

import java.util.ArrayList;
import java.util.List;

/**
 * No da arvore de derivacao construida pelos analisadores LL(1) e SLR(1).
 *
 * <p>Nos internos tem o nao-terminal; folhas tem o {@link Token} consumido.
 * Ao final, {@link #paraNoSintatico()} converte para o {@link NoSintatico}
 * que a {@code ImpressoraArvore} ja sabe desenhar.</p>
 */
public final class ArvoreDerivacao {

    private final Simbolo simbolo;
    private Token token;
    private final List<ArvoreDerivacao> filhos = new ArrayList<>();

    public ArvoreDerivacao(Simbolo simbolo) {
        this.simbolo = simbolo;
    }

    public Simbolo simbolo() {
        return simbolo;
    }

    public Token token() {
        return token;
    }

    public void token(Token token) {
        this.token = token;
    }

    public List<ArvoreDerivacao> filhos() {
        return filhos;
    }

    public NoSintatico paraNoSintatico() {
        if (token != null) {
            return new NoSintatico(token.tipo().name(), token.lexemaVisivel(), token);
        }
        List<NoSintatico> convertidos = new ArrayList<>();
        for (ArvoreDerivacao f : filhos) {
            convertidos.add(f.paraNoSintatico());
        }
        // posicao do no interno = posicao do primeiro filho que tem token
        int linha = 0;
        int coluna = 0;
        for (NoSintatico c : convertidos) {
            if (c.linha() > 0) {
                linha = c.linha();
                coluna = c.coluna();
                break;
            }
        }
        NoSintatico no = new NoSintatico(simbolo.nome(), null, linha, coluna);
        convertidos.forEach(no::adicionar);
        return no;
    }
}

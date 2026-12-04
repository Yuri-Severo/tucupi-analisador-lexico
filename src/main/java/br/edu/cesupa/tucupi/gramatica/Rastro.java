package br.edu.cesupa.tucupi.gramatica;

import java.util.ArrayList;
import java.util.List;

/**
 * Registro passo a passo de um analisador, para a saida didatica.
 *
 * <p>Cada metodo escreve aqui o que decidiu (funcao chamada, producao
 * escolhida, token consumido, retrocesso, celula preenchida...). A CLI decide
 * se mostra tudo, so um trecho ou nada. Com {@code ascii = true} os simbolos
 * graficos viram equivalentes ASCII (terminal sem UTF-8).</p>
 */
public final class Rastro {

    private final boolean ativo;
    private final boolean ascii;
    private final int limite;
    private final List<String> linhas = new ArrayList<>();
    private int omitidas = 0;

    /**
     * @param ativo  {@code false} para nao registrar nada (mais rapido)
     * @param ascii  usar apenas ASCII nos simbolos
     * @param limite numero maximo de linhas guardadas; o resto e contado
     */
    public Rastro(boolean ativo, boolean ascii, int limite) {
        this.ativo = ativo;
        this.ascii = ascii;
        this.limite = limite;
    }

    /** Rastro desligado. */
    public static Rastro desligado() {
        return new Rastro(false, false, 0);
    }

    public boolean ativo() {
        return ativo;
    }

    public boolean ascii() {
        return ascii;
    }

    /** Registra uma linha com recuo de {@code nivel} (2 espacos por nivel). */
    public void linha(int nivel, String texto) {
        if (!ativo) {
            return;
        }
        if (linhas.size() >= limite) {
            omitidas++;
            return;
        }
        linhas.add("  ".repeat(Math.max(0, nivel)) + texto);
    }

    public void linha(String texto) {
        linha(0, texto);
    }

    public List<String> linhas() {
        return linhas;
    }

    /** Linhas que passaram do limite e nao foram guardadas. */
    public int omitidas() {
        return omitidas;
    }

    // ---- simbolos usados pelos tres metodos (mesma "linguagem visual") ----

    /** Chamada de funcao / entrada em nao-terminal. */
    public String chama()    { return ascii ? "->" : "→"; }
    /** Token consumido / passo que deu certo. */
    public String ok()       { return ascii ? "[ok]" : "✔"; }
    /** Falha local. */
    public String falha()    { return ascii ? "[x]" : "✘"; }
    /** Retrocesso (volta a posicao salva). */
    public String volta()    { return ascii ? "<<" : "↩"; }
    /** Producao escolhida / aplicada. */
    public String escolhe()  { return ascii ? "=>" : "⇒"; }
    /** Ponto de escolha salvo. */
    public String salva()    { return ascii ? "[*]" : "◆"; }
}

package br.edu.cesupa.tucupi.cyk;

import br.edu.cesupa.tucupi.NoSintatico;
import br.edu.cesupa.tucupi.Token;
import br.edu.cesupa.tucupi.TokenType;
import br.edu.cesupa.tucupi.gramatica.ArvoreDerivacao;
import br.edu.cesupa.tucupi.gramatica.CadeiaDeTokens;
import br.edu.cesupa.tucupi.gramatica.Gramatica;
import br.edu.cesupa.tucupi.gramatica.GramaticasTucupi;
import br.edu.cesupa.tucupi.gramatica.Rastro;
import br.edu.cesupa.tucupi.gramatica.ResultadoAnalise;
import br.edu.cesupa.tucupi.gramatica.Simbolo;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Analisador <b>CYK</b> (Cocke-Younger-Kasami): decide se a cadeia de tokens
 * INTEIRA pertence a linguagem, por programacao dinamica sobre a gramatica
 * em Forma Normal de Chomsky ({@link FormaNormalChomsky}).
 *
 * <pre>
 *   T[i][j] = conjunto dos nao-terminais que geram os tokens i..j
 *
 *   comprimento 1:  T[i][i] = { A | A -> a_i }
 *   comprimento L = 2..n, para cada inicio i (j = i + L - 1):
 *       para cada ponto de divisao k = i..j-1:
 *           para cada regra A -> B C com B em T[i][k] e C em T[k+1][j]:
 *               T[i][j] += A
 *   aceita  se  S0 em T[0][n-1]
 * </pre>
 *
 * <p>A cadeia vazia (n = 0) nao tem tabela: e tratada a parte e so seria
 * aceita com a excecao {@code S0 -> eps}, que a Tucupi nao tem.</p>
 *
 * <p>Cada celula e um {@link BitSet} indexado pelo numero do nao-terminal;
 * as regras binarias ficam indexadas pelo filho esquerdo B, de modo que para
 * cada divisao so se percorrem as regras dos B que ja estao em T[i][k].
 * Para cada nao-terminal colocado numa celula guarda-se a regra e o ponto de
 * divisao que o colocaram ali; com isso se reconstroi uma arvore de
 * derivacao e se explica qualquer celula.</p>
 *
 * <p>Diferente dos metodos descendentes, o CYK nao percorre a entrada da
 * esquerda para a direita e nao "trava" num token: ele so responde se a
 * cadeia inteira e gerada. Na rejeicao, o diagnostico possivel e o maior
 * prefixo que ja e um programa completo (S0 em T[0][j]).</p>
 *
 * <p>Custo: O(n^3 * |regras binarias|) no pior caso; memoria O(n^2).</p>
 *
 * <p>Fonte conceitual: Hopcroft, Motwani e Ullman, <i>Introducao a Teoria de
 * Automatos, Linguagens e Computacao</i>, secao 7.4.4; Sipser, <i>Introducao
 * a Teoria da Computacao</i>, secao 2.1 e Teorema 7.16. Implementacao autoral.</p>
 */
public final class AnalisadorCYK {

    /** Uma celula T[i][j]: conjunto + (nao-terminal, regra, k) de quem entrou. */
    private static final class Celula {
        final BitSet conj = new BitSet();
        int[] dados = new int[12];   // triplas (nt, regra, k)
        int tam = 0;

        boolean adicionar(int nt, int regra, int k) {
            if (conj.get(nt)) {
                return false;
            }
            conj.set(nt);
            if (tam + 3 > dados.length) {
                dados = java.util.Arrays.copyOf(dados, dados.length * 2);
            }
            dados[tam++] = nt;
            dados[tam++] = regra;
            dados[tam++] = k;
            return true;
        }

        /** Posicao da tripla de {@code nt} em {@code dados}, ou -1. */
        int busca(int nt) {
            for (int p = 0; p < tam; p += 3) {
                if (dados[p] == nt) {
                    return p;
                }
            }
            return -1;
        }

        int quantidade() {
            return tam / 3;
        }
    }

    private final FormaNormalChomsky fnc;
    /** porEsquerda[B] = regras A -> B C, como pares (indice da regra). */
    private final int[][] porEsquerda;
    private final Map<TokenType, int[]> porTerminal = new EnumMap<>(TokenType.class);

    // ---- ultima analise ----
    private CadeiaDeTokens cadeia;
    private Celula[][] t;
    private int n = -1;
    private boolean ascii;
    private boolean aceito;
    private long combinacoes;
    private int naoVazias;

    /** CYK sobre a FNC da gramatica de referencia {@link GramaticasTucupi#SLR1}. */
    public AnalisadorCYK() {
        this(FormaNormalChomsky.converter(Gramatica.ler(GramaticasTucupi.SLR1, GramaticasTucupi.LEXEMAS)));
    }

    public AnalisadorCYK(FormaNormalChomsky fnc) {
        this.fnc = fnc;
        int nts = fnc.numNaoTerminais();
        List<List<Integer>> esq = new ArrayList<>();
        for (int i = 0; i < nts; i++) {
            esq.add(new ArrayList<>());
        }
        Map<TokenType, List<Integer>> term = new EnumMap<>(TokenType.class);
        for (FormaNormalChomsky.Regra r : fnc.regras()) {
            if (r.binaria()) {
                esq.get(r.esquerda()).add(r.id());
            } else if (r.terminalUnico()) {
                term.computeIfAbsent(r.terminal(), k -> new ArrayList<>()).add(r.id());
            }
        }
        porEsquerda = new int[nts][];
        for (int i = 0; i < nts; i++) {
            porEsquerda[i] = esq.get(i).stream().mapToInt(Integer::intValue).toArray();
        }
        term.forEach((tipo, l) -> porTerminal.put(tipo, l.stream().mapToInt(Integer::intValue).toArray()));
    }

    public FormaNormalChomsky fnc() {
        return fnc;
    }

    // =====================================================================
    //  Algoritmo
    // =====================================================================

    /**
     * Preenche a tabela CYK para a cadeia e decide se ela pertence a linguagem.
     * A tabela fica guardada para os metodos de exibicao
     * ({@link #tabelaTriangular()}, {@link #celulasDaArvore()} ...).
     */
    public ResultadoAnalise analisar(CadeiaDeTokens cadeia, Rastro rastro) {
        this.cadeia = cadeia;
        this.ascii = rastro.ascii();
        this.n = cadeia.tamanho();
        this.combinacoes = 0;
        this.naoVazias = 0;
        List<FormaNormalChomsky.Regra> regras = fnc.regras();

        if (n == 0) {
            t = new Celula[0][0];
            aceito = fnc.geraVazia();
            String msg = "entrada vazia (0 tokens): tratada à parte, sem tabela. "
                    + fnc.explicacaoVazio(ascii) + (aceito ? " -> aceita" : " -> rejeitada");
            rastro.linha("entrada vazia: não há trechos; consulta-se apenas a exceção S0 -> "
                    + (ascii ? "eps" : "ε") + ": " + (aceito ? "existe" : "não existe"));
            return new ResultadoAnalise("CYK", aceito, aceito ? -1 : 0, troca(msg), null, estatisticas());
        }

        t = new Celula[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = i; j < n; j++) {
                t[i][j] = new Celula();
            }
        }

        // comprimento 1: regras A -> a
        int preenchidas = 0;
        for (int i = 0; i < n; i++) {
            for (int id : porTerminal.getOrDefault(cadeia.get(i).tipo(), new int[0])) {
                t[i][i].adicionar(regras.get(id).cabeca(), id, -1);
            }
            if (!t[i][i].conj.isEmpty()) {
                preenchidas++;
            }
        }
        registrarComprimento(rastro, 1, preenchidas);

        // comprimentos 2..n: combina trechos menores em cada ponto de divisao
        for (int len = 2; len <= n; len++) {
            preenchidas = 0;
            for (int i = 0; i + len - 1 < n; i++) {
                int j = i + len - 1;
                Celula alvo = t[i][j];
                for (int k = i; k < j; k++) {
                    combinacoes++;
                    BitSet esq = t[i][k].conj;
                    BitSet dir = t[k + 1][j].conj;
                    if (esq.isEmpty() || dir.isEmpty()) {
                        continue;
                    }
                    for (int b = esq.nextSetBit(0); b >= 0; b = esq.nextSetBit(b + 1)) {
                        for (int id : porEsquerda[b]) {
                            FormaNormalChomsky.Regra r = regras.get(id);
                            if (dir.get(r.direita())) {
                                alvo.adicionar(r.cabeca(), id, k);
                            }
                        }
                    }
                }
                if (!alvo.conj.isEmpty()) {
                    preenchidas++;
                }
            }
            registrarComprimento(rastro, len, preenchidas);
        }

        for (int i = 0; i < n; i++) {
            for (int j = i; j < n; j++) {
                if (!t[i][j].conj.isEmpty()) {
                    naoVazias++;
                }
            }
        }

        aceito = t[0][n - 1].conj.get(fnc.inicial());
        if (aceito) {
            String msg = "cadeia aceita: S0 ∈ T[0.." + (n - 1) + "] (célula do trecho completo, "
                    + n + " tokens)";
            NoSintatico arvore = montarArvore(fnc.inicial(), 0, n - 1).get(0).paraNoSintatico();
            return new ResultadoAnalise("CYK", true, -1, troca(msg), arvore, estatisticas());
        }
        StringBuilder msg = new StringBuilder("cadeia rejeitada: S0 ∉ T[0.." + (n - 1)
                + "] (célula do trecho completo). O CYK decide a pertinência da cadeia INTEIRA; "
                + "não aponta um token de erro como os métodos descendentes");
        int prefixo = maiorPrefixoAceito();
        if (prefixo >= 0) {
            msg.append(". Diagnóstico: os tokens 0..").append(prefixo)
                    .append(" já formam um programa completo (S0 ∈ T[0..").append(prefixo)
                    .append("]); sobram ").append(n - 1 - prefixo).append(" token(s) a partir de \"")
                    .append(CadeiaDeTokens.rotulo(cadeia.get(prefixo + 1))).append("\" (posição ")
                    .append(prefixo + 1).append(")");
        }
        return new ResultadoAnalise("CYK", false, n, troca(msg.toString()), null, estatisticas());
    }

    private Map<String, Object> estatisticas() {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("tokens", n);
        e.put("produções FNC", fnc.regras().size());
        e.put("não terminais FNC", fnc.numNaoTerminais());
        e.put("células não vazias", naoVazias);
        e.put("combinações testadas", combinacoes);
        return e;
    }

    private void registrarComprimento(Rastro rastro, int len, int preenchidas) {
        if (!rastro.ativo()) {
            return;
        }
        int trechos = n - len + 1;
        rastro.linha(String.format("comprimento %d: %d trecho%s, %d célula%s preenchida%s",
                len, trechos, trechos == 1 ? "" : "s", preenchidas,
                preenchidas == 1 ? "" : "s", preenchidas == 1 ? "" : "s"));
        if (n <= 30) {
            for (int i = 0; i + len - 1 < n; i++) {
                Celula c = t[i][i + len - 1];
                if (!c.conj.isEmpty()) {
                    rastro.linha(1, troca(String.format("%-9s %-34s ∋ %s", rotuloCelula(i, i + len - 1),
                            "\"" + trecho(i, i + len - 1, 32) + "\"", conjunto(c, 6))));
                }
            }
        }
    }

    /** Maior j tal que S0 em T[0][j] (o prefixo 0..j e um programa completo), ou -1. */
    public int maiorPrefixoAceito() {
        exigirTabela();
        for (int j = n - 1; j >= 0; j--) {
            if (t[0][j].conj.get(fnc.inicial())) {
                return j;
            }
        }
        return -1;
    }

    // =====================================================================
    //  Arvore de derivacao
    // =====================================================================

    /**
     * Arvore do nao-terminal {@code a} sobre os tokens i..j. Auxiliares da BIN
     * sao "achatados" (seus filhos sobem para o pai) e T_x vira a folha do token,
     * para a arvore lembrar a da gramatica de referencia.
     */
    private List<ArvoreDerivacao> montarArvore(int a, int i, int j) {
        Celula c = t[i][j];
        int p = c.busca(a);
        FormaNormalChomsky.Regra r = fnc.regras().get(c.dados[p + 1]);
        List<ArvoreDerivacao> filhos = new ArrayList<>();
        if (r.terminalUnico()) {
            Token tok = cadeia.get(i);
            ArvoreDerivacao folha = new ArvoreDerivacao(Simbolo.terminal(tok.tipo(), tok.lexemaVisivel()));
            folha.token(tok);
            filhos.add(folha);
        } else {
            int k = c.dados[p + 2];
            filhos.addAll(montarArvore(r.esquerda(), i, k));
            filhos.addAll(montarArvore(r.direita(), k + 1, j));
        }
        if (fnc.ehAuxiliar(a)) {
            return filhos;
        }
        // a raiz S0 recebe o nome do simbolo inicial original: S0 => programa foi encurtado pela UNIT
        String nome = a == fnc.inicial() ? fnc.inicialOriginal() : fnc.nome(a);
        ArvoreDerivacao no = new ArvoreDerivacao(Simbolo.naoTerminal(nome));
        no.filhos().addAll(filhos);
        return List.of(no);
    }

    // =====================================================================
    //  Exibicao
    // =====================================================================

    /**
     * Grade triangular: linha = tamanho do trecho, coluna = posicao inicial.
     * Cada celula mostra QUANTOS nao-terminais geram aquele trecho ("·" se
     * nenhum); {@code *} marca as celulas usadas pela derivacao encontrada.
     * A celula do trecho completo aparece destacada: {@code [S0]} se aceito.
     */
    public String tabelaTriangular() {
        exigirTabela();
        if (n == 0) {
            return troca("  (entrada vazia: não há tabela; " + fnc.explicacaoVazio(ascii) + ")\n");
        }
        String barra = ascii ? "|" : "│";
        String vazio = ascii ? "." : "·";
        Set<Long> usadas = aceito ? celulasUsadas() : Set.of();
        int dig = String.valueOf(n).length();
        int rotulo = dig + 3;                       // "LL │ "
        int w = Math.max(4, Math.min(9, (120 - rotulo) / n));

        StringBuilder sb = new StringBuilder();
        // cabecalho: posicoes e tokens
        sb.append(" ".repeat(dig)).append("   ");
        for (int i = 0; i < n; i++) {
            sb.append(centro(String.valueOf(i), w));
        }
        sb.append('\n');
        sb.append(String.format("%" + dig + "s", "L")).append(' ').append(barra).append(' ');
        for (int i = 0; i < n; i++) {
            String tok = CadeiaDeTokens.rotulo(cadeia.get(i));
            sb.append(centro(tok.length() < w ? tok : tok.substring(0, w - 1), w));
        }
        sb.append('\n');
        sb.append(ascii ? "-".repeat(dig + 1) + "+" + "-".repeat(n * w + 1)
                : "─".repeat(dig + 1) + "┼" + "─".repeat(n * w + 1)).append('\n');
        for (int len = 1; len <= n; len++) {
            sb.append(String.format("%" + dig + "d", len)).append(' ').append(barra).append(' ');
            for (int i = 0; i + len - 1 < n; i++) {
                int j = i + len - 1;
                Celula c = t[i][j];
                String s;
                if (len == n) {
                    s = aceito ? "[S0]" : "[" + (c.conj.isEmpty() ? vazio : String.valueOf(c.quantidade())) + "]";
                } else if (c.conj.isEmpty()) {
                    s = vazio;
                } else {
                    s = c.quantidade() + (usadas.contains(chave(i, j)) ? "*" : "");
                }
                sb.append(centro(s, w));
            }
            sb.append('\n');
        }
        sb.append('\n');
        sb.append("  L = tamanho do trecho (linha); coluna = posição do primeiro token; ")
                .append("célula (L, i) = T[i..i+L-1]\n");
        sb.append("  número = quantos não terminais geram o trecho; ").append(vazio)
                .append(" = nenhum; * = célula usada pela derivação encontrada\n");
        Celula raiz = t[0][n - 1];
        if (aceito) {
            sb.append("  [S0] = célula do trecho completo T[0..").append(n - 1).append("] contém S0 -> ACEITA (")
                    .append(raiz.quantidade()).append(" não terminal(is) nela)\n");
        } else {
            sb.append("  [").append(raiz.conj.isEmpty() ? vazio : String.valueOf(raiz.quantidade()))
                    .append("] = célula do trecho completo T[0..").append(n - 1)
                    .append("] NÃO contém S0 -> REJEITADA\n");
        }
        return troca(sb.toString());
    }

    /**
     * Celulas usadas pela derivacao encontrada, de cima para baixo: para cada
     * no interno, a celula, o nao-terminal e as duas celulas que o formaram.
     */
    public String celulasDaArvore() {
        exigirTabela();
        if (n == 0) {
            return troca("  (entrada vazia: não há células)\n");
        }
        if (!aceito) {
            return troca("  (cadeia rejeitada: S0 ∉ T[0.." + (n - 1) + "], não há derivação para mostrar)\n");
        }
        StringBuilder sb = new StringBuilder();
        Set<Integer> auxUsados = new LinkedHashSet<>();
        int[] folhas = {0};
        descrever(fnc.inicial(), 0, n - 1, 0, sb, auxUsados, folhas);
        sb.append("  + ").append(folhas[0]).append(" células de 1 token (regras A -> a), uma por token\n");
        if (!auxUsados.isEmpty()) {
            sb.append("\n  auxiliares da FNC usados acima (o que cada um representa na GLC de referência):\n");
            for (int a : auxUsados) {
                sb.append(String.format("    %-16s = %s%n", fnc.nome(a), fnc.significado(a)));
            }
        }
        return troca(sb.toString());
    }

    private void descrever(int a, int i, int j, int nivel, StringBuilder sb, Set<Integer> aux, int[] folhas) {
        Celula c = t[i][j];
        int p = c.busca(a);
        FormaNormalChomsky.Regra r = fnc.regras().get(c.dados[p + 1]);
        if (r.terminalUnico()) {
            folhas[0]++;
            return;
        }
        int k = c.dados[p + 2];
        int b = r.esquerda();
        int d = r.direita();
        if (fnc.tipo(b) == FormaNormalChomsky.Tipo.BINARIO) {
            aux.add(b);
        }
        if (fnc.tipo(d) == FormaNormalChomsky.Tipo.BINARIO) {
            aux.add(d);
        }
        String recuo = "  " + "  ".repeat(Math.min(nivel, 12));
        sb.append(recuo).append(String.format("%-9s %s ∋ %s  = %s %s + %s %s%s%n",
                rotuloCelula(i, j), "\"" + trecho(i, j, 40) + "\"", fnc.nome(a),
                fnc.nome(b), "[" + i + ".." + k + "]", fnc.nome(d), "[" + (k + 1) + ".." + j + "]",
                outrosOriginais(c, a)));
        descrever(b, i, k, nivel + 1, sb, aux, folhas);
        descrever(d, k + 1, j, nivel + 1, sb, aux, folhas);
    }

    /**
     * Explica a celula T[i..j]: todos os nao-terminais que ela contem e, para
     * cada um, a regra e o ponto de divisao que o colocaram ali.
     */
    public String explicarCelula(int i, int j) {
        exigirTabela();
        if (i < 0 || j >= n || i > j) {
            throw new IllegalArgumentException("célula inexistente: T[" + i + ".." + j + "] (n = " + n + ")");
        }
        Celula c = t[i][j];
        StringBuilder sb = new StringBuilder();
        sb.append("  ").append(rotuloCelula(i, j)).append(" = trecho \"").append(trecho(i, j, 80))
                .append("\" (").append(j - i + 1).append(" token").append(i == j ? "" : "s").append(")\n");
        if (c.conj.isEmpty()) {
            sb.append("  célula vazia: nenhum não terminal gera este trecho");
            if (i < j) {
                sb.append(" (nenhuma das ").append(j - i).append(" divisões combina com uma regra A -> B C)");
            }
            sb.append('\n');
            return troca(sb.toString());
        }
        sb.append("  contém ").append(c.quantidade()).append(" não terminal(is): ")
                .append(conjunto(c, Integer.MAX_VALUE)).append('\n');
        for (int p = 0; p < c.tam; p += 3) {
            int a = c.dados[p];
            FormaNormalChomsky.Regra r = fnc.regras().get(c.dados[p + 1]);
            sb.append("    ").append(String.format("%-16s", fnc.nome(a)));
            if (r.terminalUnico()) {
                sb.append(" por ").append(fnc.texto(r, ascii)).append("  (o token \"")
                        .append(CadeiaDeTokens.rotulo(cadeia.get(i))).append("\")\n");
            } else {
                int k = c.dados[p + 2];
                sb.append(" por ").append(fnc.texto(r, ascii)).append(", divisão k = ").append(k).append(": ")
                        .append(fnc.nome(r.esquerda())).append(" ∈ ").append(rotuloCelula(i, k))
                        .append(" \"").append(trecho(i, k, 30)).append("\" e ")
                        .append(fnc.nome(r.direita())).append(" ∈ ").append(rotuloCelula(k + 1, j))
                        .append(" \"").append(trecho(k + 1, j, 30)).append("\"\n");
            }
        }
        return troca(sb.toString());
    }

    /** Explica a combinacao da celula do trecho completo: {@code S0 -> X Y}, k e os dois trechos. */
    public String explicarRaiz() {
        exigirTabela();
        if (n == 0) {
            return troca("  entrada vazia: não há célula do trecho completo; " + fnc.explicacaoVazio(ascii) + "\n");
        }
        Celula c = t[0][n - 1];
        StringBuilder sb = new StringBuilder();
        String raiz = rotuloCelula(0, n - 1);
        if (aceito) {
            int p = c.busca(fnc.inicial());
            FormaNormalChomsky.Regra r = fnc.regras().get(c.dados[p + 1]);
            int k = c.dados[p + 2];
            int b = r.esquerda();
            int d = r.direita();
            sb.append("  ").append(raiz).append(" (os ").append(n).append(" tokens) contém S0. Combinação que o colocou lá:\n");
            sb.append("    regra ").append(fnc.texto(r, ascii)).append(", ponto de divisão k = ").append(k).append('\n');
            sb.append("    ").append(String.format("%-16s", fnc.nome(b))).append(" ∈ ")
                    .append(rotuloCelula(0, k)).append("  \"").append(trecho(0, k, 70)).append("\"\n");
            sb.append("    ").append(String.format("%-16s", fnc.nome(d))).append(" ∈ ")
                    .append(rotuloCelula(k + 1, n - 1)).append("  \"").append(trecho(k + 1, n - 1, 70)).append("\"\n");
            sb.append("    como ").append(fnc.nome(b)).append(" gera o 1º trecho e ").append(fnc.nome(d))
                    .append(" gera o 2º, S0 gera a concatenação: a cadeia inteira -> ACEITA\n");
            for (int x : new int[] {b, d}) {
                if (fnc.ehAuxiliar(x)) {
                    sb.append("    (").append(fnc.nome(x)).append(" é auxiliar da FNC: ")
                            .append(fnc.nome(x)).append(" = ").append(fnc.significado(x)).append(")\n");
                }
            }
            sb.append("    (S0 tem as mesmas regras de ").append(fnc.inicialOriginal())
                    .append(": a etapa UNIT copiou para S0 as regras de ").append(fnc.inicialOriginal()).append(")\n");
        } else {
            sb.append("  ").append(raiz).append(" (os ").append(n).append(" tokens) NÃO contém S0 -> REJEITADA\n");
            sb.append("    conteúdo da célula: ").append(c.conj.isEmpty() ? "vazia" : conjunto(c, 10)).append('\n');
            sb.append("    nenhuma das ").append(n - 1).append(" divisões k = 0..").append(n - 2)
                    .append(" tem X ∈ T[0..k] e Y ∈ T[k+1..").append(n - 1).append("] com uma regra S0 -> X Y\n");
            int pre = maiorPrefixoAceito();
            if (pre >= 0) {
                sb.append("    diagnóstico: S0 ∈ ").append(rotuloCelula(0, pre)).append(": o prefixo \"")
                        .append(trecho(0, Math.min(pre, n - 1), 50)).append("\" já é um programa completo;\n")
                        .append("    sobra(m) \"").append(trecho(pre + 1, n - 1, 50)).append("\" (")
                        .append(n - 1 - pre).append(" token(s) a partir da posição ").append(pre + 1).append(")\n");
            } else {
                sb.append("    nenhum prefixo da entrada é um programa completo (S0 não aparece em nenhuma célula T[0..j])\n");
            }
        }
        return troca(sb.toString());
    }

    /** Todas as celulas nao vazias com seus nao-terminais, por comprimento (no maximo {@code max} linhas). */
    public String listarCelulas(int max) {
        exigirTabela();
        StringBuilder sb = new StringBuilder();
        int linhas = 0;
        int total = 0;
        for (int len = 1; len <= n; len++) {
            for (int i = 0; i + len - 1 < n; i++) {
                Celula c = t[i][i + len - 1];
                if (c.conj.isEmpty()) {
                    continue;
                }
                total++;
                if (linhas < max) {
                    sb.append(String.format("  %-9s %-34s ∋ %s%n", rotuloCelula(i, i + len - 1),
                            "\"" + trecho(i, i + len - 1, 32) + "\"", conjunto(c, 8)));
                    linhas++;
                }
            }
        }
        if (total > linhas) {
            sb.append("  ... (+").append(total - linhas).append(" células não vazias)\n");
        }
        return troca(sb.toString());
    }

    /** {@code true} se a ultima cadeia analisada foi aceita. */
    public boolean aceito() {
        exigirTabela();
        return aceito;
    }

    /** Nomes dos nao-terminais de T[i..j] (para testes e para a CLI). */
    public List<String> naoTerminaisDe(int i, int j) {
        exigirTabela();
        List<String> l = new ArrayList<>();
        Celula c = t[i][j];
        for (int b = c.conj.nextSetBit(0); b >= 0; b = c.conj.nextSetBit(b + 1)) {
            l.add(fnc.nome(b));
        }
        return l;
    }

    /**
     * Como um nao-terminal entrou numa celula: a regra usada e, se for
     * {@code A -> B C}, o ponto de divisao {@code k} e os nomes de B e C
     * (B em T[i..k], C em T[k+1..j]). Para {@code A -> a}, {@code k = -1}.
     */
    public record EntradaCelula(String naoTerminal, String regra, int k, String esquerda,
                                String direita, String significado) {
    }

    /** Os nao-terminais de T[i..j], cada um com a combinacao que o colocou la (para visualizacao). */
    public List<EntradaCelula> entradas(int i, int j) {
        exigirTabela();
        List<EntradaCelula> l = new ArrayList<>();
        Celula c = t[i][j];
        for (int p = 0; p < c.tam; p += 3) {
            int a = c.dados[p];
            FormaNormalChomsky.Regra r = fnc.regras().get(c.dados[p + 1]);
            if (r.binaria()) {
                String b = fnc.nome(r.esquerda());
                String d = fnc.nome(r.direita());
                l.add(new EntradaCelula(fnc.nome(a), fnc.nome(a) + " -> " + b + " " + d,
                        c.dados[p + 2], b, d, fnc.significado(a)));
            } else {
                String lexema = CadeiaDeTokens.rotulo(cadeia.get(i));
                l.add(new EntradaCelula(fnc.nome(a), fnc.nome(a) + " -> \"" + lexema + "\"",
                        -1, null, null, fnc.significado(a)));
            }
        }
        return l;
    }

    /** {@code true} se T[i..j] faz parte da derivacao encontrada (so quando a cadeia foi aceita). */
    public boolean usadaNaDerivacao(int i, int j) {
        exigirTabela();
        return aceito && n > 0 && celulasUsadas().contains(chave(i, j));
    }

    // ---- auxiliares de exibicao ----

    /**
     * Outros nao-terminais da GLC de referencia na mesma celula (ex.: a celula
     * de {@code comandos} tambem tem {@code condicional}, porque a UNIT copiou
     * as regras de condicional para comando e comandos).
     */
    private String outrosOriginais(Celula c, int exceto) {
        List<String> l = new ArrayList<>();
        int total = 0;
        for (int p = 0; p < c.tam; p += 3) {
            int x = c.dados[p];
            if (x != exceto && fnc.tipo(x) == FormaNormalChomsky.Tipo.ORIGINAL) {
                total++;
                if (l.size() < 3) {
                    l.add(fnc.nome(x));
                }
            }
        }
        if (l.isEmpty()) {
            return "";
        }
        return "   (também: " + String.join(", ", l) + (total > l.size() ? ", ..." : "") + ")";
    }

    private Set<Long> celulasUsadas() {
        Set<Long> s = new java.util.HashSet<>();
        marcar(fnc.inicial(), 0, n - 1, s);
        return s;
    }

    private void marcar(int a, int i, int j, Set<Long> s) {
        s.add(chave(i, j));
        Celula c = t[i][j];
        int p = c.busca(a);
        FormaNormalChomsky.Regra r = fnc.regras().get(c.dados[p + 1]);
        if (r.binaria()) {
            int k = c.dados[p + 2];
            marcar(r.esquerda(), i, k, s);
            marcar(r.direita(), k + 1, j, s);
        }
    }

    private static long chave(int i, int j) {
        return ((long) i << 32) | j;
    }

    private static String rotuloCelula(int i, int j) {
        return "T[" + i + ".." + j + "]";
    }

    /** Texto dos tokens i..j separados por espaco, cortado em {@code max} caracteres. */
    private String trecho(int i, int j, int max) {
        StringBuilder sb = new StringBuilder();
        for (int x = i; x <= j; x++) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(CadeiaDeTokens.rotulo(cadeia.get(x)));
        }
        return corta(sb.toString(), max);
    }

    private String conjunto(Celula c, int max) {
        StringBuilder sb = new StringBuilder("{");
        int q = 0;
        for (int p = 0; p < c.tam; p += 3) {
            if (q == max) {
                sb.append(", ... +").append(c.quantidade() - max);
                break;
            }
            if (q > 0) {
                sb.append(", ");
            }
            sb.append(fnc.nome(c.dados[p]));
            q++;
        }
        return sb.append('}').toString();
    }

    private static String corta(String s, int max) {
        return s.length() <= max ? s : s.substring(0, Math.max(1, max - 1)) + "…";
    }

    private static String centro(String s, int w) {
        int esq = (w - s.length()) / 2;
        int dir = w - s.length() - esq;
        return " ".repeat(Math.max(0, esq)) + s + " ".repeat(Math.max(0, dir));
    }

    private String troca(String s) {
        return FormaNormalChomsky.troca(s, ascii);
    }

    private void exigirTabela() {
        if (n < 0) {
            throw new IllegalStateException("chame analisar(...) antes de pedir a tabela");
        }
    }
}

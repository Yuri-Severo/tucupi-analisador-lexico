package br.edu.cesupa.tucupi.cyk;

import br.edu.cesupa.tucupi.TokenType;
import br.edu.cesupa.tucupi.gramatica.Gramatica;
import br.edu.cesupa.tucupi.gramatica.Producao;
import br.edu.cesupa.tucupi.gramatica.Simbolo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Conversao AUTOMATICA de uma gramatica livre de contexto para a
 * <b>Forma Normal de Chomsky</b> (FNC), usada pelo {@link AnalisadorCYK}.
 *
 * <p>Uma gramatica esta em FNC quando toda producao tem uma das formas</p>
 * <pre>
 *   A  -> B C     (dois nao-terminais; B e C diferentes de S0)
 *   A  -> a       (um terminal)
 *   S0 -> eps     (so se a linguagem contem a cadeia vazia)
 * </pre>
 *
 * <p>Etapas, na ordem classica (cada uma e registrada em {@link #etapas()}):</p>
 * <ol>
 *   <li><b>START</b>: novo simbolo inicial {@code S0 -> programa}. Assim S0
 *       nunca aparece no lado direito de nenhuma regra.</li>
 *   <li><b>TERM</b>: todo terminal {@code a} dentro de um corpo com 2+ simbolos
 *       e trocado por um nao-terminal novo {@code T_a -> a}
 *       (ex.: {@code T_se}, {@code T_abre_par}, {@code T_ponto_virgula}).</li>
 *   <li><b>BIN</b>: corpos com 3+ simbolos sao quebrados da esquerda para a
 *       direita: {@code A -> X1 X2 X3 X4} vira {@code A_1 -> X1 X2},
 *       {@code A_2 -> A_1 X3}, {@code A -> A_2 X4}. Prefixos iguais da mesma
 *       cabeca reaproveitam o mesmo auxiliar (as tres regras de
 *       {@code condicional} compartilham {@code se ( expressao ) bloco}).</li>
 *   <li><b>DEL</b>: calcula os anulaveis e, para cada regra {@code A -> B C},
 *       acrescenta as versoes sem o filho anulavel; depois apaga as regras
 *       {@code A -> eps}. So {@code S0 -> eps} poderia sobrar, e apenas se o
 *       simbolo inicial original fosse anulavel.</li>
 *   <li><b>UNIT</b>: elimina {@code A -> B} pelo fecho unitario: A recebe as
 *       regras nao unitarias de todo B alcancavel por cadeias de regras
 *       unitarias.</li>
 *   <li><b>INUTEIS</b>: remove nao-terminais que nao geram cadeia de terminais
 *       e depois os inalcancaveis a partir de S0.</li>
 * </ol>
 *
 * <p><b>Por que a FNC gera a mesma linguagem da gramatica de referencia.</b>
 * START so acrescenta {@code S0 -> programa}; TERM troca {@code a} por
 * {@code T_a}, que deriva exatamente {@code a}; BIN troca uma regra longa por
 * uma cadeia de regras cujos auxiliares so aparecem ali, logo derivam
 * exatamente o mesmo corpo; DEL preserva toda cadeia nao vazia (cada vez que
 * um filho anulavel derivaria eps, existe a regra que o omite) e perde no
 * maximo eps; UNIT apenas encurta derivacoes {@code A =>* B => alfa} para
 * {@code A => alfa}; simbolos inuteis nao participam de nenhuma derivacao de
 * cadeia terminal. Portanto L(FNC) = L(G) - {eps}, e como {@code programa}
 * nao e anulavel (toda cadeia da Tucupi comeca com o token
 * {@code "programa"}), eps nao pertence a L(G) e L(FNC) = L(G).</p>
 *
 * <p>Os nao-terminais sao numerados (0 = S0) para que o CYK guarde cada
 * celula como um {@link java.util.BitSet}.</p>
 *
 * <p>Fonte conceitual: Hopcroft, Motwani e Ullman, <i>Introducao a Teoria de
 * Automatos, Linguagens e Computacao</i>, secoes 7.1 (simplificacao e forma
 * normal de Chomsky) e 7.4.4 (algoritmo CYK); Sipser, <i>Introducao a Teoria
 * da Computacao</i>, secao 2.1 (Teorema 2.9). Implementacao autoral.</p>
 */
public final class FormaNormalChomsky {

    /** Nome do novo simbolo inicial. */
    public static final String S0 = "S0";

    /** Papel de cada nao-terminal da FNC (para nomes e para montar a arvore). */
    public enum Tipo {
        /** S0, criado na etapa START. */
        INICIAL,
        /** Nao-terminal da gramatica de referencia. */
        ORIGINAL,
        /** {@code T_a -> a}, criado na etapa TERM. */
        TERMINAL,
        /** Prefixo de um corpo longo, criado na etapa BIN. */
        BINARIO
    }

    /**
     * Uma regra da FNC.
     *
     * @param id       numero da regra (ordem de impressao)
     * @param cabeca   indice do nao-terminal do lado esquerdo
     * @param esquerda indice de B em {@code A -> B C} (-1 nas outras formas)
     * @param direita  indice de C em {@code A -> B C} (-1 nas outras formas)
     * @param terminal terminal de {@code A -> a} ({@code null} nas outras formas)
     */
    public record Regra(int id, int cabeca, int esquerda, int direita, TokenType terminal) {
        public boolean binaria() {
            return esquerda >= 0;
        }

        public boolean terminalUnico() {
            return terminal != null;
        }

        public boolean vazia() {
            return esquerda < 0 && terminal == null;
        }
    }

    /**
     * Situacao da gramatica depois de uma etapa.
     *
     * @param nome         START, TERM, BIN, DEL, UNIT, INUTEIS
     * @param descricao    o que a etapa faz, em uma linha
     * @param producoes    numero de producoes depois da etapa
     * @param naoTerminais numero de nao-terminais depois da etapa
     * @param detalhes     observacoes (anulaveis, regras criadas/removidas...)
     */
    public record Etapa(String nome, String descricao, int producoes, int naoTerminais,
                        List<String> detalhes) {
    }

    /** Regra intermediaria usada durante a conversao (nomes em texto). */
    private record R(String cabeca, List<Simbolo> corpo) {
    }

    // ---- resultado ----
    private final List<String> nomes = new ArrayList<>();
    private final List<Tipo> tipos = new ArrayList<>();
    private final Map<String, Integer> indice = new HashMap<>();
    private final Map<String, String> significado = new HashMap<>();
    private final List<Regra> regras = new ArrayList<>();
    private final List<Etapa> etapas = new ArrayList<>();
    private final Map<TokenType, String> rotulos = new EnumMap<>(TokenType.class);
    private final String inicialOriginal;
    private final int producoesOriginais;
    private final int naoTerminaisOriginais;
    private final Set<String> anulaveisOriginais;
    private boolean geraVazia;

    // ---- estado da conversao ----
    private final Map<String, Tipo> tipoPorNome = new HashMap<>();
    private final Set<String> usados = new HashSet<>();

    private FormaNormalChomsky(Gramatica g) {
        this.inicialOriginal = g.inicial().nome();
        this.producoesOriginais = g.producoes().size();
        this.naoTerminaisOriginais = g.naoTerminais().size();
        for (Simbolo t : g.terminais()) {
            rotulos.put(t.tipo(), t.nome());
        }
        usados.addAll(g.naoTerminais());
        for (String nt : g.naoTerminais()) {
            tipoPorNome.put(nt, Tipo.ORIGINAL);
        }
        List<R> p = new ArrayList<>();
        for (Producao pr : g.producoes()) {
            p.add(new R(pr.cabeca().nome(), pr.corpo()));
        }
        this.anulaveisOriginais = anulaveis(p);
        converter(p);
    }

    /** Converte {@code g} para a FNC, registrando cada etapa. */
    public static FormaNormalChomsky converter(Gramatica g) {
        return new FormaNormalChomsky(g);
    }

    // =====================================================================
    //  Etapas
    // =====================================================================

    private void converter(List<R> p) {
        // START
        String s0 = novoNome(S0);
        tipoPorNome.put(s0, Tipo.INICIAL);
        List<R> atual = new ArrayList<>();
        atual.add(new R(s0, List.of(Simbolo.naoTerminal(inicialOriginal))));
        atual.addAll(p);
        registrar("START", "novo símbolo inicial " + s0 + " -> " + inicialOriginal
                + " (" + s0 + " nunca aparece à direita)", atual, List.of());

        atual = etapaTerm(atual);
        atual = etapaBin(atual);
        atual = etapaDel(atual, s0);
        atual = etapaUnit(atual);
        atual = etapaInuteis(atual, s0);
        indexar(atual, s0);
    }

    /** TERM: terminais em corpos com 2+ simbolos viram T_x. */
    private List<R> etapaTerm(List<R> p) {
        Map<TokenType, String> criados = new LinkedHashMap<>();
        List<R> novas = new ArrayList<>();
        for (R r : p) {
            if (r.corpo().size() < 2) {
                novas.add(r);
                continue;
            }
            List<Simbolo> corpo = new ArrayList<>();
            for (Simbolo s : r.corpo()) {
                if (s.ehTerminal()) {
                    String nome = criados.computeIfAbsent(s.tipo(), t -> {
                        String n = novoNome("T_" + nomeLegivel(t));
                        tipoPorNome.put(n, Tipo.TERMINAL);
                        significado.put(n, rotulo(t));
                        return n;
                    });
                    corpo.add(Simbolo.naoTerminal(nome));
                } else {
                    corpo.add(s);
                }
            }
            novas.add(new R(r.cabeca(), corpo));
        }
        for (Map.Entry<TokenType, String> e : criados.entrySet()) {
            novas.add(new R(e.getValue(), List.of(Simbolo.terminal(e.getKey(), rotulo(e.getKey())))));
        }
        registrar("TERM", "terminal dentro de corpo com 2+ símbolos vira T_x -> x",
                novas, List.of(criados.size() + " não terminais T_x criados: "
                        + String.join(", ", criados.values())));
        return novas;
    }

    /** BIN: corpos com 3+ simbolos viram cadeias de regras binarias (prefixos a esquerda). */
    private List<R> etapaBin(List<R> p) {
        Map<String, Map<List<Simbolo>, String>> prefixos = new HashMap<>();
        Map<String, Integer> contador = new HashMap<>();
        Set<R> novas = new LinkedHashSet<>();
        List<R> auxiliares = new ArrayList<>();
        for (R r : p) {
            List<Simbolo> c = r.corpo();
            if (c.size() <= 2) {
                novas.add(r);
                continue;
            }
            // prefixo de 2 simbolos, depois de 3, ... ate n-1
            Simbolo anterior = null;
            for (int tam = 2; tam < c.size(); tam++) {
                List<Simbolo> prefixo = List.copyOf(c.subList(0, tam));
                Map<List<Simbolo>, String> daCabeca = prefixos.computeIfAbsent(r.cabeca(), k -> new HashMap<>());
                String nome = daCabeca.get(prefixo);
                if (nome == null) {
                    int num = contador.merge(r.cabeca(), 1, Integer::sum);
                    nome = novoNome(r.cabeca() + "_" + num);
                    tipoPorNome.put(nome, Tipo.BINARIO);
                    significado.put(nome, textoOriginal(prefixo));
                    daCabeca.put(prefixo, nome);
                    List<Simbolo> corpo = tam == 2 ? prefixo : List.of(anterior, c.get(tam - 1));
                    auxiliares.add(new R(nome, corpo));
                }
                anterior = Simbolo.naoTerminal(nome);
            }
            novas.add(new R(r.cabeca(), List.of(anterior, c.get(c.size() - 1))));
        }
        novas.addAll(auxiliares);
        List<R> lista = new ArrayList<>(novas);
        registrar("BIN", "corpos com 3+ símbolos quebrados em regras A -> B C (auxiliares A_1, A_2, ...)",
                lista, List.of(auxiliares.size() + " auxiliares criados (prefixos iguais reaproveitados)"));
        return lista;
    }

    /** DEL: elimina as regras A -> eps a partir dos anulaveis. */
    private List<R> etapaDel(List<R> p, String s0) {
        Set<String> anul = anulaveis(p);
        Set<R> novas = new LinkedHashSet<>();
        int removidas = 0;
        for (R r : p) {
            List<Simbolo> c = r.corpo();
            if (c.isEmpty()) {
                removidas++;
                continue;
            }
            novas.add(r);
            if (c.size() == 2) {
                if (anulavel(c.get(0), anul)) {
                    novas.add(new R(r.cabeca(), List.of(c.get(1))));
                }
                if (anulavel(c.get(1), anul)) {
                    novas.add(new R(r.cabeca(), List.of(c.get(0))));
                }
            }
        }
        List<String> det = new ArrayList<>();
        Set<String> origAnul = new LinkedHashSet<>(anulaveisOriginais);
        det.add("anuláveis da gramática de referência: "
                + (origAnul.isEmpty() ? "(nenhum)" : String.join(", ", origAnul)));
        det.add(removidas + " regras A -> ε removidas; para cada A -> B C com filho anulável "
                + "foi acrescentada a versão sem esse filho");
        if (anul.contains(s0)) {
            geraVazia = true;
            novas.add(new R(s0, List.of()));
            det.add(inicialOriginal + " é anulável: acrescentada a exceção " + s0 + " -> ε");
        } else {
            geraVazia = false;
            det.add(inicialOriginal + " NÃO é anulável (toda derivação de " + inicialOriginal
                    + " produz ao menos um terminal" + (ehTucupi() ? "; na Tucupi, o token \"programa\"" : "")
                    + "), logo ε ∉ L(G) e não há " + s0 + " -> ε");
        }
        List<R> lista = new ArrayList<>(novas);
        registrar("DEL", "eliminação das produções vazias (A -> ε)", lista, det);
        return lista;
    }

    /** UNIT: elimina A -> B usando o fecho unitario de cada nao-terminal. */
    private List<R> etapaUnit(List<R> p) {
        Map<String, List<R>> porCabeca = new LinkedHashMap<>();
        Map<String, Set<String>> unitarias = new HashMap<>();
        int numUnit = 0;
        for (R r : p) {
            porCabeca.computeIfAbsent(r.cabeca(), k -> new ArrayList<>());
            if (ehUnitaria(r)) {
                numUnit++;
                unitarias.computeIfAbsent(r.cabeca(), k -> new LinkedHashSet<>()).add(r.corpo().get(0).nome());
            } else {
                porCabeca.get(r.cabeca()).add(r);
            }
        }
        Set<R> novas = new LinkedHashSet<>();
        for (String a : porCabeca.keySet()) {
            // fecho unitario de A (busca em largura)
            Set<String> fecho = new LinkedHashSet<>();
            Deque<String> fila = new ArrayDeque<>();
            fecho.add(a);
            fila.add(a);
            while (!fila.isEmpty()) {
                for (String b : unitarias.getOrDefault(fila.poll(), Set.of())) {
                    if (fecho.add(b)) {
                        fila.add(b);
                    }
                }
            }
            for (String b : fecho) {
                for (R r : porCabeca.getOrDefault(b, List.of())) {
                    novas.add(new R(a, r.corpo()));
                }
            }
        }
        List<R> lista = new ArrayList<>(novas);
        registrar("UNIT", "eliminação das produções unitárias (A -> B) pelo fecho unitário",
                lista, List.of(numUnit + " regras unitárias removidas; cada A recebeu as regras "
                        + "não unitárias dos B alcançáveis por A =>* B"));
        return lista;
    }

    /** INUTEIS: remove nao geradores e depois inalcancaveis a partir de S0. */
    private List<R> etapaInuteis(List<R> p, String s0) {
        int ntAntes = contarNaoTerminais(p);
        // geradores
        Set<String> geradores = new HashSet<>();
        boolean mudou = true;
        while (mudou) {
            mudou = false;
            for (R r : p) {
                if (!geradores.contains(r.cabeca())
                        && r.corpo().stream().allMatch(s -> s.ehTerminal() || geradores.contains(s.nome()))) {
                    geradores.add(r.cabeca());
                    mudou = true;
                }
            }
        }
        List<R> q = new ArrayList<>();
        for (R r : p) {
            if (geradores.contains(r.cabeca())
                    && r.corpo().stream().allMatch(s -> s.ehTerminal() || geradores.contains(s.nome()))) {
                q.add(r);
            }
        }
        // alcancaveis
        Map<String, List<R>> porCabeca = new HashMap<>();
        for (R r : q) {
            porCabeca.computeIfAbsent(r.cabeca(), k -> new ArrayList<>()).add(r);
        }
        Set<String> alcancaveis = new LinkedHashSet<>();
        Deque<String> fila = new ArrayDeque<>();
        if (geradores.contains(s0)) {
            alcancaveis.add(s0);
            fila.add(s0);
        }
        while (!fila.isEmpty()) {
            for (R r : porCabeca.getOrDefault(fila.poll(), List.of())) {
                for (Simbolo s : r.corpo()) {
                    if (!s.ehTerminal() && alcancaveis.add(s.nome())) {
                        fila.add(s.nome());
                    }
                }
            }
        }
        List<R> lista = new ArrayList<>();
        Set<String> removidos = new LinkedHashSet<>();
        for (R r : q) {
            if (alcancaveis.contains(r.cabeca())) {
                lista.add(r);
            }
        }
        for (R r : p) {
            if (!alcancaveis.contains(r.cabeca())) {
                removidos.add(r.cabeca());
            }
        }
        List<String> det = new ArrayList<>();
        det.add((ntAntes - contarNaoTerminais(lista)) + " não terminais removidos"
                + (removidos.isEmpty() ? "" : ": " + resumir(removidos, 12)));
        if (removidos.contains(inicialOriginal)) {
            det.add(inicialOriginal + " ficou inalcançável: depois de UNIT, " + s0
                    + " herdou todas as regras de " + inicialOriginal + " (" + s0 + " faz o papel dele)");
        }
        registrar("INUTEIS", "remoção dos símbolos inúteis (não geradores e inalcançáveis)", lista, det);
        return lista;
    }

    // =====================================================================
    //  Auxiliares da conversao
    // =====================================================================

    private static Set<String> anulaveis(List<R> p) {
        Set<String> anul = new LinkedHashSet<>();
        boolean mudou = true;
        while (mudou) {
            mudou = false;
            for (R r : p) {
                if (!anul.contains(r.cabeca()) && r.corpo().stream().allMatch(s -> anulavel(s, anul))) {
                    anul.add(r.cabeca());
                    mudou = true;
                }
            }
        }
        return anul;
    }

    private static boolean anulavel(Simbolo s, Set<String> anul) {
        return !s.ehTerminal() && anul.contains(s.nome());
    }

    private static boolean ehUnitaria(R r) {
        return r.corpo().size() == 1 && !r.corpo().get(0).ehTerminal();
    }

    private static int contarNaoTerminais(List<R> p) {
        Set<String> nts = new HashSet<>();
        for (R r : p) {
            nts.add(r.cabeca());
            for (Simbolo s : r.corpo()) {
                if (!s.ehTerminal()) {
                    nts.add(s.nome());
                }
            }
        }
        return nts.size();
    }

    private void registrar(String nome, String descricao, List<R> p, List<String> detalhes) {
        etapas.add(new Etapa(nome, descricao, p.size(), contarNaoTerminais(p), List.copyOf(detalhes)));
    }

    /** Nome unico: acrescenta ' se ja existir. */
    private String novoNome(String base) {
        String n = base;
        while (usados.contains(n)) {
            n = n + "'";
        }
        usados.add(n);
        return n;
    }

    /** PR_SE -> se, DEL_ABRE_PAR -> abre_par, OP_MAIS -> mais, LIT_INTEIRO -> lit_inteiro. */
    private static String nomeLegivel(TokenType t) {
        String n = t.name();
        for (String pre : new String[] {"PR_", "DEL_", "OP_"}) {
            if (n.startsWith(pre)) {
                n = n.substring(pre.length());
                break;
            }
        }
        return n.toLowerCase(Locale.ROOT);
    }

    private String rotulo(TokenType t) {
        return rotulos.getOrDefault(t, t.name());
    }

    /** Texto de um prefixo com os T_x desfeitos (ex.: "se" "(" expressao ")" bloco). */
    private String textoOriginal(List<Simbolo> prefixo) {
        List<String> partes = new ArrayList<>();
        for (Simbolo s : prefixo) {
            if (s.ehTerminal()) {
                partes.add(s.nome());
            } else if (tipoPorNome.get(s.nome()) == Tipo.TERMINAL) {
                partes.add(significado.get(s.nome()));
            } else if (tipoPorNome.get(s.nome()) == Tipo.BINARIO) {
                partes.add(significado.get(s.nome()));
            } else {
                partes.add(s.nome());
            }
        }
        return String.join(" ", partes);
    }

    private static String resumir(Set<String> nomes, int max) {
        List<String> l = new ArrayList<>(nomes);
        if (l.size() <= max) {
            return String.join(", ", l);
        }
        return String.join(", ", l.subList(0, max)) + ", ... (+" + (l.size() - max) + ")";
    }

    /** Numera os nao-terminais (S0 = 0, depois na ordem de aparicao) e cria as {@link Regra}s. */
    private void indexar(List<R> p, String s0) {
        indice(s0);
        for (R r : p) {
            indice(r.cabeca());
        }
        for (R r : p) {
            for (Simbolo s : r.corpo()) {
                if (!s.ehTerminal()) {
                    indice(s.nome());
                }
            }
        }
        // ordem de impressao: S0 primeiro, depois agrupado por cabeca
        List<R> ordenadas = new ArrayList<>(p);
        ordenadas.sort((a, b) -> Integer.compare(indice.get(a.cabeca()), indice.get(b.cabeca())));
        for (R r : ordenadas) {
            int a = indice.get(r.cabeca());
            List<Simbolo> c = r.corpo();
            Regra regra;
            if (c.isEmpty()) {
                regra = new Regra(regras.size(), a, -1, -1, null);
            } else if (c.size() == 1 && c.get(0).ehTerminal()) {
                regra = new Regra(regras.size(), a, -1, -1, c.get(0).tipo());
            } else if (c.size() == 2 && !c.get(0).ehTerminal() && !c.get(1).ehTerminal()) {
                regra = new Regra(regras.size(), a, indice.get(c.get(0).nome()), indice.get(c.get(1).nome()), null);
            } else {
                throw new IllegalStateException("regra fora da FNC após a conversão: " + r);
            }
            regras.add(regra);
        }
        List<String> erros = verificar();
        if (!erros.isEmpty()) {
            throw new IllegalStateException("conversão para FNC falhou: " + erros);
        }
    }

    private int indice(String nome) {
        Integer i = indice.get(nome);
        if (i == null) {
            i = nomes.size();
            nomes.add(nome);
            tipos.add(tipoPorNome.getOrDefault(nome, Tipo.ORIGINAL));
            indice.put(nome, i);
        }
        return i;
    }

    // =====================================================================
    //  Consulta
    // =====================================================================

    /** Indice do simbolo inicial S0 (sempre 0). */
    public int inicial() {
        return 0;
    }

    /** Simbolo inicial da gramatica de referencia (ex.: {@code programa}). */
    public String inicialOriginal() {
        return inicialOriginal;
    }

    public int numNaoTerminais() {
        return nomes.size();
    }

    public String nome(int naoTerminal) {
        return nomes.get(naoTerminal);
    }

    /** Indice de um nao-terminal pelo nome, ou -1 se nao existe na FNC. */
    public int indiceDe(String nome) {
        return indice.getOrDefault(nome, -1);
    }

    public Tipo tipo(int naoTerminal) {
        return tipos.get(naoTerminal);
    }

    /** {@code true} para os nao-terminais criados pela conversao (T_x e A_k). */
    public boolean ehAuxiliar(int naoTerminal) {
        Tipo t = tipos.get(naoTerminal);
        return t == Tipo.TERMINAL || t == Tipo.BINARIO;
    }

    /**
     * O que um auxiliar representa na gramatica de referencia
     * (ex.: {@code condicional_4} = {@code "se" "(" expressao ")" bloco}); vazio se nao for auxiliar.
     */
    public String significado(int naoTerminal) {
        return significado.getOrDefault(nomes.get(naoTerminal), "");
    }

    public List<Regra> regras() {
        return Collections.unmodifiableList(regras);
    }

    public List<Etapa> etapas() {
        return Collections.unmodifiableList(etapas);
    }

    /** {@code true} se existe a excecao {@code S0 -> eps}. */
    public boolean geraVazia() {
        return geraVazia;
    }

    /** Nao-terminais anulaveis da gramatica de referencia. */
    public Set<String> anulaveisOriginais() {
        return Collections.unmodifiableSet(anulaveisOriginais);
    }

    public int producoesOriginais() {
        return producoesOriginais;
    }

    public int naoTerminaisOriginais() {
        return naoTerminaisOriginais;
    }

    /** Rotulo de um terminal como aparece na gramatica (ex.: {@code "se"}, {@code IDENTIFICADOR}). */
    public String rotuloTerminal(TokenType t) {
        return rotulo(t);
    }

    /**
     * Confere se a gramatica esta em FNC. Devolve a lista de violacoes
     * (vazia = esta em FNC): toda regra e {@code A -> B C} com B, C != S0,
     * ou {@code A -> a}, ou {@code S0 -> eps}.
     */
    public List<String> verificar() {
        List<String> erros = new ArrayList<>();
        for (Regra r : regras) {
            if (r.binaria()) {
                if (r.esquerda() == inicial() || r.direita() == inicial()) {
                    erros.add("S0 aparece à direita em: " + texto(r, false));
                }
            } else if (r.vazia()) {
                if (r.cabeca() != inicial()) {
                    erros.add("produção vazia fora de S0: " + texto(r, false));
                }
            } else if (r.terminal() == null) {
                erros.add("forma inválida: " + texto(r, false));
            }
        }
        return erros;
    }

    /** {@code true} se {@link #verificar()} nao encontrou violacoes. */
    public boolean estaEmFNC() {
        return verificar().isEmpty();
    }

    // =====================================================================
    //  Impressao
    // =====================================================================

    /** Uma regra em texto: {@code condicional -> condicional_4 bloco}. */
    public String texto(Regra r, boolean ascii) {
        String seta = ascii ? "->" : "→";
        String lado;
        if (r.binaria()) {
            lado = nome(r.esquerda()) + " " + nome(r.direita());
        } else if (r.terminalUnico()) {
            lado = rotulo(r.terminal());
        } else {
            lado = ascii ? "eps" : "ε";
        }
        return nome(r.cabeca()) + " " + seta + " " + lado;
    }

    /** Tabela com as etapas da conversao: producoes e nao-terminais depois de cada uma. */
    public String resumoEtapas(boolean ascii) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("  %-9s %9s %13s   %s%n", "etapa", "produções", "não terminais", "o que faz"));
        sb.append(String.format("  %-9s %9d %13d   %s%n", "(GLC)", producoesOriginais, naoTerminaisOriginais,
                "gramática de referência (com recursão à esquerda e produções ε)"));
        for (Etapa e : etapas) {
            sb.append(String.format("  %-9s %9d %13d   %s%n", e.nome(), e.producoes(), e.naoTerminais(),
                    troca(e.descricao(), ascii)));
            for (String d : e.detalhes()) {
                sb.append("  ").append(" ".repeat(34)).append("- ").append(troca(d, ascii)).append('\n');
            }
        }
        return sb.toString();
    }

    /** Gramatica FNC numerada, agrupada por cabeca, com o significado dos auxiliares. */
    public String comoTexto(boolean ascii) {
        StringBuilder sb = new StringBuilder();
        int cabecaAnterior = -1;
        for (Regra r : regras) {
            String nota = "";
            if (r.cabeca() != cabecaAnterior && ehAuxiliar(r.cabeca())) {
                nota = "   # " + nome(r.cabeca()) + " = " + significado(r.cabeca());
            }
            cabecaAnterior = r.cabeca();
            sb.append(String.format("  (%3d)  %s%s%n", r.id(), texto(r, ascii), troca(nota, ascii)));
        }
        return sb.toString();
    }

    /** Explica por que a cadeia vazia e tratada a parte e qual o veredito para ela. */
    public String explicacaoVazio(boolean ascii) {
        String s;
        if (geraVazia) {
            s = "a gramática tem a exceção " + S0 + " -> ε (" + inicialOriginal
                    + " é anulável): a cadeia vazia pertence à linguagem";
        } else {
            s = "a FNC não tem " + S0 + " -> ε porque " + inicialOriginal + " não é anulável "
                    + (ehTucupi() ? "(todo programa Tucupi começa com o token \"programa\")"
                                  : "(toda derivação produz ao menos um terminal)")
                    + ": a linguagem não contém a cadeia vazia";
        }
        return troca(s, ascii);
    }

    /** {@code true} se a gramatica de referencia e a da Tucupi (inicial {@code programa}). */
    private boolean ehTucupi() {
        return inicialOriginal.equals("programa");
    }

    /** Lista curta dos anulaveis, separados por virgula. */
    public String anulaveisComoTexto() {
        return anulaveisOriginais.stream().collect(Collectors.joining(", "));
    }

    /** Troca os simbolos graficos por ASCII quando pedido. */
    static String troca(String s, boolean ascii) {
        if (!ascii) {
            return s;
        }
        return s.replace("ε", "eps").replace("→", "->").replace("∉", "nao pertence a")
                .replace("∈", "pertence a").replace("∋", "contem").replace("·", ".")
                .replace("…", "...");
    }
}

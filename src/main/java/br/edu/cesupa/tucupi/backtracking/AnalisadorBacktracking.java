package br.edu.cesupa.tucupi.backtracking;

import br.edu.cesupa.tucupi.NoSintatico;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Analisador sintatico <b>descendente recursivo com backtracking completo</b>.
 *
 * <p>E um interpretador generico da gramatica
 * {@link GramaticasTucupi#BACKTRACKING}: nao ha uma funcao escrita a mao por
 * nao-terminal; a mesma rotina {@link #expandir} percorre as alternativas de
 * qualquer nao-terminal, na ordem em que aparecem na gramatica. Base
 * conceitual: Aho, Lam, Sethi e Ullman, <i>Compiladores: principios,
 * tecnicas e ferramentas</i>, 2a ed., secao 4.4.1 (descida recursiva com
 * retrocesso); Grune e Jacobs, <i>Parsing Techniques</i>, 2a ed., cap. 6
 * (analise descendente nao deterministica / busca em profundidade).</p>
 *
 * <h2>Ponto de escolha e restauracao da posicao</h2>
 * <pre>
 *   expandir(A, pos, k):                 pos = posicao SALVA no ponto de escolha
 *     para cada alternativa A -> X1..Xn, na ordem:
 *         se sequencia(X1..Xn, pos, k): devolve verdadeiro
 *         (falhou: a proxima alternativa recomeca de pos -- restauracao)
 *     devolve falso                      (o chamador reabre a escolha anterior)
 * </pre>
 *
 * <h2>Por que continuacoes (backtracking COMPLETO)</h2>
 * <p>Na descida recursiva ingenua, um nao-terminal que "deu certo" devolve
 * uma unica posicao final e a escolha feita la dentro fica fechada: se uma
 * etapa POSTERIOR falhar, a alternativa que funcionaria nunca e tentada.
 * Aqui cada chamada recebe a <b>continuacao</b> {@code k} (o resto da
 * analise). A alternativa so "vence" se {@code k} tambem chegar ao fim da
 * entrada; se {@code k} falhar, o controle volta ao laco de alternativas
 * acima e a proxima e tentada a partir da posicao salva. Isso e a busca em
 * profundidade completa sobre todas as derivacoes mais a esquerda.</p>
 *
 * <h2>Por que termina e por que reconhece a mesma linguagem da LL(1)</h2>
 * <ul>
 *   <li>A gramatica nao tem recursao a esquerda nem ciclos de {@code eps}:
 *       entre duas expansoes do mesmo nao-terminal na mesma posicao sempre
 *       ha consumo de token, entao a busca e finita. Mesmo assim ha um limite
 *       de passos ({@link #LIMITE_PADRAO}) contra explosao exponencial.</li>
 *   <li>A gramatica {@code BACKTRACKING} e a {@code LL1} com a fatoracao a
 *       esquerda desfeita. Desfatorar e o inverso da fatoracao, que e uma
 *       substituicao de nao-terminal pelas suas alternativas: preserva o
 *       conjunto de cadeias derivaveis.</li>
 *   <li>Com backtracking completo a ordem das alternativas so muda a ORDEM
 *       da busca: se existe alguma derivacao da cadeia inteira, a busca em
 *       profundidade a encontra; se nao existe, todas falham. Logo o
 *       analisador aceita exatamente L(G).</li>
 *   <li>So aceita se a cadeia INTEIRA for consumida: a continuacao final
 *       exige o {@code $}. Prefixo valido seguido de tokens extras e
 *       rejeitado.</li>
 * </ul>
 *
 * <h2>Erro</h2>
 * <p>Na rejeicao, o erro e indicado na posicao MAIS DISTANTE em que algum
 * terminal falhou (heuristica classica de analisadores com retrocesso), com
 * os terminais esperados ali.</p>
 *
 * <h2>Contagens</h2>
 * <p>Um <b>retrocesso</b> e contado quando uma alternativa que ja tinha
 * consumido pelo menos um token falha e a posicao volta ao ponto de escolha
 * para tentar a proxima. Alternativas que falham no primeiro token nao
 * movem a posicao e nao contam como retrocesso (so como alternativa
 * tentada).</p>
 */
public final class AnalisadorBacktracking {

    /** Limite padrao de passos (tentativas de simbolo) antes de desistir. */
    public static final long LIMITE_PADRAO = 5_000_000L;

    /** Pilha da thread de analise: a recursao com continuacoes e profunda. */
    private static final long PILHA_BYTES = 512L * 1024 * 1024;

    /** Quantos tokens mostrar entre colchetes nos resumos. */
    private static final int MAX_TOKENS_RESUMO = 16;

    /** Resto da analise a partir de uma posicao. */
    @FunctionalInterface
    private interface Continuacao {
        boolean continuar(int pos);
    }

    /** Sinaliza que o limite de passos estourou. */
    private static final class LimiteExcedido extends RuntimeException {
        private static final long serialVersionUID = 1L;

        LimiteExcedido() {
            super(null, null, false, false);
        }
    }

    private final Gramatica gramatica;
    private final long limitePassos;

    // ---- estado de uma analise ----
    private CadeiaDeTokens cadeia;
    private Rastro rastro;
    private boolean comRastro;
    private int n;
    private final List<Producao> caminho = new ArrayList<>();
    private List<Producao> derivacao = List.of();
    private final List<String> retrocessos = new ArrayList<>();
    private final List<Retrocesso> eventos = new ArrayList<>();
    private long passos;
    private long alternativasTentadas;
    private long numRetrocessos;
    private long tokensRelidos;

    // falha mais distante da analise inteira (para a mensagem de erro)
    private int falhaPos;
    private Set<String> falhaEsperados;

    // escopo da alternativa em curso: ate onde consumiu e onde falhou mais longe
    private int locAlcance;
    private int locFalhaPos;
    private Set<String> locEsperados;

    // usados apenas na montagem da arvore
    private int idxProducao;
    private int idxToken;

    /** Usa a gramatica {@link GramaticasTucupi#BACKTRACKING}. */
    public AnalisadorBacktracking() {
        this(Gramatica.ler(GramaticasTucupi.BACKTRACKING, GramaticasTucupi.LEXEMAS));
    }

    public AnalisadorBacktracking(Gramatica gramatica) {
        this(gramatica, LIMITE_PADRAO);
    }

    public AnalisadorBacktracking(Gramatica gramatica, long limitePassos) {
        this.gramatica = gramatica;
        this.limitePassos = limitePassos;
    }

    public Gramatica gramatica() {
        return gramatica;
    }

    /** Producoes do caminho vencedor (derivacao mais a esquerda); vazia se rejeitado. */
    public List<Producao> derivacao() {
        return derivacao;
    }

    /** Uma linha didatica por retrocesso da ultima analise. */
    public List<String> retrocessos() {
        return List.copyOf(retrocessos);
    }

    /**
     * Um retrocesso, em forma estruturada (para a saida didatica da CLI).
     *
     * @param naoTerminal    ponto de escolha onde a posicao foi salva
     * @param pos            posicao salva (e restaurada)
     * @param alternativa    numero da alternativa que falhou (1..total)
     * @param total          numero de alternativas do nao-terminal
     * @param producao       producao que falhou
     * @param consumidos     tokens consumidos e devolvidos
     * @param trecho         os tokens devolvidos, em texto
     * @param falhaPos       posicao onde a falha foi percebida
     * @param esperados      terminais esperados la
     * @param encontrado     token encontrado la
     * @param etapaPosterior {@code true} se a alternativa em si tinha dado certo
     *                       e a falha veio de um simbolo DEPOIS dela
     */
    public record Retrocesso(String naoTerminal, int pos, int alternativa, int total, Producao producao,
                             int consumidos, String trecho, int falhaPos, String esperados,
                             String encontrado, boolean etapaPosterior) {
    }

    /** Os retrocessos da ultima analise, na ordem em que aconteceram. */
    public List<Retrocesso> eventos() {
        return List.copyOf(eventos);
    }

    /**
     * Analisa a cadeia inteira. A busca roda numa thread com pilha grande
     * (512 MB), porque a recursao e proporcional ao
     * tamanho da entrada.
     */
    public ResultadoAnalise analisar(CadeiaDeTokens cadeia, Rastro rastro) {
        Rastro r = rastro == null ? Rastro.desligado() : rastro;
        ResultadoAnalise[] resultado = new ResultadoAnalise[1];
        Throwable[] erro = new Throwable[1];
        Thread t = new Thread(null, () -> {
            try {
                resultado[0] = analisarAqui(cadeia, r);
            } catch (Throwable e) {
                erro[0] = e;
            }
        }, "analise-backtracking", PILHA_BYTES);
        t.start();
        try {
            t.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("análise interrompida", e);
        }
        if (erro[0] instanceof RuntimeException re) {
            throw re;
        }
        if (erro[0] instanceof Error er) {
            throw er;
        }
        return resultado[0];
    }

    private ResultadoAnalise analisarAqui(CadeiaDeTokens cadeia, Rastro rastro) {
        this.cadeia = cadeia;
        this.rastro = rastro;
        this.comRastro = rastro.ativo();
        this.n = cadeia.tamanho();
        caminho.clear();
        derivacao = List.of();
        retrocessos.clear();
        eventos.clear();
        passos = 0;
        alternativasTentadas = 0;
        numRetrocessos = 0;
        tokensRelidos = 0;
        falhaPos = -1;
        falhaEsperados = new LinkedHashSet<>();
        locAlcance = 0;
        locFalhaPos = -1;
        locEsperados = null;

        Continuacao fimDaEntrada = pos -> {
            if (pos == n) {
                if (comRastro) {
                    rastro.linha(0, rastro.ok() + " $ [pos " + pos + "]: toda a entrada foi consumida");
                }
                return true;
            }
            registrarFalha(pos, "$");
            if (comRastro) {
                rastro.linha(0, rastro.falha() + " esperava $ (fim da entrada), encontrou "
                        + rotulo(cadeia.get(pos)) + " [pos " + pos + "]: sobram tokens");
            }
            return false;
        };

        boolean aceito;
        String mensagem;
        String motivoAbandono = null;
        try {
            aceito = tentar(gramatica.inicial(), 0, 0, fimDaEntrada);
        } catch (LimiteExcedido e) {
            aceito = false;
            motivoAbandono = "busca abandonada: limite de " + limitePassos
                    + " passos excedido (explosão de alternativas)";
        } catch (StackOverflowError e) {
            aceito = false;
            motivoAbandono = "busca abandonada: pilha de recursão insuficiente para esta entrada";
        }

        NoSintatico arvore = null;
        int posErro = -1;
        if (aceito) {
            derivacao = List.copyOf(caminho);
            arvore = montarArvore().paraNoSintatico();
            mensagem = "cadeia aceita: " + n + " tokens reconhecidos, "
                    + numRetrocessos + " retrocesso(s) durante a busca";
            if (comRastro) {
                rastro.linha(0, rastro.ok() + " ACEITO");
            }
        } else {
            posErro = Math.max(falhaPos, 0);
            mensagem = mensagemErro();
            if (motivoAbandono != null) {
                mensagem = motivoAbandono + "; falha mais distante até então: " + mensagem;
            }
            if (comRastro) {
                rastro.linha(0, rastro.falha() + " REJEITADO: " + mensagem);
            }
        }

        Map<String, Object> estat = new LinkedHashMap<>();
        estat.put("tokens", n);
        estat.put("alternativas tentadas", alternativasTentadas);
        estat.put("retrocessos", numRetrocessos);
        estat.put("tokens relidos", tokensRelidos);
        estat.put("produções na derivação", derivacao.size());
        return new ResultadoAnalise("Backtracking", aceito, posErro, mensagem, arvore, estat);
    }

    // ------------------------------------------------------------------
    // busca
    // ------------------------------------------------------------------

    /** Tenta reconhecer {@code s} a partir de {@code pos} e seguir com {@code k}. */
    private boolean tentar(Simbolo s, int pos, int prof, Continuacao k) {
        if (++passos > limitePassos) {
            throw new LimiteExcedido();
        }
        return s.ehTerminal() ? casar(s, pos, prof, k) : expandir(s.nome(), pos, prof, k);
    }

    /** Terminal: consome o token se for do tipo esperado. */
    private boolean casar(Simbolo s, int pos, int prof, Continuacao k) {
        Token t = cadeia.get(pos);
        if (pos < n && t.tipo() == s.tipo()) {
            if (comRastro) {
                String visto = s.nome().startsWith("\"") ? s.nome()
                        : s.nome() + " " + rotulo(t);
                rastro.linha(prof, rastro.ok() + " " + visto + " [pos " + pos + "]");
            }
            if (pos + 1 > locAlcance) {
                locAlcance = pos + 1;
            }
            return k.continuar(pos + 1);
        }
        registrarFalha(pos, s.nome());
        if (comRastro) {
            rastro.linha(prof, rastro.falha() + " esperava " + s.nome() + ", encontrou "
                    + rotulo(t) + " [pos " + pos + "]");
        }
        return false;
    }

    /**
     * Ponto de escolha: tenta as alternativas de {@code a} na ordem. A
     * posicao salva e o proprio parametro {@code pos}; cada alternativa
     * recomeca dele.
     */
    private boolean expandir(String a, int pos, int prof, Continuacao k) {
        List<Producao> alts = gramatica.producoesDe(a);
        int total = alts.size();
        if (comRastro && total > 1) {
            rastro.linha(prof, rastro.salva() + " " + a + " @pos " + pos + ": " + total
                    + " alternativas, posição salva = " + pos);
        }
        for (int j = 0; j < total; j++) {
            Producao p = alts.get(j);
            boolean ultima = j == total - 1;
            alternativasTentadas++;
            if (comRastro) {
                String cab = total > 1 ? "tenta " + (j + 1) + "/" + total + ": " : "";
                rastro.linha(prof, rastro.chama() + " " + cab + "(" + p.id() + ") " + p
                        + (total > 1 ? "" : "  @pos " + pos));
            }

            int marca = caminho.size();
            caminho.add(p);

            // abre o escopo local desta alternativa
            int salvoAlcance = locAlcance;
            int salvoFalhaPos = locFalhaPos;
            Set<String> salvoEsperados = locEsperados;
            locAlcance = pos;
            locFalhaPos = -1;
            locEsperados = null;

            int[] fimCorpo = {-1};
            Continuacao depois = fim -> {
                if (fim > fimCorpo[0]) {
                    fimCorpo[0] = fim;
                }
                if (comRastro) {
                    rastro.linha(prof, rastro.ok() + " " + a + " reconhecido [pos " + pos + ".." + fim + ")"
                            + (p.vazia() ? " (vazio)" : ""));
                }
                return k.continuar(fim);
            };
            boolean ok = sequencia(p.corpo(), 0, pos, prof + 1, depois);

            // fecha o escopo e repassa ao escopo de fora (maximo / uniao)
            int alcance = locAlcance;
            int falhaAqui = locFalhaPos;
            Set<String> esperadosAqui = locEsperados;
            locAlcance = Math.max(salvoAlcance, alcance);
            mesclarFalha(salvoFalhaPos, salvoEsperados, falhaAqui, esperadosAqui);

            if (ok) {
                return true;
            }
            caminho.subList(marca, caminho.size()).clear();

            if (ultima) {
                if (comRastro && total > 1) {
                    rastro.linha(prof, rastro.falha() + " " + a + " @pos " + pos
                            + ": todas as alternativas falharam");
                }
                continue;
            }
            int devolvidos = alcance - pos;
            if (devolvidos > 0) {
                numRetrocessos++;
                tokensRelidos += devolvidos;
                retrocessos.add(resumo(a, pos, j, total, p, alcance, falhaAqui, esperadosAqui, fimCorpo[0]));
                eventos.add(new Retrocesso(a, pos, j + 1, total, p, devolvidos, trecho(pos, alcance),
                        falhaAqui, listar(esperadosAqui),
                        falhaAqui >= 0 ? rotulo(cadeia.get(falhaAqui)) : "?", fimCorpo[0] >= 0));
                if (comRastro) {
                    rastro.linha(prof, rastro.volta() + " volta para pos " + pos + " (devolve "
                            + devolvidos + " token" + (devolvidos == 1 ? "" : "s") + ")");
                }
            } else if (comRastro) {
                rastro.linha(prof, (rastro.ascii() ? "- " : "· ") + "alternativa " + (j + 1)
                        + " falhou sem consumir tokens; posição continua " + pos);
            }
        }
        return false;
    }

    /** Reconhece {@code corpo[i..]} a partir de {@code pos} e segue com {@code k}. */
    private boolean sequencia(List<Simbolo> corpo, int i, int pos, int prof, Continuacao k) {
        if (i == corpo.size()) {
            return k.continuar(pos);
        }
        return tentar(corpo.get(i), pos, prof, prox -> sequencia(corpo, i + 1, prox, prof, k));
    }

    // ------------------------------------------------------------------
    // falhas
    // ------------------------------------------------------------------

    private void registrarFalha(int pos, String esperado) {
        if (pos > falhaPos) {
            falhaPos = pos;
            falhaEsperados = new LinkedHashSet<>();
        }
        if (pos == falhaPos) {
            falhaEsperados.add(esperado);
        }
        if (pos > locFalhaPos) {
            locFalhaPos = pos;
            locEsperados = new LinkedHashSet<>();
        }
        if (pos == locFalhaPos) {
            locEsperados.add(esperado);
        }
    }

    /** Junta a falha local que terminou com a do escopo de fora. */
    private void mesclarFalha(int forPos, Set<String> forEsp, int dentroPos, Set<String> dentroEsp) {
        if (dentroPos > forPos) {
            locFalhaPos = dentroPos;
            locEsperados = dentroEsp;
        } else if (dentroPos == forPos && forEsp != null && dentroEsp != null) {
            forEsp.addAll(dentroEsp);
            locFalhaPos = forPos;
            locEsperados = forEsp;
        } else {
            locFalhaPos = forPos;
            locEsperados = forEsp;
        }
    }

    private String mensagemErro() {
        Token t = cadeia.get(falhaPos < 0 ? 0 : falhaPos);
        String onde = t.tipo() == TokenType.EOF
                ? "no fim do arquivo"
                : "na linha " + t.linha() + ", coluna " + t.coluna();
        return "erro sintático " + onde + " (pos " + Math.max(falhaPos, 0) + "): esperava "
                + listar(falhaEsperados) + "; encontrou " + rotulo(t);
    }

    private static String listar(Set<String> itens) {
        if (itens == null || itens.isEmpty()) {
            return "(nada)";
        }
        List<String> l = new ArrayList<>(itens);
        if (l.size() == 1) {
            return l.get(0);
        }
        return String.join(", ", l.subList(0, l.size() - 1)) + " ou " + l.get(l.size() - 1);
    }

    /** Linha didatica de um retrocesso, para {@link #retrocessos()}. */
    private String resumo(String a, int pos, int j, int total, Producao p, int alcance,
                          int falhaAqui, Set<String> esperados, int fimCorpo) {
        int consumidos = alcance - pos;
        StringBuilder sb = new StringBuilder();
        sb.append(a).append(" @pos ").append(pos).append(": a alternativa ").append(j + 1)
                .append('/').append(total).append(" (").append(p.id()).append(") ").append(p)
                .append(" consumiu ").append(consumidos).append(consumidos == 1 ? " token " : " tokens ")
                .append(trecho(pos, alcance));
        if (falhaAqui >= 0) {
            sb.append(", falhou em pos ").append(falhaAqui).append(" (esperava ")
                    .append(listar(esperados)).append(", veio ").append(rotulo(cadeia.get(falhaAqui)))
                    .append(')');
        }
        if (fimCorpo >= 0) {
            sb.append(" -- a alternativa em si fora reconhecida até pos ").append(fimCorpo)
                    .append("; a falha veio de uma etapa posterior");
        }
        sb.append("; voltou para pos ").append(pos).append(" e tentou a alternativa ").append(j + 2);
        return sb.toString();
    }

    private String trecho(int de, int ate) {
        StringBuilder sb = new StringBuilder("[");
        int fim = Math.min(ate, de + MAX_TOKENS_RESUMO);
        for (int i = de; i < fim; i++) {
            if (i > de) {
                sb.append(' ');
            }
            sb.append(CadeiaDeTokens.rotulo(cadeia.get(i)));
        }
        if (ate > fim) {
            sb.append(" … (+").append(ate - fim).append(')');
        }
        return sb.append(']').toString();
    }

    /** Token entre aspas, ou {@code $} no fim. */
    private static String rotulo(Token t) {
        return t.tipo() == TokenType.EOF ? "$" : "\"" + t.lexemaVisivel() + "\"";
    }

    // ------------------------------------------------------------------
    // arvore a partir da derivacao mais a esquerda vencedora
    // ------------------------------------------------------------------

    private ArvoreDerivacao montarArvore() {
        idxProducao = 0;
        idxToken = 0;
        return montar(gramatica.inicial());
    }

    private ArvoreDerivacao montar(Simbolo s) {
        ArvoreDerivacao no = new ArvoreDerivacao(s);
        if (s.ehTerminal()) {
            no.token(cadeia.get(idxToken++));
            return no;
        }
        Producao p = derivacao.get(idxProducao++);
        for (Simbolo filho : p.corpo()) {
            no.filhos().add(montar(filho));
        }
        return no;
    }
}

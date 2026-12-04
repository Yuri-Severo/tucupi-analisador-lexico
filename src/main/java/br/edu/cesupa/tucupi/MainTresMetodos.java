package br.edu.cesupa.tucupi;

import br.edu.cesupa.tucupi.backtracking.AnalisadorBacktracking;
import br.edu.cesupa.tucupi.cyk.AnalisadorCYK;
import br.edu.cesupa.tucupi.cyk.FormaNormalChomsky;
import br.edu.cesupa.tucupi.gramatica.CadeiaDeTokens;
import br.edu.cesupa.tucupi.gramatica.Gramatica;
import br.edu.cesupa.tucupi.gramatica.GramaticasTucupi;
import br.edu.cesupa.tucupi.gramatica.Rastro;
import br.edu.cesupa.tucupi.gramatica.ResultadoAnalise;
import br.edu.cesupa.tucupi.preditivo.AnalisadorPreditivo;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * CLI da AV2: roda os TRES metodos de reconhecimento sobre a MESMA cadeia de
 * tokens e explica, passo a passo, como cada um decide.
 *
 * <ol>
 *   <li>Descendente recursivo preditivo (uma funcao por nao-terminal, lookahead 1);</li>
 *   <li>Descendente com backtracking (salva a posicao, tenta, volta);</li>
 *   <li>CYK sobre a gramatica na Forma Normal de Chomsky (tabela de trechos).</li>
 * </ol>
 *
 * <pre>
 *   java -cp out br.edu.cesupa.tucupi.MainTresMetodos [opcoes] arquivo.tcp
 *   java -cp out br.edu.cesupa.tucupi.MainTresMetodos --comparar dir-ou-arquivo...
 *   java -cp out br.edu.cesupa.tucupi.MainTresMetodos --gramaticas
 * </pre>
 *
 * <p>Codigo de saida: 0 = aceito por todos os metodos pedidos (ou, em
 * --comparar, todos os resultados iguais ao esperado); 1 = caso contrario;
 * 2 = uso incorreto.</p>
 */
public final class MainTresMetodos {

    private static final int LARGURA = 100;

    private PrintStream out;
    private boolean ascii;
    private boolean passos;
    private boolean resumo;
    private boolean arvore;
    private boolean fnc;
    private int celulaI = -1;
    private int celulaJ = -1;
    private boolean fazPreditivo = true;
    private boolean fazBacktracking = true;
    private boolean fazCyk = true;

    private MainTresMetodos() {
    }

    public static void main(String[] args) throws IOException {
        MainTresMetodos m = new MainTresMetodos();
        m.out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        System.exit(m.executar(args));
    }

    private int executar(String[] args) throws IOException {
        boolean comparar = false;
        boolean gramaticas = false;
        boolean so = false;
        List<String> arquivos = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            switch (a) {
                case "--ascii" -> ascii = true;
                case "--passos" -> passos = true;
                case "--resumo" -> resumo = true;
                case "--arvore" -> arvore = true;
                case "--fnc" -> fnc = true;
                case "--comparar" -> comparar = true;
                case "--gramaticas" -> gramaticas = true;
                case "--celula" -> {
                    if (i + 2 >= args.length) {
                        uso();
                        return 2;
                    }
                    celulaI = Integer.parseInt(args[++i]);
                    celulaJ = Integer.parseInt(args[++i]);
                }
                case "--so-preditivo", "--so-backtracking", "--so-cyk" -> {
                    if (!so) {
                        fazPreditivo = fazBacktracking = fazCyk = false;
                        so = true;
                    }
                    fazPreditivo |= a.equals("--so-preditivo");
                    fazBacktracking |= a.equals("--so-backtracking");
                    fazCyk |= a.equals("--so-cyk");
                }
                case "-h", "--ajuda" -> {
                    uso();
                    return 0;
                }
                default -> {
                    if (a.startsWith("--")) {
                        out.println("opção desconhecida: " + a);
                        uso();
                        return 2;
                    }
                    arquivos.add(a);
                }
            }
        }
        if (gramaticas) {
            imprimirGramaticas();
            if (arquivos.isEmpty()) {
                return 0;
            }
        }
        if (arquivos.isEmpty()) {
            uso();
            return 2;
        }
        if (comparar) {
            return compararTodos(arquivos);
        }
        boolean tudo = true;
        for (String a : arquivos) {
            tudo &= analisarArquivo(Path.of(a));
        }
        return tudo ? 0 : 1;
    }

    // =====================================================================
    // Um arquivo, explicado passo a passo
    // =====================================================================

    private boolean analisarArquivo(Path arquivo) throws IOException {
        String fonte = Files.readString(arquivo, StandardCharsets.UTF_8);
        CadeiaDeTokens cadeia = CadeiaDeTokens.deTexto(fonte);

        titulo("ENTRADA: " + arquivo);
        secao("0. ANÁLISE LÉXICA: a cadeia de tokens que os três métodos recebem");
        out.println("O lexer (JFlex) roda UMA vez. Os três métodos recebem exatamente esta lista.");
        out.println();
        if (!cadeia.lexicamenteValida()) {
            out.println(falha() + " ERRO LÉXICO: a entrada não chega aos analisadores sintáticos.");
            cadeia.errosLexicos().forEach(e -> out.println("    " + e));
            cadeia.tokens().stream().filter(t -> t.tipo() == TokenType.ERRO)
                    .forEach(t -> out.println("    token ERRO: " + t));
            return false;
        }
        if (cadeia.vazia()) {
            out.println("  (cadeia VAZIA: nenhum token, só o fim $)");
        } else {
            out.printf("  %d tokens: %s $%n%n", cadeia.tamanho(), cadeia.emLinha());
            if (!resumo) {
                out.print(cadeia.comoTabela());
            }
        }

        List<ResultadoAnalise> resultados = new ArrayList<>();
        if (fazPreditivo) {
            resultados.add(preditivo(cadeia));
        }
        if (fazBacktracking) {
            resultados.add(backtracking(cadeia));
        }
        if (fazCyk) {
            resultados.add(cyk(cadeia));
        }

        secao("RESUMO: " + arquivo.getFileName());
        for (ResultadoAnalise r : resultados) {
            out.printf("  %-14s %s%n", r.metodo(), veredito(r));
        }
        if (resultados.size() < 2) {
            out.println();
            return resultados.stream().allMatch(ResultadoAnalise::aceito);
        }
        boolean iguais = resultados.stream().map(ResultadoAnalise::aceito).distinct().count() == 1;
        out.println();
        out.println(iguais
                ? "  " + ok() + " Os métodos concordam: a cadeia " + (resultados.get(0).aceito()
                        ? "PERTENCE" : "NÃO pertence") + " à linguagem Tucupi."
                : "  " + falha() + " ATENÇÃO: os métodos discordam (isso indicaria um erro de implementação).");
        out.println();
        return resultados.stream().allMatch(ResultadoAnalise::aceito);
    }

    private ResultadoAnalise preditivo(CadeiaDeTokens cadeia) {
        secao("1. DESCENDENTE RECURSIVO PREDITIVO (top-down, sem retrocesso)");
        explicar(
                "Uma função Java para cada não terminal da gramática LL(1) (sem recursão à esquerda e fatorada).",
                "Cada função olha SÓ o próximo token e escolhe a produção cujo FIRST o contém",
                "(ou a produção vazia, se o token estiver no FOLLOW). Nunca volta atrás.",
                "Legenda: " + seta() + " função chamada   " + escolhe() + " produção escolhida   "
                        + ok() + " token consumido   " + falha() + " erro");
        Rastro rastro = new Rastro(!resumo, ascii, passos ? Integer.MAX_VALUE : 400);
        AnalisadorPreditivo a = new AnalisadorPreditivo();
        ResultadoAnalise r = a.analisar(cadeia, rastro);
        mostrarRastro("Rastro (chamadas, produções e tokens consumidos)", rastro);
        mostrarResultado(r);
        return r;
    }

    private ResultadoAnalise backtracking(CadeiaDeTokens cadeia) {
        secao("2. DESCENDENTE COM BACKTRACKING (top-down, tentativa e erro)");
        explicar(
                "Gramática SEM fatoração: alternativas com prefixo comum (atribuição x chamada, se com/sem senao...).",
                "Em cada ponto de escolha o analisador SALVA a posição e tenta as alternativas em ordem.",
                "Se o caminho falhar, mesmo numa etapa posterior, ele VOLTA à posição salva e tenta a próxima.",
                "Legenda: " + salva() + " ponto de escolha   " + seta() + " tentativa   " + ok() + " deu certo   "
                        + falha() + " falhou   " + volta() + " retrocesso");
        Rastro rastro = new Rastro(!resumo && passos, ascii, Integer.MAX_VALUE);
        AnalisadorBacktracking a = new AnalisadorBacktracking();
        ResultadoAnalise r = a.analisar(cadeia, rastro);
        if (!resumo) {
            mostrarRetrocessos(a.eventos(), r);
            if (passos) {
                mostrarRastro("Rastro completo (todas as tentativas)", rastro);
            } else {
                out.println();
                out.println("  (rastro completo de cada tentativa, linha a linha: use --passos)");
            }
        }
        mostrarResultado(r);
        return r;
    }

    /**
     * Retrocessos agrupados para leitura em sala: os que falharam no proprio
     * corpo aparecem em bloco; a cascata provocada por uma falha numa etapa
     * posterior aparece resumida; repeticoes (o trecho reanalisado depois de um
     * retrocesso) aparecem em uma linha.
     */
    private void mostrarRetrocessos(List<AnalisadorBacktracking.Retrocesso> eventos, ResultadoAnalise r) {
        Object relidos = r.estatisticas().get("tokens relidos");
        subtitulo("Retrocessos: " + eventos.size() + " (tokens relidos: " + relidos + ")");
        out.println("    Retrocesso = a alternativa CONSUMIU tokens, FALHOU e a posição salva foi RESTAURADA.");
        if (eventos.isEmpty()) {
            out.println("    (nenhum: a primeira alternativa tentada sempre deu certo)");
            return;
        }
        java.util.Map<String, Integer> vistos = new java.util.HashMap<>();
        List<AnalisadorBacktracking.Retrocesso> cascata = new ArrayList<>();
        int num = 0;
        for (AnalisadorBacktracking.Retrocesso e : eventos) {
            String chave = e.naoTerminal() + "@" + e.pos() + "#" + e.alternativa();
            if (e.etapaPosterior()) {
                cascata.add(e);
                continue;
            }
            if (!cascata.isEmpty()) {
                mostrarCascata(cascata, true);
                cascata.clear();
            }
            num++;
            Integer igual = vistos.putIfAbsent(chave, num);
            if (igual != null) {
                out.printf("%n    [%d] %s @pos %d, alternativa %d/%d: igual ao [%d] (o trecho é reanalisado"
                                + " na nova alternativa)%n",
                        num, e.naoTerminal(), e.pos(), e.alternativa(), e.total(), igual);
                continue;
            }
            out.printf("%n    [%d] %s %s @pos %d: alternativa %d de %d%n", num, salva(), e.naoTerminal(),
                    e.pos(), e.alternativa(), e.total());
            out.printf("        tentou:   (%d) %s%n", e.producao().id(), e.producao());
            out.printf("        consumiu: %s  (%d token%s)%n", e.trecho(), e.consumidos(),
                    e.consumidos() == 1 ? "" : "s");
            out.printf("        %s falhou: na pos %d esperava %s, mas veio %s%n", falha(), e.falhaPos(),
                    e.esperados(), e.encontrado());
            out.printf("        %s volta para a pos %d (devolve %d) e tenta a alternativa %d%n", volta(),
                    e.pos(), e.consumidos(), e.alternativa() + 1);
        }
        if (!cascata.isEmpty()) {
            mostrarCascata(cascata, false);
        }
    }

    private void mostrarCascata(List<AnalisadorBacktracking.Retrocesso> cascata, boolean continua) {
        AnalisadorBacktracking.Retrocesso p = cascata.get(0);
        out.printf("%n    ... FALHA NUMA ETAPA POSTERIOR: na pos %d esperava %s, mas veio %s.%n",
                p.falhaPos(), p.esperados(), p.encontrado());
        out.println("        As alternativas abaixo já tinham dado certo; a falha veio DEPOIS delas. O analisador");
        out.println("        reabre os pontos de escolha de dentro para fora, devolvendo tokens a cada vez:");
        for (AnalisadorBacktracking.Retrocesso e : cascata) {
            out.printf("          %s %-12s @pos %-3d alternativa %d/%d devolve %2d token%s %s%n", volta(),
                    e.naoTerminal(), e.pos(), e.alternativa(), e.total(), e.consumidos(),
                    e.consumidos() == 1 ? " " : "s", e.trecho());
        }
        out.println(continua
                ? "        Nenhuma outra alternativa interna resolve; a busca chega ao ponto de escolha de fora:"
                : "        Todas as alternativas se esgotaram: não há caminho que consuma a entrada INTEIRA.");
    }

    private ResultadoAnalise cyk(CadeiaDeTokens cadeia) {
        secao("3. CYK (Cocke-Younger-Kasami) sobre a Forma Normal de Chomsky (bottom-up)");
        explicar(
                "A GLC de referência é convertida AUTOMATICAMENTE para a FNC: só regras A -> B C ou A -> a.",
                "Célula T[i..j] = conjunto dos não terminais que geram os tokens i..j. Começa pelos trechos de",
                "1 token e combina dois trechos menores em cada ponto de divisão k: se A -> B C, B gera i..k e",
                "C gera k+1..j, então A entra em T[i..j]. Aceita se S0 estiver na célula da cadeia inteira.");
        AnalisadorCYK a = new AnalisadorCYK();
        FormaNormalChomsky g = a.fnc();
        if (!resumo) {
            subtitulo("Conversão da GLC de referência para a FNC");
            out.print(g.resumoEtapas(ascii));
            if (fnc) {
                subtitulo("Gramática na FNC");
                out.print(g.comoTexto(ascii));
            }
        }
        Rastro rastro = new Rastro(!resumo && passos, ascii, Integer.MAX_VALUE);
        ResultadoAnalise r = a.analisar(cadeia, rastro);
        if (!resumo) {
            if (passos) {
                mostrarRastro("Preenchimento por comprimento de trecho", rastro);
            }
            if (cadeia.vazia()) {
                subtitulo("Cadeia vazia: tratada à parte");
                out.println("  " + g.explicacaoVazio(ascii).strip().replace("\n", "\n  "));
            } else {
                subtitulo("Tabela CYK (" + cadeia.tamanho() + " tokens)");
                out.print(a.tabelaTriangular());
                subtitulo("Combinação de células na raiz (o que decide o veredito)");
                out.print(a.explicarRaiz());
                if (a.aceito()) {
                    subtitulo("Células usadas pela derivação (de cima para baixo)");
                    out.print(a.celulasDaArvore());
                }
                if (celulaI >= 0) {
                    subtitulo("Célula pedida: T[" + celulaI + ".." + celulaJ + "]");
                    out.print(a.explicarCelula(celulaI, celulaJ));
                }
            }
        }
        mostrarResultado(r);
        return r;
    }

    private void mostrarRastro(String nome, Rastro rastro) {
        if (resumo || !rastro.ativo()) {
            return;
        }
        subtitulo(nome);
        rastro.linhas().forEach(l -> out.println("  " + l));
        if (rastro.omitidas() > 0) {
            out.printf("  ... (+%d linhas; use --passos para ver tudo)%n", rastro.omitidas());
        }
    }

    private void mostrarResultado(ResultadoAnalise r) {
        out.println();
        out.println("  RESULTADO " + r.metodo() + ": " + veredito(r));
        if (!r.aceito() || !resumo) {
            out.println("    " + r.mensagem().replace("\n", "\n    "));
        }
        String est = r.estatisticas().entrySet().stream()
                .map(e -> e.getKey() + " = " + e.getValue())
                .collect(Collectors.joining(" · "));
        out.println("    " + est);
        if (arvore && r.arvore() != null) {
            subtitulo("Árvore (" + r.metodo() + ")");
            out.print(new ImpressoraArvore(ascii).comoTexto(r.arvore()));
        }
    }

    private String veredito(ResultadoAnalise r) {
        return r.aceito() ? ok() + " ACEITA" : falha() + " REJEITADA";
    }

    // =====================================================================
    // Comparacao: varios arquivos, uma tabela
    // =====================================================================

    private int compararTodos(List<String> caminhos) throws IOException {
        List<Path> arquivos = new ArrayList<>();
        for (String c : caminhos) {
            Path p = Path.of(c);
            if (Files.isDirectory(p)) {
                try (Stream<Path> s = Files.walk(p)) {
                    s.filter(f -> f.toString().endsWith(".tcp")).sorted().forEach(arquivos::add);
                }
            } else {
                arquivos.add(p);
            }
        }
        titulo("COMPARAÇÃO DOS TRÊS MÉTODOS (" + arquivos.size() + " entradas)");
        out.println("Para cada entrada: os tokens, o resultado ESPERADO e o OBTIDO por cada método.");
        out.println("Esperado = REJEITA se o arquivo está em */invalidos/, tem \"espera-erro\" ou \"erro\"/\"invalido\" no nome.");
        out.println();

        AnalisadorPreditivo pred = new AnalisadorPreditivo();
        AnalisadorBacktracking back = new AnalisadorBacktracking();
        AnalisadorCYK cyk = new AnalisadorCYK();
        int certos = 0;
        int total = 0;
        StringBuilder detalhes = new StringBuilder();
        out.printf("  %-46s %6s  %-8s %-10s %-12s %-10s %s%n",
                "entrada", "tokens", "esperado", "preditivo", "backtracking", "CYK", "");
        out.println("  " + "-".repeat(LARGURA));
        for (Path f : arquivos) {
            String fonte = Files.readString(f, StandardCharsets.UTF_8);
            CadeiaDeTokens c = CadeiaDeTokens.deTexto(fonte);
            boolean esperaAceitar = !esperaRejeitar(f, fonte);
            String nome = nomeCurto(f);
            total++;
            if (!c.lexicamenteValida()) {
                boolean certo = !esperaAceitar;
                certos += certo ? 1 : 0;
                out.printf("  %-46s %6s  %-8s %-10s %-12s %-10s %s%n", nome, "-",
                        esperaAceitar ? "aceita" : "rejeita", "(léxico)", "(léxico)", "(léxico)",
                        certo ? ok() : falha() + " DIVERGE");
                continue;
            }
            ResultadoAnalise rp = pred.analisar(c, Rastro.desligado());
            ResultadoAnalise rb = back.analisar(c, Rastro.desligado());
            ResultadoAnalise rc = cyk.analisar(c, Rastro.desligado());
            boolean certo = rp.aceito() == esperaAceitar && rb.aceito() == esperaAceitar
                    && rc.aceito() == esperaAceitar;
            certos += certo ? 1 : 0;
            out.printf("  %-46s %6d  %-8s %-10s %-12s %-10s %s%n", nome, c.tamanho(),
                    esperaAceitar ? "aceita" : "rejeita", curto(rp, c), curto(rb, c), curto(rc, c),
                    certo ? ok() : falha() + " DIVERGE");
            detalhes.append(String.format("%n  %s (%d tokens)%n    tokens: %s $%n", nome, c.tamanho(),
                    resumirTokens(c.emLinha())));
            if (!rp.aceito()) {
                detalhes.append("    preditivo:    ").append(primeiraLinha(rp.mensagem())).append('\n');
                detalhes.append("    backtracking: ").append(primeiraLinha(rb.mensagem())).append('\n');
                detalhes.append("    CYK:          ").append(primeiraLinha(rc.mensagem())).append('\n');
            }
        }
        out.println("  " + "-".repeat(LARGURA));
        out.printf("  %d de %d entradas com o resultado esperado nos três métodos.%n", certos, total);
        out.println("  (rej@L:C = linha:coluna onde o método percebeu o erro; o CYK só decide a cadeia inteira)");
        if (!resumo) {
            subtitulo("Tokens de cada entrada e motivo das rejeições");
            out.print(detalhes);
        }
        out.println();
        return certos == total ? 0 : 1;
    }

    /** Expectativa da entrada, pelas convencoes dos diretorios de teste. */
    static boolean esperaRejeitar(Path f, String fonte) {
        String nome = f.getFileName().toString();
        return f.toString().replace('\\', '/').contains("/invalidos/") || fonte.contains("espera-erro")
                || nome.contains("erro") || nome.contains("invalido");
    }

    private static String curto(ResultadoAnalise r, CadeiaDeTokens c) {
        if (r.aceito()) {
            return "aceita";
        }
        if (r.metodo().equals("CYK")) {
            return "rejeita";
        }
        Token t = c.get(Math.max(0, Math.min(r.posicaoErro(), c.tamanho())));
        return "rej@" + t.linha() + ":" + t.coluna();
    }

    private static String nomeCurto(Path f) {
        String s = f.toString().replace('\\', '/');
        return s.length() <= 46 ? s : "…" + s.substring(s.length() - 45);
    }

    private static String resumirTokens(String s) {
        return s.length() <= 160 ? s : s.substring(0, 157) + "...";
    }

    private static String primeiraLinha(String s) {
        int i = s.indexOf('\n');
        return i < 0 ? s : s.substring(0, i);
    }

    // =====================================================================
    // Gramaticas: referencia e as adaptacoes de cada metodo
    // =====================================================================

    private void imprimirGramaticas() {
        Gramatica ref = Gramatica.ler(GramaticasTucupi.SLR1, GramaticasTucupi.LEXEMAS);
        Gramatica ll1 = Gramatica.ler(GramaticasTucupi.LL1, GramaticasTucupi.LEXEMAS);
        Gramatica bt = Gramatica.ler(GramaticasTucupi.BACKTRACKING, GramaticasTucupi.LEXEMAS);
        FormaNormalChomsky g = FormaNormalChomsky.converter(ref);

        titulo("GRAMÁTICAS: a GLC de referência e as adaptações de cada método");
        out.printf("""
                  GLC                         produções  não terminais  usada por
                  referência (natural)        %9d  %13d  ponto de partida das outras três
                  LL(1) sem rec. esq./fatorada %8d  %13d  1. descendente preditivo
                  sem rec. esq./NÃO fatorada  %9d  %13d  2. descendente com backtracking
                  Forma Normal de Chomsky     %9d  %13d  3. CYK

                Por que as quatro reconhecem o MESMO conjunto de cadeias:
                  - eliminar recursão à esquerda (A -> A a | b  vira  A -> b A', A' -> a A' | eps) e
                    fatorar à esquerda são transformações que preservam a linguagem;
                  - a gramática do backtracking é a LL(1) com a fatoração desfeita em 5 regras
                    (o inverso de uma transformação que preserva a linguagem); com backtracking
                    completo, a ordem das alternativas não muda o conjunto aceito;
                  - cada etapa da FNC (START, TERM, BIN, DEL, UNIT, inúteis) preserva L(G) - {eps},
                    e a Tucupi não gera a cadeia vazia;
                  - verificação empírica: `make comparar` e `make testes` mostram o mesmo veredito nos
                    três métodos (e no LL(1)/SLR(1) por tabela) em todas as entradas de teste.
                """, ref.producoes().size(), ref.naoTerminais().size(),
                ll1.producoes().size(), ll1.naoTerminais().size(),
                bt.producoes().size(), bt.naoTerminais().size(),
                g.regras().size(), g.numNaoTerminais());

        secao("GLC DE REFERÊNCIA (natural, com recursão à esquerda)");
        out.print(ref.comoTexto());
        secao("1. GRAMÁTICA DO PREDITIVO: LL(1) (sem recursão à esquerda, fatorada)");
        out.print(ll1.comoTexto());
        secao("2. GRAMÁTICA DO BACKTRACKING (sem recursão à esquerda, prefixos comuns mantidos)");
        out.print(bt.comoTexto());
        secao("3. GRAMÁTICA DO CYK: Forma Normal de Chomsky");
        out.print(g.resumoEtapas(ascii));
        out.println();
        out.print(g.comoTexto(ascii));
        out.println();
    }

    // =====================================================================
    // Formatacao
    // =====================================================================

    private void titulo(String texto) {
        String barra = (ascii ? "=" : "═").repeat(LARGURA);
        out.println();
        out.println(barra);
        out.println("  " + texto);
        out.println(barra);
    }

    private void secao(String texto) {
        out.println();
        out.println((ascii ? "-" : "─").repeat(LARGURA));
        out.println(texto);
        out.println((ascii ? "-" : "─").repeat(LARGURA));
    }

    private void subtitulo(String texto) {
        out.println();
        out.println("  " + (ascii ? "> " : "▸ ") + texto);
    }

    private void explicar(String... linhas) {
        for (String l : linhas) {
            out.println("  " + l);
        }
    }

    private String ok()      { return ascii ? "[ok]" : "✔"; }
    private String falha()   { return ascii ? "[x]" : "✘"; }
    private String seta()    { return ascii ? "->" : "→"; }
    private String escolhe() { return ascii ? "=>" : "⇒"; }
    private String volta()   { return ascii ? "<<" : "↩"; }
    private String salva()   { return ascii ? "[*]" : "◆"; }

    private void uso() {
        out.println("""
                uso: java -cp out br.edu.cesupa.tucupi.MainTresMetodos [opções] arquivo.tcp...
                     java -cp out br.edu.cesupa.tucupi.MainTresMetodos --comparar dir-ou-arquivo...
                     java -cp out br.edu.cesupa.tucupi.MainTresMetodos --gramaticas

                  Roda os três métodos sobre a MESMA cadeia de tokens:
                    1. descendente recursivo preditivo   2. descendente com backtracking   3. CYK (FNC)

                  --so-preditivo | --so-backtracking | --so-cyk   roda só os métodos indicados
                  --passos       rastro completo (todas as chamadas/tentativas/comprimentos)
                  --resumo       só o veredito e os números de cada método
                  --arvore       imprime a árvore de derivação de cada método que aceitar
                  --fnc          imprime a gramática na Forma Normal de Chomsky
                  --celula I J   explica a célula T[I..J] da tabela CYK
                  --comparar     tabela: tokens, esperado e obtido em cada método, para vários arquivos
                  --gramaticas   GLC de referência e as gramáticas adaptadas de cada método
                  --ascii        só caracteres ASCII nos símbolos (terminal sem UTF-8)
                  -h, --ajuda    esta ajuda
                Código de saída: 0 = aceito por todos; 1 = rejeitado (ou divergência em --comparar); 2 = uso incorreto""");
    }
}

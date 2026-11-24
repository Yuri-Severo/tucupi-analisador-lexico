package br.edu.cesupa.tucupi;

import br.edu.cesupa.tucupi.gramatica.ConjuntosFirstFollow;
import br.edu.cesupa.tucupi.gramatica.Gramatica;
import br.edu.cesupa.tucupi.gramatica.GramaticasTucupi;
import br.edu.cesupa.tucupi.gramatica.Simbolo;
import br.edu.cesupa.tucupi.ll1.AnalisadorLL1;
import br.edu.cesupa.tucupi.ll1.TabelaLL1;
import br.edu.cesupa.tucupi.slr.AnalisadorSLR1;
import br.edu.cesupa.tucupi.slr.ColecaoLR0;
import br.edu.cesupa.tucupi.slr.TabelaSLR1;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Testes dos analisadores LL(1) e SLR(1), sem dependencias externas.
 *
 * <ol>
 *   <li>Gramaticas de livro-texto com resposta conhecida: FIRST, FOLLOW,
 *       deteccao de conflito (recursao a esquerda, ambiguidade).</li>
 *   <li>As duas gramaticas da Tucupi sao LL(1) e SLR(1) (zero conflitos).</li>
 *   <li>Os arquivos de {@code testes/sintatico} sao aceitos ou rejeitados
 *       na mesma posicao pelos DOIS novos analisadores e pelo analisador
 *       de descida recursiva da etapa anterior.</li>
 *   <li>Os exemplos de {@code exemplos/} tem o mesmo veredito nos tres.</li>
 * </ol>
 *
 * <pre>java -cp out br.edu.cesupa.tucupi.TestesLL1SLR [diretorio-base]</pre>
 */
public final class TestesLL1SLR {

    private static final Pattern ESPERA = Pattern.compile("espera-erro:\\s*(\\d+):(\\d+)");
    private static int passou = 0;
    private static int falhou = 0;
    private static PrintStream out;

    /** Resultado de rodar um analisador: aceito, ou posicao do erro. */
    private record Veredito(boolean aceito, int linha, int coluna) {
        static Veredito aceitoPor() {
            return new Veredito(true, 0, 0);
        }

        @Override
        public String toString() {
            return aceito ? "aceito" : "rejeitado em " + linha + ":" + coluna;
        }
    }

    public static void main(String[] args) throws IOException {
        out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        Path base = Path.of(args.length > 0 ? args[0] : "testes/sintatico");
        Path exemplos = Path.of("exemplos");

        secao("1. Conjuntos FIRST/FOLLOW e deteccao de conflitos (livro-texto)");
        testarLivroTexto();

        secao("2. Gramaticas da Tucupi: LL(1) e SLR(1) sem conflitos");
        testarGramaticasTucupi();

        secao("3. Casos validos: aceitos pelos analisadores LL(1) e SLR(1)");
        for (Path p : listar(base.resolve("validos"))) {
            comparar(p, true);
        }

        secao("4. Casos invalidos: rejeitados na posicao indicada (espera-erro)");
        for (Path p : listar(base.resolve("invalidos"))) {
            comparar(p, false);
        }

        secao("5. Exemplos: mesmo veredito nos tres analisadores (recursivo, LL(1), SLR(1))");
        if (Files.isDirectory(exemplos)) {
            for (Path p : listar(exemplos)) {
                concordar(p);
            }
        }

        out.println();
        out.printf("Resumo: %d passaram, %d falharam.%n", passou, falhou);
        System.exit(falhou == 0 ? 0 : 1);
    }

    // ---------------------------------------------------------------------
    // 1. livro-texto
    // ---------------------------------------------------------------------

    private static final String TEXTO_LL1 = """
            E  -> T EP
            EP -> OP_MAIS T EP | eps
            T  -> F TP
            TP -> OP_VEZES F TP | eps
            F  -> DEL_ABRE_PAR E DEL_FECHA_PAR | IDENTIFICADOR
            """;

    private static final String TEXTO_RECURSIVA = """
            E -> E OP_MAIS T | T
            T -> IDENTIFICADOR
            """;

    private static final String TEXTO_AMBIGUA = """
            E -> E OP_MAIS E | IDENTIFICADOR
            """;

    private static final String TEXTO_SLR_EXPRESSOES = """
            E -> E OP_MAIS T | T
            T -> T OP_VEZES F | F
            F -> DEL_ABRE_PAR E DEL_FECHA_PAR | IDENTIFICADOR
            """;

    private static void testarLivroTexto() throws IOException {
        Gramatica g = Gramatica.ler(TEXTO_LL1, Map.of());
        ConjuntosFirstFollow cf = new ConjuntosFirstFollow(g);
        check("FIRST(E) = { (, id }", tipos(cf.first("E")),
                EnumSet.of(TokenType.DEL_ABRE_PAR,
                        TokenType.IDENTIFICADOR));
        check("FOLLOW(E) = { ), $ }", tipos(cf.follow("E")),
                EnumSet.of(TokenType.DEL_FECHA_PAR,
                        TokenType.EOF));
        check("FOLLOW(T) = { +, ), $ }", tipos(cf.follow("T")),
                EnumSet.of(TokenType.OP_MAIS,
                        TokenType.DEL_FECHA_PAR,
                        TokenType.EOF));
        check("FOLLOW(F) = { *, +, ), $ }", tipos(cf.follow("F")),
                EnumSet.of(TokenType.OP_VEZES,
                        TokenType.OP_MAIS,
                        TokenType.DEL_FECHA_PAR,
                        TokenType.EOF));
        check("EP e anulavel (eps)", cf.anulavel("EP"), true);
        check("tabela LL(1) do livro-texto nao tem conflito",
                TabelaLL1.construir(g, cf).ehLL1(), true);

        Gramatica rec = Gramatica.ler(TEXTO_RECURSIVA, Map.of());
        TabelaLL1 tRec = TabelaLL1.construir(rec, new ConjuntosFirstFollow(rec));
        check("recursao a esquerda e DETECTADA como nao-LL(1)", !tRec.ehLL1(), true);

        Gramatica amb = Gramatica.ler(TEXTO_AMBIGUA, Map.of());
        ColecaoLR0 colAmb = ColecaoLR0.construir(amb);
        TabelaSLR1 tAmb = TabelaSLR1.construir(colAmb, new ConjuntosFirstFollow(amb));
        check("gramatica ambigua e DETECTADA como nao-SLR(1)", !tAmb.ehSLR1(), true);

        Gramatica expr = Gramatica.ler(TEXTO_SLR_EXPRESSOES, Map.of());
        TabelaSLR1 tExpr = TabelaSLR1.construir(ColecaoLR0.construir(expr),
                new ConjuntosFirstFollow(expr));
        check("expressoes do livro-texto sao SLR(1)", tExpr.ehSLR1(), true);
        String fonte = "x + y * (z + w)";
        try {
            new AnalisadorSLR1(new TucupiLexer(new StringReader(fonte)), tExpr).analisar();
            ok("SLR(1) aceita \"x + y * (z + w)\"");
        } catch (ErroSintatico e) {
            falha("SLR(1) deveria aceitar \"" + fonte + "\": " + e);
        }
        try {
            new AnalisadorSLR1(new TucupiLexer(new StringReader("x + * y")), tExpr).analisar();
            falha("SLR(1) deveria rejeitar \"x + * y\"");
        } catch (ErroSintatico e) {
            check("SLR(1) rejeita \"x + * y\" em 1:5", e.linha() == 1 && e.coluna() == 5, true);
        }
    }

    // ---------------------------------------------------------------------
    // 2. gramaticas da Tucupi
    // ---------------------------------------------------------------------

    private static void testarGramaticasTucupi() {
        Gramatica ll1 = Gramatica.ler(GramaticasTucupi.LL1, GramaticasTucupi.LEXEMAS);
        TabelaLL1 tll1 = TabelaLL1.construir(ll1, new ConjuntosFirstFollow(ll1));
        check("gramatica LL(1) da Tucupi: 0 conflitos", tll1.ehLL1(), true);

        Gramatica slr = Gramatica.ler(GramaticasTucupi.SLR1, GramaticasTucupi.LEXEMAS);
        ColecaoLR0 col = ColecaoLR0.construir(slr);
        TabelaSLR1 tslr = TabelaSLR1.construir(col, new ConjuntosFirstFollow(slr));
        check("gramatica SLR(1) da Tucupi: 0 conflitos", tslr.ehSLR1(), true);
        if (!tslr.ehSLR1()) {
            tslr.conflitos().forEach(c -> out.println("        " + c));
        }
    }

    // ---------------------------------------------------------------------
    // 3-5. arquivos
    // ---------------------------------------------------------------------

    private static Veredito recursivo(String fonte) {
        try {
            new AnalisadorSintatico(new TucupiLexer(new StringReader(fonte))).programa();
            return Veredito.aceitoPor();
        } catch (ErroSintatico e) {
            return new Veredito(false, e.linha(), e.coluna());
        }
    }

    private static Veredito ll1(String fonte, TabelaLL1 t) {
        try {
            new AnalisadorLL1(new TucupiLexer(new StringReader(fonte)), t.gramatica(), t).analisar();
            return Veredito.aceitoPor();
        } catch (ErroSintatico e) {
            return new Veredito(false, e.linha(), e.coluna());
        }
    }

    private static Veredito slr(String fonte, TabelaSLR1 t) {
        try {
            new AnalisadorSLR1(new TucupiLexer(new StringReader(fonte)), t).analisar();
            return Veredito.aceitoPor();
        } catch (ErroSintatico e) {
            return new Veredito(false, e.linha(), e.coluna());
        }
    }

    private static TabelaLL1 tabelaLl1;
    private static TabelaSLR1 tabelaSlr;

    private static TabelaLL1 tabelaLl1() {
        if (tabelaLl1 == null) {
            Gramatica g = Gramatica.ler(GramaticasTucupi.LL1, GramaticasTucupi.LEXEMAS);
            tabelaLl1 = TabelaLL1.construir(g, new ConjuntosFirstFollow(g));
        }
        return tabelaLl1;
    }

    private static TabelaSLR1 tabelaSlr() {
        if (tabelaSlr == null) {
            Gramatica g = Gramatica.ler(GramaticasTucupi.SLR1, GramaticasTucupi.LEXEMAS);
            tabelaSlr = TabelaSLR1.construir(ColecaoLR0.construir(g), new ConjuntosFirstFollow(g));
        }
        return tabelaSlr;
    }

    /** Valido: espera aceitacao pelos dois. Invalido: espera a posicao do comentario. */
    private static void comparar(Path p, boolean valido) throws IOException {
        String fonte = Files.readString(p, StandardCharsets.UTF_8);
        Veredito esperado;
        if (valido) {
            esperado = Veredito.aceitoPor();
        } else {
            Matcher m = ESPERA.matcher(fonte);
            if (!m.find()) {
                falha(p.getFileName() + ": sem o comentario \"espera-erro: L:C\"");
                return;
            }
            esperado = new Veredito(false, Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
        }
        Veredito v1 = ll1(fonte, tabelaLl1());
        Veredito v2 = slr(fonte, tabelaSlr());
        String nome = p.getFileName().toString();
        if (v1.equals(esperado) && v2.equals(esperado)) {
            ok(String.format("%-34s LL(1): %-22s SLR(1): %s", nome, v1, v2));
        } else {
            falha(String.format("%-34s esperado %s | LL(1): %s | SLR(1): %s",
                    nome, esperado, v1, v2));
        }
    }

    private static void concordar(Path p) throws IOException {
        String fonte = Files.readString(p, StandardCharsets.UTF_8);
        Veredito r = recursivo(fonte);
        Veredito v1 = ll1(fonte, tabelaLl1());
        Veredito v2 = slr(fonte, tabelaSlr());
        String nome = p.getFileName().toString();
        if (r.equals(v1) && r.equals(v2)) {
            ok(String.format("%-34s recursivo=%s LL(1)=%s SLR(1)=%s", nome, r, v1, v2));
        } else {
            falha(String.format("%-34s recursivo=%s LL(1)=%s SLR(1)=%s", nome, r, v1, v2));
        }
    }

    // ---------------------------------------------------------------------
    // utilitarios
    // ---------------------------------------------------------------------

    private static Set<br.edu.cesupa.tucupi.TokenType> tipos(Set<Simbolo> simbolos) {
        return simbolos.stream().map(Simbolo::tipo)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(TokenType.class)));
    }

    private static void check(String descricao, Object obtido, Object esperado) {
        if (Objects.equals(obtido, esperado)) {
            ok(descricao);
        } else {
            falha(descricao + "  (obtido: " + obtido + ", esperado: " + esperado + ")");
        }
    }

    private static List<Path> listar(Path dir) throws IOException {
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.toString().endsWith(".tcp")).sorted().collect(Collectors.toList());
        }
    }

    private static void secao(String titulo) {
        out.println();
        out.println("== " + titulo + " ==");
    }

    private static void ok(String detalhe) {
        passou++;
        out.println("  [PASSOU] " + detalhe);
    }

    private static void falha(String detalhe) {
        falhou++;
        out.println("  [FALHOU] " + detalhe);
    }
}

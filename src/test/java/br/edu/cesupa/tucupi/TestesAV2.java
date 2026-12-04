package br.edu.cesupa.tucupi;

import br.edu.cesupa.tucupi.backtracking.AnalisadorBacktracking;
import br.edu.cesupa.tucupi.cyk.AnalisadorCYK;
import br.edu.cesupa.tucupi.cyk.FormaNormalChomsky;
import br.edu.cesupa.tucupi.gramatica.CadeiaDeTokens;
import br.edu.cesupa.tucupi.gramatica.ConjuntosFirstFollow;
import br.edu.cesupa.tucupi.gramatica.Gramatica;
import br.edu.cesupa.tucupi.gramatica.GramaticasTucupi;
import br.edu.cesupa.tucupi.gramatica.Rastro;
import br.edu.cesupa.tucupi.gramatica.ResultadoAnalise;
import br.edu.cesupa.tucupi.ll1.AnalisadorLL1;
import br.edu.cesupa.tucupi.ll1.TabelaLL1;
import br.edu.cesupa.tucupi.preditivo.AnalisadorPreditivo;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Testes da AV2: descendente preditivo, descendente com backtracking e CYK.
 *
 * <ol>
 *   <li>CYK e FNC em gramaticas pequenas de livro-texto (inclusive S0 -> eps);</li>
 *   <li>a FNC da Tucupi esta mesmo na Forma Normal de Chomsky;</li>
 *   <li>a gramatica do backtracking nao tem recursao a esquerda;</li>
 *   <li>para cada entrada de teste: os tres metodos dao o resultado esperado,
 *       concordam com o LL(1) por tabela, o preditivo aplica exatamente a
 *       mesma derivacao do LL(1) e os descendentes param na posicao
 *       anotada em {@code espera-erro};</li>
 *   <li>a demonstracao (exemplo 07) provoca retrocesso com tokens consumidos.</li>
 * </ol>
 *
 * <pre>java -cp out br.edu.cesupa.tucupi.TestesAV2 [dir...]</pre>
 */
public final class TestesAV2 {

    private static final Pattern ESPERA = Pattern.compile("espera-erro:\\s*(\\d+):(\\d+)");
    private static int passou = 0;
    private static int falhou = 0;
    private static PrintStream out;

    public static void main(String[] args) throws IOException {
        out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        List<String> dirs = args.length > 0 ? List.of(args)
                : List.of("testes/av2", "testes/sintatico", "exemplos");

        secao("1. CYK e FNC em gramáticas de livro-texto");
        testarLivroTexto();

        secao("2. Gramáticas da Tucupi para os três métodos");
        testarGramaticas();

        secao("3. Entradas: esperado x obtido nos três métodos (e LL(1) por tabela)");
        for (String d : dirs) {
            for (Path p : listar(Path.of(d))) {
                testarArquivo(p);
            }
        }

        secao("4. Demonstração: o backtracking retrocede depois de consumir tokens");
        testarDemo();

        out.println();
        out.printf("Resumo: %d passaram, %d falharam.%n", passou, falhou);
        System.exit(falhou == 0 ? 0 : 1);
    }

    // ---------------------------------------------------------------------

    private static void testarLivroTexto() {
        // S -> ( S ) | eps  : gera a cadeia vazia, logo a FNC precisa de S0 -> eps
        Gramatica parens = Gramatica.ler("S -> DEL_ABRE_PAR S DEL_FECHA_PAR | eps", Map.of());
        AnalisadorCYK cyk = new AnalisadorCYK(FormaNormalChomsky.converter(parens));
        check("FNC de S -> ( S ) | eps tem S0 -> eps", cyk.fnc().geraVazia(), true);
        check("FNC de S -> ( S ) | eps está em FNC", cyk.fnc().verificar(), List.of());
        for (String c : List.of("", "()", "(())", "((()))")) {
            check("CYK aceita \"" + c + "\"", cyk.analisar(parenteses(c), Rastro.desligado()).aceito(), true);
        }
        for (String c : List.of("(", ")(", "(()", "())")) {
            check("CYK rejeita \"" + c + "\"", cyk.analisar(parenteses(c), Rastro.desligado()).aceito(), false);
        }

        // expressoes com recursao a esquerda: E -> E + T | T ; T -> T * F | F ; F -> ( E ) | id
        Gramatica expr = Gramatica.ler("""
                E -> E OP_MAIS T | T
                T -> T OP_VEZES F | F
                F -> DEL_ABRE_PAR E DEL_FECHA_PAR | IDENTIFICADOR
                """, Map.of());
        AnalisadorCYK ce = new AnalisadorCYK(FormaNormalChomsky.converter(expr));
        check("FNC de E/T/F não gera vazia", ce.fnc().geraVazia(), false);
        check("CYK aceita id + id * id",
                ce.analisar(cadeia(TokenType.IDENTIFICADOR, TokenType.OP_MAIS, TokenType.IDENTIFICADOR,
                        TokenType.OP_VEZES, TokenType.IDENTIFICADOR), Rastro.desligado()).aceito(), true);
        check("CYK rejeita id + * id",
                ce.analisar(cadeia(TokenType.IDENTIFICADOR, TokenType.OP_MAIS, TokenType.OP_VEZES,
                        TokenType.IDENTIFICADOR), Rastro.desligado()).aceito(), false);
        check("CYK rejeita a cadeia vazia em E/T/F", ce.analisar(cadeia(), Rastro.desligado()).aceito(), false);
    }

    private static void testarGramaticas() {
        FormaNormalChomsky fnc = new AnalisadorCYK().fnc();
        check("FNC da Tucupi: toda regra é A -> B C ou A -> a", fnc.verificar(), List.of());
        check("FNC da Tucupi não tem S0 -> eps (a Tucupi não gera a cadeia vazia)", fnc.geraVazia(), false);

        Gramatica bt = Gramatica.ler(GramaticasTucupi.BACKTRACKING, GramaticasTucupi.LEXEMAS);
        ConjuntosFirstFollow cf = new ConjuntosFirstFollow(bt);
        List<String> recursivas = new ArrayList<>();
        for (String a : bt.naoTerminais()) {
            if (alcancaPelaEsquerda(bt, cf, a)) {
                recursivas.add(a);
            }
        }
        check("gramática do backtracking sem recursão à esquerda (direta ou indireta)", recursivas, List.of());
        check("gramática do backtracking tem prefixos comuns (não é fatorada)",
                bt.producoesDe("comando").stream().filter(p -> !p.vazia()
                        && p.corpo().get(0).ehTerminal()
                        && p.corpo().get(0).tipo() == TokenType.IDENTIFICADOR).count(), 2L);
    }

    /** A =>+ A ... pela esquerda (considerando prefixos anulaveis). */
    private static boolean alcancaPelaEsquerda(Gramatica g, ConjuntosFirstFollow cf, String alvo) {
        java.util.Deque<String> pilha = new java.util.ArrayDeque<>(List.of(alvo));
        java.util.Set<String> vistos = new java.util.HashSet<>();
        while (!pilha.isEmpty()) {
            String a = pilha.pop();
            for (var p : g.producoesDe(a)) {
                for (var s : p.corpo()) {
                    if (s.ehTerminal()) {
                        break;
                    }
                    if (s.nome().equals(alvo)) {
                        return true;
                    }
                    if (vistos.add(s.nome())) {
                        pilha.push(s.nome());
                    }
                    if (!cf.anulavelSequencia(List.of(s))) {
                        break;
                    }
                }
            }
        }
        return false;
    }

    private static void testarArquivo(Path p) throws IOException {
        String fonte = Files.readString(p, StandardCharsets.UTF_8);
        String nome = p.toString();
        CadeiaDeTokens c = CadeiaDeTokens.deTexto(fonte);
        if (!c.lexicamenteValida()) {
            check(nome + ": erro léxico (não chega aos sintáticos)", MainTresMetodos.esperaRejeitar(p, fonte), true);
            return;
        }
        boolean esperaAceitar = !MainTresMetodos.esperaRejeitar(p, fonte);

        AnalisadorPreditivo pred = new AnalisadorPreditivo();
        ResultadoAnalise rp = pred.analisar(c, Rastro.desligado());
        AnalisadorBacktracking back = new AnalisadorBacktracking();
        ResultadoAnalise rb = back.analisar(c, Rastro.desligado());
        ResultadoAnalise rc = new AnalisadorCYK().analisar(c, Rastro.desligado());

        // referencia independente: LL(1) dirigido por tabela (etapa anterior)
        Gramatica g = Gramatica.ler(GramaticasTucupi.LL1, GramaticasTucupi.LEXEMAS);
        AnalisadorLL1 ll1 = new AnalisadorLL1(new TucupiLexer(new StringReader(fonte)), g,
                TabelaLL1.construir(g, new ConjuntosFirstFollow(g)));
        boolean aceitoLl1;
        try {
            ll1.analisar();
            aceitoLl1 = true;
        } catch (ErroSintatico e) {
            aceitoLl1 = false;
        }

        String esperado = esperaAceitar ? "aceita" : "rejeita";
        String obtido = String.format("preditivo=%s backtracking=%s CYK=%s LL(1)=%s",
                v(rp.aceito()), v(rb.aceito()), v(rc.aceito()), v(aceitoLl1));
        boolean certo = rp.aceito() == esperaAceitar && rb.aceito() == esperaAceitar
                && rc.aceito() == esperaAceitar && aceitoLl1 == esperaAceitar;
        registrar(certo, nome + " (" + c.tamanho() + " tokens): esperado " + esperado + "; " + obtido);

        if (esperaAceitar && rp.aceito()) {
            check(nome + ": preditivo aplica a MESMA derivação que o LL(1) por tabela",
                    ids(pred.derivacao()), ids(ll1.derivacao()));
        }
        Matcher m = ESPERA.matcher(fonte);
        if (!esperaAceitar && m.find()) {
            String pos = m.group(1) + ":" + m.group(2);
            check(nome + ": preditivo para em " + pos, posicao(rp, c), pos);
            check(nome + ": backtracking para em " + pos, posicao(rb, c), pos);
        }
    }

    private static void testarDemo() throws IOException {
        Path demo = Path.of("exemplos/07_demo_backtracking.tcp");
        if (!Files.exists(demo)) {
            return;
        }
        CadeiaDeTokens c = CadeiaDeTokens.deTexto(Files.readString(demo, StandardCharsets.UTF_8));
        AnalisadorBacktracking b = new AnalisadorBacktracking();
        check("exemplo 07 aceito pelo backtracking", b.analisar(c, Rastro.desligado()).aceito(), true);
        var eventos = b.eventos();
        check("exemplo 07: atribuição tentada, consome \"mostrar\", falha e volta para a chamada",
                eventos.stream().anyMatch(e -> e.naoTerminal().equals("comando") && e.consumidos() == 1
                        && !e.etapaPosterior()), true);
        check("exemplo 07: \"se\" com senao consome 13 tokens, falha e volta para o se sem senao",
                eventos.stream().anyMatch(e -> e.naoTerminal().equals("condicional") && e.consumidos() == 13),
                true);
        check("exemplo 07: há retrocesso por falha numa etapa POSTERIOR",
                eventos.stream().anyMatch(AnalisadorBacktracking.Retrocesso::etapaPosterior), true);
    }

    // ---------------------------------------------------------------------

    private static String posicao(ResultadoAnalise r, CadeiaDeTokens c) {
        if (r.aceito()) {
            return "aceito";
        }
        Token t = c.get(r.posicaoErro());
        return t.linha() + ":" + t.coluna();
    }

    private static List<Integer> ids(List<br.edu.cesupa.tucupi.gramatica.Producao> d) {
        return d.stream().map(br.edu.cesupa.tucupi.gramatica.Producao::id).collect(Collectors.toList());
    }

    private static String v(boolean aceito) {
        return aceito ? "aceita" : "rejeita";
    }

    private static CadeiaDeTokens parenteses(String s) {
        List<Token> ts = new ArrayList<>();
        for (int i = 0; i < s.length(); i++) {
            ts.add(new Token(s.charAt(i) == '(' ? TokenType.DEL_ABRE_PAR : TokenType.DEL_FECHA_PAR,
                    String.valueOf(s.charAt(i)), null, 1, i + 1));
        }
        return CadeiaDeTokens.deLista(ts);
    }

    private static CadeiaDeTokens cadeia(TokenType... tipos) {
        List<Token> ts = new ArrayList<>();
        for (int i = 0; i < tipos.length; i++) {
            ts.add(new Token(tipos[i], tipos[i].name(), null, 1, i + 1));
        }
        return CadeiaDeTokens.deLista(ts);
    }

    private static void check(String descricao, Object obtido, Object esperado) {
        boolean ok = java.util.Objects.equals(obtido, esperado);
        registrar(ok, ok ? descricao : descricao + "  (obtido: " + obtido + ", esperado: " + esperado + ")");
    }

    private static void registrar(boolean ok, String texto) {
        if (ok) {
            passou++;
            out.println("  [ok]    " + texto);
        } else {
            falhou++;
            out.println("  [FALHA] " + texto);
        }
    }

    private static List<Path> listar(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(f -> f.toString().endsWith(".tcp")).sorted().collect(Collectors.toList());
        }
    }

    private static void secao(String titulo) {
        out.println();
        out.println("== " + titulo + " ==");
    }
}

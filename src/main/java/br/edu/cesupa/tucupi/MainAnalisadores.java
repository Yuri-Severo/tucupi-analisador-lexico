package br.edu.cesupa.tucupi;

import br.edu.cesupa.tucupi.gramatica.ConjuntosFirstFollow;
import br.edu.cesupa.tucupi.gramatica.Gramatica;
import br.edu.cesupa.tucupi.gramatica.GramaticasTucupi;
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

/**
 * CLI dos analisadores sintaticos table-driven: LL(1) e SLR(1).
 *
 * <pre>
 *   java -cp out br.edu.cesupa.tucupi.MainAnalisadores --relatorio
 *   java -cp out br.edu.cesupa.tucupi.MainAnalisadores [--resumo] [--ascii] [--so-ll1|--so-slr] arquivo.tcp
 * </pre>
 *
 * <p>Codigo de saida: 0 = aceito pelos analisadores pedidos; 1 = rejeitado;
 * 2 = uso incorreto.</p>
 */
public final class MainAnalisadores {

    private MainAnalisadores() {
    }

    public static void main(String[] args) throws IOException {
        PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out),
                true, StandardCharsets.UTF_8);
        boolean relatorio = false;
        boolean ascii = false;
        boolean soLl1 = false;
        boolean soSlr = false;
        boolean resumo = false;
        String arquivo = null;
        for (String a : args) {
            switch (a) {
                case "--relatorio" -> relatorio = true;
                case "--ascii" -> ascii = true;
                case "--so-ll1" -> soLl1 = true;
                case "--so-slr" -> soSlr = true;
                case "--resumo" -> resumo = true;
                case "-h", "--ajuda" -> {
                    uso(out);
                    return;
                }
                default -> arquivo = a;
            }
        }
        if (arquivo == null && !relatorio) {
            uso(out);
            System.exit(2);
        }

        Gramatica gLl1 = Gramatica.ler(GramaticasTucupi.LL1, GramaticasTucupi.LEXEMAS);
        ConjuntosFirstFollow cfLl1 = new ConjuntosFirstFollow(gLl1);
        TabelaLL1 tabelaLl1 = TabelaLL1.construir(gLl1, cfLl1);

        Gramatica gSlr = Gramatica.ler(GramaticasTucupi.SLR1, GramaticasTucupi.LEXEMAS);
        ConjuntosFirstFollow cfSlr = new ConjuntosFirstFollow(gSlr);
        ColecaoLR0 colecao = ColecaoLR0.construir(gSlr);
        TabelaSLR1 tabelaSlr = TabelaSLR1.construir(colecao, cfSlr);

        if (relatorio) {
            out.println("==== GRAMATICA LL(1) (fatorada, sem recursao a esquerda) ====");
            out.print(gLl1.comoTexto());
            out.println();
            out.println("==== CONJUNTOS FIRST e FOLLOW (LL(1)) ====");
            cfLl1.imprimir(out);
            out.println();
            out.println("==== TABELA DE ANALISE LL(1) ====");
            tabelaLl1.imprimir(out);
            out.println();
            out.println("==== GRAMATICA SLR(1) (mesma linguagem, recursao a esquerda) ====");
            out.print(gSlr.comoTexto());
            out.println();
            out.println("==== CONJUNTOS FIRST e FOLLOW (SLR) ====");
            cfSlr.imprimir(out);
            out.println();
            out.println("==== COLECAO DE ITENS LR(0) ====");
            colecao.imprimir(out);
            out.println();
            out.println("==== TABELA DE ANALISE SLR(1) ====");
            tabelaSlr.imprimir(out);
            out.println();
        }

        if (arquivo == null) {
            return;
        }
        String fonte = Files.readString(Path.of(arquivo), StandardCharsets.UTF_8);
        boolean tudoAceito = true;
        if (!soSlr) {
            tudoAceito &= executarLl1(fonte, arquivo, tabelaLl1, ascii, resumo, out);
        }
        if (!soLl1) {
            tudoAceito &= executarSlr1(fonte, arquivo, tabelaSlr, ascii, resumo, out);
        }
        System.exit(tudoAceito ? 0 : 1);
    }

    private static boolean executarLl1(String fonte, String nome, TabelaLL1 tabela,
                                       boolean ascii, boolean resumo, PrintStream out) {
        out.println("==== LL(1) : " + nome + " ====");
        if (!tabela.ehLL1()) {
            out.println("Gramatica nao e LL(1); analise nao executada.");
            return false;
        }
        AnalisadorLL1 analisador = new AnalisadorLL1(new TucupiLexer(new StringReader(fonte)),
                tabela.gramatica(), tabela);
        try {
            NoSintatico raiz = analisador.analisar();
            out.printf("ACEITO pelo LL(1): %d producoes na derivacao mais a esquerda.%n",
                    analisador.derivacao().size());
            if (!resumo) {
                out.println();
                out.print(new ImpressoraArvore(ascii).comoTexto(raiz));
            }
            return true;
        } catch (ErroSintatico e) {
            out.println("REJEITADO pelo LL(1):");
            out.println(e.relatorio());
            return false;
        }
    }

    private static boolean executarSlr1(String fonte, String nome, TabelaSLR1 tabela,
                                        boolean ascii, boolean resumo, PrintStream out) {
        out.println("==== SLR(1) : " + nome + " ====");
        if (!tabela.ehSLR1()) {
            out.println("Gramatica nao e SLR(1); analise nao executada.");
            return false;
        }
        AnalisadorSLR1 analisador = new AnalisadorSLR1(new TucupiLexer(new StringReader(fonte)), tabela);
        try {
            NoSintatico raiz = analisador.analisar();
            out.printf("ACEITO pelo SLR(1): %d reducoes.%n", analisador.derivacao().size());
            if (!resumo) {
                out.println();
                out.print(new ImpressoraArvore(ascii).comoTexto(raiz));
            }
            return true;
        } catch (ErroSintatico e) {
            out.println("REJEITADO pelo SLR(1):");
            out.println(e.relatorio());
            return false;
        }
    }

    private static void uso(PrintStream out) {
        out.println("""
                uso: java -cp out br.edu.cesupa.tucupi.MainAnalisadores [opcoes] [arquivo.tcp]
                  --relatorio   imprime gramaticas, FIRST/FOLLOW, tabelas LL(1), itens LR(0) e tabela SLR(1)
                  --so-ll1      roda apenas o analisador LL(1) sobre o arquivo
                  --so-slr      roda apenas o analisador SLR(1) sobre o arquivo
                  --resumo      so o veredito e o numero de passos (sem a arvore)
                  --ascii       desenha a arvore com |-- e `-- (terminal sem UTF-8)
                  -h, --ajuda   mostra esta ajuda
                Codigo de saida: 0 = aceito, 1 = rejeitado, 2 = uso incorreto""");
    }
}
